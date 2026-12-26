package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import android.speech.SpeechRecognizer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.EphemeralTimer
import com.example.core.model.PeerDevice
import com.example.core.model.QuickSnippet
import com.example.core.model.ReceiveChime
import com.example.data.ClipboardSnippetEntity
import com.example.data.MeshChannelEntity
import com.example.data.MeshMessageEntity
import com.example.data.PeerPreferenceEntity
import com.example.data.TrustedPeerEntity
import com.example.core.geo.Geohash
import com.example.core.geo.GeohashRelayManager
import com.example.core.geo.RelayConnState
import com.example.ui.components.GeohashChannelDialog
import com.example.ui.components.MeshTopologyMap
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.viewmodel.FluxDropViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val QUICK_REPLIES = listOf(
    "Ready to send",
    "Got it!",
    "Sending files now",
    "Check Wi-Fi",
)

@OptIn(ExperimentalMaterial3Api::class)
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
    isDictating: Boolean = false,
    dictationPartial: String = "",
    peerPreferences: Map<String, PeerPreferenceEntity> = emptyMap(),
    meshChannels: List<MeshChannelEntity> = emptyList(),
    clipboardHistory: List<ClipboardSnippetEntity> = emptyList(),
    typingPeers: Map<String, String> = emptyMap(),
    selfFingerprint: String = "",
    quickSnippets: List<QuickSnippet> = emptyList(),
    walkieAutoPlay: Boolean = false,
    geohashRelayStates: Map<String, RelayConnState> = emptyMap(),
    geohashRelayUrl: String = GeohashRelayManager.DEFAULT_RELAY_URL,
    bottomDockPadding: Dp = 96.dp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val speechAvailable = remember(context) {
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }

    var draft by remember { mutableStateOf("") }
    var targetFingerprint by remember { mutableStateOf("") }
    var activeChannel by remember { mutableStateOf("") }
    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var showGeohashDialog by remember { mutableStateOf(false) }
    var channelDraft by remember { mutableStateOf("") }
    var manageChannel by remember { mutableStateOf<MeshChannelEntity?>(null) }
    var showClipboardSheet by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showStarredOnly by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showTopology by remember { mutableStateOf(true) }
    var ephemeralTimer by remember { mutableStateOf(EphemeralTimer.OFF) }
    var exportMenuOpen by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var showSnippetsDialog by remember { mutableStateOf(false) }
    var waveformBars by remember { mutableStateOf(List(20) { 0.14f }) }
    var voicePlaybackProgress by remember { mutableStateOf(0f) }
    var walkieMode by remember { mutableStateOf(false) }
    var pttPressed by remember { mutableStateOf(false) }
    val currentTargetFp by rememberUpdatedState(targetFingerprint)
    val currentEphemeralTimer by rememberUpdatedState(ephemeralTimer)
    val currentChannel by rememberUpdatedState(activeChannel)

    var safetyTargetPeer by remember { mutableStateOf<PeerDevice?>(null) }
    var soundTargetPeer by remember { mutableStateOf<PeerDevice?>(null) }
    var pendingMicAction by remember { mutableStateOf("voice") }
    var actionTargetMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var editTargetMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var infoTargetMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var replyTargetMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val fullTimeFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm:ss", Locale.getDefault()) }

    val selectedPeer = remember(peers, targetFingerprint) {
        if (targetFingerprint.isBlank()) null else peers.firstOrNull { it.fingerprint == targetFingerprint }
    }
    val selectedPeerVerified = remember(trustedPeers, targetFingerprint) {
        targetFingerprint.isNotBlank() && trustedPeers.any { it.fingerprint == targetFingerprint && it.safetyVerified }
    }
    val hasStarred = remember(messages) { messages.any { it.isStarred } }
    val pinnedMessage = remember(messages) { messages.lastOrNull { it.isPinned } }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri -> if (uri != null) viewModel.exportChatTranscript(uri, messages, asJson = false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) viewModel.exportChatTranscript(uri, messages, asJson = true) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.sendMeshImage(uri, targetFingerprint, ephemeralTimer, activeChannel) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            when (pendingMicAction) {
                "dictate" -> viewModel.startDictation { spoken ->
                    draft = if (draft.isBlank()) spoken else "$draft $spoken"
                }
                "ptt_perm_only" -> viewModel.showBanner("Mic ready — hold the PTT button to talk")
                else -> viewModel.startVoiceNoteRecording()
            }
        } else {
            viewModel.showBanner("Microphone permission required for voice features")
        }
    }

    // Broadcast throttled live typing status while composing
    LaunchedEffect(draft, targetFingerprint) {
        if (draft.isNotBlank()) {
            viewModel.sendTypingStatus(targetFingerprint, true)
            delay(2500L)
            viewModel.sendTypingStatus(targetFingerprint, false)
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (!isRecordingVoice) {
            waveformBars = List(20) { 0.14f }
        } else {
            while (isRecordingVoice) {
                val amp = viewModel.sampleVoiceAmplitude()
                waveformBars = waveformBars.drop(1) + amp
                delay(90L)
            }
        }
    }

    LaunchedEffect(playingVoicePath) {
        if (playingVoicePath == null) {
            voicePlaybackProgress = 0f
        } else {
            while (playingVoicePath != null) {
                voicePlaybackProgress = viewModel.sampleVoicePlaybackProgress()
                delay(150L)
            }
        }
    }

    val pollTallies = remember(messages, selfFingerprint) {
        val myId = selfFingerprint.ifBlank { "me" }
        val latestVotes = mutableMapOf<String, MutableMap<String, Int>>()
        messages.sortedBy { it.timestampMs }.forEach { msg ->
            val vote = com.example.core.mesh.MeshPollCodec.decodeVote(msg.text) ?: return@forEach
            val voterKey = if (msg.isOutgoing) myId else msg.senderFingerprint.ifBlank { vote.voterId }
            latestVotes.getOrPut(vote.pollId) { mutableMapOf() }[voterKey] = vote.optionIndex
        }
        latestVotes.mapValues { (_, voterMap) ->
            val counts = mutableMapOf<Int, Int>()
            voterMap.values.forEach { idx -> counts[idx] = (counts[idx] ?: 0) + 1 }
            com.example.core.mesh.MeshPollTally(counts, voterMap.size, voterMap[myId])
        }
    }

    val filtered = remember(messages, targetFingerprint, activeChannel, showStarredOnly, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        messages.filter { msg ->
            if (com.example.core.mesh.MeshPollCodec.isVotePacket(msg.text)) return@filter false
            val matchesPeer = targetFingerprint.isBlank() ||
                msg.senderFingerprint == targetFingerprint ||
                msg.targetFingerprint == targetFingerprint
            val matchesChannel = activeChannel.isBlank() || msg.channelName == activeChannel
            val matchesStar = !showStarredOnly || msg.isStarred
            val matchesQuery = q.isEmpty() ||
                msg.text.lowercase(Locale.getDefault()).contains(q) ||
                msg.senderAlias.lowercase(Locale.getDefault()).contains(q)
            matchesPeer && matchesChannel && matchesStar && matchesQuery
        }
    }

    val visibleTypingNames = remember(typingPeers, targetFingerprint) {
        if (targetFingerprint.isBlank()) typingPeers.values.toList()
        else typingPeers[targetFingerprint]?.let { listOf(it) }.orEmpty()
    }

    LaunchedEffect(Unit) { viewModel.markMeshRead() }
    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty() && searchQuery.isBlank() && !multiSelectMode) {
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
            // Contextual multi-select header OR standard Mesh Chat header
            if (multiSelectMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 6.dp)
                        .testTag("mesh_multiselect_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        multiSelectMode = false
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Exit selection")
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val chosen = messages.filter { it.msgId in selectedIds }
                            viewModel.starMeshMessages(chosen, starred = true)
                            multiSelectMode = false
                            selectedIds = emptySet()
                        },
                        enabled = selectedIds.isNotEmpty(),
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = "Star selected", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = {
                            val chosen = messages.filter { it.msgId in selectedIds }
                            viewModel.deleteMeshMessages(chosen)
                            multiSelectMode = false
                            selectedIds = emptySet()
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier.testTag("mesh_bulk_delete_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.mesh_chat_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = buildString {
                                if (peers.isEmpty()) append("Listening · 0 nodes")
                                else append("${peers.size} node(s) · 3-hop")
                                if (bleNearbyCount > 0) append(" · $bleNearbyCount BLE")
                                if (pendingQueueCount > 0) append(" · $pendingQueueCount queued")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { showCreatePollDialog = true },
                        modifier = Modifier.testTag("mesh_create_poll_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Poll,
                            contentDescription = "Create offline poll",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier.testTag("mesh_search_toggle"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search chat messages",
                            tint = if (showSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        IconButton(onClick = { exportMenuOpen = true }, modifier = Modifier.testTag("mesh_more_menu_button")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More chat options")
                        }
                        DropdownMenu(expanded = exportMenuOpen, onDismissRequest = { exportMenuOpen = false }) {
                            val currentChEntity = remember(meshChannels, activeChannel) {
                                if (activeChannel.isBlank()) null else meshChannels.firstOrNull { it.name == activeChannel }
                            }
                            if (currentChEntity != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.mesh_manage_channel, currentChEntity.name)) },
                                    leadingIcon = { Icon(Icons.Rounded.NotificationsOff, contentDescription = null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        manageChannel = currentChEntity
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.mesh_delete_channel, currentChEntity.name), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        exportMenuOpen = false
                                        viewModel.deleteMeshChannel(currentChEntity.name)
                                        activeChannel = ""
                                    },
                                )
                            }
                            if (selectedPeer != null) {
                                val selectedPref = peerPreferences[selectedPeer.fingerprint]
                                DropdownMenuItem(
                                    text = { Text(if (selectedPref?.isMuted == true) "Peer alerts (Muted)" else "Peer alerts & chime") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (selectedPref?.isMuted == true) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        exportMenuOpen = false
                                        soundTargetPeer = selectedPeer
                                    },
                                )
                            }
                            if (selectedPeer != null && selectedPeer.meshPublicKey.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text(if (selectedPeerVerified) "Safety number (Verified)" else "Verify safety number") },
                                    leadingIcon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        safetyTargetPeer = selectedPeer
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (showTopology) "Hide topology map" else "Show topology map") },
                                leadingIcon = { Icon(Icons.Rounded.Radar, contentDescription = null) },
                                onClick = {
                                    exportMenuOpen = false
                                    showTopology = !showTopology
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.mesh_rescan_devices)) },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    exportMenuOpen = false
                                    viewModel.refreshNetwork()
                                },
                            )
                            if (messages.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Export as Text (.txt)") },
                                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        exportTxtLauncher.launch("kiradrop_mesh_chat.txt")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export as JSON (.json)") },
                                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        exportJsonLauncher.launch("kiradrop_mesh_chat.json")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.mesh_clear_messages)) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        viewModel.clearMeshChat()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // In-chat Search bar
            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search messages or sender…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("mesh_search_input"),
                )
            }

            // Pinned message banner
            AnimatedVisibility(visible = pinnedMessage != null && !multiSelectMode) {
                pinnedMessage?.let { pMsg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val idx = filtered.indexOfFirst { it.msgId == pMsg.msgId }
                                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                            }
                            .testTag("mesh_pinned_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned message",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pinned · ${if (pMsg.isOutgoing) selfAlias else pMsg.senderAlias}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = pMsg.text.ifBlank { "Attachment" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { viewModel.toggleMeshMessagePin(pMsg) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Unpin message", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showTopology && !showSearch) {
                MeshTopologyMap(
                    selfAlias = selfAlias,
                    peers = peers,
                    pendingQueueCount = pendingQueueCount,
                    bleNearbyCount = bleNearbyCount,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            // Room / Direct peer / Starred filter chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                item(key = "all_mesh") {
                    FilterChip(
                        selected = targetFingerprint.isBlank() && activeChannel.isBlank() && !showStarredOnly,
                        onClick = {
                            targetFingerprint = ""
                            activeChannel = ""
                            showStarredOnly = false
                        },
                        label = { Text(stringResource(R.string.mesh_all_chip)) },
                    )
                }
                items(meshChannels, key = { "ch_${it.name}" }) { ch ->
                    val isSelected = activeChannel == ch.name
                    val isGeo = Geohash.isGeohashChannel(ch.name)
                    val displayLabel = if (isGeo) Geohash.displayHash(ch.name) else ch.name
                    val geoState = if (isGeo) geohashRelayStates[displayLabel] else null
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {
                                    if (isSelected) {
                                        manageChannel = ch
                                    } else {
                                        activeChannel = ch.name
                                        targetFingerprint = ""
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    manageChannel = ch
                                },
                            )
                            .testTag("mesh_channel_chip_${ch.name}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isGeo) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (geoState) {
                                                RelayConnState.CONNECTED -> Color(0xFF4CAF50)
                                                RelayConnState.CONNECTING -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                                            },
                                        ),
                                )
                            } else if (ch.isMuted) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = "Muted channel",
                                    tint = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = "#$displayLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Manage or delete channel #$displayLabel",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                item(key = "add_geohash") {
                    FilterChip(
                        selected = false,
                        onClick = { showGeohashDialog = true },
                        leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = "Join online geohash channel", modifier = Modifier.size(16.dp)) },
                        label = { Text("Geohash") },
                        modifier = Modifier.testTag("mesh_add_geohash_chip"),
                    )
                }
                item(key = "add_channel") {
                    FilterChip(
                        selected = false,
                        onClick = {
                            channelDraft = ""
                            showCreateChannelDialog = true
                        },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = "Create channel", modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.mesh_channel_chip)) },
                        modifier = Modifier.testTag("mesh_add_channel_chip"),
                    )
                }
                if (hasStarred || showStarredOnly) {
                    item(key = "starred_filter") {
                        FilterChip(
                            selected = showStarredOnly,
                            onClick = { showStarredOnly = !showStarredOnly },
                            leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(stringResource(R.string.mesh_starred_chip)) },
                            modifier = Modifier.testTag("mesh_starred_filter_chip"),
                        )
                    }
                }
                items(peers, key = { it.id }) { peer ->
                    FilterChip(
                        selected = targetFingerprint == peer.fingerprint,
                        onClick = {
                            targetFingerprint = if (targetFingerprint == peer.fingerprint) "" else peer.fingerprint
                            if (targetFingerprint.isNotBlank()) activeChannel = ""
                        },
                        label = { Text(peer.alias, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }

            if (Geohash.isGeohashChannel(activeChannel)) {
                val geoHash = Geohash.displayHash(activeChannel)
                val connState = geohashRelayStates[geoHash] ?: RelayConnState.OFFLINE
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (connState) {
                                        RelayConnState.CONNECTED -> Color(0xFF4CAF50)
                                        RelayConnState.CONNECTING -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.error
                                    },
                                ),
                        )
                        Text(
                            text = "Online #$geoHash · ${
                                when (connState) {
                                    RelayConnState.CONNECTED -> "Live relay"
                                    RelayConnState.CONNECTING -> "Connecting…"
                                    RelayConnState.ERROR -> "Relay offline"
                                    RelayConnState.OFFLINE -> "Disconnected"
                                }
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (connState == RelayConnState.ERROR || connState == RelayConnState.OFFLINE) {
                            TextButton(
                                onClick = { viewModel.reconnectGeohashChannel(activeChannel) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp),
                            ) { Text("Retry", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Message list
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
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
                                imageVector = when {
                                    searchQuery.isNotBlank() -> Icons.Rounded.Search
                                    showStarredOnly -> Icons.Rounded.StarOutline
                                    else -> Icons.Rounded.Hub
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "No matching messages"
                                    showStarredOnly -> "No starred messages"
                                    else -> "Offline Multi-Hop Mesh"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Swipe right on any message to reply, or long-press for synced delete, edit, pin, reactions, Vault save, and multi-select.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(filtered, key = { it.msgId }) { msg ->
                        val isSelected = msg.msgId in selectedIds
                        val poll = remember(msg.text) { com.example.core.mesh.MeshPollCodec.decodePoll(msg.text) }
                        if (poll != null) {
                            val tally = pollTallies[poll.pollId] ?: com.example.core.mesh.MeshPollTally(emptyMap(), 0, null)
                            MeshPollCard(
                                senderAlias = if (msg.isOutgoing) selfAlias else msg.senderAlias,
                                timeText = timeFmt.format(Date(msg.timestampMs)),
                                poll = poll,
                                tally = tally,
                                onVote = { idx ->
                                    viewModel.sendMeshPollVote(poll.pollId, idx, targetFingerprint, activeChannel)
                                },
                                onLongPress = { actionTargetMsg = msg },
                            )
                        } else {
                            MeshBubble(
                                msg = msg,
                                selfAlias = selfAlias,
                                timeText = timeFmt.format(Date(msg.timestampMs)),
                                isPlayingVoice = playingVoicePath == msg.attachmentPath && msg.attachmentPath.isNotBlank(),
                                playbackProgress = if (playingVoicePath == msg.attachmentPath && msg.attachmentPath.isNotBlank()) voicePlaybackProgress else 0f,
                                onSeekVoice = { frac ->
                                    voicePlaybackProgress = frac
                                    viewModel.seekVoicePlayback(frac)
                                },
                                multiSelectMode = multiSelectMode,
                                isSelected = isSelected,
                                onToggleVoice = { viewModel.toggleVoiceNotePlayback(msg.attachmentPath) },
                                onSwipeReply = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    replyTargetMsg = msg
                                },
                                onTap = {
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - msg.msgId else selectedIds + msg.msgId
                                    } else if (msg.burnAfterRead && !msg.isOutgoing) {
                                        viewModel.burnMeshMessage(msg)
                                        viewModel.showBanner("Message burned after reading")
                                    } else {
                                        copyMeshText(context, msg.text)
                                        viewModel.showBanner("Copied · Swipe to reply or long-press for more")
                                    }
                                },
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - msg.msgId else selectedIds + msg.msgId
                                    } else {
                                        actionTargetMsg = msg
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Live Typing indicator
            AnimatedVisibility(visible = visibleTypingNames.isNotEmpty()) {
                TypingIndicatorRow(names = visibleTypingNames)
            }

            // Reply preview banner
            AnimatedVisibility(visible = replyTargetMsg != null) {
                replyTargetMsg?.let { rMsg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("mesh_reply_preview"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (rMsg.isOutgoing) selfAlias else rMsg.senderAlias,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = rMsg.text.ifBlank { "Attachment" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { replyTargetMsg = null }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Compact active-state pills only (no clutter above the composer by default)
            AnimatedVisibility(visible = ephemeralTimer != EphemeralTimer.OFF || isDictating || walkieMode) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 4.dp),
                ) {
                    if (ephemeralTimer != EphemeralTimer.OFF) {
                        item(key = "active_timer") {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { ephemeralTimer = EphemeralTimer.OFF }
                                    .testTag("mesh_ephemeral_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (ephemeralTimer == EphemeralTimer.BURN_AFTER_READ) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Timer,
                                        contentDescription = "Disappearing message timer",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = ephemeralTimer.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Turn off timer",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (isDictating) {
                        item(key = "active_dictate") {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { viewModel.stopDictation() }
                                    .testTag("mesh_dictate_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Stop voice dictation",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Listening…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Stop",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (walkieMode) {
                        item(key = "active_walkie") {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { walkieMode = false }
                                    .testTag("mesh_walkie_mode_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RecordVoiceOver,
                                        contentDescription = "Turn off walkie-talkie mode",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Walkie ON",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Turn off",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live recording waveform strip
            AnimatedVisibility(visible = isRecordingVoice) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("mesh_recording_waveform"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Recording",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Row(
                            modifier = Modifier.weight(1f).height(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            waveformBars.forEach { level ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((6f + level * 20f).dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error),
                                )
                            }
                        }
                        TextButton(onClick = { viewModel.cancelVoiceNoteRecording() }) {
                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Walkie-Talkie Hold-to-Talk (PTT) bar
            AnimatedVisibility(visible = walkieMode) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (pttPressed || isRecordingVoice) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (pttPressed || isRecordingVoice) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("mesh_walkie_ptt_bar"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pttPressed || isRecordingVoice) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                                )
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!granted) {
                                                pendingMicAction = "ptt_perm_only"
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                return@detectTapGestures
                                            }
                                            if (isRecordingVoice) return@detectTapGestures
                                            pttPressed = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.startVoiceNoteRecording()
                                            val released = tryAwaitRelease()
                                            pttPressed = false
                                            if (released) {
                                                viewModel.stopAndSendVoiceNote(
                                                    currentTargetFp,
                                                    currentEphemeralTimer,
                                                    currentChannel,
                                                )
                                            } else {
                                                viewModel.cancelVoiceNoteRecording()
                                            }
                                        },
                                    )
                                }
                                .testTag("mesh_ptt_hold_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (pttPressed || isRecordingVoice) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                    contentDescription = "Hold to talk push-to-talk button",
                                    tint = if (pttPressed || isRecordingVoice) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = if (pttPressed || isRecordingVoice) "Transmitting… Release to send" else "Hold to Talk (PTT)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (pttPressed || isRecordingVoice) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Auto-play",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Switch(
                                checked = walkieAutoPlay,
                                onCheckedChange = { viewModel.updateWalkieAutoPlay(it) },
                                modifier = Modifier.testTag("mesh_walkie_autoplay_switch"),
                            )
                        }
                    }
                }
            }

            // Composer bar (adapts cleanly when keyboard is open without blank gap)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = if (imeVisible) 8.dp else bottomDockPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = { showToolsSheet = true },
                    modifier = Modifier.testTag("mesh_tools_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Chat tools and attachments",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(
                            text = when {
                                isRecordingVoice -> "Recording voice… tap stop"
                                isDictating && dictationPartial.isNotBlank() -> dictationPartial
                                isDictating -> "Speak now (offline)…"
                                targetFingerprint.isBlank() -> stringResource(R.string.mesh_chat_hint)
                                else -> "Direct E2E message…"
                            },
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
                    modifier = Modifier.weight(1f).testTag("mesh_chat_input"),
                )
                val showMic = draft.isBlank()
                Surface(
                    shape = CircleShape,
                    color = if (isRecordingVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (isRecordingVoice) {
                                viewModel.stopAndSendVoiceNote(targetFingerprint, ephemeralTimer, activeChannel)
                            } else if (showMic) {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    viewModel.startVoiceNoteRecording()
                                } else {
                                    pendingMicAction = "voice"
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            } else {
                                val finalPayload = replyTargetMsg?.let { rMsg ->
                                    val rName = if (rMsg.isOutgoing) selfAlias else rMsg.senderAlias
                                    val snippet = rMsg.text.take(48).replace("\n", " ")
                                    "↩ $rName: \"$snippet\"\n$draft"
                                } ?: draft
                                viewModel.sendMeshMessage(finalPayload, targetFingerprint, ephemeralTimer, activeChannel)
                                viewModel.sendTypingStatus(targetFingerprint, false)
                                draft = ""
                                replyTargetMsg = null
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

    actionTargetMsg?.let { msg ->
        MeshMessageActionsSheet(
            msg = msg,
            selfAlias = selfAlias,
            timeText = timeFmt.format(Date(msg.timestampMs)),
            context = context,
            onReact = { emoji -> viewModel.setMeshMessageReaction(msg, emoji); actionTargetMsg = null },
            onReply = { replyTargetMsg = msg; actionTargetMsg = null },
            onEdit = { editTargetMsg = msg; actionTargetMsg = null },
            onPinToggle = { viewModel.toggleMeshMessagePin(msg); actionTargetMsg = null },
            onCopy = { copyMeshText(context, msg.text); viewModel.showBanner("Copied message"); actionTargetMsg = null },
            onShare = { shareMeshMessage(context, msg); actionTargetMsg = null },
            onSaveVault = { viewModel.saveMeshMessageToVault(msg); actionTargetMsg = null },
            onQueueSend = { viewModel.addTextNoteToQueue(msg.text); actionTargetMsg = null },
            onStarToggle = { viewModel.toggleMeshMessageStar(msg); actionTargetMsg = null },
            onSelectMultiple = {
                multiSelectMode = true
                selectedIds = setOf(msg.msgId)
                actionTargetMsg = null
            },
            onShowInfo = { infoTargetMsg = msg; actionTargetMsg = null },
            onDelete = { viewModel.deleteMeshMessage(msg); actionTargetMsg = null },
            onDismiss = { actionTargetMsg = null },
        )
    }

    editTargetMsg?.let { msg ->
        MeshEditMessageDialog(
            originalText = msg.text,
            onSave = { updated ->
                viewModel.editMeshMessage(msg, updated)
                editTargetMsg = null
            },
            onDismiss = { editTargetMsg = null },
        )
    }

    infoTargetMsg?.let { msg ->
        MeshMessageInfoDialog(
            msg = msg,
            selfAlias = selfAlias,
            fullTimeFmt = fullTimeFmt,
            onDismiss = { infoTargetMsg = null },
        )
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

    soundTargetPeer?.let { peer ->
        val pref = peerPreferences[peer.fingerprint]
        val isMuted = pref?.isMuted == true
        val selectedChime = pref?.chimeName?.takeIf { it.isNotBlank() }?.let { name ->
            runCatching { ReceiveChime.valueOf(name) }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { soundTargetPeer = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Alerts for ${peer.alias}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mute this device", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Silence chimes & vibration for messages and requests from this peer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isMuted,
                            onCheckedChange = { muted ->
                                viewModel.setPeerMuted(peer.fingerprint, peer.alias, muted)
                            },
                            modifier = Modifier.testTag("peer_mute_switch"),
                        )
                    }
                    Text(
                        "Custom chime",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.setPeerChime(peer.fingerprint, peer.alias, null) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedChime == null,
                            onClick = { viewModel.setPeerChime(peer.fingerprint, peer.alias, null) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Use global default", style = MaterialTheme.typography.bodyMedium)
                    }
                    ReceiveChime.entries.forEach { chime ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.setPeerChime(peer.fingerprint, peer.alias, chime) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selectedChime == chime,
                                onClick = { viewModel.setPeerChime(peer.fingerprint, peer.alias, chime) },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(chime.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { soundTargetPeer = null }) { Text("Done") }
            },
        )
    }

    if (showCreateChannelDialog) {
        AlertDialog(
            onDismissRequest = { showCreateChannelDialog = false },
            title = { Text("New Mesh Channel") },
            text = {
                OutlinedTextField(
                    value = channelDraft,
                    onValueChange = { channelDraft = it.take(20) },
                    label = { Text("Channel name (e.g. team, media)") },
                    prefix = { Text("#") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mesh_new_channel_input"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = channelDraft.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
                        if (clean.isNotEmpty()) {
                            viewModel.createMeshChannel(clean)
                            activeChannel = clean
                            targetFingerprint = ""
                        }
                        showCreateChannelDialog = false
                    },
                    modifier = Modifier.testTag("mesh_new_channel_confirm"),
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChannelDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showGeohashDialog) {
        GeohashChannelDialog(
            currentRelayUrl = geohashRelayUrl,
            onDismiss = { showGeohashDialog = false },
            onJoin = { hash, relay ->
                val ch = viewModel.joinGeohashChannel(hash, relay)
                if (ch != null) {
                    activeChannel = ch
                    targetFingerprint = ""
                    showStarredOnly = false
                }
                showGeohashDialog = false
            },
        )
    }

    manageChannel?.let { ch ->
        AlertDialog(
            onDismissRequest = { manageChannel = null },
            title = {
                Text(
                    if (Geohash.isGeohashChannel(ch.name)) "Online #${Geohash.displayHash(ch.name)}"
                    else "#${ch.name}",
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.mesh_mute_channel), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = ch.isMuted,
                            onCheckedChange = { muted ->
                                viewModel.setMeshChannelMuted(ch.name, muted)
                                manageChannel = ch.copy(isMuted = muted)
                            },
                            modifier = Modifier.testTag("mesh_channel_mute_switch"),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.deleteMeshChannel(ch.name)
                                if (activeChannel == ch.name) activeChannel = ""
                                manageChannel = null
                            }
                            .testTag("mesh_channel_delete_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.mesh_delete_channel, ch.name),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { manageChannel = null }) { Text(stringResource(R.string.common_done)) }
            },
        )
    }

    if (showToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.testTag("mesh_tools_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.mesh_tools_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeshToolTile(
                        icon = Icons.Rounded.Image,
                        label = stringResource(R.string.mesh_tool_photo),
                        modifier = Modifier.weight(1f).testTag("mesh_attach_image_button"),
                        onClick = {
                            showToolsSheet = false
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                    MeshToolTile(
                        icon = Icons.Rounded.ContentPaste,
                        label = stringResource(R.string.mesh_tool_send_clip),
                        highlighted = sharedClipboardEnabled,
                        modifier = Modifier.weight(1f).testTag("mesh_sync_clipboard_chip"),
                        onClick = {
                            showToolsSheet = false
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            viewModel.broadcastSharedClipboard(clipText)
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val clipsLabel = stringResource(R.string.mesh_tool_saved_clips)
                    MeshToolTile(
                        icon = Icons.Rounded.History,
                        label = if (clipboardHistory.isEmpty()) clipsLabel else "$clipsLabel (${clipboardHistory.size})",
                        modifier = Modifier.weight(1f).testTag("mesh_clipboard_history_chip"),
                        onClick = {
                            showToolsSheet = false
                            showClipboardSheet = true
                        },
                    )
                    val snipLabel = stringResource(R.string.snippets_label)
                    MeshToolTile(
                        icon = Icons.Rounded.Bookmarks,
                        label = if (quickSnippets.isEmpty()) snipLabel else "$snipLabel (${quickSnippets.size})",
                        modifier = Modifier.weight(1f).testTag("mesh_snippets_chip"),
                        onClick = {
                            showToolsSheet = false
                            showSnippetsDialog = true
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeshToolTile(
                        icon = if (ephemeralTimer == EphemeralTimer.BURN_AFTER_READ) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Timer,
                        label = "Timer: ${ephemeralTimer.label}",
                        highlighted = ephemeralTimer != EphemeralTimer.OFF,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val entries = EphemeralTimer.entries
                            ephemeralTimer = entries[(entries.indexOf(ephemeralTimer) + 1) % entries.size]
                        },
                    )
                    MeshToolTile(
                        icon = Icons.Rounded.RecordVoiceOver,
                        label = if (walkieMode) "Walkie ON" else stringResource(R.string.mesh_tool_walkie),
                        highlighted = walkieMode,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            walkieMode = !walkieMode
                            showToolsSheet = false
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeshToolTile(
                        icon = Icons.Rounded.Poll,
                        label = stringResource(R.string.mesh_tool_poll),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showToolsSheet = false
                            showCreatePollDialog = true
                        },
                    )
                    if (speechAvailable) {
                        MeshToolTile(
                            icon = Icons.Rounded.GraphicEq,
                            label = if (isDictating) "Stop" else stringResource(R.string.mesh_tool_dictate),
                            highlighted = isDictating,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showToolsSheet = false
                                if (isDictating) {
                                    viewModel.stopDictation()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.startDictation { spoken ->
                                            draft = if (draft.isBlank()) spoken else "$draft $spoken"
                                        }
                                    } else {
                                        pendingMicAction = "dictate"
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Text(
                    text = stringResource(R.string.mesh_quick_send),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QUICK_REPLIES) { reply ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    showToolsSheet = false
                                    viewModel.sendMeshMessage(reply, targetFingerprint, ephemeralTimer, activeChannel)
                                },
                        ) {
                            Text(
                                text = reply,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClipboardSheet) {
        ModalBottomSheet(
            onDismissRequest = { showClipboardSheet = false },
            modifier = Modifier.testTag("mesh_clipboard_history_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Clipboard History", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    if (clipboardHistory.isNotEmpty()) {
                        TextButton(
                            onClick = { viewModel.clearClipboardHistory() },
                            modifier = Modifier.testTag("clipboard_clear_all_button"),
                        ) { Text("Clear all") }
                    }
                }
                if (clipboardHistory.isEmpty()) {
                    Text(
                        "Shared or synced LAN clipboard snippets will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(320.dp),
                    ) {
                        items(clipboardHistory, key = { it.id }) { snippet ->
                            val isSafeUrl = snippet.text.trim().let {
                                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = snippet.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${snippet.senderAlias} · ${timeFmt.format(Date(snippet.timestampMs))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (isSafeUrl) {
                                                IconButton(
                                                    onClick = {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(snippet.text.trim())))
                                                        }
                                                    },
                                                ) {
                                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open link", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cb?.setPrimaryClip(ClipData.newPlainText("kiraDrop snippet", snippet.text))
                                                    viewModel.showBanner("Copied snippet")
                                                },
                                            ) {
                                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Copy snippet", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    viewModel.sendMeshMessage(snippet.text, targetFingerprint, ephemeralTimer, activeChannel)
                                                    showClipboardSheet = false
                                                },
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send snippet to chat", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { viewModel.deleteClipboardSnippet(snippet.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete snippet", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePollDialog) {
        var pollQuestion by remember { mutableStateOf("") }
        var opt1 by remember { mutableStateOf("") }
        var opt2 by remember { mutableStateOf("") }
        var opt3 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePollDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Create Offline Poll") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pollQuestion,
                        onValueChange = { pollQuestion = it.take(120) },
                        label = { Text("Question") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("poll_question_input"),
                    )
                    OutlinedTextField(
                        value = opt1,
                        onValueChange = { opt1 = it.take(60) },
                        label = { Text("Option 1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("poll_option1_input"),
                    )
                    OutlinedTextField(
                        value = opt2,
                        onValueChange = { opt2 = it.take(60) },
                        label = { Text("Option 2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("poll_option2_input"),
                    )
                    OutlinedTextField(
                        value = opt3,
                        onValueChange = { opt3 = it.take(60) },
                        label = { Text("Option 3 (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val opts = listOf(opt1, opt2, opt3).map { it.trim() }.filter { it.isNotEmpty() }
                Button(
                    onClick = {
                        viewModel.sendMeshPoll(pollQuestion.trim(), opts, targetFingerprint, activeChannel)
                        showCreatePollDialog = false
                    },
                    enabled = pollQuestion.isNotBlank() && opts.size >= 2,
                    modifier = Modifier.testTag("poll_send_button"),
                ) { Text("Send Poll") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePollDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showSnippetsDialog) {
        var snippetTitle by remember { mutableStateOf("") }
        var snippetBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSnippetsDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Quick Snippets & Templates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (quickSnippets.isEmpty()) {
                        Text(
                            text = "Save reusable messages to insert or send with one tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(190.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(quickSnippets, key = { it.id }) { s ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            draft = if (draft.isBlank()) s.body else "$draft ${s.body}"
                                            showSnippetsDialog = false
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(s.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = { viewModel.deleteQuickSnippet(s.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete snippet", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = snippetTitle,
                        onValueChange = { snippetTitle = it.take(40) },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = snippetBody,
                        onValueChange = { snippetBody = it.take(1000) },
                        label = { Text("Template message") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addQuickSnippet(snippetTitle, snippetBody)
                        snippetTitle = ""
                        snippetBody = ""
                    },
                    enabled = snippetBody.isNotBlank(),
                ) { Text("Save New") }
            },
            dismissButton = {
                TextButton(onClick = { showSnippetsDialog = false }) { Text("Close") }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MeshPollCard(
    senderAlias: String,
    timeText: String,
    poll: com.example.core.mesh.MeshPollPayload,
    tally: com.example.core.mesh.MeshPollTally,
    onVote: (Int) -> Unit,
    onLongPress: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
            .testTag("mesh_poll_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$senderAlias · Poll",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "$timeText · ${tally.totalVotes} vote${if (tally.totalVotes == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = poll.question,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            poll.options.forEachIndexed { idx, label ->
                val count = tally.counts[idx] ?: 0
                val pct = if (tally.totalVotes > 0) count.toFloat() / tally.totalVotes.toFloat() else 0f
                val isMine = tally.myVoteIndex == idx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onVote(idx) }
                        .testTag("poll_vote_option_$idx"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                text = "$count (${(pct * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MeshBubble(
    msg: MeshMessageEntity,
    selfAlias: String,
    timeText: String,
    isPlayingVoice: Boolean,
    playbackProgress: Float = 0f,
    onSeekVoice: (Float) -> Unit = {},
    multiSelectMode: Boolean,
    isSelected: Boolean,
    onToggleVoice: () -> Unit,
    onSwipeReply: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val align = if (msg.isOutgoing) Alignment.End else Alignment.Start
    val bubbleColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
    else if (msg.isOutgoing) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerLow
    val textColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
    else if (msg.isOutgoing) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val hopLabel = when {
        msg.isOutgoing -> if (msg.targetFingerprint.isBlank()) "Broadcast" else "Direct"
        msg.hopCount > 0 -> "Relayed · ${msg.hopCount} hop${if (msg.hopCount > 1) "s" else ""}"
        msg.targetFingerprint.isNotBlank() -> "Direct"
        else -> "LAN Mesh"
    }
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (msg.isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (msg.isOutgoing) 4.dp else 18.dp,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(msg.msgId, multiSelectMode) {
                if (multiSelectMode) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragOffset.value >= 120f) onSwipeReply()
                        scope.launch { dragOffset.animateTo(0f, spring()) }
                    },
                    onDragCancel = { scope.launch { dragOffset.animateTo(0f, spring()) } },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (dragOffset.value + dragAmount).coerceIn(0f, 160f)
                        scope.launch { dragOffset.snapTo(next) }
                    },
                )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start,
    ) {
        if (multiSelectMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onTap() },
            )
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) },
            horizontalAlignment = align,
        ) {
            Surface(
                shape = bubbleShape,
                color = bubbleColor,
                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(bubbleShape)
                    .combinedClickable(onClick = onTap, onLongClick = onLongPress)
                    .testTag("mesh_message_bubble"),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = if (msg.isOutgoing) selfAlias else msg.senderAlias,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (msg.isPinned) {
                            Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (msg.attachmentType == "IMAGE" && msg.attachmentPath.isNotBlank()) {
                        AsyncImage(
                            model = File(msg.attachmentPath),
                            contentDescription = "Mesh photo attachment",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(172.dp).clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                    } else if (msg.attachmentType == "VOICE" && msg.attachmentPath.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                            modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleVoice).testTag("mesh_voice_play_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(if (isPlayingVoice) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = if (isPlayingVoice) "Stop voice note" else "Play voice note", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = textColor.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                                Text("${msg.attachmentDurationSec.coerceAtLeast(1)}s", style = MaterialTheme.typography.labelMedium, color = textColor)
                            }
                        }
                        if (isPlayingVoice) {
                            Slider(
                                value = playbackProgress.coerceIn(0f, 1f),
                                onValueChange = onSeekVoice,
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp).testTag("mesh_voice_scrubber"),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    if (msg.text.isNotBlank()) {
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = textColor)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (msg.isStarred) Icon(Icons.Rounded.Star, contentDescription = "Starred", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                        if (msg.isEncrypted) Icon(Icons.Rounded.Lock, contentDescription = "End-to-end encrypted", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                        if (msg.burnAfterRead) Icon(Icons.Rounded.LocalFireDepartment, contentDescription = "Burn after read", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                        else if (msg.expiresAtMs > 0L) Icon(Icons.Rounded.Timer, contentDescription = "Disappearing message", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(12.dp))
                        Text(
                            text = buildString {
                                if (msg.channelName.isNotBlank()) append("#${msg.channelName} · ")
                                append("$timeText · $hopLabel")
                                if (msg.isEdited) append(" · edited")
                                if (msg.isEncrypted) append(" · E2E")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.65f),
                        )
                        if (msg.isOutgoing) {
                            when {
                                msg.isPending -> Icon(Icons.Rounded.Schedule, contentDescription = "Queued", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(13.dp))
                                msg.isRead -> Icon(Icons.Rounded.DoneAll, contentDescription = "Delivered and acknowledged", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                else -> Icon(Icons.Rounded.Done, contentDescription = "Sent", tint = textColor.copy(alpha = 0.6f), modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
            if (msg.reaction.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.padding(top = 2.dp, start = 8.dp, end = 8.dp).clip(CircleShape).clickable(onClick = onLongPress),
                ) {
                    Text(text = msg.reaction, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun MeshToolTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

