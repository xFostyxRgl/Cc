package com.example.ui.profile

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConnectionMethod
import com.example.data.model.MediaType
import com.example.data.model.Post
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.SocialRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GradientPillButton
import com.example.ui.components.NeonRingAvatar
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.ChatXMainViewModel
import com.example.util.MediaUtils
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    viewModel: ChatXMainViewModel,
    myProfile: PublicProfile,
    onOpenSettings: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onOpenChatRoom: (String) -> Unit
) {
    val context = LocalContext.current
    val myPostsState by viewModel.myPostsState.collectAsStateWithLifecycle()
    val allFeedPostsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val profilesState by viewModel.discoverableProfilesState.collectAsStateWithLifecycle()
    val privateAcc by viewModel.myPrivateState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditSheet by remember { mutableStateOf(false) }

    val myPosts = (myPostsState as? UiState.Success)?.data.orEmpty()
    val savedIds = privateAcc?.savedPostIds.orEmpty().toSet()
    val savedPosts = ((allFeedPostsState as? UiState.Success)?.data.orEmpty() + myPosts)
        .distinctBy { it.id }
        .filter { it.id in savedIds }
    val allProfiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val friendProfiles = allProfiles.filter { it.userId in myProfile.friendIds }
    val bannerBmp = remember(myProfile.bannerData) { MediaUtils.decodeDataUriToImageBitmap(myProfile.bannerData) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 115.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Atmospheric Banner + Overlapping Avatar
        item(key = "profile_header") {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                ) {
                    if (bannerBmp != null) {
                        Image(
                            bitmap = bannerBmp,
                            contentDescription = "Profile banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF2D1654), Color(0xFF140B29), MaterialTheme.colorScheme.background)
                                    )
                                )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Connect with ${myProfile.displayName} (@${myProfile.username}) on ChatX! chatx://bump/${myProfile.userId}/@${myProfile.username}"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Profile"))
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share profile", tint = PureWhite)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .testTag("open_settings_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = PureWhite)
                        }
                    }
                }

                NeonRingAvatar(
                    avatarData = myProfile.avatarData,
                    displayName = myProfile.displayName,
                    size = 98.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 44.dp)
                )
            }
        }

        // Identity Info + Stats + Edit Button
        item(key = "profile_info") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 52.dp, start = 18.dp, end = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = myProfile.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (myProfile.privateAccount) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Filled.Lock, contentDescription = "Private account", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = "@${myProfile.username}",
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan
                )
                if (myProfile.bio.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = myProfile.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }

                if (myProfile.locationLabel.isNotBlank() || myProfile.linkUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (myProfile.locationLabel.isNotBlank()) {
                            InfoChip(Icons.Filled.LocationOn, myProfile.locationLabel, NeonMagenta)
                        }
                        if (myProfile.linkUrl.isNotBlank()) {
                            InfoChip(Icons.Filled.Link, myProfile.linkUrl, ElectricCyan)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                StatsGlassCard(
                    posts = myPosts.size.toLong(),
                    followers = myProfile.followersCount,
                    following = myProfile.followingCount,
                    friends = myProfile.friendsCount
                )

                Spacer(modifier = Modifier.height(14.dp))
                GradientPillButton(
                    text = "Edit Profile",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_profile_button"),
                    onClick = { showEditSheet = true }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Sub-Tabs: Posts, Saved, Friends
        item(key = "profile_tabs") {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = ElectricCyan
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Posts") },
                    icon = { Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Saved") },
                    icon = { Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Friends") },
                    icon = { Icon(Icons.Filled.People, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }
        }

        when (selectedTab) {
            0 -> {
                if (myPosts.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.GridView,
                                title = "No posts yet",
                                subtitle = "Photos and videos you share on Home appear in your gallery."
                            )
                        }
                    }
                } else {
                    val rows = myPosts.chunked(3)
                    items(rows) { rowPosts ->
                        ProfileMediaGridRow(posts = rowPosts)
                    }
                }
            }

            1 -> {
                if (savedPosts.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.Bookmark,
                                title = "No saved posts",
                                subtitle = "Bookmark posts on Home to keep your favorites here."
                            )
                        }
                    }
                } else {
                    val rows = savedPosts.chunked(3)
                    items(rows) { rowPosts ->
                        ProfileMediaGridRow(posts = rowPosts)
                    }
                }
            }

            else -> {
                if (friendProfiles.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.People,
                                title = "No Bump friends yet",
                                subtitle = "Open Bump to shake phones or scan QR codes with friends."
                            )
                        }
                    }
                } else {
                    items(friendProfiles, key = { it.userId }) { friend ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUserProfile(friend.userId) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeonRingAvatar(
                                avatarData = friend.avatarData,
                                displayName = friend.displayName,
                                size = 46.dp,
                                showOnlineDot = true,
                                online = friend.online
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(friend.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("@${friend.username}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                            }
                            IconButton(onClick = { viewModel.openDirectChat(friend.userId, onOpenChatRoom) }) {
                                Icon(Icons.Filled.ChatBubble, contentDescription = "Message", tint = ElectricCyan)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditSheet) {
        EditProfileSheet(
            profile = myProfile,
            onDismiss = { showEditSheet = false },
            onSave = { name, bio, loc, link, priv, avatar, banner ->
                viewModel.updateProfile(name, bio, loc, link, priv, avatar, banner) {
                    showEditSheet = false
                }
            }
        )
    }
}

@Composable
fun OtherUserProfileScreen(
    targetUserId: String,
    myProfile: PublicProfile,
    socialRepository: SocialRepository,
    mainViewModel: ChatXMainViewModel,
    onBack: () -> Unit,
    onOpenChatRoom: (String) -> Unit
) {
    BackHandler { onBack() }

    val followingIds by mainViewModel.followingIds.collectAsStateWithLifecycle()
    var targetProfile by remember(targetUserId) { mutableStateOf<PublicProfile?>(null) }
    var targetPosts by remember(targetUserId) { mutableStateOf<List<Post>>(emptyList()) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(targetUserId) {
        socialRepository.getPublicProfile(targetUserId).onSuccess { targetProfile = it }
        socialRepository.observeUserPosts(targetUserId).collect { targetPosts = it }
    }

    val prof = targetProfile
    val isFollowing = followingIds.contains(targetUserId)
    val isFriend = myProfile.friendIds.contains(targetUserId)

    LazyColumn(
        contentPadding = PaddingValues(bottom = 40.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = prof?.let { "@${it.username}" } ?: "Profile",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Block user") },
                            leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                mainViewModel.blockUser(targetUserId)
                                onBack()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Report user") },
                            leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                mainViewModel.reportContent(targetUserId, "USER", targetUserId, "Profile report")
                            }
                        )
                    }
                }
            }
        }

        if (prof != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NeonRingAvatar(
                        avatarData = prof.avatarData,
                        displayName = prof.displayName,
                        size = 94.dp,
                        showOnlineDot = true,
                        online = prof.online
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(prof.displayName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("@${prof.username}", color = ElectricCyan, style = MaterialTheme.typography.titleMedium)
                    if (prof.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(prof.bio, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    StatsGlassCard(
                        posts = targetPosts.size.toLong(),
                        followers = prof.followersCount,
                        following = prof.followingCount,
                        friends = prof.friendsCount
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GradientPillButton(
                            text = if (isFollowing) "Following" else "Follow",
                            modifier = Modifier.weight(1f),
                            onClick = { mainViewModel.toggleFollow(prof) }
                        )
                        OutlinedButton(
                            onClick = { mainViewModel.openDirectChat(prof.userId, onOpenChatRoom) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(25.dp)
                        ) {
                            Icon(Icons.Filled.ChatBubble, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Message")
                        }
                    }
                    if (!isFriend) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { mainViewModel.sendFriendRequestToUser(prof, ConnectionMethod.PROFILE) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send Bump Friend Request")
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("✓ Connected Friends on ChatX", color = OnlineEmerald, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            if (prof.privateAccount && !isFollowing && !isFriend) {
                item {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.Lock,
                            title = "This account is private",
                            subtitle = "Follow @${prof.username} to see their posts."
                        )
                    }
                }
            } else {
                val rows = targetPosts.chunked(3)
                items(rows) { rowPosts ->
                    ProfileMediaGridRow(posts = rowPosts)
                }
            }
        }
    }
}

@Composable
private fun InfoChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatsGlassCard(
    posts: Long,
    followers: Long,
    following: Long,
    friends: Long
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatCol("Posts", posts)
            StatCol("Followers", followers)
            StatCol("Following", following)
            StatCol("Friends", friends)
        }
    }
}

@Composable
private fun StatCol(label: String, value: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileMediaGridRow(posts: List<Post>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        posts.forEach { post ->
            val bmp = remember(post.mediaData) { MediaUtils.decodeDataUriToImageBitmap(post.mediaData) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(126.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = post.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = post.caption,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(8.dp)
                    )
                }
                if (post.resolvedMediaType() == MediaType.VIDEO) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Video",
                        tint = PureWhite,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
            }
        }
        repeat(3 - posts.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    profile: PublicProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean, String?, String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio) }
    var locationLabel by remember { mutableStateOf(profile.locationLabel) }
    var linkUrl by remember { mutableStateOf(profile.linkUrl) }
    var privateAcc by remember { mutableStateOf(profile.privateAccount) }
    var avatarData by remember { mutableStateOf<String?>(null) }
    var bannerData by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch { avatarData = MediaUtils.encodeImageUriToDataUri(context, uri, 384, 72) }
        }
    }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch { bannerData = MediaUtils.encodeImageUriToDataUri(context, uri, 640, 70) }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Edit Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Avatar")
                }
                OutlinedButton(
                    onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Banner")
                }
            }
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(60) },
                label = { Text("Full Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(300) },
                label = { Text("Biography") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = locationLabel,
                onValueChange = { locationLabel = it.take(80) },
                label = { Text("Location") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = linkUrl,
                onValueChange = { linkUrl = it.take(200) },
                label = { Text("Website / Link") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Private Account", style = MaterialTheme.typography.titleMedium)
                Switch(checked = privateAcc, onCheckedChange = { privateAcc = it })
            }
            GradientPillButton(
                text = "Save Changes",
                enabled = displayName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                onClick = {
                    onSave(displayName, bio, locationLabel, linkUrl, privateAcc, avatarData, bannerData)
                }
            )
        }
    }
}
