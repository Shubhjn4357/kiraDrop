package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import android.provider.Settings
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Detects whether the user has turned off or minimized system animations (reduced motion).
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale <= 0.05f
        }.getOrDefault(false)
    }
}

/**
 * Tactile spring scale-down feedback on touch without consuming click events.
 */
fun Modifier.kiraPressScale(
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
): Modifier = composed {
    val reduced = rememberSystemReducedMotion()
    if (!enabled || reduced) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "kira_press_scale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    isPressed = true
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    isPressed = false
                }
            }
        }
}

/**
 * Gentle staggered slide-up + fade entrance played once when a card or tile mounts.
 */
fun Modifier.kiraStaggeredEntrance(
    index: Int,
    enabled: Boolean = true,
    delayStepMs: Long = 38L,
    offsetYPx: Float = 26f,
): Modifier = composed {
    val reduced = rememberSystemReducedMotion()
    if (!enabled || reduced) return@composed this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val wait = (index.coerceIn(0, 8) * delayStepMs)
        if (wait > 0L) delay(wait)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val p = progress.value
    this.graphicsLayer {
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * offsetYPx
    }
}

/**
 * Reusable live status dot with an expanding soft halo ring when active.
 */
@Composable
fun PulseHaloDot(
    color: Color,
    pulsing: Boolean,
    modifier: Modifier = Modifier,
    dotSize: Dp = 8.dp,
) {
    val infinite = rememberInfiniteTransition(label = "pulse_halo_dot")
    val ring by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_ring",
    )
    Box(
        modifier = modifier.size(dotSize * 2.1f),
        contentAlignment = Alignment.Center,
    ) {
        if (pulsing) {
            Box(
                modifier = Modifier
                    .size(dotSize * (1f + ring * 1.1f))
                    .clip(CircleShape)
                    .background(color.copy(alpha = (1f - ring) * 0.48f)),
            )
        }
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(color),
        )
    }
}

/**
 * Vertical ticker animation for live progress percentages, counters, and speeds.
 */
@Composable
fun AnimatedTickerText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(tween(180)) { it / 3 } + fadeIn(tween(160))) togetherWith
                (slideOutVertically(tween(140)) { -it / 3 } + fadeOut(tween(120)))
        },
        label = "ticker_text",
        modifier = modifier,
    ) { value ->
        Text(text = value, style = style, color = color, maxLines = 1)
    }
}

/**
 * Celebratory checkmark pop with radial amber-gold & emerald sparkle particles
 * displayed when a file transfer finishes cleanly.
 */
@Composable
fun TransferCompleteCelebration(
    fileName: String,
    triggerKey: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Transfer Complete",
) {
    if (triggerKey == 0) return
    val progress = remember(triggerKey) { Animatable(0f) }
    val checkScale = remember(triggerKey) { Animatable(0.4f) }
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val successColor = Color(0xFF4CAF50)

    val sparks = remember(triggerKey) {
        val rng = Random(triggerKey)
        List(18) { idx ->
            val angle = (idx / 18.0) * Math.PI * 2.0 + rng.nextDouble(-0.18, 0.18)
            val dist = rng.nextFloat() * 54f + 42f
            Triple(
                Offset(cos(angle).toFloat() * dist, sin(angle).toFloat() * dist),
                rng.nextFloat() * 3.5f + 2.5f,
                idx % 3,
            )
        }
    }

    LaunchedEffect(triggerKey) {
        checkScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        )
        progress.animateTo(1f, tween(780, easing = FastOutSlowInEasing))
        delay(1700)
        onDismiss()
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val p = progress.value
                    sparks.forEach { (delta, r, kind) ->
                        val col = when (kind) {
                            0 -> primary
                            1 -> successColor
                            else -> tertiary
                        }
                        drawCircle(
                            color = col.copy(alpha = (1f - p).coerceIn(0f, 1f)),
                            radius = r * (1f - p * 0.4f),
                            center = Offset(center.x + delta.x * p, center.y + delta.y * p),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .graphicsLayer {
                            scaleX = checkScale.value
                            scaleY = checkScale.value
                        }
                        .clip(CircleShape)
                        .background(successColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Transfer complete",
                        tint = successColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = successColor,
                )
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Diagonal frosted shimmer sweep played briefly when unlocking Vault or App Lock.
 */
@Composable
fun UnlockShimmerSweep(
    triggerKey: Int,
    modifier: Modifier = Modifier,
) {
    if (triggerKey == 0) return
    val progress = remember(triggerKey) { Animatable(-0.5f) }
    val tint = MaterialTheme.colorScheme.primary

    LaunchedEffect(triggerKey) {
        progress.snapTo(-0.5f)
        progress.animateTo(1.5f, tween(durationMillis = 720, easing = FastOutSlowInEasing))
    }

    if (progress.value < 1.49f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w * progress.value
            val band = w * 0.42f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        tint.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.22f),
                        tint.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    start = Offset(centerX - band, 0f),
                    end = Offset(centerX + band, h * 0.65f),
                ),
            )
        }
    }
}

