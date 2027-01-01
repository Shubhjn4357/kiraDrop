package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.core.model.PeerDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Animated Mesh Signal Radar showing the local device at center,
 * rotating radar sweep beam, concentric range rings, glowing peer blips
 * scaled by latency, and tap-to-DM directly from any blip.
 */
@Composable
fun MeshTopologyMap(
    selfAlias: String,
    peers: List<PeerDevice>,
    pendingQueueCount: Int,
    bleNearbyCount: Int,
    modifier: Modifier = Modifier,
    onPeerTap: (PeerDevice) -> Unit = {},
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val surfaceRing = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    val bgNode = MaterialTheme.colorScheme.surfaceContainerHighest

    val animateRadar = peers.isNotEmpty()
    val sweepAngle: Float
    val pulse: Float
    if (animateRadar) {
        val infinite = rememberInfiniteTransition(label = "meshRadar")
        sweepAngle = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
            label = "sweep",
        ).value
        pulse = infinite.animateFloat(
            initialValue = 0.65f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "pulse",
        ).value
    } else {
        sweepAngle = 0f
        pulse = 0.85f
    }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val visiblePeers = remember(peers) { peers.take(8) }

    val avgLatency = peers.map { it.latencyMs }.filter { it > 0 }.let {
        if (it.isEmpty()) null else it.average().toInt()
    }
    val e2eReadyCount = peers.count { it.meshPublicKey.isNotBlank() }

    fun nodePositions(width: Float, height: Float): List<Pair<PeerDevice, Offset>> {
        val cx = width / 2f
        val cy = height / 2f
        val maxR = (minOf(width, height) * 0.40f).coerceAtLeast(36f)
        return visiblePeers.mapIndexed { idx, peer ->
            val angle = (2.0 * PI * idx / visiblePeers.size.coerceAtLeast(1)) - (PI / 2.0)
            val distFactor = when {
                peer.latencyMs in 1..25 -> 0.58f
                peer.latencyMs in 26..80 -> 0.78f
                else -> 0.94f
            }
            val r = maxR * distFactor
            peer to Offset(cx + (r * cos(angle)).toFloat(), cy + (r * sin(angle)).toFloat())
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Signal Radar",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = buildString {
                        append("${peers.size} online")
                        if (avgLatency != null) append(" · ${avgLatency}ms")
                        if (bleNearbyCount > 0) append(" · $bleNearbyCount BLE")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = primary,
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(visiblePeers, canvasSize) {
                        detectTapGestures { tap ->
                            if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                            val nodes = nodePositions(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                            val hit = nodes.firstOrNull { (_, pos) ->
                                hypot(tap.x - pos.x, tap.y - pos.y) <= 28.dp.toPx()
                            }
                            hit?.let { (peer, _) -> onPeerTap(peer) }
                        }
                    },
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val center = Offset(cx, cy)
                val maxR = (minOf(size.width, size.height) * 0.40f).coerceAtLeast(36f)

                // Concentric range rings
                listOf(0.45f, 0.72f, 1.0f).forEachIndexed { idx, frac ->
                    drawCircle(
                        color = surfaceRing,
                        radius = maxR * frac,
                        center = center,
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = if (idx < 2) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null,
                        ),
                    )
                }

                // Rotating radar sweep wedge
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1f to primary.copy(alpha = 0.28f),
                        center = center,
                    ),
                    startAngle = sweepAngle - 50f,
                    sweepAngle = 50f,
                    useCenter = true,
                    topLeft = Offset(cx - maxR, cy - maxR),
                    size = androidx.compose.ui.geometry.Size(maxR * 2f, maxR * 2f),
                )

                val rad = Math.toRadians(sweepAngle.toDouble())
                drawLine(
                    color = primary.copy(alpha = 0.5f),
                    start = center,
                    end = Offset(cx + (maxR * cos(rad)).toFloat(), cy + (maxR * sin(rad)).toFloat()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                val nodes = nodePositions(size.width, size.height)
                nodes.forEach { (peer, nodeOffset) ->
                    val isE2e = peer.meshPublicKey.isNotBlank()
                    drawLine(
                        color = if (isE2e) primary.copy(alpha = 0.55f) else muted,
                        start = center,
                        end = nodeOffset,
                        strokeWidth = if (isE2e) 1.8.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (peer.latencyMs > 0) null else PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
                    )
                    drawCircle(
                        color = (if (isE2e) primary else secondary).copy(alpha = 0.25f * pulse),
                        radius = 15.dp.toPx(),
                        center = nodeOffset,
                    )
                    drawCircle(
                        color = bgNode,
                        radius = 11.dp.toPx(),
                        center = nodeOffset,
                    )
                    drawCircle(
                        color = if (isE2e) primary else secondary,
                        radius = 6.dp.toPx(),
                        center = nodeOffset,
                    )
                }

                // Center local node
                drawCircle(
                    color = primary.copy(alpha = 0.20f * pulse),
                    radius = 20.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = primary,
                    radius = 10.dp.toPx(),
                    center = center,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (peers.isNotEmpty()) "You: $selfAlias · Tap a blip to DM" else "You: $selfAlias",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "$e2eReadyCount E2E · $pendingQueueCount queued",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (pendingQueueCount > 0) secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
