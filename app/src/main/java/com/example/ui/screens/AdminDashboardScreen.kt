package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.firebase.QueueScheduler
import com.example.data.model.CloudServer
import com.example.data.model.GamingSession
import com.example.data.model.MembershipTier
import com.example.data.model.QueueTicket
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
import com.example.ui.viewmodel.AdminDashboardSnapshot

@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    userEmail: String?,
    snapshot: AdminDashboardSnapshot?,
    onSeedCluster: () -> Unit,
    onAddServer: (String, String, String, ServerTier, Long) -> Unit,
    onUpdateServer: (CloudServer, Long, ServerStatus) -> Unit,
    onDeleteServer: (CloudServer) -> Unit,
    onTerminateSession: (GamingSession) -> Unit,
    onEvictTicket: (String) -> Unit,
    onUpdateTier: (MembershipTier, Long, Long) -> Unit,
    onUpdateSystemConfig: (Long, Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!isAdmin || snapshot == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, ObsidianOutline),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = UltraAmber,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Administrator Access Required",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Signed in as ${userEmail ?: "Player"}. Only verified cluster administrators can adjust GPU server capacity, priority weights, or evict sessions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    var showAddServerDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = PulseEmerald
                        )
                        Text(
                            text = "Operations Command Center",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                    Button(
                        onClick = { showAddServerDialog = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("admin_add_server_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PulseEmerald,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Add Server", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Telemetry Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiCard(
                            label = "WAITING PLAYERS",
                            value = "${snapshot.waitingQueue.size}",
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        AdminKpiCard(
                            label = "ACTIVE SESSIONS",
                            value = "${snapshot.activeSessions.size}",
                            accent = PulseEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiCard(
                            label = "GPU CAPACITY",
                            value = "${snapshot.usedSlots} / ${snapshot.totalSlots}",
                            accent = UltraAmber,
                            modifier = Modifier.weight(1f)
                        )
                        AdminKpiCard(
                            label = "AVG WAIT TIME",
                            value = QueueScheduler.formatWaitDuration(snapshot.averageWaitSeconds),
                            accent = ProCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (snapshot.allServers.isEmpty()) {
                item {
                    OutlinedButton(
                        onClick = onSeedCluster,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Initialize Default GPU Cluster & Priority Policies")
                    }
                }
            }

            // Section: GPU Servers
            item {
                Text(
                    text = "GPU SERVERS (${snapshot.allServers.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(snapshot.allServers, key = { it.id }) { server ->
                AdminServerCard(
                    server = server,
                    onUpdate = { cap, status -> onUpdateServer(server, cap, status) },
                    onDelete = { onDeleteServer(server) }
                )
            }

            // Section: Active Sessions
            item {
                Text(
                    text = "ACTIVE GAMING SESSIONS (${snapshot.activeSessions.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (snapshot.activeSessions.isEmpty()) {
                item {
                    EmptyAdminPanel("No active gaming streams right now.")
                }
            } else {
                items(snapshot.activeSessions, key = { it.id }) { session ->
                    AdminSessionCard(
                        session = session,
                        nowMillis = snapshot.nowMillis,
                        onTerminate = { onTerminateSession(session) }
                    )
                }
            }

            // Section: Live Waiting Queue
            item {
                Text(
                    text = "LIVE WAITING QUEUE (${snapshot.waitingQueue.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (snapshot.waitingQueue.isEmpty()) {
                item {
                    EmptyAdminPanel("No players waiting in queue.")
                }
            } else {
                items(snapshot.waitingQueue, key = { it.id }) { ticket ->
                    AdminQueueTicketCard(
                        ticket = ticket,
                        nowMillis = snapshot.nowMillis,
                        onEvict = { onEvictTicket(ticket.id) }
                    )
                }
            }

            // Section: Priority Levels & Grace Period Tuning
            item {
                Text(
                    text = "PRIORITY LEVELS & GRACE PERIOD",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                AdminPolicyPanel(
                    snapshot = snapshot,
                    onUpdateTier = onUpdateTier,
                    onUpdateSystemConfig = onUpdateSystemConfig
                )
            }
        }
    }

    if (showAddServerDialog) {
        AddServerDialog(
            onDismiss = { showAddServerDialog = false },
            onConfirm = { name, region, gpu, tier, cap ->
                onAddServer(name, region, gpu, tier, cap)
                showAddServerDialog = false
            }
        )
    }
}

@Composable
private fun AdminKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent
            )
        }
    }
}

@Composable
private fun AdminServerCard(
    server: CloudServer,
    onUpdate: (Long, ServerStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val currentStatus = server.statusEnum()
    val statusColor = when (currentStatus) {
        ServerStatus.ONLINE -> PulseEmerald
        ServerStatus.MAINTENANCE -> UltraAmber
        ServerStatus.OFFLINE -> SignalRed
    }
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(server.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${server.region} • ${server.gpuModel} • ${server.tierEnum().label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove server",
                        tint = SignalRed
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Capacity:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            if (server.maxCapacity > 1L) {
                                onUpdate(server.maxCapacity - 1L, currentStatus)
                            }
                        },
                        enabled = server.maxCapacity > 1L
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease capacity")
                    }
                    Text(
                        text = "${server.activeSessionsCount}/${server.maxCapacity}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    IconButton(
                        onClick = {
                            if (server.maxCapacity < 64L) {
                                onUpdate(server.maxCapacity + 1L, currentStatus)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase capacity")
                    }
                }

                // Cycle ONLINE -> MAINTENANCE -> OFFLINE
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            val next = when (currentStatus) {
                                ServerStatus.ONLINE -> ServerStatus.MAINTENANCE
                                ServerStatus.MAINTENANCE -> ServerStatus.OFFLINE
                                ServerStatus.OFFLINE -> ServerStatus.ONLINE
                            }
                            onUpdate(server.maxCapacity, next)
                        }
                ) {
                    Text(
                        text = currentStatus.label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminSessionCard(
    session: GamingSession,
    nowMillis: Long,
    onTerminate: () -> Unit,
) {
    val elapsedSec = ((nowMillis - (session.createdAt?.toDate()?.time ?: nowMillis)).coerceAtLeast(0L)) / 1000L
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${session.gamerTag} • ${session.gameTitle}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${session.serverName} • ${session.tierEnum().displayName} • ${QueueScheduler.formatWaitDuration(elapsedSec)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onTerminate,
                border = BorderStroke(1.dp, SignalRed.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalRed),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Terminate")
            }
        }
    }
}

@Composable
private fun AdminQueueTicketCard(
    ticket: QueueTicket,
    nowMillis: Long,
    onEvict: () -> Unit,
) {
    val waitedSec = ((nowMillis - (ticket.createdAt?.toDate()?.time ?: nowMillis)).coerceAtLeast(0L)) / 1000L
    val hbAgeSec = ((nowMillis - (ticket.lastHeartbeatAt?.toDate()?.time ?: nowMillis)).coerceAtLeast(0L)) / 1000L
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${ticket.gamerTag} (${ticket.tierEnum().displayName} • ${ticket.priorityWeight}x)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${ticket.gameTitle} • Waited ${QueueScheduler.formatWaitDuration(waitedSec)} • Ping ${hbAgeSec}s ago",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onEvict) {
                Text("Evict", color = SignalRed)
            }
        }
    }
}

@Composable
private fun AdminPolicyPanel(
    snapshot: AdminDashboardSnapshot,
    onUpdateTier: (MembershipTier, Long, Long) -> Unit,
    onUpdateSystemConfig: (Long, Long) -> Unit,
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MembershipTier.entries.forEach { tier ->
                val cfg = snapshot.tierConfigs[tier]
                val currentWeight = cfg?.priorityWeight ?: tier.defaultWeight
                val currentMinutes = cfg?.maxSessionMinutes ?: tier.defaultSessionMinutes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(tier.badgeTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Priority ${currentWeight}x • ${currentMinutes}m limit",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (currentWeight > 10L) onUpdateTier(tier, currentWeight - 10L, currentMinutes)
                            },
                            enabled = currentWeight > 10L
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease priority")
                        }
                        Text("${currentWeight}x", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        IconButton(
                            onClick = {
                                if (currentWeight < 500L) onUpdateTier(tier, currentWeight + 10L, currentMinutes)
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase priority")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Disconnect Grace Period", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Auto-evict offline users after ${snapshot.systemConfig.gracePeriodSeconds}s",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val next = (snapshot.systemConfig.gracePeriodSeconds - 15L).coerceAtLeast(15L)
                            onUpdateSystemConfig(next, snapshot.systemConfig.agingBoostPerMinute)
                        },
                        enabled = snapshot.systemConfig.gracePeriodSeconds > 15L
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease grace period")
                    }
                    Text(
                        text = "${snapshot.systemConfig.gracePeriodSeconds}s",
                        style = MaterialTheme.typography.labelLarge,
                        color = PulseEmerald
                    )
                    IconButton(
                        onClick = {
                            val next = (snapshot.systemConfig.gracePeriodSeconds + 15L).coerceAtMost(600L)
                            onUpdateSystemConfig(next, snapshot.systemConfig.agingBoostPerMinute)
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase grace period")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAdminPanel(message: String) {
    Surface(
        color = ObsidianSurfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun AddServerDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, ServerTier, Long) -> Unit,
) {
    var name by remember { mutableStateOf("US-EAST-RTX4090-04") }
    var region by remember { mutableStateOf("US-East") }
    var gpuModel by remember { mutableStateOf("NVIDIA RTX 4090") }
    var selectedTier by remember { mutableStateOf(ServerTier.ULTRA) }
    var capacity by remember { mutableLongStateOf(2L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Provision New GPU Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Node Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("Region") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gpuModel,
                    onValueChange = { gpuModel = it },
                    label = { Text("GPU Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServerTier.entries.forEach { tier ->
                        FilterChip(
                            selected = selectedTier == tier,
                            onClick = { selectedTier = tier },
                            label = { Text(tier.label) }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Slot Capacity: $capacity")
                    Row {
                        IconButton(onClick = { if (capacity > 1L) capacity-- }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                        }
                        IconButton(onClick = { if (capacity < 32L) capacity++ }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && region.isNotBlank() && gpuModel.isNotBlank()) {
                        onConfirm(name, region, gpuModel, selectedTier, capacity)
                    }
                }
            ) {
                Text("Add Node")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
