package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.model.ActiveTransfer
import com.example.core.model.TransferStatus
import com.example.core.model.formatBytes
import com.example.core.model.formatSpeed
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class ReceiveDrawerPhase {
    ACTIVE,
    COMPLETE,
    FAILED,
}

/**
 * Global bottom drawer that animates incoming file transfer progress (sloshing LiquidTransferOrb,
 * live speed sparkline, progress bar) and morphs smoothly into a celebratory checkmark burst
 * when receiving completes.
 */
@Composable
fun ReceiveProgressDrawer(
    sessionTransfers: List<ActiveTransfer>,
    speedHistory: Map<String, List<Long>>,
    onTogglePause: (String) -> Unit,
    onCancel: (String) -> Unit,
    onOpenFile: (ActiveTransfer) -> Unit,
    onOpenHistory: () -> Unit,
    onMinimize: () -> Unit,
    onDone: () -> Unit,
) {
    if (sessionTransfers.isEmpty()) return

    val activeList = sessionTransfers.filter {
        it.status == TransferStatus.IN_PROGRESS ||
            it.status == TransferStatus.PAUSED ||
            it.status == TransferStatus.PENDING_APPROVAL
    }
    val completedList = sessionTransfers.filter { it.status == TransferStatus.COMPLETED }
    val failedList = sessionTransfers.filter { it.status == TransferStatus.FAILED }

    val phase = when {
        activeList.isNotEmpty() -> ReceiveDrawerPhase.ACTIVE
        completedList.isNotEmpty() -> ReceiveDrawerPhase.COMPLETE
        else -> ReceiveDrawerPhase.FAILED
    }

    val totalBytes = sessionTransfers.sumOf { it.totalBytes }.coerceAtLeast(1L)
    val doneBytes = sessionTransfers.sumOf {
        when (it.status) {
            TransferStatus.COMPLETED -> maxOf(it.transferredBytes, it.totalBytes)
            else -> it.transferredBytes
        }
    }.coerceAtMost(totalBytes)
    val aggregateProgress = (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    val primary = activeList.firstOrNull() ?: completedList.lastOrNull() ?: sessionTransfers.last()
    val isPaused = activeList.isNotEmpty() && activeList.all { it.status == TransferStatus.PAUSED }
    val verifiedAll = completedList.isNotEmpty() && completedList.all { !it.sha256.isNullOrBlank() }

    KiraBottomDrawer(
        onDismissRequest = {
            if (phase == ReceiveDrawerPhase.ACTIVE) onMinimize() else onDone()
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = null,
        text = {
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.94f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                    )) togetherWith (fadeOut(tween(150)) + scaleOut(targetScale = 0.96f))
                },
                label = "receive_drawer_phase",
            ) { currentPhase ->
                when (currentPhase) {
                    ReceiveDrawerPhase.ACTIVE -> {
                        val smoothBar by animateFloatAsState(
                            targetValue = aggregateProgress,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            label = "receive_drawer_bar",
                        )
                        val speed = primary.speedBytesPerSec
                        val samples = speedHistory[primary.id].orEmpty()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receive_progress_drawer"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Centered sloshing liquid orb
                            Box(
                                modifier = Modifier.padding(top = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidTransferOrb(
                                    progress = aggregateProgress,
                                    size = 92.dp,
                                    accentColor = if (isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (isPaused) "Receiving paused" else "Receiving file…",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (primary.isEncrypted) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = "TLS encrypted",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }

                                Text(
                                    text = primary.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )

                                AnimatedTickerText(
                                    text = buildString {
                                        append(primary.peerAlias)
                                        append(" · ")
                                        append(formatBytes(doneBytes))
                                        append(" / ")
                                        append(formatBytes(totalBytes))
                                        if (!isPaused && speed > 0L) {
                                            append(" · ")
                                            append(formatSpeed(speed))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            LinearProgressIndicator(
                                progress = { smoothBar },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                            )

                            if (samples.size >= 2) {
                                SpeedSparkline(
                                    samplesBytesPerSec = samples,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (sessionTransfers.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "${completedList.size} of ${sessionTransfers.size} files received",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        sessionTransfers.take(3).forEach { item ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (item.status == TransferStatus.COMPLETED) {
                                                        Icons.Rounded.CheckCircle
                                                    } else {
                                                        Icons.Rounded.InsertDriveFile
                                                    },
                                                    contentDescription = null,
                                                    tint = if (item.status == TransferStatus.COMPLETED) {
                                                        StatusSuccess
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    },
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = item.fileName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = if (item.status == TransferStatus.COMPLETED) "Done"
                                                    else "${(item.progress * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (item.status == TransferStatus.COMPLETED) {
                                                        StatusSuccess
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onTogglePause(primary.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("receive_drawer_pause_button"),
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isPaused) "Resume" else "Pause")
                                }
                                OutlinedButton(
                                    onClick = { activeList.forEach { onCancel(it.id) } },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("receive_drawer_cancel_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cancel")
                                }
                            }

                            TextButton(
                                onClick = onMinimize,
                                modifier = Modifier.testTag("receive_drawer_hide_button"),
                            ) {
                                Text("Continue in background")
                            }
                        }
                    }

                    ReceiveDrawerPhase.COMPLETE -> {
                        val singleCompleted = completedList.singleOrNull()
                        val openable = singleCompleted?.takeIf { !it.localUri.isNullOrBlank() }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receive_complete_drawer"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AnimatedCheckmarkBurst(
                                triggerKey = completedList.joinToString("|") { it.id },
                                size = 96.dp,
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (completedList.size == 1) "File received!"
                                    else "${completedList.size} files received!",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = StatusSuccess,
                                )
                                Text(
                                    text = if (singleCompleted != null) singleCompleted.fileName
                                    else "Saved from ${primary.peerAlias}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "${primary.peerAlias} · ${formatBytes(completedList.sumOf { maxOf(it.transferredBytes, it.totalBytes) })}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (verifiedAll) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = StatusSuccess.copy(alpha = 0.14f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = StatusSuccess,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "SHA-256 verified",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = StatusSuccess,
                                        )
                                    }
                                }
                            }

                            if (completedList.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        completedList.take(3).forEach { file ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = StatusSuccess,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = file.fileName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = formatBytes(maxOf(file.transferredBytes, file.totalBytes)),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (completedList.size > 3) {
                                            Text(
                                                text = "+${completedList.size - 3} more file(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onDone,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("receive_done_button"),
                                ) {
                                    Text("Done")
                                }
                                Button(
                                    onClick = {
                                        if (openable != null) {
                                            onOpenFile(openable)
                                        } else {
                                            onOpenHistory()
                                        }
                                        onDone()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("receive_open_button"),
                                ) {
                                    Icon(
                                        imageVector = if (openable != null) Icons.Rounded.FolderOpen else Icons.Rounded.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (openable != null) "Open" else "History")
                                }
                            }
                        }
                    }

                    ReceiveDrawerPhase.FAILED -> {
                        val failed = failedList.lastOrNull() ?: sessionTransfers.last()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receive_failed_drawer"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(StatusError.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = "Receive failed",
                                    tint = StatusError,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            Text(
                                text = "Receive interrupted",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = StatusError,
                            )
                            Text(
                                text = failed.errorMessage ?: failed.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = onDone,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
    )
}

/**
 * Animated checkmark badge with expanding ripple ring, stroke-drawn tick, and radial sparkle burst.
 */
@Composable
fun AnimatedCheckmarkBurst(
    triggerKey: String,
    size: Dp = 96.dp,
    modifier: Modifier = Modifier,
) {
    val reduced = rememberSystemReducedMotion()
    val circleScale = remember(triggerKey) { Animatable(if (reduced) 1f else 0.45f) }
    val checkDraw = remember(triggerKey) { Animatable(if (reduced) 1f else 0f) }
    val burst = remember(triggerKey) { Animatable(if (reduced) 1f else 0f) }
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val sparks = remember {
        List(12) { i ->
            val angle = (i / 12.0) * PI * 2.0
            val dist = if (i % 2 == 0) 1.0f else 0.72f
            Triple(cos(angle).toFloat() * dist, sin(angle).toFloat() * dist, i % 3)
        }
    }

    LaunchedEffect(triggerKey) {
        if (reduced) return@LaunchedEffect
        circleScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMediumLow),
        )
        checkDraw.animateTo(1f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
        burst.animateTo(1f, tween(durationMillis = 760, easing = FastOutSlowInEasing))
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = minOf(this.size.width, this.size.height) / 2f
            val b = burst.value

            if (!reduced && b > 0f && b < 1f) {
                drawCircle(
                    color = StatusSuccess.copy(alpha = (1f - b) * 0.55f),
                    radius = maxR * (0.58f + 0.40f * b),
                    center = c,
                    style = Stroke(width = (1f - b) * 6f + 1f),
                )
                sparks.forEach { (dx, dy, kind) ->
                    val col = when (kind) {
                        0 -> StatusSuccess
                        1 -> primary
                        else -> tertiary
                    }
                    val reach = maxR * (0.55f + 0.42f * b)
                    drawCircle(
                        color = col.copy(alpha = (1f - b).coerceIn(0f, 1f)),
                        radius = (if (kind == 1) 4.2f else 3.2f) * (1f - b * 0.35f) * density,
                        center = Offset(c.x + dx * reach, c.y + dy * reach),
                    )
                }
            }

            // Filled circle background
            val r = maxR * 0.56f * circleScale.value
            drawCircle(
                color = StatusSuccess.copy(alpha = 0.16f),
                radius = r,
                center = c,
            )
            drawCircle(
                color = StatusSuccess,
                radius = r,
                center = c,
                style = Stroke(width = 3.dp.toPx()),
            )
        }

        // Animated stroke-drawn checkmark
        Canvas(
            modifier = Modifier
                .size(size * 0.36f)
                .graphicsLayer {
                    scaleX = circleScale.value
                    scaleY = circleScale.value
                },
        ) {
            val t = checkDraw.value
            val p0 = Offset(this.size.width * 0.14f, this.size.height * 0.53f)
            val p1 = Offset(this.size.width * 0.40f, this.size.height * 0.78f)
            val p2 = Offset(this.size.width * 0.88f, this.size.height * 0.24f)

            val path = Path().apply {
                moveTo(p0.x, p0.y)
                if (t <= 0.42f) {
                    val seg = (t / 0.42f).coerceIn(0f, 1f)
                    lineTo(
                        p0.x + (p1.x - p0.x) * seg,
                        p0.y + (p1.y - p0.y) * seg,
                    )
                } else {
                    lineTo(p1.x, p1.y)
                    val seg = ((t - 0.42f) / 0.58f).coerceIn(0f, 1f)
                    lineTo(
                        p1.x + (p2.x - p1.x) * seg,
                        p1.y + (p2.y - p1.y) * seg,
                    )
                }
            }
            if (t > 0f) {
                drawPath(
                    path = path,
                    color = StatusSuccess,
                    style = Stroke(
                        width = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}
