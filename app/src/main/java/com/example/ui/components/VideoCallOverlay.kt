package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.call.CallPhase
import com.example.core.call.CallTransport
import com.example.core.call.CallUiState
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.Locale

@Composable
fun VideoCallOverlay(
    state: CallUiState,
    eglBaseProvider: () -> EglBase,
    localTrack: VideoTrack?,
    remoteTrack: VideoTrack?,
    onAcceptVideo: () -> Unit,
    onAcceptAudio: () -> Unit,
    onDecline: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
) {
    var isMinimized by remember(state.phase == CallPhase.IDLE) { mutableStateOf(false) }

    AnimatedVisibility(
        visible = state.phase != CallPhase.IDLE,
        enter = fadeIn(tween(240)) + slideInVertically(initialOffsetY = { it / 8 }),
        exit = fadeOut(tween(200)) + slideOutVertically(targetOffsetY = { it / 8 }),
    ) {
        if (state.phase == CallPhase.INCOMING_RINGING) {
            IncomingCallBanner(
                state = state,
                onAcceptVideo = onAcceptVideo,
                onAcceptAudio = onAcceptAudio,
                onDecline = onDecline,
            )
        } else if (isMinimized) {
            ActiveCallPipCard(
                state = state,
                eglBaseProvider = eglBaseProvider,
                remoteTrack = remoteTrack,
                onExpand = { isMinimized = false },
                onToggleMute = onToggleMute,
                onHangUp = onHangUp,
            )
        } else {
            BackHandler(onBack = { isMinimized = true })
            ActiveCallFullScreen(
                state = state,
                eglBaseProvider = eglBaseProvider,
                localTrack = localTrack,
                remoteTrack = remoteTrack,
                onMinimize = { isMinimized = true },
                onHangUp = onHangUp,
                onToggleMute = onToggleMute,
                onToggleCamera = onToggleCamera,
                onSwitchCamera = onSwitchCamera,
                onToggleSpeaker = onToggleSpeaker,
            )
        }
    }
}

