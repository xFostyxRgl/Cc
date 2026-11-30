package com.example.ui.feed

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MediaType
import com.example.data.model.Post
import com.example.data.model.PostVisibility
import com.example.data.model.PublicProfile
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.ui.components.CameraCaptureDialog
import com.example.ui.components.ChatXLogoMark
import com.example.ui.components.ChatXMediaImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GradientPillButton
import com.example.ui.components.NeonRingAvatar
import com.example.ui.components.PostCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.ChatXPrimaryGradient
import com.example.ui.theme.ChatXStoryRingGradient
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.ChatXMainViewModel
import com.example.util.MediaUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
    viewModel: ChatXMainViewModel,
    myProfile: PublicProfile,
    unreadNotificationsCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val feedState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val storiesState by viewModel.storiesState.collectAsStateWithLifecycle()
    val privateAcc by viewModel.myPrivateState.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIds.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingFeed.collectAsStateWithLifecycle()
    val isPublishingStory by viewModel.isPublishingStory.collectAsStateWithLifecycle()
    val activeComments by viewModel.activePostComments.collectAsStateWithLifecycle()

    var showCreatePost by remember { mutableStateOf(false) }
    var showCreateStory by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<Story?>(null) }
    var viewedStoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var commentPost by remember { mutableStateOf<Post?>(null) }
    var mediaViewerPost by remember { mutableStateOf<Post?>(null) }
    var reportPostTarget by remember { mutableStateOf<Post?>(null) }

    val blockedIds = privateAcc?.blockedUserIds.orEmpty().toSet()
    val savedPostIds = privateAcc?.savedPostIds.orEmpty().toSet()
    val listState = rememberLazyListState()

    val reachedBottom by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(reachedBottom) {
        if (reachedBottom) viewModel.loadMorePosts()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChatXLogoMark(size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.brand_slogan),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showCreatePost = true },
                    modifier = Modifier.testTag("create_post_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Create post",
                        tint = ElectricCyan
                    )
                }
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("notifications_bell_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationsCount > 0) {
                                Badge(containerColor = NeonMagenta, contentColor = PureWhite) {
                                    Text(
                                        text = if (unreadNotificationsCount > 9) "9+" else unreadNotificationsCount.toString(),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "Notifications"
                        )
                    }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshFeed() },
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 24h Stories Strip
                item(key = "stories_strip") {
                    val nowMs = System.currentTimeMillis()
                    val stories = (storiesState as? UiState.Success)?.data.orEmpty()
                        .filter { it.authorId !in blockedIds && !it.isExpired(nowMs) }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stories_lazy_row")
                    ) {
                        item(key = "add_story_item") {
                            AddStoryAvatarItem(
                                myProfile = myProfile,
                                onClick = { showCreateStory = true }
                            )
                        }

                        items(stories, key = { it.id }) { story ->
                            StoryAvatarItem(
                                story = story,
                                isViewed = viewedStoryIds.contains(story.id),
                                onClick = {
                                    viewedStoryIds = viewedStoryIds + story.id
                                    activeStory = story
                                    viewModel.markStoryViewed(story)
                                }
                            )
                        }
                    }
                }

                when (val state = feedState) {
                    UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = ElectricCyan)
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.DynamicFeed,
                                title = "Unable to load feed",
                                subtitle = state.message,
                                actionLabel = "Retry",
                                onAction = { viewModel.refreshFeed() }
                            )
                        }
                    }

                    is UiState.Success -> {
                        val visiblePosts = state.data.filter { it.authorId !in blockedIds }
                        if (visiblePosts.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.DynamicFeed,
                                    title = stringResource(R.string.empty_feed_title),
                                    subtitle = stringResource(R.string.empty_feed_subtitle),
                                    actionLabel = "Create First Post",
                                    onAction = { showCreatePost = true }
                                )
                            }
                        } else {
                            items(visiblePosts, key = { it.id }) { post ->
                                LaunchedEffect(post.id) {
                                    viewModel.checkPostLiked(post.id)
                                }
                                PostCard(
                                    post = post,
                                    currentUserId = myProfile.userId,
                                    isLiked = likedPostIds.contains(post.id),
                                    isSaved = savedPostIds.contains(post.id),
                                    isFollowingAuthor = followingIds.contains(post.authorId),
                                    onAuthorClick = onOpenUserProfile,
                                    onLikeClick = { viewModel.toggleLike(post) },
                                    onCommentClick = {
                                        commentPost = post
                                        viewModel.openComments(post.id)
                                    },
                                    onShareClick = {
                                        viewModel.recordShare(post.id)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Check out @${post.authorUsername} on ChatX: ${post.caption}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share via"))
                                    },
                                    onSaveClick = { viewModel.toggleSavePost(post.id) },
                                    onFollowClick = {
                                        viewModel.toggleFollow(
                                            PublicProfile(
                                                userId = post.authorId,
                                                username = post.authorUsername,
                                                displayName = post.authorName
                                            )
                                        )
                                    },
                                    onDeleteClick = { viewModel.deletePost(post) },
                                    onReportClick = { reportPostTarget = post },
                                    onMediaClick = { mediaViewerPost = it }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePost) {
        CreatePostSheet(
            onDismiss = { showCreatePost = false },
            onPublish = { caption, mediaType, mediaData, durationSec, category, visibility ->
                viewModel.createPost(
                    caption = caption,
                    mediaType = mediaType,
                    mediaData = mediaData,
                    videoDurationSec = durationSec,
                    category = category,
                    visibility = visibility
                ) {
                    showCreatePost = false
                }
            }
        )
    }

    if (showCreateStory) {
        StoryCameraDialog(
            isPublishing = isPublishingStory,
            onDismiss = { showCreateStory = false },
            onPublishStory = { imageFile, mediaUri, caption ->
                viewModel.createStory(
                    caption = caption,
                    imageFile = imageFile,
                    mediaUri = mediaUri,
                    context = context
                ) {
                    showCreateStory = false
                }
            }
        )
    }

    activeStory?.let { story ->
        val visibleStories = (storiesState as? UiState.Success)?.data.orEmpty()
            .filter { it.authorId !in blockedIds && !it.isExpired() }
        StoryViewerDialog(
            story = story,
            allStories = visibleStories,
            onSelectStory = { next ->
                viewedStoryIds = viewedStoryIds + next.id
                activeStory = next
                viewModel.markStoryViewed(next)
            },
            onDismiss = { activeStory = null },
            onOpenAuthor = {
                activeStory = null
                onOpenUserProfile(story.authorId)
            }
        )
    }

    commentPost?.let { post ->
        CommentsBottomSheet(
            post = post,
            comments = activeComments,
            onDismiss = {
                commentPost = null
                viewModel.openComments(null)
            },
            onSendComment = { text ->
                viewModel.addComment(post, text)
            },
            onAuthorClick = { uid ->
                commentPost = null
                viewModel.openComments(null)
                onOpenUserProfile(uid)
            }
        )
    }

    mediaViewerPost?.let { post ->
        if (post.mediaData.isNotBlank()) {
            Dialog(
                onDismissRequest = { mediaViewerPost = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable { mediaViewerPost = null }
                ) {
                    ChatXMediaImage(
                        mediaData = post.mediaData,
                        contentDescription = post.caption,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = { mediaViewerPost = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = PureWhite)
                    }
                }
            }
        }
    }

    reportPostTarget?.let { target ->
        var reason by remember { mutableStateOf("Spam or inappropriate content") }
        AlertDialog(
            onDismissRequest = { reportPostTarget = null },
            title = { Text("Report Post") },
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
                        viewModel.reportContent(target.authorId, "POST", target.id, reason)
                        reportPostTarget = null
                    }
                ) {
                    Text("Submit", color = NeonMagenta)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportPostTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePostSheet(
    onDismiss: () -> Unit,
    onPublish: (String, MediaType, String?, Long, String, PostVisibility) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var mediaData by remember { mutableStateOf<String?>(null) }
    var mediaType by remember { mutableStateOf(MediaType.TEXT) }
    var videoDuration by remember { mutableStateOf(0L) }
    var selectedCategory by remember { mutableStateOf("General") }
    var visibility by remember { mutableStateOf(PostVisibility.PUBLIC) }
    var showCamera by remember { mutableStateOf(false) }
    var isProcessingMedia by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessingMedia = true
            scope.launch {
                val mime = context.contentResolver.getType(uri).orEmpty()
                if (mime.startsWith("video/")) {
                    val res = MediaUtils.extractVideoThumbnailAndDuration(context, uri)
                    if (res != null) {
                        mediaData = res.thumbnailDataUri
                        videoDuration = res.durationSec
                        mediaType = MediaType.VIDEO
                    }
                } else {
                    val encoded = MediaUtils.encodeImageUriToDataUri(context, uri)
                    if (encoded != null) {
                        mediaData = encoded
                        videoDuration = 0L
                        mediaType = MediaType.PHOTO
                    }
                }
                isProcessingMedia = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Create Post",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it.take(2000) },
                label = { Text("Share your vibe, #hashtags...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_caption_input"),
                shape = RoundedCornerShape(16.dp)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Photo / Video")
                }
                OutlinedButton(
                    onClick = { showCamera = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Camera")
                }
            }

            if (isProcessingMedia) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Optimizing media...", style = MaterialTheme.typography.bodySmall)
                }
            }

            val previewBmp = remember(mediaData) { MediaUtils.decodeDataUriToImageBitmap(mediaData) }
            if (previewBmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Image(
                        bitmap = previewBmp,
                        contentDescription = "Selected media preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = {
                            mediaData = null
                            mediaType = MediaType.TEXT
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove media", tint = PureWhite)
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("General", "Nightlife", "Music", "Tech", "Travel", "Art")) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Visibility:", style = MaterialTheme.typography.labelLarge)
                FilterChip(
                    selected = visibility == PostVisibility.PUBLIC,
                    onClick = { visibility = PostVisibility.PUBLIC },
                    label = { Text("Public") }
                )
                FilterChip(
                    selected = visibility == PostVisibility.FRIENDS,
                    onClick = { visibility = PostVisibility.FRIENDS },
                    label = { Text("Friends") }
                )
            }

            GradientPillButton(
                text = "Publish Post",
                enabled = !isProcessingMedia && (caption.isNotBlank() || mediaData != null),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_post_button"),
                onClick = {
                    onPublish(caption, mediaType, mediaData, videoDuration, selectedCategory, visibility)
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCamera) {
        CameraCaptureDialog(
            onCapturedDataUri = { dataUri ->
                mediaData = dataUri
                mediaType = MediaType.PHOTO
                videoDuration = 0L
                showCamera = false
            },
            onDismiss = { showCamera = false }
        )
    }
}

@Composable
private fun AddStoryAvatarItem(
    myProfile: PublicProfile,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(78.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .testTag("add_story_button")
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, ChatXPrimaryGradient, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (myProfile.avatarData.isNotBlank()) {
                    NeonRingAvatar(
                        avatarData = myProfile.avatarData,
                        displayName = myProfile.displayName,
                        size = 58.dp,
                        showRing = false
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add 24h Story",
                        tint = ElectricCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(ObsidianBlack)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(ElectricCyan),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Create 24h story",
                    tint = ObsidianBlack,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Your Story",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StoryAvatarItem(
    story: Story,
    isViewed: Boolean,
    onClick: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val remainingFraction = remember(story.id, story.expiresAtMs) {
        story.remainingFraction(nowMs)
    }
    val remainingLabel = remember(story.id, story.expiresAtMs) {
        story.remainingLabel(nowMs)
    }
    val expiringSoon = remember(story.id, story.expiresAtMs) {
        story.isExpiringSoon(nowMs)
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    val badgeBorderColor = when {
        expiringSoon -> NeonMagenta
        isViewed -> MaterialTheme.colorScheme.outline
        else -> ElectricCyan
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(78.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .testTag("story_avatar_${story.id}")
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier.size(74.dp),
            contentAlignment = Alignment.Center
        ) {
            // 24-hour expiration countdown ring
            Canvas(modifier = Modifier.size(68.dp)) {
                val strokeWidth = 3.dp.toPx()
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth)
                )
                val sweep = (360f * remainingFraction).coerceAtLeast(12f)
                if (isViewed) {
                    drawArc(
                        color = trackColor.copy(alpha = 0.75f),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                } else {
                    drawArc(
                        brush = if (expiringSoon) {
                            Brush.sweepGradient(listOf(NeonMagenta, Color(0xFFFFB020), NeonMagenta))
                        } else {
                            ChatXStoryRingGradient
                        },
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            NeonRingAvatar(
                avatarData = story.authorAvatar.ifBlank { story.mediaData },
                displayName = story.authorName,
                size = 56.dp,
                showRing = false
            )

            // 24-hour expiration indicator badge
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBlack.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 2.dp)
                    .border(1.dp, badgeBorderColor, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "24-hour story timer",
                        tint = badgeBorderColor,
                        modifier = Modifier.size(9.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = remainingLabel,
                        color = PureWhite,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = story.authorName.substringBefore(" "),
            style = MaterialTheme.typography.labelMedium,
            color = if (isViewed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StoryViewerDialog(
    story: Story,
    allStories: List<Story>,
    onSelectStory: (Story) -> Unit,
    onDismiss: () -> Unit,
    onOpenAuthor: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val remainingLabel = remember(story.id, story.expiresAtMs) { story.remainingLabel(nowMs) }
    val remainingFraction = remember(story.id, story.expiresAtMs) { story.remainingFraction(nowMs) }
    val currentIdx = allStories.indexOfFirst { it.id == story.id }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(story.id, allStories) {
                    detectTapGestures { offset ->
                        if (allStories.size > 1 && currentIdx >= 0) {
                            if (offset.x < size.width * 0.33f && currentIdx > 0) {
                                onSelectStory(allStories[currentIdx - 1])
                            } else if (offset.x > size.width * 0.66f) {
                                if (currentIdx < allStories.lastIndex) {
                                    onSelectStory(allStories[currentIdx + 1])
                                } else {
                                    onDismiss()
                                }
                            }
                        }
                    }
                }
        ) {
            if (story.mediaData.isNotBlank()) {
                ChatXMediaImage(
                    mediaData = story.mediaData,
                    contentDescription = story.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // 24-hour remaining time progress indicator
                LinearProgressIndicator(
                    progress = { remainingFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = if (story.isExpiringSoon(nowMs)) NeonMagenta else ElectricCyan,
                    trackColor = PureWhite.copy(alpha = 0.25f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onOpenAuthor() }
                    ) {
                        NeonRingAvatar(
                            avatarData = story.authorAvatar,
                            displayName = story.authorName,
                            size = 42.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(story.authorName, color = PureWhite, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "@${story.authorUsername} • Expires in $remainingLabel",
                                    color = ElectricCyan,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close story", tint = PureWhite)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(20.dp)
            ) {
                if (story.caption.isNotBlank()) {
                    Text(story.caption, color = PureWhite, style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${story.viewersCount} views • 24h Story", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsBottomSheet(
    post: Post,
    comments: List<com.example.data.model.PostComment>,
    onDismiss: () -> Unit,
    onSendComment: (String) -> Unit,
    onAuthorClick: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Comments (${post.commentsCount})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (comments.isEmpty()) {
                    item {
                        Text(
                            text = "No comments yet. Start the conversation!",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(comments, key = { it.id }) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAuthorClick(c.authorId) },
                            verticalAlignment = Alignment.Top
                        ) {
                            NeonRingAvatar(
                                avatarData = c.authorAvatar,
                                displayName = c.authorName,
                                size = 34.dp,
                                showRing = false
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("@${c.authorUsername}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                    Text(formatRelativeTime(c.createdAt), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(c.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(1000) },
                    placeholder = { Text("Add a comment...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            val txt = draft
                            draft = ""
                            onSendComment(txt)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NeonViolet)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Post comment", tint = PureWhite)
                }
            }
        }
    }
}
