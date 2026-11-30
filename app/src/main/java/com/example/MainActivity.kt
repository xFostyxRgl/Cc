package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.extractFriendlyFirestoreMessage
import com.example.data.model.ChatType
import com.example.data.model.NotificationType
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.BumpRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.SocialRepository
import com.example.data.repository.authStateFlow
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.ProfileSetupScreen
import com.example.ui.bump.BumpScreen
import com.example.ui.components.ChatXLogoMark
import com.example.ui.components.ChatXTab
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassBottomNavBar
import com.example.ui.explore.ExploreScreen
import com.example.ui.feed.HomeFeedScreen
import com.example.ui.messages.ChatRoomScreen
import com.example.ui.messages.MessagesScreen
import com.example.ui.notifications.NotificationsScreen
import com.example.ui.profile.OtherUserProfileScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.ChatXTheme
import com.example.ui.theme.ElectricCyan
import com.example.ui.viewmodel.ChatRoomViewModel
import com.example.ui.viewmodel.ChatXMainViewModel
import com.example.util.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

sealed interface SubRoute {
    data class ChatRoom(val chatId: String) : SubRoute
    data class UserProfile(val userId: String) : SubRoute
    data object Notifications : SubRoute
    data object Settings : SubRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent {
            ChatXAppRoot()
        }
    }
}

