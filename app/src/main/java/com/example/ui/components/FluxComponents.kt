package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.core.files.FileUtils
import com.example.core.model.formatBytes
import com.example.core.security.TlsIdentityManager
import com.example.ui.viewmodel.PreviewTarget
import java.security.MessageDigest

/**
 * Signature kiraDrop rotating emblem: a glowing faceted crystal-drop surrounded by
 * counter-rotating orbital signal arcs, luminous tip nodes, and a gentle radar pulse wave.
 */
@Composable
fun FluxDropEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    animate: Boolean = true,
) {
    val infinite = rememberInfiniteTransition(label = "kiradrop_emblem")
    val outerRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "outer_orbit",
    )
    val innerRotation by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "inner_orbit",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drop_pulse",
    )
    val wave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "signal_wave",
    )

    val actualOuter = if (animate) outerRotation else 18f
    val actualInner = if (animate) innerRotation else -22f
    val actualPulse = if (animate) pulse else 1f
    val actualWave = if (animate) wave else 0.45f
    val glowHighlight = MaterialTheme.colorScheme.onPrimaryContainer.takeIf { it != Color.Unspecified } ?: color
    val coreShadow = color.copy(alpha = 0.72f)

    Canvas(modifier = modifier.size(size)) {
        val diameter = minOf(this.size.width, this.size.height)
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        // Subtle ambient aura behind the crystal drop
        drawCircle(
            color = color.copy(alpha = 0.08f),
            radius = diameter * 0.46f,
            center = center,
        )

        // Expanding radar pulse wave
        val waveRadius = diameter * (0.20f + 0.28f * actualWave)
        val waveAlpha = (1f - actualWave) * 0.34f
        drawCircle(
            color = color.copy(alpha = waveAlpha),
            radius = waveRadius,
            center = center,
            style = Stroke(width = diameter * 0.014f),
        )

        // Outer counter-sweeping orbital arcs + luminous signal tip nodes (clockwise)
        val outerRadius = diameter * 0.43f
        val outerStroke = diameter * 0.044f
        val outerTopLeft = Offset(center.x - outerRadius, center.y - outerRadius)
        val outerArcSize = Size(outerRadius * 2f, outerRadius * 2f)

        rotate(degrees = actualOuter, pivot = center) {
            listOf(0f, 180f).forEach { baseAngle ->
                drawArc(
                    color = color,
                    startAngle = baseAngle + 18f,
                    sweepAngle = 112f,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = outerArcSize,
                    style = Stroke(width = outerStroke, cap = StrokeCap.Round),
                )
                // Glowing node at leading tip of each arc
                val tipRad = Math.toRadians((baseAngle + 130f).toDouble())
                val tip = Offset(
                    x = center.x + (outerRadius * kotlin.math.cos(tipRad)).toFloat(),
                    y = center.y + (outerRadius * kotlin.math.sin(tipRad)).toFloat(),
                )
                drawCircle(color = color.copy(alpha = 0.28f), radius = diameter * 0.068f, center = tip)
                drawCircle(color = glowHighlight, radius = diameter * 0.036f, center = tip)
            }
        }

        // Inner orbital dashed halo (counter-clockwise parallax)
        val innerRadius = diameter * 0.32f
        val innerStroke = diameter * 0.024f
        val innerTopLeft = Offset(center.x - innerRadius, center.y - innerRadius)
        val innerArcSize = Size(innerRadius * 2f, innerRadius * 2f)

        rotate(degrees = actualInner, pivot = center) {
            for (i in 0 until 3) {
                drawArc(
                    color = color.copy(alpha = 0.48f),
                    startAngle = i * 120f + 16f,
                    sweepAngle = 62f,
                    useCenter = false,
                    topLeft = innerTopLeft,
                    size = innerArcSize,
                    style = Stroke(width = innerStroke, cap = StrokeCap.Round),
                )
            }
        }

        // Central faceted kiraDrop crystal teardrop with gentle breathing pulse
        val dropScale = diameter * 0.24f * actualPulse
        val topY = center.y - dropScale * 1.18f
        val bottomY = center.y + dropScale * 0.96f
        val sideX = dropScale * 0.88f
        val midY = center.y + dropScale * 0.14f

        val dropPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(center.x, topY)
            cubicTo(
                center.x + sideX * 0.36f, topY + dropScale * 0.56f,
                center.x + sideX * 1.12f, midY - dropScale * 0.24f,
                center.x + sideX * 0.86f, midY + dropScale * 0.32f,
            )
            quadraticTo(center.x + sideX * 0.58f, bottomY, center.x, bottomY)
            quadraticTo(center.x - sideX * 0.58f, bottomY, center.x - sideX * 0.86f, midY + dropScale * 0.32f)
            cubicTo(
                center.x - sideX * 1.12f, midY - dropScale * 0.24f,
                center.x - sideX * 0.36f, topY + dropScale * 0.56f,
                center.x, topY,
            )
            close()
        }
        drawPath(path = dropPath, color = color)

        // Subtle left-facet highlight giving a polished kira crystal sheen
        val facetPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(center.x, topY + dropScale * 0.20f)
            lineTo(center.x + dropScale * 0.04f, bottomY - dropScale * 0.22f)
            quadraticTo(center.x - sideX * 0.42f, bottomY - dropScale * 0.24f, center.x - sideX * 0.52f, midY + dropScale * 0.12f)
            close()
        }
        drawPath(path = facetPath, color = coreShadow.copy(alpha = 0.28f))

        // Crisp spark glint near the crown of the drop
        drawCircle(
            color = glowHighlight.copy(alpha = 0.85f),
            radius = diameter * 0.022f,
            center = Offset(center.x - dropScale * 0.22f, center.y + dropScale * 0.02f),
        )
    }
}

