package com.example.ui.bump

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BumpBeacon
import com.example.data.model.ConnectionMethod
import com.example.data.model.FriendRequest
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.UiState
import com.example.ui.components.CameraCaptureDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GradientPillButton
import com.example.ui.components.NeonRingAvatar
import com.example.ui.theme.ChatXBumpOrbGradient
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.ChatXMainViewModel
import com.example.util.QrCodeCard
import com.example.util.ShakeDetectorEffect
import com.example.util.triggerBumpHaptic
import com.google.android.gms.location.LocationServices
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BumpScreen(
    viewModel: ChatXMainViewModel,
    myProfile: PublicProfile,
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val beaconsState by viewModel.nearbyBeaconsState.collectAsStateWithLifecycle()
    val friendRequests by viewModel.friendRequests.collectAsStateWithLifecycle()
    val isShakingActive by viewModel.isShakingActive.collectAsStateWithLifecycle()
    val currentVenue by viewModel.currentVenueLabel.collectAsStateWithLifecycle()
    val privateAcc by viewModel.myPrivateState.collectAsStateWithLifecycle()

    var selectedSubTab by remember { mutableIntStateOf(0) }
    var bumpCodeInput by remember { mutableStateOf("") }
    var showQrCamera by remember { mutableStateOf(false) }

    val blocked = privateAcc?.blockedUserIds.orEmpty().toSet()
    val nearbyBeacons = (beaconsState as? UiState.Success)?.data.orEmpty()
        .filter { it.userId !in blocked }

    val incomingPending = friendRequests.filter {
        it.toId == myProfile.userId && it.status == RequestStatus.PENDING.name
    }
    val sentPending = friendRequests.filter {
        it.fromId == myProfile.userId && it.status == RequestStatus.PENDING.name
    }

    // Real Accelerometer Shake Listener active while on Bump screen and discovery enabled
    ShakeDetectorEffect(enabled = myProfile.discoverable && selectedSubTab == 0) {
        viewModel.triggerBumpShake()
    }

    LaunchedEffect(myProfile.discoverable) {
        viewModel.publishBumpPresence(shakingNow = false, discoverableOverride = myProfile.discoverable)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fetchCoarseLocation(context) { lat, lon ->
                viewModel.updateZoneFromCoarseLocation(lat, lon, "Nearby Zone (Protected)")
                viewModel.emitMessage("Coarse zone updated (exact location stays private)")
            }
        } else {
            viewModel.updateZoneFromCoarseLocation(null, null, "ChatX Hub")
            viewModel.emitMessage("Location denied — using general ChatX Hub zone")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1D0D3B), MaterialTheme.colorScheme.background)
                )
            )
            .statusBarsPadding()
    ) {
        // Header + Discovery Privacy Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bump & Meet Nearby",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Shake phones together or scan QR • Exact GPS hidden",
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (myProfile.discoverable) "Visible" else "Hidden",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (myProfile.discoverable) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Switch(
                    checked = myProfile.discoverable,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings(
                            privateAccount = myProfile.privateAccount,
                            discoverable = enabled,
                            darkMode = privateAcc?.darkMode ?: true,
                            notifyLikes = privateAcc?.notifyLikes ?: true,
                            notifyComments = privateAcc?.notifyComments ?: true,
                            notifyFollows = privateAcc?.notifyFollows ?: true,
                            notifyMessages = privateAcc?.notifyMessages ?: true,
                            notifyBumps = privateAcc?.notifyBumps ?: true
                        )
                    },
                    modifier = Modifier.testTag("bump_discovery_toggle"),
                    colors = SwitchDefaults.colors(checkedThumbColor = ElectricCyan, checkedTrackColor = NeonViolet)
                )
            }
        }

        TabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = Color.Transparent,
            contentColor = ElectricCyan
        ) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("Radar (${nearbyBeacons.size})") },
                icon = { Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("QR & Code") },
                icon = { Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Requests")
                        if (incomingPending.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Badge(containerColor = NeonMagenta, contentColor = PureWhite) {
                                Text(incomingPending.size.toString())
                            }
                        }
                    }
                },
                icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        when (selectedSubTab) {
            0 -> {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 115.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Zone pill + Coarse Location sync button
                    item(key = "zone_pill") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ChatXBumpOrbGradient, RoundedCornerShape(22.dp))
                                .clickable {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        fetchCoarseLocation(context) { lat, lon ->
                                            viewModel.updateZoneFromCoarseLocation(lat, lon, "Nearby Zone (Protected)")
                                            viewModel.emitMessage("Coarse zone refreshed")
                                        }
                                    } else {
                                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = NeonMagenta)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = currentVenue,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "Update Zone",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ElectricCyan
                                )
                            }
                        }
                    }

                    // Cosmic Radar Ring Display
                    item(key = "cosmic_radar") {
                        CosmicBumpRadar(
                            myProfile = myProfile,
                            nearbyBeacons = nearbyBeacons.take(6),
                            isShakingActive = isShakingActive,
                            onBeaconClick = { onOpenUserProfile(it.userId) }
                        )
                    }

                    // Shake / Fallback Pulse Button
                    item(key = "shake_action") {
                        GradientPillButton(
                            text = if (isShakingActive) "Bump Pulse Active! Shake Nearby..." else "Shake Phone or Tap to Bump",
                            icon = Icons.Filled.Vibration,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bump_shake_button"),
                            onClick = {
                                triggerBumpHaptic(context)
                                viewModel.triggerBumpShake()
                            }
                        )
                    }

                    item(key = "nearby_header") {
                        Text(
                            text = "${nearbyBeacons.size} People Discoverable Nearby",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!myProfile.discoverable) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Sensors,
                                title = "Discovery is paused",
                                subtitle = "Turn on 'Visible' above to discover and Bump with nearby ChatX users."
                            )
                        }
                    } else if (nearbyBeacons.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Radar,
                                title = "Scanning nearby radar...",
                                subtitle = "No other users have discovery enabled right now. Share your QR code or tap Shake to Bump!"
                            )
                        }
                    } else {
                        items(nearbyBeacons, key = { it.userId }) { beacon ->
                            val mutualCount = remember(myProfile.friendIds, beacon.friendIds) {
                                myProfile.friendIds.intersect(beacon.friendIds.toSet()).size
                            }
                            val alreadyFriend = myProfile.friendIds.contains(beacon.userId)
                            NearbyBeaconRow(
                                beacon = beacon,
                                mutualFriendsCount = mutualCount,
                                alreadyFriend = alreadyFriend,
                                onOpenProfile = { onOpenUserProfile(beacon.userId) },
                                onConnect = {
                                    viewModel.sendFriendRequestToUser(
                                        PublicProfile(
                                            userId = beacon.userId,
                                            username = beacon.username,
                                            displayName = beacon.displayName,
                                            avatarData = beacon.avatarData
                                        ),
                                        method = if (beacon.shakingNow) ConnectionMethod.SHAKE else ConnectionMethod.NEARBY
                                    )
                                }
                            )
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 115.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        val payload = "chatx://bump/${myProfile.userId}/@${myProfile.username}"
                        Card(
                            shape = RoundedCornerShape(26.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ChatXBumpOrbGradient, RoundedCornerShape(26.dp))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Your Bump QR Card", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("@${myProfile.username}", color = ElectricCyan, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(14.dp))
                                QrCodeCard(payload = payload, size = 190.dp)
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Bump with me on ChatX! My handle is @${myProfile.username} ($payload)")
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Bump Code"))
                                    }
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Bump Link")
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Connect via @username or Bump Code", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = bumpCodeInput,
                                    onValueChange = { bumpCodeInput = it },
                                    label = { Text("Enter @username or chatx://bump/...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bump_code_input"),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GradientPillButton(
                                        text = "Add Friend",
                                        enabled = bumpCodeInput.isNotBlank(),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("connect_by_code_button"),
                                        onClick = {
                                            viewModel.sendFriendRequestByBumpCode(bumpCodeInput, ConnectionMethod.QR)
                                            bumpCodeInput = ""
                                        }
                                    )
                                    OutlinedButton(
                                        onClick = { showQrCamera = true },
                                        modifier = Modifier.height(50.dp),
                                        shape = RoundedCornerShape(25.dp)
                                    ) {
                                        Icon(Icons.Filled.CameraAlt, contentDescription = "Open QR Camera")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 115.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (incomingPending.isEmpty() && sentPending.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.PersonAdd,
                                title = "No pending friend requests",
                                subtitle = "Shake phones with someone nearby or scan a Bump QR code to connect."
                            )
                        }
                    }
                    if (incomingPending.isNotEmpty()) {
                        item {
                            Text("Incoming Requests (${incomingPending.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        items(incomingPending, key = { it.id }) { req ->
                            FriendRequestCard(
                                request = req,
                                isIncoming = true,
                                onAccept = { viewModel.respondToFriendRequest(req, true) },
                                onDecline = { viewModel.respondToFriendRequest(req, false) },
                                onOpenProfile = { onOpenUserProfile(req.fromId) }
                            )
                        }
                    }
                    if (sentPending.isNotEmpty()) {
                        item {
                            Text("Sent Requests (${sentPending.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        items(sentPending, key = { it.id }) { req ->
                            FriendRequestCard(
                                request = req,
                                isIncoming = false,
                                onAccept = {},
                                onDecline = {},
                                onOpenProfile = { onOpenUserProfile(req.toId) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQrCamera) {
        CameraCaptureDialog(
            onCapturedDataUri = {
                showQrCamera = false
                viewModel.emitMessage("Snapshot captured! Enter @username or Bump code below to connect.")
            },
            onDismiss = { showQrCamera = false }
        )
    }
}

@Composable
private fun CosmicBumpRadar(
    myProfile: PublicProfile,
    nearbyBeacons: List<BumpBeacon>,
    isShakingActive: Boolean,
    onBeaconClick: (BumpBeacon) -> Unit
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulse"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        if (isShakingActive) NeonMagenta.copy(alpha = 0.35f) else NeonViolet.copy(alpha = 0.25f),
                        Color(0xFF0C071A)
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val maxRadius = minOf(wPx, hPx) * 0.44f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val r = minOf(size.width, size.height) * 0.44f
            listOf(0.45f, 0.72f, 1.0f).forEach { factor ->
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            ElectricCyan.copy(alpha = 0.45f * pulse),
                            NeonMagenta.copy(alpha = 0.45f * pulse),
                            ElectricCyan.copy(alpha = 0.45f * pulse)
                        ),
                        center = center
                    ),
                    radius = r * factor,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
            }
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, ElectricCyan.copy(alpha = 0.32f), Color.Transparent),
                    center = center
                ),
                startAngle = sweepAngle,
                sweepAngle = 55f,
                useCenter = true,
                topLeft = Offset(center.x - r, center.y - r),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NeonRingAvatar(
                avatarData = myProfile.avatarData,
                displayName = myProfile.displayName,
                size = 76.dp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "@${myProfile.username}",
                style = MaterialTheme.typography.labelLarge,
                color = PureWhite,
                fontWeight = FontWeight.Bold
            )
        }

        nearbyBeacons.forEachIndexed { idx, beacon ->
            val angleRad = (idx * (2.0 * PI / nearbyBeacons.size.coerceAtLeast(1))) - (PI / 3.0)
            val orbitR = maxRadius * 0.78f
            val dx = (cos(angleRad) * orbitR).roundToInt()
            val dy = (sin(angleRad) * orbitR).roundToInt()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset { IntOffset(dx, dy) }
                    .clickable { onBeaconClick(beacon) }
            ) {
                NeonRingAvatar(
                    avatarData = beacon.avatarData,
                    displayName = beacon.displayName,
                    size = 48.dp,
                    showOnlineDot = true,
                    online = beacon.shakingNow
                )
                Text(
                    text = beacon.displayName.substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NearbyBeaconRow(
    beacon: BumpBeacon,
    mutualFriendsCount: Int,
    alreadyFriend: Boolean,
    onOpenProfile: () -> Unit,
    onConnect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenProfile),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeonRingAvatar(
                avatarData = beacon.avatarData,
                displayName = beacon.displayName,
                size = 50.dp,
                showOnlineDot = true,
                online = beacon.shakingNow
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(beacon.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@${beacon.username} • ${beacon.venueLabel}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                if (mutualFriendsCount > 0 || beacon.shakingNow) {
                    Text(
                        text = buildString {
                            if (beacon.shakingNow) append("Shaking right now! ")
                            if (mutualFriendsCount > 0) append("$mutualFriendsCount mutual friends")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (beacon.shakingNow) NeonMagenta else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (alreadyFriend) {
                Surface(shape = RoundedCornerShape(14.dp), color = OnlineEmerald.copy(alpha = 0.18f)) {
                    Text("Friends", color = OnlineEmerald, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NeonViolet,
                    modifier = Modifier.clickable(onClick = onConnect)
                ) {
                    Text(
                        text = if (beacon.shakingNow) "Bump!" else "Connect",
                        color = PureWhite,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendRequestCard(
    request: FriendRequest,
    isIncoming: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val name = if (isIncoming) request.fromName else request.toName
    val uname = if (isIncoming) request.fromUsername else request.toUsername
    val avatar = if (isIncoming) request.fromAvatar else request.toAvatar

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenProfile),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeonRingAvatar(avatarData = avatar, displayName = name, size = 48.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text("@$uname • via ${request.method}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
            }
            if (isIncoming) {
                IconButton(
                    onClick = onAccept,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(OnlineEmerald.copy(alpha = 0.2f))
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Accept", tint = OnlineEmerald)
                }
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = onDecline,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Decline", tint = MaterialTheme.colorScheme.error)
                }
            } else {
                Text("Pending", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun fetchCoarseLocation(context: android.content.Context, onResult: (Double?, Double?) -> Unit) {
    try {
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.lastLocation
            .addOnSuccessListener { loc -> onResult(loc?.latitude, loc?.longitude) }
            .addOnFailureListener { onResult(null, null) }
    } catch (_: Exception) {
        onResult(null, null)
    }
}
