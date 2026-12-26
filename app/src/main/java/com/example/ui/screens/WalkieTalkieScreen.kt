package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.core.audio.WalkieLiveUiState
import com.example.ui.components.PulseHaloDot
import java.util.Locale

/**
 * Dedicated full-screen pure Walkie-Talkie radio experience.
 * Giant round Hold-to-Talk button streams live microphone PCM directly over Wi-Fi,
 * and incoming live voice plays immediately with zero play button needed.
 */
@Composable
fun WalkieTalkieScreen(
    state: WalkieLiveUiState,
    channelLabel: String,
    peerCount: Int,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStartTalking: () -> Unit,
    onStopTalking: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleMute: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Ready on next hold */ }

    DisposableEffect(Unit) {
        onStartListening()
        onDispose { onStopListening() }
    }

    BackHandler {
        onStopTalking()
        onBack()
    }

    val targetLiveColor = when {
        state.isTalking -> Color(0xFFE0533C) // Warm transmitting crimson
        state.isReceiving -> Color(0xFF4CAF50) // Live incoming emerald
        else -> MaterialTheme.colorScheme.primary
    }
    val liveColor by animateColorAsState(
        targetValue = targetLiveColor,
        animationSpec = tween(220),
        label = "walkie_live_color",
    )

    val idleBreathTransition = rememberInfiniteTransition(label = "walkie_breath")
    val idleBreath by idleBreathTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1700), RepeatMode.Reverse),
        label = "walkie_idle_breath",
    )

    val ringScale by animateFloatAsState(
        targetValue = when {
            state.isTalking -> 1.18f + (state.audioLevel * 0.36f)
            state.isReceiving -> 1.14f + (state.audioLevel * 0.32f)
            else -> idleBreath
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "walkieRingScale",
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (state.isTalking) 0.92f else 1.0f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
        label = "walkieButtonScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF15120D), Color(0xFF1F1A13), Color(0xFF13100B)),
                ),
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("walkie_talkie_screen"),
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    onStopTalking()
                    onBack()
                },
                modifier = Modifier.testTag("walkie_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Exit walkie-talkie",
                    tint = Color(0xFFEDE7DC),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Walkie-Talkie",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFEDE7DC),
                )
                Text(
                    text = "$channelLabel · $peerCount nearby · Live Wi-Fi",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onToggleSpeaker,
                modifier = Modifier.testTag("walkie_speaker_button"),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (state.isSpeakerOn) Color(0xFF332B1E) else Color.Transparent,
                ),
            ) {
                Icon(
                    imageVector = if (state.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = if (state.isSpeakerOn) "Speaker on" else "Earpiece",
                    tint = if (state.isSpeakerOn) MaterialTheme.colorScheme.primary else Color(0xFFABA294),
                )
            }
        }

        // Center live status + giant round Hold-to-Talk button
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = liveColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, liveColor.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PulseHaloDot(
                        color = liveColor,
                        pulsing = state.isTalking || state.isReceiving,
                        dotSize = 8.dp,
                    )
                    Text(
                        text = when {
                            state.isTalking -> "TRANSMITTING · ${String.format(Locale.US, "%02d:%02d", state.talkDurationSec / 60, state.talkDurationSec % 60)}"
                            state.isReceiving -> "LIVE · ${state.activeSpeakerAlias.uppercase()}"
                            state.isMuted -> "RX MUTED"
                            else -> "STANDBY · LIVE CHANNEL"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = liveColor,
                    )
                }
            }

            // Concentric reactive pulse rings + big round PTT button
            Box(
                modifier = Modifier.size(310.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(236.dp)
                        .scale(ringScale * 1.24f)
                        .clip(CircleShape)
                        .background(liveColor.copy(alpha = if (state.isTalking || state.isReceiving) 0.07f else 0.025f)),
                )
                Box(
                    modifier = Modifier
                        .size(230.dp)
                        .scale(ringScale * 1.12f)
                        .clip(CircleShape)
                        .background(liveColor.copy(alpha = if (state.isTalking || state.isReceiving) 0.12f else 0.05f)),
                )
                Box(
                    modifier = Modifier
                        .size(226.dp)
                        .scale(ringScale)
                        .clip(CircleShape)
                        .background(liveColor.copy(alpha = if (state.isTalking || state.isReceiving) 0.24f else 0.09f)),
                )

                // Giant round HOLD TO TALK button
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .scale(buttonScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    liveColor,
                                    liveColor.copy(alpha = 0.82f),
                                ),
                            ),
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        return@detectTapGestures
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartTalking()
                                    tryAwaitRelease()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onStopTalking()
                                },
                            )
                        }
                        .testTag("walkie_big_ptt_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                state.isTalking -> Icons.Rounded.GraphicEq
                                state.isReceiving -> Icons.Rounded.Radio
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = "Hold to talk live walkie-talkie button",
                            tint = if (state.isTalking || state.isReceiving) Color.White else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(58.dp),
                        )
                        Text(
                            text = when {
                                state.isTalking -> "RELEASE\nTO LISTEN"
                                state.isReceiving -> "LISTENING\nLIVE"
                                else -> "HOLD\nTO TALK"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp,
                            ),
                            color = if (state.isTalking || state.isReceiving) Color.White else MaterialTheme.colorScheme.onPrimary,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }

            // Live 12-bar audio level visualizer with smooth interpolated heights
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(34.dp),
            ) {
                val pattern = listOf(0.35f, 0.55f, 0.78f, 0.92f, 1.0f, 0.85f, 0.85f, 1.0f, 0.92f, 0.78f, 0.55f, 0.35f)
                pattern.forEachIndexed { idx, weight ->
                    val targetHeight = if (state.isTalking || state.isReceiving) {
                        (6f + state.audioLevel * weight * 26f).coerceIn(6f, 32f).dp
                    } else {
                        6.dp
                    }
                    val smoothHeight by animateDpAsState(
                        targetValue = targetHeight,
                        animationSpec = spring(
                            dampingRatio = 0.68f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "walkie_bar_$idx",
                    )
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(smoothHeight)
                            .clip(CircleShape)
                            .background(
                                if (state.isTalking || state.isReceiving) liveColor
                                else Color(0xFF4A3F2B),
                            ),
                    )
                }
            }

            Text(
                text = state.statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFABA294),
                textAlign = TextAlign.Center,
            )
        }

        // Bottom hint & RX Mute button
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Instant voice plays live —\nno play button needed.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFABA294),
            )
            Surface(
                onClick = onToggleMute,
                shape = RoundedCornerShape(16.dp),
                color = if (state.isMuted) MaterialTheme.colorScheme.errorContainer else Color(0xFF2D271E),
                modifier = Modifier.testTag("walkie_rx_mute_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (state.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = if (state.isMuted) "Unmute incoming audio" else "Mute incoming audio",
                        tint = if (state.isMuted) MaterialTheme.colorScheme.onErrorContainer else Color(0xFFEDE7DC),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (state.isMuted) "Unmute" else "Mute RX",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.isMuted) MaterialTheme.colorScheme.onErrorContainer else Color(0xFFEDE7DC),
                    )
                }
            }
        }
    }
}
