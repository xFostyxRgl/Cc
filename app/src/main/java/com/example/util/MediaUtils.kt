package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object MediaUtils {
    private val bitmapCache = LruCache<Int, ImageBitmap>(48)

    fun isRemoteMediaUrl(data: String?): Boolean {
        if (data.isNullOrBlank()) return false
        val normalized = data.trim().lowercase()
        return normalized.startsWith("http://") ||
            normalized.startsWith("https://") ||
            normalized.startsWith("content://") ||
            normalized.startsWith("file://")
    }

    fun decodeDataUriToBytes(dataUri: String?): ByteArray? {
        if (dataUri.isNullOrBlank() || isRemoteMediaUrl(dataUri)) return null
        return try {
            val base64Part = if (dataUri.contains(",")) dataUri.substringAfter(",") else dataUri
            Base64.decode(base64Part, Base64.DEFAULT)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeDataUriToImageBitmap(dataUri: String?): ImageBitmap? {
        if (dataUri.isNullOrBlank() || isRemoteMediaUrl(dataUri)) return null
        val key = dataUri.hashCode()
        bitmapCache.get(key)?.let { return it }
        return try {
            val bytes = decodeDataUriToBytes(dataUri) ?: return null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val imageBmp = bmp.asImageBitmap()
            bitmapCache.put(key, imageBmp)
            imageBmp
        } catch (_: Exception) {
            null
        }
    }

    suspend fun encodeToJpegBytes(
        context: Context?,
        file: File?,
        uri: Uri?,
        maxDimension: Int = 1080,
        quality: Int = 84
    ): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val decoded = when {
                file != null && file.exists() -> {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
                    val sample = calculateSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
                    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                }
                uri != null && context != null -> {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, boundsOpts)
                    }
                    if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null
                    val sample = calculateSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                }
                else -> null
            } ?: return@withContext null

            val scaled = scaleBitmap(decoded, maxDimension)
            var q = quality
            val baos = ByteArrayOutputStream()
            do {
                baos.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, q, baos)
                q -= 10
            } while (baos.size() > 1_800_000 && q >= 40)

            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            baos.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateSampleSize(origW: Int, origH: Int, maxDimension: Int): Int {
        var sampleSize = 1
        while (origW / sampleSize > maxDimension * 2 || origH / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    suspend fun encodeImageUriToDataUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 640,
        quality: Int = 72
    ): String? = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return@withContext null

            val sampleSize = calculateSampleSize(origW, origH, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val scaled = scaleBitmap(decoded, maxDimension)
            val result = compressBitmapToDataUri(scaled, quality)
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            result
        } catch (_: Exception) {
            null
        }
    }

    suspend fun encodeBitmapFileToDataUri(
        file: File,
        maxDimension: Int = 640,
        quality: Int = 72
    ): String? = withContext(Dispatchers.IO) {
        try {
            val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext null
            val scaled = scaleBitmap(decoded, maxDimension)
            val result = compressBitmapToDataUri(scaled, quality)
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            result
        } catch (_: Exception) {
            null
        }
    }

    data class VideoExtractionResult(
        val thumbnailDataUri: String,
        val durationSec: Long
    )

    suspend fun extractVideoThumbnailAndDuration(
        context: Context,
        uri: Uri
    ): VideoExtractionResult? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val scaled = scaleBitmap(frame, 640)
            val dataUri = compressBitmapToDataUri(scaled, 70)
            if (scaled !== frame) frame.recycle()
            scaled.recycle()
            VideoExtractionResult(
                thumbnailDataUri = dataUri,
                durationSec = (durationMs / 1000L).coerceAtLeast(1L)
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun scaleBitmap(src: Bitmap, maxDimension: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDimension && h <= maxDimension) return src
        val ratio = if (w >= h) maxDimension.toFloat() / w else maxDimension.toFloat() / h
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    private fun compressBitmapToDataUri(bitmap: Bitmap, initialQuality: Int): String {
        var q = initialQuality
        val baos = ByteArrayOutputStream()
        do {
            baos.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
            q -= 10
        } while (baos.size() > 220_000 && q >= 30)
        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$encoded"
    }
}

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun startRecording(): Boolean {
        return try {
            stopAndDiscard()
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            outputFile = file
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(32000)
                setAudioSamplingRate(16000)
                setMaxDuration(30_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            startedAtMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            stopAndDiscard()
            false
        }
    }

    fun stopAndEncode(): Pair<String, Long>? {
        val file = outputFile ?: return null
        val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
        return try {
            recorder?.apply {
                stop()
                release()
            }
            recorder = null
            val bytes = file.readBytes()
            file.delete()
            outputFile = null
            if (bytes.isEmpty() || bytes.size > 280_000) return null
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:audio/mp4;base64,$b64" to durationSec
        } catch (_: Exception) {
            stopAndDiscard()
            null
        }
    }

    fun stopAndDiscard() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

class VoicePlayerHelper(private val context: Context) {
    private var player: MediaPlayer? = null
    private var tempFile: File? = null

    fun playDataUri(dataUri: String, onComplete: () -> Unit) {
        stop()
        try {
            val base64Part = if (dataUri.contains(",")) dataUri.substringAfter(",") else dataUri
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val file = File(context.cacheDir, "play_${System.currentTimeMillis()}.m4a")
            FileOutputStream(file).use { it.write(bytes) }
            tempFile = file
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stop()
                    onComplete()
                }
                start()
            }
        } catch (_: Exception) {
            stop()
            onComplete()
        }
    }

    fun stop() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        tempFile?.delete()
        tempFile = null
    }
}
