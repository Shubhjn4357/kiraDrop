package com.emptysol.kiradrop.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppTab
import com.emptysol.kiradrop.shared.model.IncomingTransferRequest
import com.emptysol.kiradrop.shared.model.QrMatrix
import com.emptysol.kiradrop.shared.model.TransferDirection
import com.emptysol.kiradrop.shared.model.TransferStatus
import com.emptysol.kiradrop.shared.model.formatBytes
import com.emptysol.kiradrop.shared.model.formatSpeed
import com.emptysol.kiradrop.shared.protocol.SmartConnectParser
import com.emptysol.kiradrop.shared.protocol.SmartTargetKind
import com.emptysol.kiradrop.shared.theme.StatusSuccess
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact bespoke kiraDrop orbital crystal teardrop emblem matching the Android app.
 */
@Composable
fun FluxDropEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    isActive: Boolean = true,
    animationsEnabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    val infinite = rememberInfiniteTransition(label = "emblem")
    val orbitDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
        ),
        label = "orbitDeg",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )
    val activeOrbit = if (isActive && animationsEnabled) orbitDeg else 24f
    val activeBreathe = if (isActive && animationsEnabled) breathe else 1f
    val ringAlpha = if (isActive) 0.55f else 0.18f

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.48f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isActive) 0.16f else 0.05f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = r * 1.1f * activeBreathe,
                ),
                radius = r * 1.08f,
                center = Offset(cx, cy),
            )

            drawCircle(
                color = accentColor.copy(alpha = ringAlpha * 0.30f),
                radius = r * 0.88f,
                center = Offset(cx, cy),
                style = Stroke(width = r * 0.028f),
            )

            rotate(degrees = activeOrbit, pivot = Offset(cx, cy)) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.0f),
                            accentColor.copy(alpha = ringAlpha),
                            accentColor.copy(alpha = 0.0f),
                        ),
                        center = Offset(cx, cy),
                    ),
                    startAngle = 0f,
                    sweepAngle = 220f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
                    size = Size(r * 1.44f, r * 1.44f),
                    style = Stroke(width = r * 0.045f, cap = StrokeCap.Round),
                )
            }

            val rad = (activeOrbit * PI / 180.0).toFloat()
            val satX = cx + r * 0.72f * cos(rad)
            val satY = cy + r * 0.72f * sin(rad)
            if (isActive) {
                drawCircle(
                    color = accentColor,
                    radius = r * 0.055f,
                    center = Offset(satX, satY),
                )
            }

            val dropTop = cy - r * 0.44f
            val dropBottom = cy + r * 0.42f
            val dropW = r * 0.34f
            val dropPath = Path().apply {
                moveTo(cx, dropTop)
                cubicTo(
                    cx + dropW * 0.85f, cy - r * 0.04f,
                    cx + dropW, cy + r * 0.36f,
                    cx, dropBottom,
                )
                cubicTo(
                    cx - dropW, cy + r * 0.36f,
                    cx - dropW * 0.85f, cy - r * 0.04f,
                    cx, dropTop,
                )
                close()
            }
            drawPath(
                path = dropPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.96f),
                        containerColor.copy(alpha = 0.92f),
                    ),
                    start = Offset(cx, dropTop),
                    end = Offset(cx, dropBottom),
                ),
            )
            drawPath(
                path = dropPath,
                color = accentColor,
                style = Stroke(width = r * 0.03f, cap = StrokeCap.Round),
            )

            drawLine(
                color = containerColor.copy(alpha = 0.85f),
                start = Offset(cx - dropW * 0.14f, cy + r * 0.04f),
                end = Offset(cx, cy - r * 0.16f),
                strokeWidth = r * 0.036f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun PulseHaloDot(active: Boolean, color: Color, animationsEnabled: Boolean = true) {
    val infinite = rememberInfiniteTransition(label = "halo")
    val scale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "haloScale",
    )
    Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        if (active && animationsEnabled) {
            Box(
                modifier = Modifier
                    .size((7f * scale).dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = (1.9f - scale).coerceIn(0f, 0.35f))),
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
fun QrMatrixCanvas(
    matrix: QrMatrix,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = 2.dp,
    ) {
        Canvas(modifier = Modifier.padding(8.dp).size(204.dp)) {
            val cell = size.width / matrix.size.toFloat()
            val pad = (cell * 0.04f).coerceAtMost(0.25f)
            for (y in 0 until matrix.size) {
                val top = y * cell
                val bottom = (y + 1) * cell + pad
                for (x in 0 until matrix.size) {
                    if (matrix.get(x, y)) {
                        val left = x * cell
                        val right = (x + 1) * cell + pad
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(left, top),
                            size = Size(right - left, bottom - top),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingSpringBottomBar(
    currentTab: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = remember {
        listOf(
            Triple(AppTab.RECEIVE, Icons.Rounded.WifiTethering, "Receive"),
            Triple(AppTab.SEND, Icons.AutoMirrored.Rounded.Send, "Send"),
            Triple(AppTab.MESH, Icons.Rounded.Hub, "Mesh"),
            Triple(AppTab.SETTINGS, Icons.Rounded.Settings, "Settings"),
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { (tab, icon, label) ->
                    val selected = currentTab == tab
                    val pillWidth by animateDpAsState(
                        targetValue = if (selected) 58.dp else 44.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "pillWidth",
                    )
                    val bg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        label = "pillBg",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "pillFg",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                onClick = { onSelect(tab) },
                            )
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(pillWidth)
                                .height(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingTransferCard(
    request: IncomingTransferRequest,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Incoming transfer",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${request.senderAlias} wants to send ${request.files.size} file(s)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${request.senderModel} · ${request.senderIp} · ${formatBytes(request.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val previewNames = request.files.take(3).joinToString(", ") { it.fileName }
            val extra = (request.files.size - 3).coerceAtLeast(0)
            Text(
                text = if (extra > 0) "$previewNames + $extra more" else previewNames,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDecline,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text("Decline")
                }
                Button(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text("Accept")
                }
            }
        }
    }
}

@Composable
fun ActiveTransferCard(
    transfer: ActiveTransfer,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onOpenFolder: (() -> Unit)? = null,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = transfer.progress,
        animationSpec = tween(180),
        label = "xferProgress",
    )
    val isRunning = transfer.status == TransferStatus.IN_PROGRESS || transfer.status == TransferStatus.PAUSED
    val accent = when (transfer.status) {
        TransferStatus.COMPLETED -> StatusSuccess
        TransferStatus.FAILED, TransferStatus.CANCELLED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = when {
                        transfer.status == TransferStatus.COMPLETED -> Icons.Rounded.CheckCircle
                        transfer.direction == TransferDirection.SEND -> Icons.AutoMirrored.Rounded.Send
                        else -> Icons.Rounded.Download
                    },
                    contentDescription = transfer.fileName,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transfer.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when (transfer.status) {
                        TransferStatus.IN_PROGRESS ->
                            "${if (transfer.direction == TransferDirection.SEND) "To" else "From"} ${transfer.peerAlias} · ${formatBytes(transfer.transferredBytes)} / ${formatBytes(transfer.totalBytes)} · ${formatSpeed(transfer.speedBytesPerSec)}"
                        TransferStatus.PAUSED -> "Paused · ${formatBytes(transfer.transferredBytes)} / ${formatBytes(transfer.totalBytes)}"
                        TransferStatus.COMPLETED -> "Completed · ${formatBytes(maxOf(transfer.totalBytes, transfer.transferredBytes))}"
                        TransferStatus.FAILED -> transfer.errorMessage ?: "Transfer failed"
                        TransferStatus.CANCELLED -> "Cancelled"
                        TransferStatus.PENDING_APPROVAL -> "Waiting for approval…"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (transfer.status == TransferStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isRunning) {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            imageVector = if (transfer.status == TransferStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (transfer.status == TransferStatus.PAUSED) "Resume" else "Pause",
                        )
                    }
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel transfer")
                    }
                } else if (transfer.status == TransferStatus.COMPLETED && onOpenFolder != null) {
                    TextButton(onClick = onOpenFolder) {
                        Text("Open")
                    }
                }
            }
            if (isRunning) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}

@Composable
fun SmartConnectDialog(
    initialValue: String = "",
    defaultPort: Int,
    onReadClipboard: () -> String,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit,
) {
    var input by remember { mutableStateOf(initialValue) }
    val parsed = remember(input, defaultPort) { SmartConnectParser.parseSmart(input, defaultPort) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.QrCodeScanner, contentDescription = null) },
        title = { Text("Smart Connect") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste any device IP (192.168.1.45), kiradrop:// pairing link, P2P room code, or #geohash.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("192.168.1.45 or #tdr1y or ROOM") },
                    trailingIcon = {
                        IconButton(onClick = {
                            val clip = onReadClipboard()
                            if (clip.isNotBlank()) input = clip.trim()
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste from clipboard")
                        }
                    },
                )
                AnimatedVisibility(visible = parsed != null, enter = fadeIn(), exit = fadeOut()) {
                    if (parsed != null) {
                        val badgeLabel = when (parsed.kind) {
                            SmartTargetKind.LOCAL_DEVICE -> "LAN Device · ${parsed.protocol}://${parsed.host}:${parsed.port}"
                            SmartTargetKind.P2P_ROOM -> "P2P Room · ${parsed.roomCode}"
                            SmartTargetKind.GEOHASH_CHANNEL -> "Geohash Channel · #${parsed.geohash}"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        onConnect(input.trim())
                        onDismiss()
                    }
                },
                enabled = parsed != null,
                colors = ButtonDefaults.buttonColors(),
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
