package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.QueueScheduler
import com.example.data.model.MembershipTier
import com.example.data.model.QueueProjection
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FreeSlate
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ProCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SignalRed
import com.example.ui.theme.UltraAmber

@Composable
fun LiveQueueScreen(
    projection: QueueProjection,
    isNetworkConnected: Boolean,
    isRecoveringConnection: Boolean,
    onCancelQueue: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tier = projection.ticket.tierEnum()
    val tierAccent = when (tier) {
        MembershipTier.ULTRA -> UltraAmber
        MembershipTier.PRO -> ProCyan
        MembershipTier.FREE -> PulseEmerald
    }

    val infiniteTransition = rememberInfiniteTransition(label = "queue_radar")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val waveOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        tierAccent.copy(alpha = 0.14f),
                        ObsidianBg
                    ),
                    radius = 900f
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Connection loss / recovery banner
            AnimatedVisibility(visible = !isNetworkConnected || isRecoveringConnection) {
                Surface(
                    color = if (!isNetworkConnected) SignalRed.copy(alpha = 0.16f) else PulseEmerald.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (!isNetworkConnected) SignalRed.copy(alpha = 0.5f) else PulseEmerald.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = if (!isNetworkConnected) SignalRed else PulseEmerald
                        )
                        Column {
                            Text(
                                text = if (!isNetworkConnected) {
                                    "Connection Interrupted — Position Protected"
                                } else {
                                    "Reconnected — Queue Position Recovered"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (!isNetworkConnected) SignalRed else PulseEmerald
                            )
                            Text(
                                text = if (!isNetworkConnected) {
                                    "Grace period active (${projection.ticket.gracePeriodSeconds}s). Reconnecting automatically..."
                                } else {
                                    "Heartbeat verified with cloud scheduler."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Tier + Game Header
            Surface(
                color = tierAccent.copy(alpha = 0.12f),
                shape = CircleShape,
                border = BorderStroke(1.dp, tierAccent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = tierAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "CONNECTING TO ${tier.badgeTitle}",
                        style = MaterialTheme.typography.labelLarge,
                        color = tierAccent
                    )
                }
            }

            Text(
                text = projection.ticket.gameTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (projection.isNextInLine) {
                    "You're Next! Allocating GPU Blade..."
                } else {
                    stringResource(R.string.finding_gaming_server)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (projection.isNextInLine) PulseEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Animated Orbital GPU Queue Radar + Position Display
            Box(
                modifier = Modifier.size(210.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 10.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    val arcSize = Size(diameter, diameter)

                    // Outer track
                    drawArc(
                        color = ObsidianOutline.copy(alpha = 0.45f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )

                    // Inner pulse halo
                    drawCircle(
                        color = tierAccent.copy(alpha = 0.08f * pulseProgress),
                        radius = (diameter / 2f) * (0.72f + 0.14f * pulseProgress)
                    )

                    // Animated sweep arc
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color.Transparent, tierAccent, ElectricCyan)
                        ),
                        startAngle = sweepAngle,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "YOUR POSITION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "#${projection.position}",
                        style = MaterialTheme.typography.displayLarge,
                        color = tierAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("queue_position_text")
                    )
                    if (projection.isNextInLine) {
                        Surface(
                            color = PulseEmerald.copy(alpha = 0.2f),
                            shape = CircleShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = PulseEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "NEXT UP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PulseEmerald
                                )
                            }
                        }
                    }
                }
            }

            // Metrics Row: Players Ahead & Estimated Wait Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QueueMetricTile(
                    label = "PLAYERS AHEAD",
                    value = "${projection.playersAhead}",
                    sublabel = "of ${projection.totalActiveWaiting} queued",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                QueueMetricTile(
                    label = "ESTIMATED WAIT",
                    value = QueueScheduler.formatWaitDuration(projection.estimatedWaitSeconds),
                    sublabel = if (projection.estimatedWaitSeconds < 0L) "No eligible node online" else "Live server pace",
                    accent = tierAccent,
                    modifier = Modifier.weight(1f)
                )
            }

            // Animated Queue Progress Bar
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = tierAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Priority Scheduling Active",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${projection.ticket.priorityWeight}x WEIGHT",
                            style = MaterialTheme.typography.labelMedium,
                            color = tierAccent
                        )
                    }

                    // Smooth wave progress track
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    ) {
                        drawRect(color = ObsidianSurfaceContainer)
                        val barWidth = size.width * 0.42f
                        val startX = (size.width + barWidth) * waveOffset - barWidth
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, tierAccent, ElectricCyan, Color.Transparent)
                            ),
                            topLeft = Offset(startX, 0f),
                            size = Size(barWidth, size.height)
                        )
                    }

                    Text(
                        text = if (projection.isNextInLine) {
                            "Auto-connect armed. As soon as a GPU slot frees up, your stream starts automatically."
                        } else {
                            "Your gaming server is being prepared. You'll receive an alert when you're next."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Real-time Server Availability Status Card
            Surface(
                color = ObsidianSurfaceContainer,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ObsidianOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricCyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Server status",
                            tint = ElectricCyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SERVER AVAILABILITY STATUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val used = (projection.eligibleTotalSlots - projection.eligibleFreeSlots).coerceAtLeast(0)
                        Text(
                            text = if (projection.eligibleOnlineNodes == 0) {
                                "0 Eligible GPU Nodes Online"
                            } else {
                                "$used / ${projection.eligibleTotalSlots} GPU Slots Busy • ${projection.eligibleOnlineNodes} Nodes Online"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Eligible tiers: ${tier.allowedServerTiers.joinToString(" / ") { it.label }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FreeSlate
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = { onCancelQueue(projection.ticket.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("cancel_queue_button"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SignalRed.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalRed)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.cancel_queue),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun QueueMetricTile(
    label: String,
    value: String,
    sublabel: String,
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.displaySmall,
                color = accent
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
