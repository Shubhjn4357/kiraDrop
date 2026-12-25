package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.model.PeerDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive visual Mesh Topology Map showing the local device at center,
 * connected peers on the LAN ring (color-coded for E2E key readiness),
 * dashed edges for BLE/queued links, and real measured RTT latency stats.
 */
@Composable
fun MeshTopologyMap(
    selfAlias: String,
    peers: List<PeerDevice>,
    pendingQueueCount: Int,
    bleNearbyCount: Int,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val surfaceRing = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    val bgNode = MaterialTheme.colorScheme.surfaceContainerHighest

    val avgLatency = peers.map { it.latencyMs }.filter { it > 0 }.let {
        if (it.isEmpty()) null else it.average().toInt()
    }
    val e2eReadyCount = peers.count { it.meshPublicKey.isNotBlank() }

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
                    text = "Mesh Topology",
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
                    .height(148.dp),
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val center = Offset(cx, cy)
                val innerRadius = (minOf(size.width, size.height) * 0.36f).coerceAtLeast(36f)

                // Subtle radar ring
                drawCircle(
                    color = surfaceRing,
                    radius = innerRadius,
                    center = center,
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    ),
                )

                val visiblePeers = peers.take(8)
                visiblePeers.forEachIndexed { idx, peer ->
                    val angle = (2.0 * PI * idx / visiblePeers.size.coerceAtLeast(1)) - (PI / 2.0)
                    val px = cx + (innerRadius * cos(angle)).toFloat()
                    val py = cy + (innerRadius * sin(angle)).toFloat()
                    val nodeOffset = Offset(px, py)
                    val isE2e = peer.meshPublicKey.isNotBlank()

                    drawLine(
                        color = if (isE2e) primary.copy(alpha = 0.72f) else muted,
                        start = center,
                        end = nodeOffset,
                        strokeWidth = if (isE2e) 2.2.dp.toPx() else 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (peer.latencyMs > 0) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    )

                    drawCircle(
                        color = bgNode,
                        radius = 12.dp.toPx(),
                        center = nodeOffset,
                    )
                    drawCircle(
                        color = if (isE2e) primary else secondary,
                        radius = 7.dp.toPx(),
                        center = nodeOffset,
                    )
                }

                // Center local node
                drawCircle(
                    color = primary.copy(alpha = 0.22f),
                    radius = 20.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = primary,
                    radius = 11.dp.toPx(),
                    center = center,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "You: $selfAlias",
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
