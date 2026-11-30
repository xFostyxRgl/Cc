package com.example.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.PublicProfile
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.OnlineEmerald
import com.example.ui.viewmodel.ChatXMainViewModel

@Composable
fun SettingsScreen(
    viewModel: ChatXMainViewModel,
    myProfile: PublicProfile,
    userEmail: String?,
    emailVerified: Boolean,
    darkModeEnabled: Boolean,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val privateAcc by viewModel.myPrivateState.collectAsStateWithLifecycle()

    var showTermsDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val notifyLikes = privateAcc?.notifyLikes ?: true
    val notifyComments = privateAcc?.notifyComments ?: true
    val notifyFollows = privateAcc?.notifyFollows ?: true
    val notifyMessages = privateAcc?.notifyMessages ?: true
    val notifyBumps = privateAcc?.notifyBumps ?: true
    val blockedIds = privateAcc?.blockedUserIds.orEmpty()

    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) viewModel.emitMessage("System notifications enabled!")
    }

    fun persist(
        priv: Boolean = myProfile.privateAccount,
        disc: Boolean = myProfile.discoverable,
        dark: Boolean = darkModeEnabled,
        likes: Boolean = notifyLikes,
        comments: Boolean = notifyComments,
        follows: Boolean = notifyFollows,
        msgs: Boolean = notifyMessages,
        bumps: Boolean = notifyBumps
    ) {
        viewModel.updateSettings(priv, disc, dark, likes, comments, follows, msgs, bumps)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Settings & Privacy",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Account Info
            item {
                SettingsSectionCard("Account") {
                    Text("@${myProfile.username}", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                    Text(userEmail ?: "Google Account", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = if (emailVerified) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (emailVerified) "Email verified via Google" else "Email verification pending",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (emailVerified) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Authentication & password management are handled securely via your Google Account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance & Privacy
            item {
                SettingsSectionCard("Appearance & Privacy") {
                    SettingsToggleRow(
                        title = "Dark Mode (Default)",
                        subtitle = "Neon obsidian dark theme",
                        checked = darkModeEnabled,
                        onCheckedChange = { persist(dark = it) }
                    )
                    SettingsToggleRow(
                        title = "Private Account",
                        subtitle = "Only followers see your posts",
                        checked = myProfile.privateAccount,
                        onCheckedChange = { persist(priv = it) }
                    )
                    SettingsToggleRow(
                        title = "Nearby Bump Discovery",
                        subtitle = "Appear on nearby Bump radar (exact GPS hidden)",
                        checked = myProfile.discoverable,
                        onCheckedChange = { persist(disc = it) }
                    )
                }
            }

            // Notifications
            item {
                SettingsSectionCard("Notification Preferences") {
                    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow Device Notifications")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    SettingsToggleRow("Likes", "Notify when someone likes your post", notifyLikes) {
                        persist(likes = it)
                    }
                    SettingsToggleRow("Comments", "Notify on new comments", notifyComments) {
                        persist(comments = it)
                    }
                    SettingsToggleRow("Followers", "Notify when someone follows you", notifyFollows) {
                        persist(follows = it)
                    }
                    SettingsToggleRow("Messages", "Real-time message alerts", notifyMessages) {
                        persist(msgs = it)
                    }
                    SettingsToggleRow("Bump Requests", "Nearby shakes & friend requests", notifyBumps) {
                        persist(bumps = it)
                    }
                }
            }

            // Blocked Users
            item {
                SettingsSectionCard("Blocked Users (${blockedIds.size})") {
                    if (blockedIds.isEmpty()) {
                        Text(
                            "No blocked users.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        blockedIds.forEach { blockedUid ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("User ${blockedUid.take(10)}...", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { viewModel.blockUser(blockedUid, unblock = true) }) {
                                    Text("Unblock", color = ElectricCyan)
                                }
                            }
                        }
                    }
                }
            }

            // Legal & Actions
            item {
                SettingsSectionCard("Legal & Session") {
                    TextButton(onClick = { showTermsDialog = true }) {
                        Icon(Icons.Filled.Policy, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Terms & Privacy Policy")
                    }
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Log Out", color = ElectricCyan, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("delete_account_button")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Account", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            title = { Text(stringResource(R.string.terms_title)) },
            text = { Text(stringResource(R.string.terms_body)) },
            confirmButton = {
                TextButton(onClick = { showTermsDialog = false }) { Text("Got it") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ChatX Account?") },
            text = { Text("This permanently deletes your ChatX profile, @username reservation, and private settings.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    }
                ) {
                    Text("Delete Forever", color = NeonMagenta)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ElectricCyan)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