/**
 * Expandable/collapsible Settings group card with a rotating chevron and smooth spring expansion.
 */
@Composable
fun CollapsibleSettingsGroup(
    title: String,
    initiallyExpanded: Boolean = true,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "settings_chevron",
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ) + fadeOut(tween(120)),
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * Helper to trigger a single damped horizontal shake (e.g. incorrect PIN entry).
 */
suspend fun Animatable<Float, *>.playErrorShake() {
    val deltas = listOf(-18f, 16f, -12f, 10f, -6f, 0f)
    for (target in deltas) {
        animateTo(target, tween(durationMillis = 48, easing = LinearEasing))
    }
}

/**
 * Circular liquid transfer meter with dual sloshing sine waves and glowing rim.
 */
@Composable
fun LiquidTransferOrb(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "liquid_orb_progress",
    )
    val infinite = rememberInfiniteTransition(label = "liquid_orb_wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "liquid_phase",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(trackColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val baseY = h * (1f - smoothProgress)
            val amp = if (smoothProgress in 0.02f..0.98f) h * 0.065f else 0f

            val backPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w + 4f) {
                    val y = baseY + sin((x / w) * Math.PI * 2.0 + phase + 1.4).toFloat() * amp
                    lineTo(x, y)
                    x += 4f
                }
                lineTo(w, h)
                close()
            }
            drawPath(path = backPath, color = accentColor.copy(alpha = 0.38f))

            val frontPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w + 4f) {
                    val y = baseY + sin((x / w) * Math.PI * 2.0 + phase).toFloat() * (amp * 0.85f)
                    lineTo(x, y)
                    x += 4f
                }
                lineTo(w, h)
                close()
            }
            drawPath(path = frontPath, color = accentColor.copy(alpha = 0.78f))

            drawCircle(
                color = accentColor.copy(alpha = 0.45f),
                radius = minOf(w, h) / 2f - 1.5f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
            )
        }
        Text(
            text = "${(smoothProgress * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (smoothProgress > 0.52f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Slow-drifting espresso/amber radial glow canvas that subtly responds to active state.
 */
@Composable
fun AmbientDriftGlow(
    active: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val reduced = rememberSystemReducedMotion()
    if (!enabled || reduced) return
    val infinite = rememberInfiniteTransition(label = "ambient_drift")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambient_drift_t",
    )
    val intensity by animateFloatAsState(
        targetValue = if (active) 0.16f else 0.065f,
        animationSpec = tween(durationMillis = 600),
        label = "ambient_intensity",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val c1 = Offset(w * (0.22f + 0.56f * drift), h * (0.18f + 0.10f * drift))
        val c2 = Offset(w * (0.82f - 0.52f * drift), h * (0.78f - 0.14f * drift))
        val r = size.minDimension * if (active) 0.92f else 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = intensity), Color.Transparent),
                center = c1,
                radius = r,
            ),
            center = c1,
            radius = r,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = intensity * 0.72f), Color.Transparent),
                center = c2,
                radius = r * 0.85f,
            ),
            center = c2,
            radius = r * 0.85f,
        )
    }
}
