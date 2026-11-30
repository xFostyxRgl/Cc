package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}

@Keep
@IgnoreExtraProperties
data class PrivateAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val darkMode: Boolean = true,
    val notifyLikes: Boolean = true,
    val notifyComments: Boolean = true,
    val notifyFollows: Boolean = true,
    val notifyMessages: Boolean = true,
    val notifyBumps: Boolean = true,
    val blockedUserIds: List<String> = emptyList(),
    val savedPostIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarData: String = "",
    val bannerData: String = "",
    val locationLabel: String = "",
    val linkUrl: String = "",
    val privateAccount: Boolean = false,
    val discoverable: Boolean = true,
    val online: Boolean = true,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val postsCount: Long = 0L,
    val friendsCount: Long = 0L,
    val friendIds: List<String> = emptyList(),
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class MediaType { PHOTO, VIDEO, TEXT }
enum class PostVisibility { PUBLIC, FRIENDS }

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val caption: String = "",
    val mediaType: String = MediaType.PHOTO.name,
    val mediaData: String = "",
    val videoDurationSec: Long = 0L,
    val hashtags: List<String> = emptyList(),
    val category: String = "General",
    val visibility: String = PostVisibility.PUBLIC.name,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMediaType(): MediaType = safeEnum(mediaType, MediaType.PHOTO)
}

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

const val STORY_TTL_MS: Long = 24L * 60L * 60L * 1000L

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val mediaData: String = "",
    val caption: String = "",
    val active: Boolean = true,
    val viewersCount: Long = 0L,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs in 1..nowMs

    fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long =
        if (expiresAtMs <= 0L) STORY_TTL_MS else (expiresAtMs - nowMs).coerceIn(0L, STORY_TTL_MS)

    fun remainingFraction(nowMs: Long = System.currentTimeMillis()): Float =
        (remainingMillis(nowMs).toFloat() / STORY_TTL_MS.toFloat()).coerceIn(0f, 1f)

    fun isExpiringSoon(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs > 0L && remainingMillis(nowMs) in 1L..(2L * 60L * 60L * 1000L)

    fun remainingLabel(nowMs: Long = System.currentTimeMillis()): String {
        val rem = remainingMillis(nowMs)
        if (rem <= 0L && expiresAtMs > 0L) return "Expired"
        val totalMinutes = (rem / (60L * 1000L)).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        return when {
            hours >= 1L -> "${hours}h"
            totalMinutes >= 1L -> "${totalMinutes}m"
            else -> "<1m"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Follow(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val targetId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BumpBeacon(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarData: String = "",
    val zoneBucket: String = "zone_global",
    val venueLabel: String = "Nearby Hub",
    val discoverable: Boolean = true,
    val shakingNow: Boolean = false,
    val friendIds: List<String> = emptyList(),
    val bumpNonce: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ConnectionMethod { SHAKE, QR, NEARBY, PROFILE }
enum class RequestStatus { PENDING, ACCEPTED, DECLINED }

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromId: String = "",
    val fromUsername: String = "",
    val fromName: String = "",
    val fromAvatar: String = "",
    val toId: String = "",
    val toUsername: String = "",
    val toName: String = "",
    val toAvatar: String = "",
    val method: String = ConnectionMethod.NEARBY.name,
    val status: String = RequestStatus.PENDING.name,
    val participantIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val connectedVia: String = ConnectionMethod.NEARBY.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ChatType { DIRECT, GROUP }
enum class MessageType { TEXT, IMAGE, VIDEO, VOICE }

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val chatType: String = ChatType.DIRECT.name,
    val title: String = "",
    val memberUids: List<String> = emptyList(),
    val createdBy: String = "",
    val lastMessageText: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastMessageSenderId: String = "",
    val typingUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedChatType(): ChatType = safeEnum(chatType, ChatType.DIRECT)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaData: String = "",
    val audioData: String = "",
    val audioDurationSec: Long = 0L,
    val reactions: Map<String, String> = emptyMap(),
    val readBy: List<String> = emptyList(),
    val deliveredTo: List<String> = emptyList(),
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): MessageType = safeEnum(messageType, MessageType.TEXT)
}

enum class NotificationType {
    FOLLOW, LIKE, COMMENT, FRIEND_REQUEST, FRIEND_ACCEPTED, MESSAGE, STORY
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorUsername: String = "",
    val actorName: String = "",
    val actorAvatar: String = "",
    val type: String = NotificationType.LIKE.name,
    val targetId: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedType(): NotificationType = safeEnum(type, NotificationType.LIKE)
}
