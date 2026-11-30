package com.example

import com.example.data.model.AppNotification
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.ChatType
import com.example.data.model.MediaType
import com.example.data.model.MessageType
import com.example.data.model.NotificationType
import com.example.data.model.Post
import com.example.data.model.Story
import com.example.data.model.safeEnum
import com.example.data.repository.AuthRepository
import com.example.util.QrCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class ChatXUnitTest {

    @Test
    fun `username sanitization normalizes handles`() {
        assertEquals("mayavibes99", AuthRepository.sanitizeUsername(" @Maya.Vibes-99! "))
        assertEquals("maya_vibes99", AuthRepository.sanitizeUsername(" @Maya_Vibes99 "))
        assertTrue(AuthRepository.isValidUsernameFormat("maya_vibes99"))
        assertFalse(AuthRepository.isValidUsernameFormat("ab"))
        assertFalse(AuthRepository.isValidUsernameFormat("Bad-Name"))
    }

    @Test
    fun `qr matrix produces valid 33x33 grid with finder patterns`() {
        val matrix = QrCodeGenerator.generateMatrix("chatx://bump/user123/@mayavibes")
        assertEquals(33, matrix.size)
        assertTrue(matrix.all { it.size == 33 })
        // Top-left 7x7 finder outer border must be dark
        assertTrue(matrix[0][0])
        assertTrue(matrix[0][6])
        assertTrue(matrix[6][0])
        assertTrue(matrix[3][3]) // center module
        assertFalse(matrix[1][1]) // inner white ring
    }

    @Test
    fun `coarse zone bucketing rounds exact GPS coordinates`() {
        val lat = 40.712776
        val lon = -74.005974
        val bucket = "zone_${(lat * 100.0).roundToInt()}_${(lon * 100.0).roundToInt()}"
        assertEquals("zone_4071_-7401", bucket)
        assertFalse(bucket.contains("712776"))
    }

    @Test
    fun `models resolve enums safely and track 24h story expiration`() {
        assertEquals(MediaType.PHOTO, safeEnum("UNKNOWN", MediaType.PHOTO))
        assertEquals(MediaType.VIDEO, Post(mediaType = "video").resolvedMediaType())
        assertEquals(ChatType.GROUP, Chat(chatType = "GROUP").resolvedChatType())
        assertEquals(MessageType.VOICE, ChatMessage(messageType = "VOICE").resolvedType())
        assertEquals(NotificationType.FRIEND_REQUEST, AppNotification(type = "FRIEND_REQUEST").resolvedType())

        val now = 1_700_000_000_000L
        assertTrue(Story(expiresAtMs = now - 1000L).isExpired(now))
        assertFalse(Story(expiresAtMs = now + 60_000L).isExpired(now))

        val halfDayLeft = Story(expiresAtMs = now + 12L * 60L * 60L * 1000L)
        assertEquals(0.5f, halfDayLeft.remainingFraction(now), 0.01f)
        assertEquals("12h", halfDayLeft.remainingLabel(now))
        assertFalse(halfDayLeft.isExpiringSoon(now))

        val fortyFiveMinLeft = Story(expiresAtMs = now + 45L * 60L * 1000L)
        assertEquals("45m", fortyFiveMinLeft.remainingLabel(now))
        assertTrue(fortyFiveMinLeft.isExpiringSoon(now))
    }

    @Test
    fun `remote media url helper distinguishes Firebase Storage URLs from data URIs`() {
        assertTrue(com.example.util.MediaUtils.isRemoteMediaUrl("https://firebasestorage.googleapis.com/v0/b/app/o/stories%2F1.jpg"))
        assertTrue(com.example.util.MediaUtils.isRemoteMediaUrl("http://10.0.2.2:9199/stories/test.jpg"))
        assertTrue(com.example.util.MediaUtils.isRemoteMediaUrl("content://media/external/images/media/42"))
        assertFalse(com.example.util.MediaUtils.isRemoteMediaUrl("data:image/jpeg;base64,/9j/4AAQ"))
        assertFalse(com.example.util.MediaUtils.isRemoteMediaUrl(""))
        assertFalse(com.example.util.MediaUtils.isRemoteMediaUrl(null))
    }
}
