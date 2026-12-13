package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.firebase.QueueScheduler
import com.example.data.model.CloudServer
import com.example.data.model.MembershipTier
import com.example.data.model.ServerStatus
import com.example.data.model.ServerTier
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

@Composable
fun ClusterStatusScreen(
    data: CloudPlayDashboardData,
    modifier: Modifier = Modifier,
) {
    val sortedQueue = QueueScheduler.sortActiveWaitingTickets(
        tickets = data.activeQueueTickets,
        nowMillis = data.nowMillis,
        agingBoostPerMinute = data.systemConfig.agingBoostPerMinute
    )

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                    Text(
                        text = "GPU Server Infrastructure",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            if (data.servers.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No GPU servers provisioned yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "An administrator can add or initialize GPU nodes from the Admin tab.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(data.servers, key = { it.id }) { server ->
                    ServerNodeReadonlyCard(server = server)
                }
            }

            item {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = UltraAmber
                    )
                    Text(
                        text = "Priority Tiers & Fair Scheduling",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            items(MembershipTier.entries, key = { it.name }) { tier ->
                val cfg = data.tierConfigs[tier]
                val weight = cfg?.priorityWeight ?: tier.defaultWeight
                val maxMin = cfg?.maxSessionMinutes ?: tier.defaultSessionMinutes
                val accent = when (tier) {
                    MembershipTier.ULTRA -> UltraAmber
                    MembershipTier.PRO -> ProCyan
                    MembershipTier.FREE -> PulseEmerald
                }
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tier.badgeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = accent
                            )
                            Text(
                                text = "${tier.streamQuality} • Max ${maxMin}m • Nodes: ${tier.allowedServerTiers.joinToString("/") { it.label }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = accent.copy(alpha = 0.16f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${weight}x",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = PulseEmerald
                    )
                    Text(
                        text = "Live Priority Queue (${sortedQueue.size})",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            if (sortedQueue.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Queue is currently empty — pressing PLAY connects immediately when slots are online.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(sortedQueue, key = { _, t -> t.id }) { idx, ticket ->
                    val isMe = ticket.userId == data.userProfile.userId
                    val tier = ticket.tierEnum()
                    val accent = when (tier) {
                        MembershipTier.ULTRA -> UltraAmber
                        MembershipTier.PRO -> ProCyan
                        MembershipTier.FREE -> PulseEmerald
                    }
                    val waitedSec = ((data.nowMillis - (ticket.createdAt?.toDate()?.time ?: data.nowMillis)).coerceAtLeast(0L)) / 1000L

                    Surface(
                        color = if (isMe) accent.copy(alpha = 0.14f) else ObsidianSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (isMe) accent else ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                style = MaterialTheme.typography.titleLarge,
                                color = accent
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isMe) "${ticket.gamerTag} (You)" else ticket.gamerTag,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${ticket.gameTitle} • Waited ${QueueScheduler.formatWaitDuration(waitedSec)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = accent.copy(alpha = 0.18f),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = tier.displayName.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerNodeReadonlyCard(server: CloudServer) {
    val status = server.statusEnum()
    val statusColor = when (status) {
        ServerStatus.ONLINE -> PulseEmerald
        ServerStatus.MAINTENANCE -> UltraAmber
        ServerStatus.OFFLINE -> SignalRed
    }
    val tierColor = when (server.tierEnum()) {
        ServerTier.ULTRA -> UltraAmber
        ServerTier.PRO -> ProCyan
        ServerTier.STANDARD -> PulseEmerald
    }
    val utilization = if (server.maxCapacity > 0L) {
        (server.activeSessionsCount.toFloat() / server.maxCapacity.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${server.region} • ${server.gpuModel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = tierColor.copy(alpha = 0.15f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = server.tierEnum().label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = tierColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.15f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = status.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { utilization },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape),
                color = if (server.availableSlots > 0) PulseEmerald else SignalRed,
                trackColor = ObsidianSurfaceContainer
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${server.activeSessionsCount} / ${server.maxCapacity} Slots Active",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${server.availableSlots} Free",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (server.availableSlots > 0) PulseEmerald else SignalRed
                )
            }
        }
    }
}
