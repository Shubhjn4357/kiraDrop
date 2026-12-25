package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.EphemeralTimer
import com.example.core.model.PeerDevice
import com.example.data.MeshMessageEntity
import com.example.data.TrustedPeerEntity
import com.example.ui.components.MeshTopologyMap
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.viewmodel.FluxDropViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_REPLIES = listOf(
    "Ready to send",
    "Got it!",
    "Sending files now",
    "Check Wi-Fi",
)

@Composable
fun MeshChatScreen(
    viewModel: FluxDropViewModel,
    messages: List<MeshMessageEntity>,
    peers: List<PeerDevice>,
    selfAlias: String,
    modifier: Modifier = Modifier,
    pendingQueueCount: Int = 0,
    bleNearbyCount: Int = 0,
    sharedClipboardEnabled: Boolean = false,
    trustedPeers: List<TrustedPeerEntity> = emptyList(),
    isRecordingVoice: Boolean = false,
    playingVoicePath: String? = null,
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var targetFingerprint by remember { mutableStateOf("") }
    var showTopology by remember { mutableStateOf(true) }
    var ephemeralTimer by remember { mutableStateOf(EphemeralTimer.OFF) }
    var safetyTargetPeer by remember { mutableStateOf<PeerDevice?>(null) }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val selectedPeer = remember(peers, targetFingerprint) {
        if (targetFingerprint.isBlank()) null else peers.firstOrNull { it.fingerprint == targetFingerprint }
    }
    val selectedPeerVerified = remember(trustedPeers, targetFingerprint) {
        targetFingerprint.isNotBlank() && trustedPeers.any { it.fingerprint == targetFingerprint && it.safetyVerified }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.sendMeshImage(uri, targetFingerprint, ephemeralTimer)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.startVoiceNoteRecording()
        else viewModel.showBanner("Microphone permission required for voice walkie-talkie notes")
    }

    val filtered = remember(messages, targetFingerprint) {
        if (targetFingerprint.isBlank()) messages
        else messages.filter {
            it.senderFingerprint == targetFingerprint || it.targetFingerprint == targetFingerprint
        }
    }

    LaunchedEffect(Unit) { viewModel.markMeshRead() }
    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.animateScrollToItem(filtered.size - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mesh_chat_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = buildString {
                            if (peers.isEmpty()) append("Listening on LAN · 0 nodes")
                            else append("${peers.size} node(s) · up to 3 hops")
                            if (bleNearbyCount > 0) append(" · $bleNearbyCount BLE")
                            if (pendingQueueCount > 0) append(" · $pendingQueueCount queued")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (selectedPeer != null && selectedPeer.meshPublicKey.isNotBlank()) {
                    IconButton(
                        onClick = { safetyTargetPeer = selectedPeer },
                        modifier = Modifier.testTag("mesh_safety_number_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "Verify E2E safety number",
                            tint = if (selectedPeerVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { showTopology = !showTopology },
                    modifier = Modifier.testTag("mesh_topology_toggle"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = "Toggle mesh topology map",
                        tint = if (showTopology) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.refreshNetwork() }, modifier = Modifier.testTag("mesh_rescan_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_scan_devices))
                }
                if (messages.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearMeshChat() }, modifier = Modifier.testTag("mesh_clear_button")) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item))
                    }
                }
            }

            AnimatedVisibility(visible = showTopology) {
                MeshTopologyMap(
                    selfAlias = selfAlias,
                    peers = peers,
                    pendingQueueCount = pendingQueueCount,
                    bleNearbyCount = bleNearbyCount,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            // Room / Direct peer filter chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item(key = "all_mesh") {
                    FilterChip(
                        selected = targetFingerprint.isBlank(),
                        onClick = { targetFingerprint = "" },
                        label = { Text("All Mesh") },
                    )
                }
                items(peers, key = { it.id }) { peer ->
                    FilterChip(
                        selected = targetFingerprint == peer.fingerprint,
                        onClick = {
                            targetFingerprint = if (targetFingerprint == peer.fingerprint) "" else peer.fingerprint
                        },
                        label = { Text(peer.alias, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Message list
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Text("Offline Multi-Hop Mesh", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Chat instantly with nearby kiraDrop devices over Wi-Fi or hotspot. Messages automatically relay up to 3 hops across connected peers — zero internet, zero servers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(filtered, key = { it.msgId }) { msg ->
                        MeshBubble(
                            msg = msg,
                            selfAlias = selfAlias,
                            timeText = timeFmt.format(Date(msg.timestampMs)),
                            isPlayingVoice = playingVoicePath == msg.attachmentPath && msg.attachmentPath.isNotBlank(),
                            onToggleVoice = { viewModel.toggleVoiceNotePlayback(msg.attachmentPath) },
                            onCopy = {
                                if (msg.burnAfterRead && !msg.isOutgoing) {
                                    viewModel.burnMeshMessage(msg)
                                    viewModel.showBanner("Message burned after reading")
                                } else {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(ClipData.newPlainText("Mesh message", msg.text))
                                    viewModel.showBanner("Copied message")
                                }
                            },
                        )
                    }
                }
            }

            // Quick replies + 1-tap LAN clipboard sync chip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 6.dp),
            ) {
                item(key = "sync_clipboard") {
                    Surface(
                        shape = CircleShape,
                        color = if (sharedClipboardEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                viewModel.broadcastSharedClipboard(clipText)
                            }
                            .testTag("mesh_sync_clipboard_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Sync clipboard",
                                tint = if (sharedClipboardEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Sync Clipboard",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sharedClipboardEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                item(key = "ephemeral_timer") {
                    val active = ephemeralTimer != EphemeralTimer.OFF
                    Surface(
                        shape = CircleShape,
                        color = if (active) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                val entries = EphemeralTimer.entries
                                ephemeralTimer = entries[(entries.indexOf(ephemeralTimer) + 1) % entries.size]
                            }
                            .testTag("mesh_ephemeral_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (ephemeralTimer == EphemeralTimer.BURN_AFTER_READ) {
                                    Icons.Rounded.LocalFireDepartment
                                } else {
                                    Icons.Rounded.Timer
                                },
                                contentDescription = "Disappearing message timer",
                                tint = if (active) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Timer: ${ephemeralTimer.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                items(QUICK_REPLIES) { reply ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                viewModel.sendMeshMessage(reply, targetFingerprint, ephemeralTimer)
                            },
                    ) {
                        Text(
                            text = reply,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // Composer bar floating cleanly above bottom nav capsule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 96.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("mesh_attach_image_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = "Send inline image preview",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(
                            text = if (isRecordingVoice) "Recording voice… tap stop"
                            else if (targetFingerprint.isBlank()) stringResource(R.string.mesh_chat_hint)
                            else "Direct E2E message…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mesh_chat_input"),
                )
                // Voice walkie-talkie button when input empty, Send button when typing
                val showMic = draft.isBlank()
                Surface(
                    shape = CircleShape,
                    color = when {
                        isRecordingVoice -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (isRecordingVoice) {
                                viewModel.stopAndSendVoiceNote(targetFingerprint, ephemeralTimer)
                            } else if (showMic) {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) viewModel.startVoiceNoteRecording()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.sendMeshMessage(draft, targetFingerprint, ephemeralTimer)
                                draft = ""
                            }
                        }
                        .testTag(if (showMic) "mesh_voice_button" else "mesh_send_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                isRecordingVoice -> Icons.Rounded.Stop
                                showMic -> Icons.Rounded.Mic
                                else -> Icons.AutoMirrored.Rounded.Send
                            },
                            contentDescription = when {
                                isRecordingVoice -> "Stop and send voice note"
                                showMic -> "Record voice walkie-talkie note"
                                else -> "Send mesh message"
                            },
                            tint = if (isRecordingVoice) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    safetyTargetPeer?.let { peer ->
        val verifiedNow = trustedPeers.any { it.fingerprint == peer.fingerprint && it.safetyVerified }
        SafetyNumberDialog(
            peerAlias = peer.alias,
            safetyNumber = viewModel.safetyNumberForPeer(peer),
            isVerified = verifiedNow,
            onToggleVerified = { v -> viewModel.setPeerSafetyVerified(peer, v) },
            onDismiss = { safetyTargetPeer = null },
        )
    }
}

@Composable
private fun MeshBubble(
    msg: MeshMessageEntity,
    selfAlias: String,
    timeText: String,
    isPlayingVoice: Boolean,
    onToggleVoice: () -> Unit,
    onCopy: () -> Unit,
) {
    val align = if (msg.isOutgoing) Alignment.End else Alignment.Start
    val bubbleColor = if (msg.isOutgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val textColor = if (msg.isOutgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val hopLabel = when {
        msg.isOutgoing -> if (msg.targetFingerprint.isBlank()) "Broadcast" else "Direct"
        msg.hopCount > 0 -> "Relayed · ${msg.hopCount} hop${if (msg.hopCount > 1) "s" else ""}"
        msg.targetFingerprint.isNotBlank() -> "Direct"
        else -> "LAN Mesh"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (msg.isOutgoing) 18.dp else 4.dp,
                bottomEnd = if (msg.isOutgoing) 4.dp else 18.dp,
            ),
            color = bubbleColor,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onCopy),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = if (msg.isOutgoing) selfAlias else msg.senderAlias,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                if (msg.attachmentType == "IMAGE" && msg.attachmentPath.isNotBlank()) {
                    AsyncImage(
                        model = File(msg.attachmentPath),
                        contentDescription = "Mesh photo attachment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.height(4.dp))
                } else if (msg.attachmentType == "VOICE" && msg.attachmentPath.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onToggleVoice)
                            .testTag("mesh_voice_play_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isPlayingVoice) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlayingVoice) "Stop voice note" else "Play voice note",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = textColor.copy(alpha = 0.75f),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "${msg.attachmentDurationSec.coerceAtLeast(1)}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = textColor,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (msg.text.isNotBlank()) {
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (msg.isEncrypted) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "End-to-end encrypted",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    if (msg.isPending) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Queued for offline delivery",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    if (msg.burnAfterRead) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Burn after read — tap to delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(12.dp),
                        )
                    } else if (msg.expiresAtMs > 0L) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Disappearing message",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = buildString {
                            append("$timeText · $hopLabel")
                            if (msg.isEncrypted) append(" · E2E")
                            if (msg.isPending) append(" · Queued")
                            if (msg.burnAfterRead) append(" · Tap to burn")
                            else if (msg.expiresAtMs > 0L) append(" · Expiring")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}
