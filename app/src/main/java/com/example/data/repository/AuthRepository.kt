package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.PrivateAccount
import com.example.data.model.PublicProfile
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    fun currentUser(): FirebaseUser? = auth.currentUser

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        if (auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        scope.launch {
            try {
                val activity = context as? Activity
                val cred = credentialManager.getCredential(activity ?: context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type returned by Google Sign-In.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed")
            }
        }
    }

    suspend fun signOut(credentialManager: CredentialManager) {
        withContext(NonCancellable) {
            try {
                val uid = auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    runCatching {
                        db.collection("public_profiles").document(uid).update(
                            mapOf(
                                "online" to false,
                                "lastSeenAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Sign-out cleanup warning: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    fun observeMyPublicProfile(userId: String): Flow<PublicProfile?> = flow {
        val path = "public_profiles/$userId"
        emitAll(
            db.collection("public_profiles").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        PublicProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyPrivateAccount(userId: String): Flow<PrivateAccount?> = flow {
        val path = "users/$userId/private/account"
        emitAll(
            db.collection("users").document(userId).collection("private").document("account")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        PrivateAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun isUsernameAvailable(rawUsername: String): Result<Boolean> {
        val username = sanitizeUsername(rawUsername)
        if (!isValidUsernameFormat(username)) {
            return Result.failure(IllegalArgumentException("Username must be 3-30 lowercase letters, numbers, or underscores."))
        }
        val path = "usernames/$username"
        return try {
            requireUserId()
            val snap = db.collection("usernames").document(username).get().await()
            val uid = auth.currentUser?.uid
            val available = !snap.exists() || snap.getString("userId") == uid
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createInitialProfile(
        rawUsername: String,
        displayName: String,
        bio: String,
        locationLabel: String,
        avatarData: String?,
        darkModeDefault: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val username = sanitizeUsername(rawUsername)
        if (!isValidUsernameFormat(username)) {
            return Result.failure(IllegalArgumentException("Username must be 3-30 characters (a-z, 0-9, _)."))
        }
        val cleanName = displayName.trim().take(60)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Display name is required."))
        }
        val cleanBio = bio.trim().take(300)
        val cleanLoc = locationLabel.trim().take(80)
        val email = auth.currentUser?.email.orEmpty().take(200)

        return try {
            val usernameRef = db.collection("usernames").document(username)
            val existingClaim = usernameRef.get().await()
            if (existingClaim.exists() && existingClaim.getString("userId") != uid) {
                return Result.failure(IllegalStateException("@$username is already taken. Try another."))
            }

            val batch = db.batch()
            if (!existingClaim.exists()) {
                batch.set(
                    usernameRef,
                    mapOf(
                        "userId" to uid,
                        "username" to username,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val publicPayload = buildMap<String, Any> {
                put("userId", uid)
                put("username", username)
                put("displayName", cleanName)
                if (cleanBio.isNotEmpty()) put("bio", cleanBio)
                if (!avatarData.isNullOrBlank()) put("avatarData", avatarData)
                if (cleanLoc.isNotEmpty()) put("locationLabel", cleanLoc)
                put("privateAccount", false)
                put("discoverable", true)
                put("online", true)
                put("followersCount", 0L)
                put("followingCount", 0L)
                put("postsCount", 0L)
                put("friendsCount", 0L)
                put("friendIds", emptyList<String>())
                put("lastSeenAt", FieldValue.serverTimestamp())
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(db.collection("public_profiles").document(uid), publicPayload)

            val privatePayload = buildMap<String, Any> {
                put("userId", uid)
                if (email.isNotEmpty()) put("email", email)
                put("darkMode", darkModeDefault)
                put("notifyLikes", true)
                put("notifyComments", true)
                put("notifyFollows", true)
                put("notifyMessages", true)
                put("notifyBumps", true)
                put("blockedUserIds", emptyList<String>())
                put("savedPostIds", emptyList<String>())
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(
                db.collection("users").document(uid).collection("private").document("account"),
                privatePayload
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val docRef = db.collection("public_profiles").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(credentialManager: CredentialManager): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No signed-in user."))
        val uid = user.uid
        return try {
            val profileSnap = db.collection("public_profiles").document(uid).get().await()
            val username = profileSnap.getString("username")

            val batch = db.batch()
            batch.delete(db.collection("users").document(uid).collection("private").document("account"))
            batch.delete(db.collection("public_profiles").document(uid))
            batch.delete(db.collection("bump_beacons").document(uid))
            if (!username.isNullOrBlank()) {
                batch.delete(db.collection("usernames").document(username))
            }
            batch.commit().await()

            withContext(NonCancellable) {
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                runCatching { user.delete().await() }.onFailure { auth.signOut() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    companion object {
        fun sanitizeUsername(input: String): String =
            input.trim().lowercase().removePrefix("@").replace(Regex("[^a-z0-9_]"), "")

        fun isValidUsernameFormat(username: String): Boolean =
            username.length in 3..30 && username.matches(Regex("^[a-z0-9_]+$"))
    }
}
