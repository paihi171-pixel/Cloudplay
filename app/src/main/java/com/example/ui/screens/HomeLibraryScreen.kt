package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.QueueScheduler
import com.example.data.model.GameCatalog
import com.example.data.model.GameCatalogItem
import com.example.data.model.MembershipTier
import com.example.data.model.ServerStatus
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ProCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SignalRed
import com.example.ui.theme.UltraAmber
import com.example.ui.viewmodel.CloudPlayDashboardData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLibraryScreen(
    data: CloudPlayDashboardData,
    isLaunchingPlay: Boolean,
    onPressPlay: (GameCatalogItem) -> Unit,
    onSelectTier: (MembershipTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTier = data.userProfile.tierEnum()
    val allowedTiers = QueueScheduler.allowedServerTiersFor(activeTier, data.tierConfigs)
    val eligibleOnlineServers = data.servers.filter {
        it.statusEnum() == ServerStatus.ONLINE && it.tierEnum() in allowedTiers
    }
    val freeSlots = eligibleOnlineServers.sumOf { it.availableSlots.toInt() }
    val totalSlots = eligibleOnlineServers.sumOf { it.maxCapacity.toInt() }
    val waitingCount = data.activeQueueTickets.count {
        !QueueScheduler.isTicketExpired(it, data.nowMillis)
    }

    var showTierSheet by remember { mutableStateOf(false) }

    val tierAccent = when (activeTier) {
        MembershipTier.ULTRA -> UltraAmber
        MembershipTier.PRO -> ProCyan
        MembershipTier.FREE -> PulseEmerald
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Active Membership & Live Cluster Availability Bar
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "GAMERTAG: ${data.userProfile.gamerTag.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = activeTier.badgeTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = tierAccent
                                )
                            }

                            Surface(
                                color = tierAccent.copy(alpha = 0.14f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, tierAccent.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showTierSheet = true }
                                    .testTag("switch_tier_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WorkspacePremium,
                                        contentDescription = "Change membership",
                                        tint = tierAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Switch Plan",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tierAccent
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatusPill(
                                icon = Icons.Rounded.Dns,
                                label = if (totalSlots == 0) {
                                    "0 Eligible Nodes"
                                } else {
                                    "$freeSlots / $totalSlots Slots Open"
                                },
                                tint = if (freeSlots > 0) PulseEmerald else SignalRed,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                icon = Icons.Rounded.CloudQueue,
                                label = "$waitingCount in Queue",
                                tint = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Hero Cluster Card
            item {
                val featured = GameCatalog.games.first()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_cloud_rig_1797177277353),
                        contentDescription = "CloudPlay GPU Cluster",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.92f),
                                        ObsidianBg.copy(alpha = 0.55f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            color = PulseEmerald.copy(alpha = 0.18f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (freeSlots > 0) "INSTANT LAUNCH AVAILABLE" else "ALL ELIGIBLE GPUS BUSY — QUEUE READY",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = featured.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "${activeTier.streamQuality} • Up to ${QueueScheduler.maxSessionMinutesFor(activeTier, data.tierConfigs)}m session",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { onPressPlay(featured) },
                                enabled = !isLaunchingPlay,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("play_button_featured"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PulseEmerald,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (isLaunchingPlay) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = if (freeSlots > 0) "PLAY NOW" else "JOIN QUEUE",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "CLOUD LIBRARY",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(GameCatalog.games, key = { it.id }) { game ->
                GameLibraryCard(
                    game = game,
                    freeSlots = freeSlots,
                    isLaunching = isLaunchingPlay,
                    onPlayClick = { onPressPlay(game) }
                )
            }
        }
    }

    if (showTierSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTierSheet = false },
            sheetState = sheetState,
            containerColor = ObsidianSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Choose CloudPlay Priority Tier",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Your membership tier determines real-time queue priority weight, GPU node access, and session duration.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                MembershipTier.entries.forEach { tier ->
                    val cfg = data.tierConfigs[tier]
                    val weight = cfg?.priorityWeight ?: tier.defaultWeight
                    val minutes = cfg?.maxSessionMinutes ?: tier.defaultSessionMinutes
                    val isSelected = tier == activeTier
                    val color = when (tier) {
                        MembershipTier.ULTRA -> UltraAmber
                        MembershipTier.PRO -> ProCyan
                        MembershipTier.FREE -> PulseEmerald
                    }

                    Surface(
                        color = if (isSelected) color.copy(alpha = 0.14f) else ObsidianSurfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) color else ObsidianOutline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                onSelectTier(tier)
                                showTierSheet = false
                            }
                            .testTag("select_tier_${tier.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = tier.badgeTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = color
                                    )
                                    Surface(
                                        color = color.copy(alpha = 0.16f),
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${weight}x PRIORITY",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = color,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${tier.streamQuality} • ${minutes}m max session",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Servers: ${tier.allowedServerTiers.joinToString(", ") { it.label }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Active tier",
                                    tint = color
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StatusPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ObsidianSurfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun GameLibraryCard(
    game: GameCatalogItem,
    freeSlots: Int,
    isLaunching: Boolean,
    onPlayClick: () -> Unit,
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = game.coverRes),
                contentDescription = game.title,
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = game.genre,
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
                Text(
                    text = game.recommendedGpu,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onPlayClick,
                enabled = !isLaunching,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("play_button_${game.id}"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (freeSlots > 0) PulseEmerald else ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = if (freeSlots > 0) Icons.Rounded.PlayArrow else Icons.Rounded.Bolt,
                    contentDescription = "Play ${game.title}",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = "PLAY",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
