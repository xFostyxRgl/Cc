package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BumpBeacon
import com.example.data.model.ConnectionMethod
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.NotificationType
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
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
import kotlin.math.roundToInt

class BumpRepository(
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

    fun computeCoarseZoneBucket(latitude: Double?, longitude: Double?): String {
        if (latitude == null || longitude == null) return "zone_nearby_hub"
        // ~1.1km grid rounding so exact coordinates are NEVER stored or exposed
        val latBucket = (latitude * 100.0).roundToInt()
        val lonBucket = (longitude * 100.0).roundToInt()
        return "zone_${latBucket}_${lonBucket}"
    }

    fun observeNearbyBeacons(): Flow<List<BumpBeacon>> = flow {
        val uid = requireUserId()
        val path = "bump_beacons"
        emitAll(
            db.collection(path)
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BumpBeacon::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != uid }
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMyFriendRequests(userId: String): Flow<List<FriendRequest>> = flow {
        val path = "friend_requests"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMyFriendships(userId: String): Flow<List<Friendship>> = flow {
        val path = "friendships"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun publishBeacon(
        profile: PublicProfile,
        zoneBucket: String,
        venueLabel: String,
        discoverable: Boolean,
        shakingNow: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "bump_beacons/$uid"
        return try {
            val docRef = db.collection("bump_beacons").document(uid)
            val existing = docRef.get().await()
            val nonce = if (shakingNow) System.currentTimeMillis().toString() else ""
            if (existing.exists()) {
                docRef.update(
                    buildMap<String, Any> {
                        put("username", profile.username)
                        put("displayName", profile.displayName)
                        if (profile.avatarData.isNotBlank()) put("avatarData", profile.avatarData)
                        put("zoneBucket", zoneBucket.take(64))
                        put("venueLabel", venueLabel.trim().take(80))
                        put("discoverable", discoverable)
                        put("shakingNow", shakingNow)
                        put("friendIds", profile.friendIds.take(200))
                        put("bumpNonce", nonce)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                ).await()
            } else {
                docRef.set(
                    buildMap<String, Any> {
                        put("userId", uid)
                        put("username", profile.username)
                        put("displayName", profile.displayName)
                        if (profile.avatarData.isNotBlank()) put("avatarData", profile.avatarData)
                        put("zoneBucket", zoneBucket.take(64))
                        put("venueLabel", venueLabel.trim().take(80))
                        put("discoverable", discoverable)
                        put("shakingNow", shakingNow)
                        put("friendIds", profile.friendIds.take(200))
                        put("bumpNonce", nonce)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendFriendRequest(
        from: PublicProfile,
        to: PublicProfile,
        method: ConnectionMethod
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (to.userId == uid) return Result.failure(IllegalArgumentException("Cannot add yourself."))
        val reqId = "${uid}_${to.userId}"
        val path = "friend_requests/$reqId"
        return try {
            val reqRef = db.collection("friend_requests").document(reqId)
            val existing = reqRef.get().await()
            if (existing.exists()) {
                val status = existing.getString("status")
                if (status == RequestStatus.ACCEPTED.name) {
                    return Result.success(Unit)
                }
                reqRef.update(
                    mapOf(
                        "status" to RequestStatus.PENDING.name,
                        "method" to method.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(Unit)
            }
            val payload = buildMap<String, Any> {
                put("fromId", uid)
                put("fromUsername", from.username)
                put("fromName", from.displayName)
                if (from.avatarData.isNotBlank()) put("fromAvatar", from.avatarData)
                put("toId", to.userId)
                put("toUsername", to.username)
                put("toName", to.displayName)
                if (to.avatarData.isNotBlank()) put("toAvatar", to.avatarData)
                put("method", method.name)
                put("status", RequestStatus.PENDING.name)
                put("participantIds", listOf(uid, to.userId))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val batch = db.batch()
            batch.set(reqRef, payload)
            val notifRef = db.collection("users").document(to.userId)
                .collection("notifications").document()
            batch.set(
                notifRef,
                buildMap<String, Any> {
                    put("recipientId", to.userId)
                    put("actorId", uid)
                    put("actorUsername", from.username)
                    put("actorName", from.displayName)
                    if (from.avatarData.isNotBlank()) put("actorAvatar", from.avatarData)
                    put("type", NotificationType.FRIEND_REQUEST.name)
                    put("targetId", reqId)
                    val viaLabel = when (method) {
                        ConnectionMethod.SHAKE -> "via Bump Shake"
                        ConnectionMethod.QR -> "via QR Scan"
                        ConnectionMethod.NEARBY -> "nearby"
                        ConnectionMethod.PROFILE -> "on ChatX"
                    }
                    put("message", "@${from.username} sent a friend request $viaLabel")
                    put("read", false)
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(
        request: FriendRequest,
        accept: Boolean,
        responder: PublicProfile
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "friend_requests/${request.id}"
        return try {
            val reqRef = db.collection("friend_requests").document(request.id)
            val batch = db.batch()
            val newStatus = if (accept) RequestStatus.ACCEPTED.name else RequestStatus.DECLINED.name
            batch.update(
                reqRef,
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (accept) {
                val sorted = listOf(request.fromId, request.toId).sorted()
                val pairId = "${sorted[0]}_${sorted[1]}"
                batch.set(
                    db.collection("friendships").document(pairId),
                    mapOf(
                        "participantIds" to sorted,
                        "connectedVia" to request.method,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("public_profiles").document(uid),
                    mapOf(
                        "friendsCount" to FieldValue.increment(1L),
                        "friendIds" to FieldValue.arrayUnion(request.fromId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("public_profiles").document(request.fromId),
                    mapOf(
                        "friendsCount" to FieldValue.increment(1L),
                        "friendIds" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val notifRef = db.collection("users").document(request.fromId)
                    .collection("notifications").document()
                batch.set(
                    notifRef,
                    buildMap<String, Any> {
                        put("recipientId", request.fromId)
                        put("actorId", uid)
                        put("actorUsername", responder.username)
                        put("actorName", responder.displayName)
                        if (responder.avatarData.isNotBlank()) put("actorAvatar", responder.avatarData)
                        put("type", NotificationType.FRIEND_ACCEPTED.name)
                        put("targetId", pairId)
                        put("message", "@${responder.username} accepted your friend request!")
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
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun findProfileByBumpCode(rawInput: String): Result<PublicProfile?> {
        val cleaned = rawInput.trim()
            .removePrefix("chatx://bump/")
            .substringBefore("/")
            .removePrefix("@")
            .lowercase()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Enter a @username or Bump QR code."))
        return try {
            requireUserId()
            // Try direct UID first, then username registry
            val direct = db.collection("public_profiles").document(rawInput.trim().removePrefix("chatx://bump/").substringBefore("/")).get().await()
            if (direct.exists()) {
                return Result.success(direct.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
            val uname = AuthRepository.sanitizeUsername(cleaned)
            if (AuthRepository.isValidUsernameFormat(uname)) {
                val claim = db.collection("usernames").document(uname).get().await()
                val targetUid = claim.getString("userId")
                if (!targetUid.isNullOrBlank()) {
                    val prof = db.collection("public_profiles").document(targetUid).get().await()
                    if (prof.exists()) {
                        return Result.success(prof.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
                    }
                }
            }
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usernames/$cleaned")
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
