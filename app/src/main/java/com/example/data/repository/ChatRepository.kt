package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AppNotification
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.ChatType
import com.example.data.model.MessageType
import com.example.data.model.NotificationType
import com.example.data.model.PublicProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeMyChats(userId: String): Flow<List<Chat>> = flow {
        val path = "chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMyNotifications(userId: String): Flow<List<AppNotification>> = flow {
        val path = "users/$userId/notifications"
        emitAll(
            db.collection("users").document(userId).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(myUid: String, otherUid: String): Result<String> {
        val sorted = listOf(myUid, otherUid).sorted()
        val chatId = "dm_${sorted[0]}_${sorted[1]}"
        val path = "chats/$chatId"
        return try {
            requireUserId()
            val chatRef = db.collection("chats").document(chatId)
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                chatRef.set(
                    mapOf(
                        "chatType" to ChatType.DIRECT.name,
                        "title" to "",
                        "memberUids" to sorted,
                        "createdBy" to myUid,
                        "lastMessageText" to "",
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastMessageSenderId" to "",
                        "typingUids" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(title: String, memberUids: List<String>): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Group name required."))
        val distinctMembers = (memberUids + uid).distinct().take(50)
        if (distinctMembers.size < 2) return Result.failure(IllegalArgumentException("Select at least 1 member."))
        val chatRef = db.collection("chats").document()
        return try {
            chatRef.set(
                mapOf(
                    "chatType" to ChatType.GROUP.name,
                    "title" to cleanTitle,
                    "memberUids" to distinctMembers,
                    "createdBy" to uid,
                    "lastMessageText" to "Group created",
                    "lastMessageType" to MessageType.TEXT.name,
                    "lastMessageSenderId" to uid,
                    "typingUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: Chat,
        sender: PublicProfile,
        messageType: MessageType,
        text: String = "",
        mediaData: String? = null,
        audioData: String? = null,
        audioDurationSec: Long = 0L
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanText = text.trim().take(4000)
        if (messageType == MessageType.TEXT && cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val msgRef = db.collection("chats").document(chat.id).collection("messages").document()
        return try {
            val payload = buildMap<String, Any> {
                put("chatId", chat.id)
                put("senderId", uid)
                put("senderName", sender.displayName)
                if (sender.avatarData.isNotBlank()) put("senderAvatar", sender.avatarData)
                put("memberUids", chat.memberUids)
                put("messageType", messageType.name)
                if (cleanText.isNotEmpty()) put("text", cleanText)
                if (!mediaData.isNullOrBlank()) put("mediaData", mediaData)
                if (!audioData.isNullOrBlank()) {
                    put("audioData", audioData)
                    put("audioDurationSec", audioDurationSec.coerceIn(1L, 300L))
                }
                put("reactions", emptyMap<String, String>())
                put("readBy", listOf(uid))
                put("deliveredTo", chat.memberUids)
                put("deleted", false)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val preview = when (messageType) {
                MessageType.TEXT -> cleanText.take(120)
                MessageType.IMAGE -> "Sent a photo"
                MessageType.VIDEO -> "Sent a video"
                MessageType.VOICE -> "Voice message (${audioDurationSec}s)"
            }
            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                db.collection("chats").document(chat.id),
                mapOf(
                    "lastMessageText" to preview,
                    "lastMessageType" to messageType.name,
                    "lastMessageSenderId" to uid,
                    "typingUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            chat.memberUids.filter { it != uid }.take(10).forEach { recipientId ->
                val notifRef = db.collection("users").document(recipientId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    buildMap<String, Any> {
                        put("recipientId", recipientId)
                        put("actorId", uid)
                        put("actorUsername", sender.username)
                        put("actorName", sender.displayName)
                        if (sender.avatarData.isNotBlank()) put("actorAvatar", sender.avatarData)
                        put("type", NotificationType.MESSAGE.name)
                        put("targetId", chat.id)
                        put("message", "${sender.displayName}: $preview".take(300))
                        put("read", false)
                        put("createdAt", FieldValue.serverTimestamp())
                    }
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "chats/$chatId"
        return try {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "typingUids" to if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesRead(chatId: String, messages: List<ChatMessage>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val unread = messages.filter { it.senderId != uid && !it.readBy.contains(uid) }.take(20)
        if (unread.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unread.forEach { msg ->
                batch.update(
                    db.collection("chats").document(chatId).collection("messages").document(msg.id),
                    mapOf(
                        "readBy" to FieldValue.arrayUnion(uid),
                        "deliveredTo" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "chats/$chatId/messages/${message.id}"
        return try {
            val nextReactions = message.reactions.toMutableMap()
            if (nextReactions[uid] == emoji) nextReactions.remove(uid) else nextReactions[uid] = emoji
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to nextReactions,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "chats/$chatId/messages/$messageId"
        return try {
            require(uid.isNotBlank())
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "deleted" to true,
                        "text" to "",
                        "mediaData" to "",
                        "audioData" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(targetUserId: String, currentBlocked: List<String>, unblock: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/private/account"
        return try {
            val updated = if (unblock) {
                currentBlocked - targetUserId
            } else {
                (currentBlocked + targetUserId).distinct().take(100)
            }
            db.collection("users").document(uid).collection("private").document("account")
                .update(
                    mapOf(
                        "blockedUserIds" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetUserId: String,
        targetType: String,
        targetId: String,
        reason: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("reports").document()
        return try {
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "targetUserId" to targetUserId,
                    "targetType" to targetType,
                    "targetId" to targetId.take(128),
                    "reason" to reason.trim().take(500).ifEmpty { "Inappropriate behavior" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/notifications/$notificationId"
        return try {
            db.collection("users").document(uid).collection("notifications").document(notificationId)
                .update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val unread = notifications.filter { !it.read }.take(50)
        if (unread.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unread.forEach { n ->
                batch.update(
                    db.collection("users").document(uid).collection("notifications").document(n.id),
                    "read",
                    true
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications")
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, op, path)
        }
    }
}
