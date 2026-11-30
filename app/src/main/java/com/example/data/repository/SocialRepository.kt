package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.Follow
import com.example.data.model.MediaType
import com.example.data.model.NotificationType
import com.example.data.model.Post
import com.example.data.model.PostComment
import com.example.data.model.PostVisibility
import com.example.data.model.PrivateAccount
import com.example.data.model.PublicProfile
import com.example.data.model.STORY_TTL_MS
import com.example.data.model.Story
import com.example.util.MediaUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File

class SocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage? = runCatching { Firebase.storage }.getOrNull()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observePublicPosts(limitCount: Long = 30L): Flow<List<Post>> = flow {
        val uid = requireUserId()
        val path = "posts"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", PostVisibility.PUBLIC.name)
                .limit(limitCount)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeUserPosts(targetUserId: String): Flow<List<Post>> = flow {
        val uid = requireUserId()
        val path = "posts"
        val query = if (targetUserId == uid) {
            db.collection(path).whereEqualTo("authorId", targetUserId)
        } else {
            db.collection(path)
                .whereEqualTo("authorId", targetUserId)
                .whereEqualTo("visibility", PostVisibility.PUBLIC.name)
        }
        emitAll(
            query
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeActiveStories(): Flow<List<Story>> = flow {
        val uid = requireUserId()
        val path = "stories"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.isExpired(now) }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeDiscoverableProfiles(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection(path)
                .whereEqualTo("privateAccount", false)
                .limit(60L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMyFollowingIds(userId: String): Flow<Set<String>> = flow {
        val path = "follows"
        emitAll(
            db.collection(path)
                .whereEqualTo("followerId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Follow::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.targetId }
                        .toSet()
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePostComments(postId: String): Flow<List<PostComment>> = flow {
        val uid = requireUserId()
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .whereEqualTo("postId", postId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun getPublicProfile(userId: String): Result<PublicProfile?> {
        val path = "public_profiles/$userId"
        return try {
            requireUserId()
            val snap = db.collection("public_profiles").document(userId).get().await()
            val profile = if (snap.exists()) {
                snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createPost(
        author: PublicProfile,
        caption: String,
        mediaType: MediaType,
        mediaData: String?,
        videoDurationSec: Long = 0L,
        category: String = "General",
        visibility: PostVisibility = PostVisibility.PUBLIC
    ): Result<Unit> {
        val docRef = db.collection("posts").document()
        return try {
            val uid = requireUserId()
            check(uid == author.userId)
            val cleanCaption = caption.trim().take(2000)
            if (cleanCaption.isEmpty() && mediaData.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Add a caption or media before posting."))
            }
            val hashtags = Regex("#([A-Za-z0-9_]{1,30})")
                .findAll(cleanCaption)
                .map { it.groupValues[1].lowercase() }
                .distinct()
                .take(10)
                .toList()

            val payload = buildMap<String, Any> {
                put("authorId", uid)
                put("authorUsername", author.username)
                put("authorName", author.displayName)
                if (author.avatarData.isNotBlank()) put("authorAvatar", author.avatarData)
                put("caption", cleanCaption)
                put("mediaType", mediaType.name)
                if (!mediaData.isNullOrBlank()) put("mediaData", mediaData)
                if (mediaType == MediaType.VIDEO && videoDurationSec > 0L) {
                    put("videoDurationSec", videoDurationSec)
                }
                put("hashtags", hashtags)
                put("category", category.take(40))
                put("visibility", visibility.name)
                put("likesCount", 0L)
                put("commentsCount", 0L)
                put("sharesCount", 0L)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val batch = db.batch()
            batch.set(docRef, payload)
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf(
                    "postsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(post: Post): Result<Unit> {
        val path = "posts/${post.id}"
        return try {
            val uid = requireUserId()
            check(post.authorId == uid)
            val batch = db.batch()
            batch.delete(db.collection("posts").document(post.id))
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf(
                    "postsCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun isPostLikedByMe(postId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            db.collection("posts").document(postId)
                .collection("likes").document(uid)
                .get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun toggleLike(post: Post, actor: PublicProfile): Result<Boolean> {
        val path = "posts/${post.id}/likes"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(post.id)
            val likeRef = postRef.collection("likes").document(uid)
            val existing = likeRef.get().await()
            val nowLiked: Boolean
            val batch = db.batch()
            if (existing.exists()) {
                nowLiked = false
                batch.delete(likeRef)
                val nextCount = (post.likesCount - 1L).coerceAtLeast(0L)
                batch.update(
                    postRef,
                    mapOf("likesCount" to nextCount, "updatedAt" to FieldValue.serverTimestamp())
                )
            } else {
                nowLiked = true
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "postId" to post.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (post.authorId != uid) {
                    val notifRef = db.collection("users").document(post.authorId)
                        .collection("notifications").document()
                    batch.set(
                        notifRef,
                        buildNotificationMap(
                            recipientId = post.authorId,
                            actor = actor,
                            type = NotificationType.LIKE,
                            targetId = post.id,
                            message = "@${actor.username} liked your post"
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(nowLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addComment(post: Post, actor: PublicProfile, text: String): Result<Unit> {
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Comment cannot be empty."))
        }
        val path = "posts/${post.id}/comments"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(post.id)
            val commentRef = postRef.collection("comments").document()
            val payload = buildMap<String, Any> {
                put("postId", post.id)
                put("authorId", uid)
                put("authorUsername", actor.username)
                put("authorName", actor.displayName)
                if (actor.avatarData.isNotBlank()) put("authorAvatar", actor.avatarData)
                put("text", cleanText)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (post.authorId != uid) {
                val notifRef = db.collection("users").document(post.authorId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    buildNotificationMap(
                        recipientId = post.authorId,
                        actor = actor,
                        type = NotificationType.COMMENT,
                        targetId = post.id,
                        message = "@${actor.username} commented: ${cleanText.take(60)}"
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordShare(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "sharesCount" to FieldValue.increment(1L),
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

    suspend fun toggleSavePost(postId: String, currentSaved: List<String>): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/private/account"
        return try {
            val isSaved = currentSaved.contains(postId)
            val updated = if (isSaved) currentSaved - postId else (currentSaved + postId).takeLast(200)
            db.collection("users").document(uid).collection("private").document("account")
                .update(
                    mapOf(
                        "savedPostIds" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(!isSaved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createStory(
        author: PublicProfile,
        caption: String,
        imageFile: File? = null,
        mediaUri: Uri? = null,
        fallbackDataUri: String? = null,
        context: Context? = null
    ): Result<Boolean> {
        val docRef = db.collection("stories").document()
        val storyId = docRef.id
        return try {
            val uid = requireUserId()
            val jpegBytes = when {
                imageFile != null || mediaUri != null ->
                    MediaUtils.encodeToJpegBytes(context = context, file = imageFile, uri = mediaUri)
                !fallbackDataUri.isNullOrBlank() ->
                    MediaUtils.decodeDataUriToBytes(fallbackDataUri)
                else -> null
            } ?: return Result.failure(IllegalArgumentException("Capture or select a photo for your story."))

            var uploadedToStorage = false
            var finalMediaData: String? = null
            if (storage != null) {
                try {
                    val storageRef = storage.reference.child("stories/$uid/$storyId.jpg")
                    val metadata = storageMetadata {
                        contentType = "image/jpeg"
                        setCustomMetadata("authorId", uid)
                        setCustomMetadata("storyId", storyId)
                    }
                    storageRef.putBytes(jpegBytes, metadata).await()
                    finalMediaData = storageRef.downloadUrl.await().toString()
                    uploadedToStorage = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: StorageException) {
                    // Fallback to compressed inline JPEG if Storage is not activated in Firebase Console yet
                } catch (_: IllegalStateException) {
                }
            }

            if (finalMediaData.isNullOrBlank()) {
                finalMediaData = when {
                    imageFile != null && imageFile.exists() -> MediaUtils.encodeBitmapFileToDataUri(imageFile)
                    mediaUri != null && context != null -> MediaUtils.encodeImageUriToDataUri(context, mediaUri)
                    else -> fallbackDataUri
                }
            }

            if (finalMediaData.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Could not prepare story image."))
            }

            val expiresAtMs = System.currentTimeMillis() + STORY_TTL_MS
            val payload = buildMap<String, Any> {
                put("authorId", uid)
                put("authorUsername", author.username)
                put("authorName", author.displayName)
                if (author.avatarData.isNotBlank()) put("authorAvatar", author.avatarData)
                put("mediaData", finalMediaData)
                if (caption.isNotBlank()) put("caption", caption.trim().take(300))
                put("active", true)
                put("viewersCount", 0L)
                put("expiresAtMs", expiresAtMs)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(uploadedToStorage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        } finally {
            if (imageFile != null && imageFile.exists()) {
                imageFile.delete()
            }
        }
    }

    suspend fun markStoryViewed(story: Story, viewer: PublicProfile): Result<Unit> {
        val path = "stories/${story.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("stories").document(story.id),
                mapOf(
                    "viewersCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (story.authorId != uid) {
                val notifRef = db.collection("users").document(story.authorId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    buildNotificationMap(
                        recipientId = story.authorId,
                        actor = viewer,
                        type = NotificationType.STORY,
                        targetId = story.id,
                        message = "@${viewer.username} viewed your story"
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFollow(target: PublicProfile, actor: PublicProfile, currentlyFollowing: Boolean): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (target.userId == uid) return Result.success(false)
        val followId = "${uid}_${target.userId}"
        val path = "follows/$followId"
        return try {
            val followRef = db.collection("follows").document(followId)
            val targetRef = db.collection("public_profiles").document(target.userId)
            val actorRef = db.collection("public_profiles").document(uid)
            val batch = db.batch()
            if (currentlyFollowing) {
                batch.delete(followRef)
                batch.update(
                    targetRef,
                    mapOf(
                        "followersCount" to (target.followersCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    actorRef,
                    mapOf(
                        "followingCount" to (actor.followingCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    followRef,
                    mapOf(
                        "followerId" to uid,
                        "targetId" to target.userId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    targetRef,
                    mapOf(
                        "followersCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    actorRef,
                    mapOf(
                        "followingCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val notifRef = db.collection("users").document(target.userId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    buildNotificationMap(
                        recipientId = target.userId,
                        actor = actor,
                        type = NotificationType.FOLLOW,
                        targetId = uid,
                        message = "@${actor.username} started following you"
                    )
                )
            }
            batch.commit().await()
            Result.success(!currentlyFollowing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        current: PublicProfile,
        displayName: String,
        bio: String,
        locationLabel: String,
        linkUrl: String,
        privateAccount: Boolean,
        avatarData: String?,
        bannerData: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid != current.userId) return Result.failure(IllegalStateException("Unauthorized"))
        val cleanName = displayName.trim().take(60)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Name cannot be empty"))
        val path = "public_profiles/$uid"
        return try {
            val updates = buildMap<String, Any> {
                put("displayName", cleanName)
                put("bio", bio.trim().take(300))
                put("locationLabel", locationLabel.trim().take(80))
                put("linkUrl", linkUrl.trim().take(200))
                put("privateAccount", privateAccount)
                if (!avatarData.isNullOrBlank()) put("avatarData", avatarData)
                if (!bannerData.isNullOrBlank()) put("bannerData", bannerData)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("public_profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacyAndNotifications(
        privateAccount: Boolean,
        discoverable: Boolean,
        darkMode: Boolean,
        notifyLikes: Boolean,
        notifyComments: Boolean,
        notifyFollows: Boolean,
        notifyMessages: Boolean,
        notifyBumps: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf(
                    "privateAccount" to privateAccount,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid).collection("private").document("account"),
                mapOf(
                    "darkMode" to darkMode,
                    "notifyLikes" to notifyLikes,
                    "notifyComments" to notifyComments,
                    "notifyFollows" to notifyFollows,
                    "notifyMessages" to notifyMessages,
                    "notifyBumps" to notifyBumps,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/account")
            Result.failure(e)
        }
    }

    private fun buildNotificationMap(
        recipientId: String,
        actor: PublicProfile,
        type: NotificationType,
        targetId: String,
        message: String
    ): Map<String, Any> = buildMap {
        put("recipientId", recipientId)
        put("actorId", actor.userId)
        put("actorUsername", actor.username)
        put("actorName", actor.displayName)
        if (actor.avatarData.isNotBlank()) put("actorAvatar", actor.avatarData)
        put("type", type.name)
        put("targetId", targetId)
        put("message", message.take(300))
        put("read", false)
        put("createdAt", FieldValue.serverTimestamp())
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
