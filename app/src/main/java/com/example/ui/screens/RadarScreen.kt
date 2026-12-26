package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableFloatStateOf
import com.example.R
import com.example.core.model.PeerDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RadarScreen(
    peers: List<PeerDevice>,
    bleNearbyCount: Int,
    queuedCount: Int,
    onBack: () -> Unit,
    onRescan: () -> Unit,
    onSendToPeer: (PeerDevice) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    var selectedPeer by remember(peers) { mutableStateOf(peers.firstOrNull()) }
    var refreshSpinTarget by remember { mutableFloatStateOf(0f) }
    val refreshSpin by animateFloatAsState(
        targetValue = refreshSpinTarget,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "radar_refresh_spin",
    )
    val transition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    val wavePulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "radar_wave",
    )
    val blipPulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "blip_pulse",
    )

    val ringColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val accentColor = MaterialTheme.colorScheme.primary
    val peerColor = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("radar_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text("Device Radar", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp))
                }
                IconButton(
                    onClick = {
                        refreshSpinTarget += 360f
                        onRescan()
                    },
                    modifier = Modifier.testTag("radar_rescan_button"),
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Rescan devices",
                        modifier = Modifier.graphicsLayer { rotationZ = refreshSpin },
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("device_radar_canvas"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val maxR = minOf(size.width, size.height) / 2f - 18f

                            listOf(0.28f, 0.56f, 0.82f, 1f).forEach { factor ->
                                drawCircle(
                                    color = ringColor,
                                    radius = maxR * factor,
                                    center = center,
                                    style = Stroke(width = 2f),
                                )
                            }

                            // Expanding discovery pulse ring
                            drawCircle(
                                color = accentColor.copy(alpha = (1f - wavePulse) * 0.36f),
                                radius = maxR * (0.08f + wavePulse * 0.92f),
                                center = center,
                                style = Stroke(width = 3.5f),
                            )

                            // Translucent sweeping radar wedge
                            drawArc(
                                color = accentColor.copy(alpha = 0.14f),
                                startAngle = sweepAngle - 46f,
                                sweepAngle = 46f,
                                useCenter = true,
                                topLeft = Offset(center.x - maxR, center.y - maxR),
                                size = androidx.compose.ui.geometry.Size(maxR * 2f, maxR * 2f),
                            )

                            // Sweep leading beam
                            val rad = sweepAngle * PI / 180.0
                            val end = Offset(
                                center.x + (cos(rad) * maxR).toFloat(),
                                center.y + (sin(rad) * maxR).toFloat(),
                            )
                            drawLine(
                                brush = Brush.linearGradient(listOf(accentColor.copy(alpha = 0.08f), accentColor.copy(alpha = 0.8f)), center, end),
                                start = center,
                                end = end,
                                strokeWidth = 5f,
                            )

                            // Self node with soft glow
                            drawCircle(color = accentColor.copy(alpha = 0.24f), radius = 26f + blipPulse * 8f, center = center)
                            drawCircle(color = accentColor, radius = 14f, center = center)
                            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 5f, center = center)

                            // Peer nodes grouped by latency ring with pulsing halo
                            peers.forEachIndexed { idx, peer ->
                                val ringFactor = when {
                                    peer.latencyMs in 1..25 -> 0.30f
                                    peer.latencyMs in 26..80 -> 0.58f
                                    else -> 0.82f
                                }
                                val angleDeg = (peer.fingerprint.ifBlank { peer.ip }.hashCode().let { if (it < 0) -it else it } + idx * 73) % 360
                                val pRad = angleDeg * PI / 180.0
                                val pt = Offset(
                                    center.x + (cos(pRad) * maxR * ringFactor).toFloat(),
                                    center.y + (sin(pRad) * maxR * ringFactor).toFloat(),
                                )
                                val isSel = selectedPeer?.id == peer.id
                                drawCircle(
                                    color = (if (isSel) accentColor else peerColor).copy(alpha = 0.25f * blipPulse),
                                    radius = if (isSel) 34f else 22f,
                                    center = pt,
                                )
                                drawCircle(
                                    color = if (isSel) accentColor else peerColor,
                                    radius = if (isSel) 20f else 13f,
                                    center = pt,
                                )
                            }
                        }
                    }
                    Text(
                        text = "${peers.size} LAN peer(s) · $bleNearbyCount BLE beacon(s) · Inner ring < 25 ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (peers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No nearby devices detected yet. Tap refresh to scan your Wi-Fi network.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                peers.forEach { peer ->
                    val isSel = selectedPeer?.id == peer.id
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedPeer = peer },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.alias, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${peer.ip}:${peer.port}" + if (peer.latencyMs > 0) " · ${peer.latencyMs}ms" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (queuedCount > 0) {
                                Button(
                                    onClick = { onSendToPeer(peer) },
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("radar_send_button"),
                                ) {
                                    Text("Send ($queuedCount)")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