@Composable
private fun IncomingCallBanner(
    state: CallUiState,
    onAcceptVideo: () -> Unit,
    onAcceptAudio: () -> Unit,
    onDecline: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("incoming_call_card"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.peerAlias.ifBlank { "Nearby Peer" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${if (state.isVideo) "Incoming video call" else "Incoming voice call"} · ${
                                if (state.transport == CallTransport.LAN_MESH) "Wi-Fi" else "Online"
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onDecline,
                        modifier = Modifier.weight(1f).testTag("call_decline_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Decline", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onAcceptAudio,
                        modifier = Modifier.weight(1f).testTag("call_accept_audio_button"),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Audio", maxLines = 1)
                    }
                    Button(
                        onClick = onAcceptVideo,
                        modifier = Modifier.weight(1f).testTag("call_accept_video_button"),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Video", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveCallFullScreen(
    state: CallUiState,
    eglBaseProvider: () -> EglBase,
    localTrack: VideoTrack?,
    remoteTrack: VideoTrack?,
    onMinimize: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val eglContext = remember { eglBaseProvider().eglBaseContext }
    val durationText = remember(state.durationSec) {
        String.format(Locale.US, "%02d:%02d", state.durationSec / 60, state.durationSec % 60)
    }
    var cameraFlipCount by remember { mutableStateOf(0) }
    var isFrontMirrored by remember { mutableStateOf(true) }
    val pipFlipAngle by animateFloatAsState(
        targetValue = cameraFlipCount * 180f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "pipCameraFlip",
    )
    val pipFlipScale by animateFloatAsState(
        targetValue = if (pipFlipAngle % 180f in 30f..150f) 0.9f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pipFlipScale",
    )
    val switchIconRotation by animateFloatAsState(
        targetValue = cameraFlipCount * 180f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "switchIconSpin",
    )
    val pulseTransition = rememberInfiniteTransition(label = "callPulse")
    val ring1 by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing), RepeatMode.Restart),
        label = "ring1",
    )
    val ring2 by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1900, delayMillis = 650, easing = LinearEasing), RepeatMode.Restart),
        label = "ring2",
    )
    val statusDotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "statusDot",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF12100C))
            .testTag("active_call_overlay"),
    ) {
        // Remote full-screen video (or animated pulsing avatar placeholder)
        if (remoteTrack != null) {
            WebRtcVideoView(
                track = remoteTrack,
                eglContext = eglContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                    // Expanding pulsing radar rings while ringing or on audio call
                    listOf(ring1, ring2).forEach { progress ->
                        Box(
                            modifier = Modifier
                                .size((96f + progress * 72f).dp)
                                .graphicsLayer {
                                    alpha = (1f - progress) * 0.45f
                                }
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
                Text(
                    text = state.peerAlias.ifBlank { "Peer" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFFEDE7DC),
                )
                Text(
                    text = state.statusText.ifBlank { "Connecting…" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Top call header pill with Minimize-to-PiP button
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 16.dp, top = 16.dp, end = 140.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xB8181511),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            ) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier.testTag("call_minimize_pip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloseFullscreen,
                        contentDescription = "Minimize call to picture-in-picture",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        text = state.peerAlias.ifBlank { "Peer" },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFFEDE7DC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    (if (state.phase == CallPhase.CONNECTED) Color(0xFF66BB6A)
                                    else MaterialTheme.colorScheme.primary).copy(
                                        alpha = if (state.phase == CallPhase.CONNECTED) 1f else statusDotAlpha,
                                    ),
                                ),
                        )
                        Text(
                            text = "${if (state.phase == CallPhase.CONNECTED) durationText else state.statusText} · ${
                                if (state.transport == CallTransport.LAN_MESH) "Offline Wi-Fi" else "Online Relay"
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Local corner PiP preview with 3D camera flip rotation animation
        AnimatedVisibility(
            visible = localTrack != null && state.isVideo && !state.isCameraOff,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 16.dp, end = 16.dp),
        ) {
            if (localTrack != null) {
                Box(
                    modifier = Modifier
                        .size(width = 108.dp, height = 148.dp)
                        .graphicsLayer {
                            rotationY = pipFlipAngle
                            cameraDistance = 12f * density
                            scaleX = pipFlipScale
                            scaleY = pipFlipScale
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                        .background(Color(0xFF1C1914)),
                ) {
                    WebRtcVideoView(
                        track = localTrack,
                        eglContext = eglContext,
                        mirror = isFrontMirrored,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Bottom control bar with >=48.dp touch targets
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xEB181511),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallControlCircle(
                    icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (state.isMuted) "Unmute microphone" else "Mute microphone",
                    active = state.isMuted,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleMute()
                    },
                    tag = "call_mute_button",
                )
                if (state.isVideo) {
                    CallControlCircle(
                        icon = if (state.isCameraOff) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                        contentDescription = if (state.isCameraOff) "Turn camera on" else "Turn camera off",
                        active = state.isCameraOff,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleCamera()
                        },
                        tag = "call_camera_button",
                    )
                    CallControlCircle(
                        icon = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch camera",
                        active = false,
                        iconRotationDeg = switchIconRotation,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            cameraFlipCount++
                            isFrontMirrored = !isFrontMirrored
                            onSwitchCamera()
                        },
                        tag = "call_switch_camera_button",
                    )
                }
                CallControlCircle(
                    icon = if (state.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = if (state.isSpeakerOn) "Switch to earpiece" else "Turn speaker on",
                    active = state.isSpeakerOn,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSpeaker()
                    },
                    tag = "call_speaker_button",
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onHangUp()
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .testTag("call_hangup_button"),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFFD93025),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "End call",
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    iconRotationDeg: Float = 0f,
    onClick: () -> Unit,
    tag: String,
) {
    val activeScale by animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "callCtlScale",
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .scale(activeScale)
            .clip(CircleShape)
            .testTag(tag),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) MaterialTheme.colorScheme.primary else Color(0xFF2D271E),
            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else Color(0xFFEDE7DC),
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { rotationZ = iconRotationDeg },
        )
    }
}

@Composable
private fun ActiveCallPipCard(
    state: CallUiState,
    eglBaseProvider: () -> EglBase,
    remoteTrack: VideoTrack?,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onHangUp: () -> Unit,
) {
    val eglContext = remember { eglBaseProvider().eglBaseContext }
    val durationText = remember(state.durationSec) {
        String.format(Locale.US, "%02d:%02d", state.durationSec / 60, state.durationSec % 60)
    }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val maxLeftPx = with(density) { (-(maxWidth - 160.dp)).coerceAtMost(0.dp).toPx() }
        val maxDownPx = with(density) { (maxHeight - 280.dp).coerceAtLeast(0.dp).toPx() }
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 68.dp, end = 12.dp)
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .size(width = 144.dp, height = 188.dp)
                .pointerInput(maxLeftPx, maxDownPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(maxLeftPx, 0f)
                        offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxDownPx)
                    }
                }
                .clickable(onClick = onExpand)
                .testTag("active_call_pip_card"),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xEE181511),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            shadowElevation = 10.dp,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (remoteTrack != null) {
                    WebRtcVideoView(
                        track = remoteTrack,
                        eglContext = eglContext,
                        mirror = false,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = state.peerAlias.ifBlank { "Peer" },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFEDE7DC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.phase == CallPhase.CONNECTED) durationText else "Connecting…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                // Top-right expand icon hint
                IconButton(
                    onClick = onExpand,
                    modifier = Modifier.align(Alignment.TopEnd).testTag("call_pip_expand_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Expand call",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                // Compact bottom mute + end buttons
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xA614110D))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.testTag("call_pip_mute_button"),
                    ) {
                        Icon(
                            imageVector = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (state.isMuted) "Unmute" else "Mute",
                            tint = if (state.isMuted) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onHangUp,
                        modifier = Modifier.testTag("call_pip_hangup_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End call",
                            tint = Color(0xFFFF6B6B),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebRtcVideoView(
    track: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier,
) {
    val viewRef = remember { arrayOfNulls<SurfaceViewRenderer>(1) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                runCatching {
                    init(eglContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setMirror(mirror)
                    setEnableHardwareScaler(true)
                    if (isOverlay) setZOrderMediaOverlay(true)
                    track.addSink(this)
                }
                viewRef[0] = this
            }
        },
        update = { view ->
            runCatching { view.setMirror(mirror) }
        },
    )
    DisposableEffect(track) {
        onDispose {
            viewRef[0]?.let { v ->
                runCatching { v.clearImage() }
                runCatching { track.removeSink(v) }
                runCatching { v.release() }
            }
            viewRef[0] = null
        }
    }
}
