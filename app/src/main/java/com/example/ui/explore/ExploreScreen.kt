package com.example.ui.explore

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConnectionMethod
import com.example.data.model.MediaType
import com.example.data.model.Post
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.NeonRingAvatar
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.ChatXMainViewModel
import com.example.util.MediaUtils

@Composable
fun ExploreScreen(
    viewModel: ChatXMainViewModel,
    myProfile: PublicProfile,
    onOpenUserProfile: (String) -> Unit
) {
    val postsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val profilesState by viewModel.discoverableProfilesState.collectAsStateWithLifecycle()
    val privateAcc by viewModel.myPrivateState.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val blocked = privateAcc?.blockedUserIds.orEmpty().toSet()
    val allPosts = (postsState as? UiState.Success)?.data.orEmpty().filter { it.authorId !in blocked }
    val allProfiles = (profilesState as? UiState.Success)?.data.orEmpty()
        .filter { it.userId != myProfile.userId && it.userId !in blocked }

    val trendingHashtags = remember(allPosts) {
        allPosts.flatMap { it.hashtags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key }
    }

    val filteredUsers = remember(allProfiles, searchQuery) {
        if (searchQuery.isBlank()) allProfiles.take(15)
        else {
            val q = searchQuery.trim().lowercase().removePrefix("@")
            allProfiles.filter {
                it.username.contains(q, ignoreCase = true) ||
                    it.displayName.contains(q, ignoreCase = true)
            }
        }
    }

    val filteredPosts = remember(allPosts, searchQuery, selectedCategory) {
        allPosts
            .filter { post ->
                val catOk = selectedCategory == "All" ||
                    post.category.equals(selectedCategory, ignoreCase = true) ||
                    post.hashtags.any { it.equals(selectedCategory.removePrefix("#"), ignoreCase = true) }
                val q = searchQuery.trim().lowercase()
                val queryOk = q.isEmpty() ||
                    post.caption.contains(q, ignoreCase = true) ||
                    post.authorUsername.contains(q.removePrefix("@"), ignoreCase = true) ||
                    post.hashtags.any { it.contains(q.removePrefix("#"), ignoreCase = true) }
                catOk && queryOk
            }
            .sortedByDescending { it.likesCount * 2 + it.commentsCount * 3 + it.sharesCount }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "Explore",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search @users, posts, or #hashtags...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricCyan) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("explore_search_input"),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                )
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Categories & Trending Hashtags
            item(key = "categories_row") {
                val chips = listOf("All", "Nightlife", "Music", "Tech", "Travel", "Art") +
                    trendingHashtags.map { "#$it" }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chips.distinct()) { chip ->
                        FilterChip(
                            selected = selectedCategory == chip,
                            onClick = { selectedCategory = chip },
                            leadingIcon = if (chip.startsWith("#")) {
                                { Icon(Icons.Filled.Tag, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(chip) }
                        )
                    }
                }
            }

            // Suggested Friends / Matching Users
            item(key = "suggested_users") {
                Column {
                    Text(
                        text = if (searchQuery.isBlank()) "Suggested Creators & Friends" else "Matching Users (${filteredUsers.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredUsers.isEmpty()) {
                        Text(
                            text = "No matching creators found yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(filteredUsers, key = { it.userId }) { user ->
                                val isFollowing = followingIds.contains(user.userId)
                                val isFriend = myProfile.friendIds.contains(user.userId)
                                SuggestedUserCard(
                                    user = user,
                                    isFollowing = isFollowing,
                                    isFriend = isFriend,
                                    onOpenProfile = { onOpenUserProfile(user.userId) },
                                    onToggleFollow = { viewModel.toggleFollow(user) },
                                    onAddFriend = { viewModel.sendFriendRequestToUser(user, ConnectionMethod.PROFILE) }
                                )
                            }
                        }
                    }
                }
            }

            // Trending & Popular Posts
            item(key = "trending_header") {
                Text(
                    text = "Trending on ChatX",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (filteredPosts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Explore,
                        title = "Nothing trending here yet",
                        subtitle = "Try another hashtag or publish a post to spark a trend."
                    )
                }
            } else {
                val rows = filteredPosts.chunked(2)
                items(rows) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { post ->
                            TrendingPostTile(
                                post = post,
                                onClick = { onOpenUserProfile(post.authorId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedUserCard(
    user: PublicProfile,
    isFollowing: Boolean,
    isFriend: Boolean,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
    onAddFriend: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(164.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenProfile),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NeonRingAvatar(
                avatarData = user.avatarData,
                displayName = user.displayName,
                size = 62.dp,
                showOnlineDot = true,
                online = user.online
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = user.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = ElectricCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isFollowing) MaterialTheme.colorScheme.surface else NeonViolet,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleFollow)
                ) {
                    Text(
                        text = if (isFollowing) "Following" else "Follow",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFollowing) MaterialTheme.colorScheme.onSurface else PureWhite,
                        modifier = Modifier.padding(vertical = 7.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                if (!isFriend) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ElectricCyan.copy(alpha = 0.2f),
                        modifier = Modifier.clickable(onClick = onAddFriend)
                    ) {
                        Text(
                            text = "+Bump",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendingPostTile(
    post: Post,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bmp = remember(post.mediaData) { MediaUtils.decodeDataUriToImageBitmap(post.mediaData) }
    Card(
        modifier = modifier
            .height(210.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = post.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF24134A), Color(0xFF0E1C36))))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = post.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (post.resolvedMediaType() == MediaType.VIDEO) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Video",
                    tint = PureWhite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))
                    )
                    .padding(10.dp)
            ) {
                Column {
                    Text(
                        text = "@${post.authorUsername}",
                        style = MaterialTheme.typography.labelLarge,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = NeonMagenta,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${post.likesCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = post.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }
            }
        }
    }
}