@Composable
fun ChatXAppRoot() {
    val context = LocalContext.current.applicationContext
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()

    val themePreferences = remember(context) { ThemePreferences(context) }
    val darkMode by themePreferences.darkModeFlow.collectAsStateWithLifecycle(initialValue = true)

    val db = remember(context) {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }
    val authRepository = remember(db) { AuthRepository(db) }
    val socialRepository = remember(db) { SocialRepository(db) }
    val bumpRepository = remember(db) { BumpRepository(db) }
    val chatRepository = remember(db) { ChatRepository(db) }
    val credentialManager = remember(activityContext) { CredentialManager.create(activityContext) }

    val authUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    // Update online presence when app moves foreground/background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, authUser?.uid) {
        val observer = LifecycleEventObserver { _, event ->
            if (authUser != null) {
                when (event) {
                    Lifecycle.Event.ON_START -> scope.launch { authRepository.setOnlineStatus(true) }
                    Lifecycle.Event.ON_STOP -> scope.launch { authRepository.setOnlineStatus(false) }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ChatXTheme(darkTheme = darkMode) {
        val user = authUser
        if (user == null) {
            AuthScreen(
                authRepository = authRepository,
                onAuthSuccess = {}
            )
        } else {
            key(user.uid) {
                val mainViewModel: ChatXMainViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            ChatXMainViewModel(
                                currentUserId = user.uid,
                                authRepository = authRepository,
                                socialRepository = socialRepository,
                                bumpRepository = bumpRepository,
                                chatRepository = chatRepository,
                                themePreferences = themePreferences
                            )
                        }
                    }
                )
                AuthenticatedRouter(
                    user = user,
                    darkMode = darkMode,
                    mainViewModel = mainViewModel,
                    authRepository = authRepository,
                    socialRepository = socialRepository,
                    chatRepository = chatRepository,
                    themePreferences = themePreferences,
                    credentialManager = credentialManager
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedRouter(
    user: FirebaseUser,
    darkMode: Boolean,
    mainViewModel: ChatXMainViewModel,
    authRepository: AuthRepository,
    socialRepository: SocialRepository,
    chatRepository: ChatRepository,
    themePreferences: ThemePreferences,
    credentialManager: CredentialManager
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val profileState by mainViewModel.myProfileState.collectAsStateWithLifecycle()
    val privateAcc by mainViewModel.myPrivateState.collectAsStateWithLifecycle()

    LaunchedEffect(privateAcc?.darkMode) {
        privateAcc?.darkMode?.let { remoteDark ->
            if (remoteDark != darkMode) {
                themePreferences.setDarkMode(remoteDark)
            }
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val state = profileState) {
        UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ChatXLogoMark(size = 64.dp)
                    Spacer(modifier = Modifier.height(18.dp))
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .safeDrawingPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyStateCard(
                        icon = Icons.Filled.CloudOff,
                        title = "Connection Issue",
                        subtitle = state.message
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    TextButton(onClick = { scope.launch { authRepository.signOut(credentialManager) } }) {
                        Text("Sign out and try again", color = ElectricCyan)
                    }
                }
            }
        }

        is UiState.Success -> {
            val myProfile = state.data
            if (myProfile == null) {
                ProfileSetupScreen(
                    authRepository = authRepository,
                    darkModeDefault = darkMode,
                    onProfileCreated = {},
                    onSignOut = {
                        scope.launch { authRepository.signOut(credentialManager) }
                    }
                )
            } else {
                ChatXMainShell(
                    user = user,
                    myProfile = myProfile,
                    darkMode = darkMode,
                    mainViewModel = mainViewModel,
                    authRepository = authRepository,
                    socialRepository = socialRepository,
                    chatRepository = chatRepository,
                    credentialManager = credentialManager,
                    snackbarHostState = snackbarHostState,
                    onShowSystemNotification = { title, body, id ->
                        NotificationHelper.showNotification(context, title, body, id)
                    }
                )
            }
        }
    }
}

@Composable
private fun ChatXMainShell(
    user: FirebaseUser,
    myProfile: PublicProfile,
    darkMode: Boolean,
    mainViewModel: ChatXMainViewModel,
    authRepository: AuthRepository,
    socialRepository: SocialRepository,
    chatRepository: ChatRepository,
    credentialManager: CredentialManager,
    snackbarHostState: SnackbarHostState,
    onShowSystemNotification: (String, String, Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    var currentTab by remember { mutableStateOf(ChatXTab.HOME) }
    val subStack = remember { mutableStateListOf<SubRoute>() }
    val activeSubRoute = subStack.lastOrNull()

    val notificationsState by mainViewModel.notificationsState.collectAsStateWithLifecycle()
    val chatsState by mainViewModel.chatsState.collectAsStateWithLifecycle()
    val discoverableProfilesState by mainViewModel.discoverableProfilesState.collectAsStateWithLifecycle()
    val privateAcc by mainViewModel.myPrivateState.collectAsStateWithLifecycle()

    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadNotificationsCount = notifications.count { !it.read }
    val unreadMessagesCount = notifications.count {
        !it.read && it.resolvedType() == NotificationType.MESSAGE
    }

    // Dispatch local Android notifications for newly received real-time events
    var seenNotificationIds by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(notifications) {
        val currentIds = notifications.map { it.id }.toSet()
        val previous = seenNotificationIds
        if (previous == null) {
            seenNotificationIds = currentIds
        } else {
            val newlyArrived = notifications.filter { !it.read && it.id !in previous }
            newlyArrived.forEach { notif ->
                val allowed = when (notif.resolvedType()) {
                    NotificationType.LIKE -> privateAcc?.notifyLikes ?: true
                    NotificationType.COMMENT -> privateAcc?.notifyComments ?: true
                    NotificationType.FOLLOW -> privateAcc?.notifyFollows ?: true
                    NotificationType.MESSAGE -> privateAcc?.notifyMessages ?: true
                    NotificationType.FRIEND_REQUEST, NotificationType.FRIEND_ACCEPTED ->
                        privateAcc?.notifyBumps ?: true
                    NotificationType.STORY -> true
                }
                if (allowed) {
                    onShowSystemNotification("ChatX", notif.message, notif.id.hashCode())
                }
            }
            seenNotificationIds = previous + currentIds
        }
    }

    fun popSubRoute() {
        if (subStack.isNotEmpty()) subStack.removeAt(subStack.lastIndex)
    }

    fun openUserProfile(targetUid: String) {
        if (targetUid == myProfile.userId) {
            subStack.clear()
            currentTab = ChatXTab.PROFILE
        } else {
            subStack.add(SubRoute.UserProfile(targetUid))
        }
    }

    fun openChatRoom(chatId: String) {
        subStack.add(SubRoute.ChatRoom(chatId))
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (activeSubRoute == null) 88.dp else 8.dp)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (activeSubRoute) {
                null -> {
                    Crossfade(targetState = currentTab, label = "mainTabCrossfade") { tab ->
                        when (tab) {
                            ChatXTab.HOME -> HomeFeedScreen(
                                viewModel = mainViewModel,
                                myProfile = myProfile,
                                unreadNotificationsCount = unreadNotificationsCount,
                                onOpenNotifications = { subStack.add(SubRoute.Notifications) },
                                onOpenUserProfile = ::openUserProfile
                            )

                            ChatXTab.EXPLORE -> ExploreScreen(
                                viewModel = mainViewModel,
                                myProfile = myProfile,
                                onOpenUserProfile = ::openUserProfile
                            )

                            ChatXTab.BUMP -> BumpScreen(
                                viewModel = mainViewModel,
                                myProfile = myProfile,
                                onOpenUserProfile = ::openUserProfile
                            )

                            ChatXTab.MESSAGES -> MessagesScreen(
                                viewModel = mainViewModel,
                                myProfile = myProfile,
                                onOpenChatRoom = ::openChatRoom
                            )

                            ChatXTab.PROFILE -> ProfileScreen(
                                viewModel = mainViewModel,
                                myProfile = myProfile,
                                onOpenSettings = { subStack.add(SubRoute.Settings) },
                                onOpenUserProfile = ::openUserProfile,
                                onOpenChatRoom = ::openChatRoom
                            )
                        }
                    }

                    GlassBottomNavBar(
                        currentRoute = currentTab.route,
                        unreadMessagesCount = unreadMessagesCount,
                        onSelectTab = { currentTab = it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                is SubRoute.Notifications -> {
                    NotificationsScreen(
                        viewModel = mainViewModel,
                        onBack = ::popSubRoute,
                        onOpenUserProfile = ::openUserProfile,
                        onOpenChatRoom = ::openChatRoom,
                        onOpenBumpRequests = {
                            subStack.clear()
                            currentTab = ChatXTab.BUMP
                        }
                    )
                }

                is SubRoute.Settings -> {
                    SettingsScreen(
                        viewModel = mainViewModel,
                        myProfile = myProfile,
                        userEmail = user.email,
                        emailVerified = user.isEmailVerified,
                        darkModeEnabled = darkMode,
                        onBack = ::popSubRoute,
                        onSignOut = {
                            scope.launch { authRepository.signOut(credentialManager) }
                        },
                        onDeleteAccount = {
                            scope.launch {
                                authRepository.deleteAccount(credentialManager).onFailure { err ->
                                    mainViewModel.emitMessage(
                                        extractFriendlyFirestoreMessage(err, "Could not delete account")
                                    )
                                }
                            }
                        }
                    )
                }

                is SubRoute.UserProfile -> {
                    OtherUserProfileScreen(
                        targetUserId = activeSubRoute.userId,
                        myProfile = myProfile,
                        socialRepository = socialRepository,
                        mainViewModel = mainViewModel,
                        onBack = ::popSubRoute,
                        onOpenChatRoom = ::openChatRoom
                    )
                }

                is SubRoute.ChatRoom -> {
                    val chat = (chatsState as? UiState.Success)?.data?.firstOrNull {
                        it.id == activeSubRoute.chatId
                    }
                    if (chat == null) {
                        androidx.activity.compose.BackHandler { popSubRoute() }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ElectricCyan)
                        }
                    } else {
                        val otherId = chat.memberUids.firstOrNull { it != myProfile.userId }
                        val cachedOther = (discoverableProfilesState as? UiState.Success)?.data
                            ?.firstOrNull { it.userId == otherId }
                        var fetchedOther by remember(otherId) { mutableStateOf(cachedOther) }
                        LaunchedEffect(otherId, cachedOther) {
                            if (cachedOther != null) {
                                fetchedOther = cachedOther
                            } else if (otherId != null && chat.resolvedChatType() == ChatType.DIRECT) {
                                socialRepository.getPublicProfile(otherId).onSuccess {
                                    fetchedOther = it
                                }
                            }
                        }

                        LaunchedEffect(chat.id, notifications.size) {
                            notifications
                                .filter { !it.read && it.resolvedType() == NotificationType.MESSAGE && it.targetId == chat.id }
                                .forEach { mainViewModel.markNotificationRead(it.id) }
                        }

                        val roomViewModel: ChatRoomViewModel = viewModel(
                            key = "${user.uid}_${chat.id}",
                            factory = viewModelFactory {
                                initializer {
                                    ChatRoomViewModel(
                                        chatId = chat.id,
                                        currentUserId = user.uid,
                                        chatRepository = chatRepository
                                    )
                                }
                            }
                        )
                        LaunchedEffect(roomViewModel) {
                            roomViewModel.events.collect { msg ->
                                snackbarHostState.showSnackbar(msg)
                            }
                        }

                        ChatRoomScreen(
                            chat = chat,
                            myProfile = myProfile,
                            otherProfile = fetchedOther,
                            roomViewModel = roomViewModel,
                            mainViewModel = mainViewModel,
                            onBack = ::popSubRoute,
                            onOpenUserProfile = ::openUserProfile
                        )
                    }
                }
            }
        }
    }
}
