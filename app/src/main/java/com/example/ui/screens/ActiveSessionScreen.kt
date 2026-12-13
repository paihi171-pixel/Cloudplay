package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.QueueScheduler
import com.example.data.model.GameCatalog
import com.example.data.model.GamingSession
import com.example.data.model.MembershipTier
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceContainer
import com.example.ui.theme.ProCyan
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SignalRed
import com.example.ui.theme.UltraAmber

@Composable
fun ActiveSessionScreen(
    session: GamingSession,
    nowMillis: Long,
    onEndSession: (GamingSession) -> Unit,
    modifier: Modifier = Modifier,
) {
    val game = remember(session.gameId) { GameCatalog.findById(session.gameId) }
    val tier = session.tierEnum()
    val tierColor = when (tier) {
        MembershipTier.ULTRA -> UltraAmber
        MembershipTier.PRO -> ProCyan
        MembershipTier.FREE -> PulseEmerald
    }

    val startMillis = session.createdAt?.toDate()?.time ?: nowMillis
    val elapsedSeconds = ((nowMillis - startMillis).coerceAtLeast(0L)) / 1000L
    val maxSeconds = (session.maxDurationMinutes * 60L).coerceAtLeast(60L)
    val remainingSeconds = (maxSeconds - elapsedSeconds).coerceAtLeast(0L)
    val sessionProgress = (elapsedSeconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)

    var lastInputLabel by remember { mutableStateOf("Controller Linked • Low-Latency Input Active") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Cloud Stream Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.5.dp, PulseEmerald.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = game.coverRes),
                    contentDescription = game.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.5f),
                                    Color.Transparent,
                                    ObsidianBg.copy(alpha = 0.9f)
                                )
                            )
                        )
                )

                // Top Live HUD Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = PulseEmerald.copy(alpha = 0.22f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(PulseEmerald)
                            )
                            Text(
                                text = "STREAMING LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseEmerald
                            )
                        }
                    }

                    Surface(
                        color = ObsidianBg.copy(alpha = 0.78f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hd,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = tier.streamQuality,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                    }
                }

                // Bottom Game Title Overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = session.gameTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Node: ${session.serverName} • ${tier.badgeTitle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tierColor
                    )
                }
            }

            // Session Timer & Limit Bar
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(20.dp),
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
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = tierColor
                            )
                            Text(
                                text = "Session Elapsed",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "${QueueScheduler.formatWaitDuration(elapsedSeconds)} / ${session.maxDurationMinutes}m",
                            style = MaterialTheme.typography.labelLarge,
                            color = tierColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { sessionProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = tierColor,
                        trackColor = ObsidianSurfaceContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Remaining: ${QueueScheduler.formatWaitDuration(remainingSeconds)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = PulseEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Slot Reserved",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseEmerald
                            )
                        }
                    }
                }
            }

            // Interactive Cloud Touch Controller Overlay
            Surface(
                color = ObsidianSurfaceContainer,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, ObsidianOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = lastInputLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Directional Pad
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("◀", "▲", "▼", "▶").forEach { dir ->
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, ObsidianOutline),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            lastInputLabel = "Input Sent: D-Pad $dir → ${session.serverName}"
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = dir,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // Right ABXY Buttons
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "A" to PulseEmerald,
                                "B" to SignalRed,
                                "X" to ElectricCyan,
                                "Y" to UltraAmber
                            ).forEach { (btn, color) ->
                                Surface(
                                    color = color.copy(alpha = 0.16f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            lastInputLabel = "Input Sent: Button $btn → ${session.serverName}"
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = btn,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onEndSession(session) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("end_session_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalRed,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.end_session),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
