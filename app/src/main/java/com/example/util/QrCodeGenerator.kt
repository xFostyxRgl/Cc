package com.example.util

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure-Kotlin QR Code matrix generator (Version 4-L, 33x33, Byte mode up to 78 bytes)
 * with Reed-Solomon error correction, standard finder/timing/alignment patterns, and mask 0.
 */
object QrCodeGenerator {
    private const val SIZE = 33
    private const val DATA_CODEWORDS = 80
    private const val EC_CODEWORDS = 20

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsEncode(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGeneratorPoly(ecCount)
        val res = IntArray(ecCount)
        for (b in data) {
            val factor = b xor res[0]
            System.arraycopy(res, 1, res, 0, ecCount - 1)
            res[ecCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecCount) {
                    res[j] = res[j] xor gfMul(gen[j + 1], factor)
                }
            }
        }
        return res
    }

    fun generateMatrix(payload: String): Array<BooleanArray> {
        val bytes = payload.toByteArray(Charsets.UTF_8).take(76)
        val bits = ArrayList<Int>(DATA_CODEWORDS * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value shr i) and 1)
            }
        }
        // Byte mode indicator (0100), 8-bit length
        pushBits(0b0100, 4)
        pushBits(bytes.size, 8)
        for (b in bytes) pushBits(b.toInt() and 0xFF, 8)
        // Terminator
        val maxBits = DATA_CODEWORDS * 8
        for (i in 0 until minOf(4, maxBits - bits.size)) bits.add(0)
        while (bits.size % 8 != 0) bits.add(0)
        var padIndex = 0
        while (bits.size < maxBits) {
            pushBits(if (padIndex % 2 == 0) 0xEC else 0x11, 8)
            padIndex++
        }

        val dataCw = IntArray(DATA_CODEWORDS) { idx ->
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[idx * 8 + b]
            }
            v
        }
        val ecCw = rsEncode(dataCw, EC_CODEWORDS)
        val allCw = IntArray(DATA_CODEWORDS + EC_CODEWORDS)
        System.arraycopy(dataCw, 0, allCw, 0, DATA_CODEWORDS)
        System.arraycopy(ecCw, 0, allCw, DATA_CODEWORDS, EC_CODEWORDS)

        val matrix = Array(SIZE) { BooleanArray(SIZE) }
        val reserved = Array(SIZE) { BooleanArray(SIZE) }

        fun setModule(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until SIZE && c in 0 until SIZE) {
                matrix[r][c] = dark
                reserved[r][c] = true
            }
        }

        fun drawFinder(row: Int, col: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = row + dr
                    val c = col + dc
                    if (r !in 0 until SIZE || c !in 0 until SIZE) continue
                    val dark = dr in 0..6 && dc in 0..6 && (
                        dr == 0 || dr == 6 || dc == 0 || dc == 6 ||
                            (dr in 2..4 && dc in 2..4)
                        )
                    setModule(r, c, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, SIZE - 7)
        drawFinder(SIZE - 7, 0)

        // Alignment pattern at (26, 26) for Version 4 (33x33)
        for (dr in -2..2) {
            for (dc in -2..2) {
                val dark = kotlin.math.abs(dr) == 2 || kotlin.math.abs(dc) == 2 || (dr == 0 && dc == 0)
                setModule(26 + dr, 26 + dc, dark)
            }
        }

        // Timing patterns
        for (i in 8 until SIZE - 8) {
            val dark = i % 2 == 0
            if (!reserved[6][i]) setModule(6, i, dark)
            if (!reserved[i][6]) setModule(i, 6, dark)
        }

        // Dark module
        setModule(SIZE - 8, 8, true)

        // Reserve format info areas
        for (i in 0..8) {
            if (!reserved[8][i]) reserved[8][i] = true
            if (!reserved[i][8]) reserved[i][8] = true
        }
        for (i in SIZE - 8 until SIZE) {
            reserved[8][i] = true
            reserved[i][8] = true
        }

        // Place data bits in zig-zag
        val totalBits = allCw.size * 8
        var bitIdx = 0
        var col = SIZE - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until SIZE) {
                val r = if (upward) SIZE - 1 - step else step
                for (dc in 0..1) {
                    val c = col - dc
                    if (!reserved[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            (allCw[bitIdx / 8] shr (7 - (bitIdx % 8))) and 1
                        } else 0
                        bitIdx++
                        val masked = if ((r + c) % 2 == 0) bit xor 1 else bit
                        matrix[r][c] = masked == 1
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // Format info for EC Level L (01), Mask 0 (000) -> 0x77C4 (111011111000100)
        val formatBits = 0b111011111000100
        val coords1 = listOf(
            8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5, 8 to 7, 8 to 8,
            7 to 8, 5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8
        )
        val coords2 = listOf(
            SIZE - 1 to 8, SIZE - 2 to 8, SIZE - 3 to 8, SIZE - 4 to 8,
            SIZE - 5 to 8, SIZE - 6 to 8, SIZE - 7 to 8,
            8 to SIZE - 8, 8 to SIZE - 7, 8 to SIZE - 6, 8 to SIZE - 5,
            8 to SIZE - 4, 8 to SIZE - 3, 8 to SIZE - 2, 8 to SIZE - 1
        )
        for (i in 0 until 15) {
            val dark = ((formatBits shr (14 - i)) and 1) == 1
            val (r1, c1) = coords1[i]
            val (r2, c2) = coords2[i]
            matrix[r1][c1] = dark
            matrix[r2][c2] = dark
        }

        return matrix
    }
}

@Composable
fun QrCodeCard(
    payload: String,
    size: Dp = 200.dp,
    modifier: Modifier = Modifier
) {
    val matrix = remember(payload) { QrCodeGenerator.generateMatrix(payload) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val count = matrix.size
            val cellSize = this.size.width / count
            for (r in 0 until count) {
                for (c in 0 until count) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color(0xFF0E091A),
                            topLeft = Offset(c * cellSize, r * cellSize),
                            size = Size(cellSize + 0.5f, cellSize + 0.5f)
                        )
                    }
                }
            }
        }
    }
}