/**
 * Wide rounded pill toggle embedded inside a tonal control capsule — exact match to reference Settings UI.
 */
@Composable
fun ReferenceCapsuleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
        animationSpec = tween(180),
        label = "switch_track",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "switch_thumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "switch_offset",
    )
    val outerShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .width(116.dp)
            .height(48.dp)
            .clip(outerShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .let { if (testTag != null) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(30.dp)
                .clip(CircleShape)
                .background(trackColor)
                .border(
                    width = if (checked) 0.dp else 1.5.dp,
                    color = if (checked) Color.Transparent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(if (checked) 24.dp else 16.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

/**
 * Subtle placeholder card shown in Send screen while scanning for nearby devices — exact match to reference screenshot.
 */
@Composable
fun SkeletonPeerCard(
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "skeleton")
    val alpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_alpha",
    )
    val barAlpha = if (animate) alpha else 0.7f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhoneAndroid,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = barAlpha * 0.65f),
                modifier = Modifier.size(34.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = barAlpha * 0.55f)),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = barAlpha)),
                    )
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = barAlpha)),
                    )
                }
            }
        }
    }
}

fun fileCategoryIcon(mimeType: String, fileName: String = ""): ImageVector {
    val lower = mimeType.lowercase()
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        lower.startsWith("image/") -> Icons.Outlined.Image
        lower.startsWith("video/") -> Icons.Outlined.Videocam
        lower.startsWith("audio/") -> Icons.Outlined.AudioFile
        lower.contains("pdf") || lower.startsWith("text/") -> Icons.Outlined.Description
        lower.contains("zip") || ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Outlined.FolderZip
        else -> Icons.Outlined.InsertDriveFile
    }
}

@Composable
fun PairingMatrixCode(
    payload: String,
    modifier: Modifier = Modifier,
) {
    val hashBytes = remember(payload) {
        MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
    }
    val gridSize = 19
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
        ) {
            val cell = size.width / gridSize
            fun isFinder(x: Int, y: Int): Boolean =
                (x in 0..5 && y in 0..5) ||
                    (x in (gridSize - 6) until gridSize && y in 0..5) ||
                    (x in 0..5 && y in (gridSize - 6) until gridSize)

            for (y in 0 until gridSize) {
                for (x in 0 until gridSize) {
                    val dark = if (isFinder(x, y)) {
                        val lx = if (x > 6) x - (gridSize - 6) else x
                        val ly = if (y > 6) y - (gridSize - 6) else y
                        lx == 0 || lx == 5 || ly == 0 || ly == 5 || (lx in 2..3 && ly in 2..3)
                    } else {
                        val idx = y * gridSize + x
                        val byteVal = hashBytes[idx % hashBytes.size].toInt() and 0xFF
                        ((byteVal shr (idx % 8)) and 1) == 1
                    }
                    if (dark) {
                        drawRect(
                            color = Color(0xFF1C1914),
                            topLeft = Offset(x * cell, y * cell),
                            size = Size(cell * 0.92f, cell * 0.92f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FilePreviewDialog(
    target: PreviewTarget,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp)),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${target.mimeType} · ${formatBytes(target.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("preview_close_button")) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                }
                Spacer(Modifier.height(14.dp))
                when {
                    target.mimeType.startsWith("image/") && target.uriString != null -> {
                        AsyncImage(
                            model = target.uriString,
                            contentDescription = target.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    !target.textContent.isNullOrBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 300.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(14.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(target.textContent, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                fileCategoryIcon(target.mimeType, target.title),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Ready to open or share", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!target.sha256.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            "SHA-256: ${TlsIdentityManager.formatFingerprintGrouped(target.sha256)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (target.uriString != null) {
                        OutlinedButton(
                            onClick = { FileUtils.openWithOtherApp(context, target.uriString, target.mimeType) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open")
                        }
                    }
                    Button(
                        onClick = {
                            if (target.uriString != null) FileUtils.shareToOtherApps(context, target.uriString, target.mimeType, target.title)
                            else if (!target.textContent.isNullOrBlank()) FileUtils.shareTextToOtherApps(context, target.textContent, target.title)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        }
    }
}
