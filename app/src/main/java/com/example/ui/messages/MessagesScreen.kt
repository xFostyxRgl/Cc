package com.example.ui.messages

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.ChatType
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GradientPillButton
import com.example.ui.components.NeonRingAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.ChatXButtonGradient
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.ChatRoomViewModel
import com.example.ui.viewmodel.ChatXMainViewModel
import com.example.util.MediaUtils
import com.example.util.VoicePlayerHelper
import com.example.util.VoiceRecorderHelper
import kotlinx.coroutines.launch

@Composable
fun MessagesScreen(
    viewModel: ChatXMainViewModel,
    myProfile: PublicProfile,
    onOpenChatRoom: (String) -> Unit
) {
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val profilesState by viewModel.discoverableProfilesState.collectAsStateWithLifecycle()
    val privateAcc by viewModel.myPrivateState.collectAsStateWithLifecycle()

    var showNewChatSheet by remember { mutableStateOf(false) }

    val blocked = privateAcc?.blockedUserIds.orEmpty().toSet()
    val allProfiles = (profilesState as? UiState.Success)?.data.orEmpty()
        .filter { it.userId != myProfile.userId && it.userId !in blocked }
    val profileById = remember(allProfiles) { allProfiles.associateBy { it.userId } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A0B2E), MaterialTheme.colorScheme.background)
                )
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Messages",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = ElectricCyan
            )
            IconButton(
                onClick = { showNewChatSheet = true },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .testTag("new_chat_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New conversation", tint = ElectricCyan)
            }
        }

        when (val state = chatsState) {
            UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }

            is UiState.Error -> {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.ChatBubble,
                        title = "Unable to load messages",
                        subtitle = state.message
                    )
                }
            }

            is UiState.Success -> {
                val visibleChats = state.data.filter { chat ->
                    if (chat.resolvedChatType() == ChatType.DIRECT) {
                        val otherId = chat.memberUids.firstOrNull { it != myProfile.userId }
                        otherId == null || otherId !in blocked
                    } else true
                }
                if (visibleChats.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.ChatBubble,
                            title = stringResource(R.string.empty_messages_title),
                            subtitle = stringResource(R.string.empty_messages_subtitle),
                            actionLabel = "Start a Conversation",
                            onAction = { showNewChatSheet = true }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(visibleChats, key = { it.id }) { chat ->
                            val otherId = chat.memberUids.firstOrNull { it != myProfile.userId }
                            val otherProfile = otherId?.let { profileById[it] }
                            val displayTitle = when (chat.resolvedChatType()) {
                                ChatType.GROUP -> chat.title.ifBlank { "Group Chat (${chat.memberUids.size})" }
                                ChatType.DIRECT -> otherProfile?.displayName ?: "Direct Message"
                            }
                            val isTyping = chat.typingUids.any { it != myProfile.userId }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                                    .clickable { onOpenChatRoom(chat.id) },
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeonRingAvatar(
                                        avatarData = otherProfile?.avatarData,
                                        displayName = displayTitle,
                                        size = 52.dp,
                                        showOnlineDot = chat.resolvedChatType() == ChatType.DIRECT,
                                        online = otherProfile?.online == true
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = displayTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatRelativeTime(chat.updatedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = if (isTyping) "Typing..." else chat.lastMessageText.ifBlank { "Tap to say hello!" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isTyping) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        NewConversationSheet(
            profiles = allProfiles,
            onDismiss = { showNewChatSheet = false },
            onStartDm = { uid ->
                showNewChatSheet = false
                viewModel.openDirectChat(uid, onOpenChatRoom)
            },
            onCreateGroup = { title, uids ->
                showNewChatSheet = false
                viewModel.createGroupChat(title, uids, onOpenChatRoom)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewConversationSheet(
    profiles: List<PublicProfile>,
    onDismiss: () -> Unit,
    onStartDm: (String) -> Unit,
    onCreateGroup: (String, List<String>) -> Unit
) {
    var groupMode by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    val selectedUids = remember { mutableStateListOf<String>() }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (groupMode) "New Group Chat" else "New Direct Message",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { groupMode = !groupMode }) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (groupMode) "1:1 DM" else "Group Chat")
                }
            }

            if (groupMode) {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it.take(80) },
                    label = { Text("Group Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (profiles.isEmpty()) {
                    item {
                        Text(
                            text = "No other users available yet. Connect via Bump or Explore first!",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(profiles, key = { it.userId }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (groupMode) {
                                        if (selectedUids.contains(user.userId)) selectedUids.remove(user.userId)
                                        else selectedUids.add(user.userId)
                                    } else {
                                        onStartDm(user.userId)
                                    }
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeonRingAvatar(avatarData = user.avatarData, displayName = user.displayName, size = 42.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                            }
                            if (groupMode) {
                                Checkbox(
                                    checked = selectedUids.contains(user.userId),
                                    onCheckedChange = { checked ->
                                        if (checked) selectedUids.add(user.userId) else selectedUids.remove(user.userId)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (groupMode) {
                GradientPillButton(
                    text = "Create Group (${selectedUids.size})",
                    enabled = groupTitle.isNotBlank() && selectedUids.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    onClick = { onCreateGroup(groupTitle, selectedUids.toList()) }
                )
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatRoomScreen(
    chat: Chat,
    myProfile: PublicProfile,
    otherProfile: PublicProfile?,
    roomViewModel: ChatRoomViewModel,
    mainViewModel: ChatXMainViewModel,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messagesState by roomViewModel.messagesState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var draftText by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var reactionTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val voiceRecorder = remember { VoiceRecorderHelper(context) }
    val voicePlayer = remember { VoicePlayerHelper(context) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecordingVoice = voiceRecorder.startRecording()
        } else {
            mainViewModel.emitMessage("Microphone permission is needed for voice messages")
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val mime = context.contentResolver.getType(uri).orEmpty()
                if (mime.startsWith("video/")) {
                    val res = MediaUtils.extractVideoThumbnailAndDuration(context, uri)
                    if (res != null) {
                        roomViewModel.sendMedia(chat, myProfile, MessageType.VIDEO, res.thumbnailDataUri, res.durationSec)
                    }
                } else {
                    val img = MediaUtils.encodeImageUriToDataUri(context, uri)
                    if (img != null) {
                        roomViewModel.sendMedia(chat, myProfile, MessageType.IMAGE, img)
                    }
                }
            }
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            roomViewModel.markVisibleRead(messages)
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val title = when (chat.resolvedChatType()) {
        ChatType.GROUP -> chat.title.ifBlank { "Group Chat" }
        ChatType.DIRECT -> otherProfile?.displayName ?: "Chat"
    }
    val otherTyping = chat.typingUids.any { it != myProfile.userId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Chat Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                NeonRingAvatar(
                    avatarData = otherProfile?.avatarData,
                    displayName = title,
                    size = 40.dp,
                    showOnlineDot = chat.resolvedChatType() == ChatType.DIRECT,
                    online = otherProfile?.online == true,
                    onClick = { otherProfile?.let { onOpenUserProfile(it.userId) } }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    val subtitle = when {
                        otherTyping -> "Typing..."
                        chat.resolvedChatType() == ChatType.GROUP -> "${chat.memberUids.size} members"
                        otherProfile?.online == true -> "Online"
                        else -> "Offline"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (otherTyping || otherProfile?.online == true) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (otherProfile != null) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Chat options")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Block @${otherProfile.username}") },
                                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    mainViewModel.blockUser(otherProfile.userId)
                                    onBack()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Report user") },
                                leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showReportDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myProfile.userId
                val isRead = msg.readBy.any { it != myProfile.userId }
                val msgBitmap = remember(msg.mediaData) { MediaUtils.decodeDataUriToImageBitmap(msg.mediaData) }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    if (!isMine && chat.resolvedChatType() == ChatType.GROUP) {
                        Text(
                            text = msg.senderName,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .widthIn(max = 285.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp,
                                    bottomStart = if (isMine) 20.dp else 6.dp,
                                    bottomEnd = if (isMine) 6.dp else 20.dp
                                )
                            )
                            .background(
                                brush = if (isMine) ChatXButtonGradient else Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                            )
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { if (!msg.deleted) reactionTarget = msg }
                            )
                            .padding(12.dp)
                    ) {
                        Column {
                            if (msg.deleted) {
                                Text(
                                    text = "Message deleted",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PureWhite.copy(alpha = 0.65f)
                                )
                            } else {
                                if (msgBitmap != null) {
                                    Box {
                                        Image(
                                            bitmap = msgBitmap,
                                            contentDescription = "Chat media",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(180.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                        )
                                        if (msg.resolvedType() == MessageType.VIDEO) {
                                            Icon(
                                                Icons.Filled.PlayArrow,
                                                contentDescription = "Video",
                                                tint = PureWhite,
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(38.dp)
                                            )
                                        }
                                    }
                                    if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                                }

                                if (msg.resolvedType() == MessageType.VOICE && msg.audioData.isNotBlank()) {
                                    val isPlaying = playingMsgId == msg.id
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable {
                                            if (isPlaying) {
                                                voicePlayer.stop()
                                                playingMsgId = null
                                            } else {
                                                playingMsgId = msg.id
                                                voicePlayer.playDataUri(msg.audioData) {
                                                    playingMsgId = null
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                            contentDescription = "Play voice message",
                                            tint = PureWhite
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = ElectricCyan)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${msg.audioDurationSec}s voice", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                                    }
                                }

                                if (msg.text.isNotBlank()) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (isMine) PureWhite else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(
                                    text = formatRelativeTime(msg.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMine) PureWhite.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isMine) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (msg.deliveredTo.size > 1 || isRead) Icons.Filled.DoneAll else Icons.Filled.Check,
                                        contentDescription = if (isRead) "Read" else "Delivered",
                                        tint = if (isRead) ElectricCyan else PureWhite.copy(alpha = 0.75f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (msg.reactions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = msg.reactions.values.joinToString(" "),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showEmojiBar) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            ) {
                items(listOf("❤️", "🔥", "😂", "🙌", "⚡", "😍", "🎉", "👋", "💯", "✨")) { emoji ->
                    Text(
                        text = emoji,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.clickable { draftText += emoji }
                    )
                }
            }
        }

        // Composer Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = "Send photo or video", tint = ElectricCyan)
            }
            IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                Icon(Icons.Filled.EmojiEmotions, contentDescription = "Emojis", tint = NeonMagenta)
            }
            OutlinedTextField(
                value = draftText,
                onValueChange = {
                    draftText = it.take(4000)
                    roomViewModel.onTypingChanged(draftText)
                },
                placeholder = { Text(if (isRecordingVoice) "Recording voice..." else "Message...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input"),
                shape = RoundedCornerShape(24.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            if (draftText.isNotBlank()) {
                IconButton(
                    onClick = {
                        val txt = draftText
                        draftText = ""
                        roomViewModel.sendText(chat, myProfile, txt)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NeonViolet)
                        .testTag("send_message_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = PureWhite)
                }
            } else {
                IconButton(
                    onClick = {
                        if (isRecordingVoice) {
                            isRecordingVoice = false
                            val encoded = voiceRecorder.stopAndEncode()
                            if (encoded != null) {
                                roomViewModel.sendMedia(chat, myProfile, MessageType.VOICE, encoded.first, encoded.second)
                            } else {
                                mainViewModel.emitMessage("Voice message too short or too large")
                            }
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                isRecordingVoice = voiceRecorder.startRecording()
                            } else {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isRecordingVoice) NeonMagenta else MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = if (isRecordingVoice) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = "Voice message",
                        tint = if (isRecordingVoice) PureWhite else ElectricCyan
                    )
                }
            }
        }
    }

    // Long-press Reaction & Delete Dialog
    reactionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reactionTarget = null },
            title = { Text("React to Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("❤️", "😂", "🔥", "👍", "😮").forEach { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineMedium,
                                modifier = Modifier.clickable {
                                    roomViewModel.toggleReaction(target, emoji)
                                    reactionTarget = null
                                }
                            )
                        }
                    }
                    if (target.senderId == myProfile.userId) {
                        TextButton(
                            onClick = {
                                roomViewModel.deleteMessage(target.id)
                                reactionTarget = null
                            }
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete Message", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reactionTarget = null }) { Text("Close") }
            }
        )
    }

    if (showReportDialog && otherProfile != null) {
        var reason by remember { mutableStateOf("Harassment or spam") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report @${otherProfile.username}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(300) },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mainViewModel.reportContent(otherProfile.userId, "USER", chat.id, reason)
                        showReportDialog = false
                    }
                ) { Text("Report", color = NeonMagenta) }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}
