package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
    AnimatedVisibility(
        visible = state.phase != CallPhase.IDLE,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        if (state.phase == CallPhase.INCOMING_RINGING) {
            IncomingCallBanner(
                state = state,
                onAcceptVideo = onAcceptVideo,
                onAcceptAudio = onAcceptAudio,
                onDecline = onDecline,
            )
        } else {
            ActiveCallFullScreen(
                state = state,
                eglBaseProvider = eglBaseProvider,
                localTrack = localTrack,
                remoteTrack = remoteTrack,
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
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
) {
    val eglContext = remember { eglBaseProvider().eglBaseContext }
    val durationText = remember(state.durationSec) {
        String.format(Locale.US, "%02d:%02d", state.durationSec / 60, state.durationSec % 60)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF12100C))
            .testTag("active_call_overlay"),
    ) {
        // Remote full-screen video (or clean audio-only avatar placeholder)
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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

        // Top call header pill
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 16.dp, top = 16.dp, end = 140.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xB8181511),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(
                    text = state.peerAlias.ifBlank { "Peer" },
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFFEDE7DC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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

        // Local corner PiP preview
        if (localTrack != null && state.isVideo && !state.isCameraOff) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 16.dp, end = 16.dp)
                    .size(width = 108.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1914)),
            ) {
                WebRtcVideoView(
                    track = localTrack,
                    eglContext = eglContext,
                    mirror = true,
                    isOverlay = true,
                    modifier = Modifier.fillMaxSize(),
                )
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
                    onClick = onToggleMute,
                    tag = "call_mute_button",
                )
                if (state.isVideo) {
                    CallControlCircle(
                        icon = if (state.isCameraOff) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                        contentDescription = if (state.isCameraOff) "Turn camera on" else "Turn camera off",
                        active = state.isCameraOff,
                        onClick = onToggleCamera,
                        tag = "call_camera_button",
                    )
                    CallControlCircle(
                        icon = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch camera",
                        active = false,
                        onClick = onSwitchCamera,
                        tag = "call_switch_camera_button",
                    )
                }
                CallControlCircle(
                    icon = if (state.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = if (state.isSpeakerOn) "Switch to earpiece" else "Turn speaker on",
                    active = state.isSpeakerOn,
                    onClick = onToggleSpeaker,
                    tag = "call_speaker_button",
                )
                IconButton(
                    onClick = onHangUp,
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
    onClick: () -> Unit,
    tag: String,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .testTag(tag),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) MaterialTheme.colorScheme.primary else Color(0xFF2D271E),
            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else Color(0xFFEDE7DC),
        ),
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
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
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(mirror)
                setEnableHardwareScaler(true)
                if (isOverlay) setZOrderMediaOverlay(true)
                track.addSink(this)
                viewRef[0] = this
            }
        },
        update = { view ->
            view.setMirror(mirror)
        },
    )
    DisposableEffect(track) {
        onDispose {
            viewRef[0]?.let { v ->
                runCatching { track.removeSink(v) }
                runCatching { v.release() }
            }
            viewRef[0] = null
        }
    }
}
