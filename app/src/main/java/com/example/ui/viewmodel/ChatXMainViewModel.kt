package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import com.example.data.firebase.extractFriendlyFirestoreMessage
import com.example.data.model.AppNotification
import com.example.data.model.BumpBeacon
import com.example.data.model.Chat
import com.example.data.model.ConnectionMethod
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.MediaType
import com.example.data.model.Post
import com.example.data.model.PostComment
import com.example.data.model.PostVisibility
import com.example.data.model.PrivateAccount
import com.example.data.model.PublicProfile
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.BumpRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.SocialRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatXMainViewModel(
    val currentUserId: String,
    private val authRepository: AuthRepository,
    private val socialRepository: SocialRepository,
    private val bumpRepository: BumpRepository,
    private val chatRepository: ChatRepository,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    private val _postLimit = MutableStateFlow(25L)
    private val _isRefreshingFeed = MutableStateFlow(false)
    val isRefreshingFeed = _isRefreshingFeed.asStateFlow()

    private val _isPublishingStory = MutableStateFlow(false)
    val isPublishingStory = _isPublishingStory.asStateFlow()

    private val _likedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val likedPostIds = _likedPostIds.asStateFlow()

    private val _isShakingActive = MutableStateFlow(false)
    val isShakingActive = _isShakingActive.asStateFlow()

    private val _currentZoneBucket = MutableStateFlow("zone_nearby_hub")
    val currentZoneBucket = _currentZoneBucket.asStateFlow()

    private val _currentVenueLabel = MutableStateFlow("ChatX Hub")
    val currentVenueLabel = _currentVenueLabel.asStateFlow()

    private val _activeCommentPostId = MutableStateFlow<String?>(null)

    val myProfileState: StateFlow<UiState<PublicProfile?>> =
        authRepository.observeMyPublicProfile(currentUserId)
            .toUiState("Failed to load profile")

    val myPrivateState: StateFlow<PrivateAccount?> =
        authRepository.observeMyPrivateAccount(currentUserId)
            .catch { error ->
                if (error is CancellationException && unwrapFirestore(error) == null) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val feedPostsState: StateFlow<UiState<List<Post>>> =
        _postLimit.flatMapLatest { limit ->
            socialRepository.observePublicPosts(limit)
        }.toUiState("Failed to load feed")

    val myPostsState: StateFlow<UiState<List<Post>>> =
        socialRepository.observeUserPosts(currentUserId)
            .toUiState("Failed to load your posts")

    val storiesState: StateFlow<UiState<List<Story>>> =
        socialRepository.observeActiveStories()
            .toUiState("Failed to load stories")

    val discoverableProfilesState: StateFlow<UiState<List<PublicProfile>>> =
        socialRepository.observeDiscoverableProfiles()
            .toUiState("Failed to load creators")

    val followingIds: StateFlow<Set<String>> =
        socialRepository.observeMyFollowingIds(currentUserId)
            .catch { error ->
                if (error is CancellationException && unwrapFirestore(error) == null) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val nearbyBeaconsState: StateFlow<UiState<List<BumpBeacon>>> =
        bumpRepository.observeNearbyBeacons()
            .toUiState("Failed to scan nearby beacons")

    val friendRequests: StateFlow<List<FriendRequest>> =
        bumpRepository.observeMyFriendRequests(currentUserId)
            .catch { error ->
                if (error is CancellationException && unwrapFirestore(error) == null) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friendships: StateFlow<List<Friendship>> =
        bumpRepository.observeMyFriendships(currentUserId)
            .catch { error ->
                if (error is CancellationException && unwrapFirestore(error) == null) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val chatsState: StateFlow<UiState<List<Chat>>> =
        chatRepository.observeMyChats(currentUserId)
            .toUiState("Failed to load conversations")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        chatRepository.observeMyNotifications(currentUserId)
            .toUiState("Failed to load notifications")

    val activePostComments: StateFlow<List<PostComment>> =
        _activeCommentPostId.flatMapLatest { postId ->
            if (postId.isNullOrBlank()) flowOf(emptyList())
            else socialRepository.observePostComments(postId)
        }.catch { error ->
            if (error is CancellationException && unwrapFirestore(error) == null) throw error
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            authRepository.setOnlineStatus(true)
        }
    }

    fun loadMorePosts() {
        _postLimit.value = (_postLimit.value + 20L).coerceAtMost(200L)
    }

    fun refreshFeed() {
        viewModelScope.launch {
            _isRefreshingFeed.value = true
            delay(550)
            _isRefreshingFeed.value = false
        }
    }

    fun checkPostLiked(postId: String) {
        viewModelScope.launch {
            if (socialRepository.isPostLikedByMe(postId)) {
                _likedPostIds.value = _likedPostIds.value + postId
            }
        }
    }

    fun openComments(postId: String?) {
        _activeCommentPostId.value = postId
    }

    fun createPost(
        caption: String,
        mediaType: MediaType,
        mediaData: String?,
        videoDurationSec: Long = 0L,
        category: String = "General",
        visibility: PostVisibility = PostVisibility.PUBLIC,
        onDone: () -> Unit = {}
    ) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepository.createPost(
                author = profile,
                caption = caption,
                mediaType = mediaType,
                mediaData = mediaData,
                videoDurationSec = videoDurationSec,
                category = category,
                visibility = visibility
            ).onSuccess {
                _events.tryEmit("Post published!")
                onDone()
            }.onFailure {
                _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not publish post"))
            }
        }
    }

    fun deletePost(post: Post) {
        viewModelScope.launch {
            socialRepository.deletePost(post)
                .onSuccess { _events.tryEmit("Post deleted") }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not delete post")) }
        }
    }

    fun toggleLike(post: Post) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepository.toggleLike(post, profile)
                .onSuccess { liked ->
                    _likedPostIds.value = if (liked) _likedPostIds.value + post.id else _likedPostIds.value - post.id
                }
                .onFailure {
                    _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to update like"))
                }
        }
    }

    fun addComment(post: Post, text: String, onDone: () -> Unit = {}) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepository.addComment(post, profile, text)
                .onSuccess { onDone() }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to post comment")) }
        }
    }

    fun recordShare(postId: String) {
        viewModelScope.launch { socialRepository.recordShare(postId) }
    }

    fun toggleSavePost(postId: String) {
        val saved = myPrivateState.value?.savedPostIds ?: emptyList()
        viewModelScope.launch {
            socialRepository.toggleSavePost(postId, saved)
                .onSuccess { nowSaved ->
                    _events.tryEmit(if (nowSaved) "Saved to collection" else "Removed from saved")
                }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to save post")) }
        }
    }

    fun createStory(
        caption: String,
        imageFile: File? = null,
        mediaUri: Uri? = null,
        fallbackDataUri: String? = null,
        context: Context? = null,
        onDone: () -> Unit = {}
    ) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        if (_isPublishingStory.value) return
        viewModelScope.launch {
            _isPublishingStory.value = true
            try {
                socialRepository.createStory(
                    author = profile,
                    caption = caption,
                    imageFile = imageFile,
                    mediaUri = mediaUri,
                    fallbackDataUri = fallbackDataUri,
                    context = context
                ).onSuccess { uploadedToStorage ->
                    val msg = if (uploadedToStorage) {
                        "Story uploaded to Firebase Storage for 24h!"
                    } else {
                        "Story posted for 24h! Enable Firebase Storage in Console for cloud media URLs."
                    }
                    _events.tryEmit(msg)
                    onDone()
                }.onFailure {
                    _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not share story"))
                }
            } finally {
                _isPublishingStory.value = false
            }
        }
    }

    fun markStoryViewed(story: Story) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepository.markStoryViewed(story, profile)
        }
    }

    fun toggleFollow(target: PublicProfile) {
        val actor = (myProfileState.value as? UiState.Success)?.data ?: return
        val currentlyFollowing = followingIds.value.contains(target.userId)
        viewModelScope.launch {
            socialRepository.toggleFollow(target, actor, currentlyFollowing)
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Follow failed")) }
        }
    }

    fun updateZoneFromCoarseLocation(lat: Double?, lon: Double?, venueLabel: String = "Nearby Hub") {
        val bucket = bumpRepository.computeCoarseZoneBucket(lat, lon)
        _currentZoneBucket.value = bucket
        _currentVenueLabel.value = venueLabel
        publishBumpPresence(shakingNow = false)
    }

    fun publishBumpPresence(shakingNow: Boolean, discoverableOverride: Boolean? = null) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        val discoverable = discoverableOverride ?: profile.discoverable
        viewModelScope.launch {
            bumpRepository.publishBeacon(
                profile = profile,
                zoneBucket = _currentZoneBucket.value,
                venueLabel = _currentVenueLabel.value,
                discoverable = discoverable,
                shakingNow = shakingNow
            )
        }
    }

    fun triggerBumpShake() {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        if (!profile.discoverable) {
            _events.tryEmit("Enable Nearby Discovery to Bump with friends")
            return
        }
        viewModelScope.launch {
            _isShakingActive.value = true
            bumpRepository.publishBeacon(
                profile = profile,
                zoneBucket = _currentZoneBucket.value,
                venueLabel = _currentVenueLabel.value,
                discoverable = true,
                shakingNow = true
            )
            // Check if any nearby discoverable user is also shaking in the same zone
            val nearby = (nearbyBeaconsState.value as? UiState.Success)?.data.orEmpty()
            val shakingMatch = nearby.firstOrNull {
                it.shakingNow && (it.zoneBucket == _currentZoneBucket.value || it.zoneBucket == "zone_nearby_hub")
            }
            if (shakingMatch != null) {
                socialRepository.getPublicProfile(shakingMatch.userId).getOrNull()?.let { targetProf ->
                    bumpRepository.sendFriendRequest(profile, targetProf, ConnectionMethod.SHAKE)
                        .onSuccess { _events.tryEmit("Bumped with @${targetProf.username}! Request sent.") }
                }
            } else {
                _events.tryEmit("Bump pulse broadcasted! Ask a friend nearby to shake too.")
            }
            delay(4500L)
            _isShakingActive.value = false
            bumpRepository.publishBeacon(
                profile = profile,
                zoneBucket = _currentZoneBucket.value,
                venueLabel = _currentVenueLabel.value,
                discoverable = profile.discoverable,
                shakingNow = false
            )
        }
    }

    fun sendFriendRequestToUser(target: PublicProfile, method: ConnectionMethod) {
        val me = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            bumpRepository.sendFriendRequest(me, target, method)
                .onSuccess { _events.tryEmit("Friend request sent to @${target.username}") }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not send request")) }
        }
    }

    fun sendFriendRequestByBumpCode(rawCode: String, method: ConnectionMethod) {
        val me = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            bumpRepository.findProfileByBumpCode(rawCode)
                .onSuccess { target ->
                    if (target == null) {
                        _events.tryEmit("No ChatX user found for '$rawCode'")
                    } else if (target.userId == currentUserId) {
                        _events.tryEmit("That's your own Bump QR code!")
                    } else {
                        bumpRepository.sendFriendRequest(me, target, method)
                            .onSuccess { _events.tryEmit("Connected with @${target.username}!") }
                            .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Request failed")) }
                    }
                }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Invalid Bump code")) }
        }
    }

    fun respondToFriendRequest(request: FriendRequest, accept: Boolean) {
        val me = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            bumpRepository.respondToFriendRequest(request, accept, me)
                .onSuccess {
                    _events.tryEmit(if (accept) "You are now friends with @${request.fromUsername}!" else "Request declined")
                }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not update request")) }
        }
    }

    fun openDirectChat(otherUserId: String, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            chatRepository.getOrCreateDirectChat(currentUserId, otherUserId)
                .onSuccess(onChatReady)
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not open chat")) }
        }
    }

    fun createGroupChat(title: String, memberUids: List<String>, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            chatRepository.createGroupChat(title, memberUids)
                .onSuccess { chatId ->
                    _events.tryEmit("Group chat '$title' created")
                    onChatReady(chatId)
                }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not create group")) }
        }
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        locationLabel: String,
        linkUrl: String,
        privateAccount: Boolean,
        avatarData: String?,
        bannerData: String?,
        onDone: () -> Unit = {}
    ) {
        val current = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepository.updateProfile(
                current, displayName, bio, locationLabel, linkUrl, privateAccount, avatarData, bannerData
            ).onSuccess {
                _events.tryEmit("Profile updated")
                onDone()
            }.onFailure {
                _events.tryEmit(extractFriendlyFirestoreMessage(it, "Could not update profile"))
            }
        }
    }

    fun updateSettings(
        privateAccount: Boolean,
        discoverable: Boolean,
        darkMode: Boolean,
        notifyLikes: Boolean,
        notifyComments: Boolean,
        notifyFollows: Boolean,
        notifyMessages: Boolean,
        notifyBumps: Boolean
    ) {
        viewModelScope.launch {
            themePreferences.setDarkMode(darkMode)
            socialRepository.updatePrivacyAndNotifications(
                privateAccount = privateAccount,
                discoverable = discoverable,
                darkMode = darkMode,
                notifyLikes = notifyLikes,
                notifyComments = notifyComments,
                notifyFollows = notifyFollows,
                notifyMessages = notifyMessages,
                notifyBumps = notifyBumps
            ).onSuccess {
                publishBumpPresence(shakingNow = false, discoverableOverride = discoverable)
            }.onFailure {
                _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to update settings"))
            }
        }
    }

    fun blockUser(targetUserId: String, unblock: Boolean = false) {
        val blocked = myPrivateState.value?.blockedUserIds ?: emptyList()
        viewModelScope.launch {
            chatRepository.blockUser(targetUserId, blocked, unblock)
                .onSuccess { _events.tryEmit(if (unblock) "User unblocked" else "User blocked") }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Action failed")) }
        }
    }

    fun reportContent(targetUserId: String, targetType: String, targetId: String, reason: String) {
        viewModelScope.launch {
            chatRepository.submitReport(targetUserId, targetType, targetId, reason)
                .onSuccess { _events.tryEmit("Report submitted. Thank you for keeping ChatX safe.") }
                .onFailure { _events.tryEmit(extractFriendlyFirestoreMessage(it, "Failed to submit report")) }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { chatRepository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val list = (notificationsState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch { chatRepository.markAllNotificationsRead(list) }
    }

    fun emitMessage(msg: String) {
        _events.tryEmit(msg)
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestore(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(extractFriendlyFirestoreMessage(firestoreError ?: error, fallbackError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun unwrapFirestore(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
