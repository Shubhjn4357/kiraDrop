package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.material.icons.rounded.Description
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
import androidx.compose.material.icons.rounded.QrCodeScanner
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RecordVoiceOver
import com.example.ui.components.KiraBottomDrawer
import com.example.ui.components.QrScannerDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.example.ui.components.AnimatedDeliveryStatusIcon
import com.example.ui.components.AutocompleteSuggestion
import com.example.ui.components.BouncingTypingBubble
import com.example.ui.components.BurnDissolveParticleOverlay
import com.example.ui.components.ChatFilterPillRow
import com.example.ui.components.ChatFilterType
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.DateDividerPill
import com.example.ui.components.FloatingEmojiBurst
import com.example.ui.components.GeohashAreaPinCard
import com.example.ui.components.LiveActivityQuickBanner
import com.example.ui.components.MediaLightboxDialog
import com.example.ui.components.MentionAutocompleteTray
import com.example.ui.components.MeshChannelDrawerSheet
import com.example.ui.components.PeerProfileCardDialog
import com.example.ui.components.BookmarkCollection
import com.example.ui.components.BookmarkCollectionChips
import com.example.ui.components.CustomEmojiPickerDialog
import com.example.ui.components.PinnedCarouselBanner
import com.example.ui.components.PrivacySafeLinkPreviewCard
import com.example.ui.components.ScheduleSendDialog
import com.example.ui.components.ScheduledMessageBanner
import com.example.ui.components.channelAccentColor
import com.example.ui.components.kiraPressScale
import com.example.ui.components.RichLinkPill
import com.example.ui.components.ScrollToBottomPill
import com.example.ui.components.ThreadSheetDialog
import com.example.ui.components.UnreadDividerLine
import com.example.ui.components.ChatLockPrefs
import com.example.ui.components.DocumentPreviewSheet
import com.example.ui.components.DrawerFolderFilter
import com.example.ui.components.LockedChatsPinDialog
import com.example.ui.components.PeerStatusNote
import com.example.ui.components.PhotoAlbumGrid
import com.example.ui.components.PostStatusDialog
import com.example.ui.components.PresenceTypingBubble
import com.example.ui.components.ViewOnceBlurredImagePill
import com.example.ui.components.ViewStatusDialog
import com.example.ui.components.formatChatDateDivider
import com.example.ui.components.warmContourBackground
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    var showTopology by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var ephemeralTimer by remember { mutableStateOf(EphemeralTimer.OFF) }
    var exportMenuOpen by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var showSnippetsDialog by remember { mutableStateOf(false) }
    var waveformBars by remember { mutableStateOf(List(20) { 0.14f }) }
    var voicePlaybackProgress by remember { mutableStateOf(0f) }
    var walkieMode by remember { mutableStateOf(false) }
    var pttPressed by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var lightboxImagePath by remember { mutableStateOf<String?>(null) }
    var burstEmoji by remember { mutableStateOf("") }
    var burstTrigger by remember { mutableIntStateOf(0) }
    var burnParticleTrigger by remember { mutableIntStateOf(0) }
    var sendMenuOpen by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(ChatFilterType.ALL) }
    var bookmarkCollection by remember { mutableStateOf(BookmarkCollection.ALL) }
    var emojiPickerTargetMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var voiceLocked by remember { mutableStateOf(false) }
    var voiceElapsedSec by remember { mutableIntStateOf(0) }
    var threadRootMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var profileTargetMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var unreadAnchorMsgId by remember { mutableStateOf<String?>(null) }
    var highlightedMsgId by remember { mutableStateOf<String?>(null) }
    var drawerFolderFilter by remember { mutableStateOf(DrawerFolderFilter.ALL) }
    var lockedRoomKeys by remember(context) { mutableStateOf(ChatLockPrefs.getLockedRooms(context)) }
    var isLockedFolderUnlocked by remember { mutableStateOf(false) }
    var showLockedPinDialog by remember { mutableStateOf(false) }
    var pendingLockRoomKey by remember { mutableStateOf<String?>(null) }
    var lockedPinError by remember { mutableStateOf<String?>(null) }
    var selfStatusNote by remember { mutableStateOf("") }
    var showPostStatusDialog by remember { mutableStateOf(false) }
    var viewingStatusNote by remember { mutableStateOf<PeerStatusNote?>(null) }
    var previewDocumentMsg by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var burnOnLightboxDismiss by remember { mutableStateOf<MeshMessageEntity?>(null) }
    var voiceAutoQueue by remember { mutableStateOf(true) }
    var lastPlayingVoicePath by remember { mutableStateOf<String?>(null) }
    var manualStopVoice by remember { mutableStateOf(false) }
    var voiceCancelDragOffset by remember { mutableFloatStateOf(0f) }
    val voicePlaybackSpeed by viewModel.voicePlaybackSpeed.collectAsStateWithLifecycle()
    val scheduledMessages by viewModel.scheduledMessages.collectAsStateWithLifecycle()
    val currentTargetFp by rememberUpdatedState(targetFingerprint)
    val currentEphemeralTimer by rememberUpdatedState(ephemeralTimer)
    val currentChannel by rememberUpdatedState(activeChannel)

    var safetyTargetPeer by remember { mutableStateOf<PeerDevice?>(null) }
    var soundTargetPeer by remember { mutableStateOf<PeerDevice?>(null) }
    var pendingMicAction by remember { mutableStateOf("voice") }
    var callMenuOpen by remember { mutableStateOf(false) }
    var pendingCallIsVideo by remember { mutableStateOf<Boolean?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val wantVideo = pendingCallIsVideo ?: true
        pendingCallIsVideo = null
        if (micGranted) {
            val peer = peers.firstOrNull { it.fingerprint == currentTargetFp }
            val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            viewModel.startCall(
                peerAlias = peer?.alias.orEmpty(),
                peerFingerprint = currentTargetFp,
                channelName = currentChannel,
                isVideo = wantVideo && camGranted,
            )
        } else {
            viewModel.showBanner("Microphone permission is needed to place a call")
        }
    }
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

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            voiceElapsedSec = 0
            while (isRecordingVoice) {
                delay(1000L)
                voiceElapsedSec++
            }
        } else {
            voiceLocked = false
            voiceElapsedSec = 0
        }
    }

    val filtered = remember(messages, targetFingerprint, activeChannel, showStarredOnly, searchQuery, activeFilter, bookmarkCollection) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        messages.filter { msg ->
            if (com.example.core.mesh.MeshPollCodec.isVotePacket(msg.text)) return@filter false
            val matchesConversation = when {
                showStarredOnly -> true
                targetFingerprint.isNotBlank() ->
                    msg.senderFingerprint == targetFingerprint || msg.targetFingerprint == targetFingerprint
                activeChannel.isNotBlank() ->
                    msg.channelName == activeChannel
                else ->
                    msg.channelName.isBlank() && msg.targetFingerprint.isBlank()
            }
            val matchesStar = !showStarredOnly || msg.isStarred
            val matchesBookmark = !showStarredOnly || when (bookmarkCollection) {
                BookmarkCollection.ALL -> true
                BookmarkCollection.MEDIA -> msg.attachmentType.isNotBlank()
                BookmarkCollection.LINKS -> msg.text.contains("http://", ignoreCase = true) || msg.text.contains("https://", ignoreCase = true)
                BookmarkCollection.CODE -> msg.text.contains("```")
                BookmarkCollection.POLLS -> com.example.core.mesh.MeshPollCodec.decodePoll(msg.text) != null
                BookmarkCollection.NOTES -> msg.attachmentType.isBlank() && !msg.text.contains("http://", ignoreCase = true) && !msg.text.contains("https://", ignoreCase = true) && !msg.text.contains("```") && com.example.core.mesh.MeshPollCodec.decodePoll(msg.text) == null
            }
            val matchesFilter = when (activeFilter) {
                ChatFilterType.ALL -> true
                ChatFilterType.MEDIA -> msg.attachmentType.isNotBlank()
                ChatFilterType.LINKS -> msg.text.contains("http://", ignoreCase = true) || msg.text.contains("https://", ignoreCase = true)
                ChatFilterType.PINS -> msg.isPinned
                ChatFilterType.POLLS -> com.example.core.mesh.MeshPollCodec.decodePoll(msg.text) != null
            }
            val matchesQuery = q.isEmpty() ||
                msg.text.lowercase(Locale.getDefault()).contains(q) ||
                msg.senderAlias.lowercase(Locale.getDefault()).contains(q)
            matchesConversation && matchesStar && matchesBookmark && matchesFilter && matchesQuery
        }
    }

    val autocompleteSuggestions = remember(draft, peers, meshChannels) {
        val lastToken = draft.substringAfterLast(" ")
        when {
            lastToken.startsWith("@") && lastToken.length >= 1 -> {
                val query = lastToken.removePrefix("@").lowercase()
                peers.filter { query.isEmpty() || it.alias.lowercase().contains(query) }
                    .map {
                        AutocompleteSuggestion(
                            label = "@${it.alias}",
                            insertText = "@${it.alias} ",
                            isChannel = false,
                            subtitle = if (it.meshPublicKey.isNotBlank()) "Online · E2E" else "Online",
                        )
                    }
            }
            lastToken.startsWith("#") && lastToken.length >= 1 -> {
                val query = lastToken.removePrefix("#").lowercase()
                (listOf("general") + meshChannels.map { it.name })
                    .distinct()
                    .filter { query.isEmpty() || it.lowercase().contains(query) }
                    .map {
                        val isGeo = Geohash.isGeohashChannel(it)
                        val display = if (isGeo) Geohash.displayHash(it) else it
                        AutocompleteSuggestion(
                            label = "#$display",
                            insertText = "#$display ",
                            isChannel = true,
                            subtitle = if (isGeo) "Online geohash room" else "LAN channel",
                        )
                    }
            }
            else -> emptyList()
        }
    }

    val channelMessageCounts = remember(messages) {
        messages
            .filter { !com.example.core.mesh.MeshPollCodec.isVotePacket(it.text) && it.targetFingerprint.isBlank() }
            .groupingBy { it.channelName }
            .eachCount()
    }
    val peerMessageCounts = remember(messages) {
        messages
            .filter { !com.example.core.mesh.MeshPollCodec.isVotePacket(it.text) && it.targetFingerprint.isNotBlank() }
            .groupingBy { if (it.isOutgoing) it.targetFingerprint else it.senderFingerprint }
            .eachCount()
    }
    val showScrollToBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 4 && lastVisible < info.totalItemsCount - 2
        }
    }

    val visibleTypingNames = remember(typingPeers, targetFingerprint) {
        if (targetFingerprint.isBlank()) typingPeers.values.toList()
        else typingPeers[targetFingerprint]?.let { listOf(it) }.orEmpty()
    }

    LaunchedEffect(Unit) { viewModel.markMeshRead() }
    LaunchedEffect(activeChannel, targetFingerprint) {
        unreadAnchorMsgId = null
        activeFilter = ChatFilterType.ALL
    }
    LaunchedEffect(filtered.size, activeChannel, targetFingerprint) {
        if (filtered.isNotEmpty() && searchQuery.isBlank() && !multiSelectMode) {
            val newest = filtered.last()
            if (!newest.isOutgoing && unreadAnchorMsgId == null && showScrollToBottom) {
                unreadAnchorMsgId = newest.msgId
            }
            if (!showScrollToBottom) {
                listState.animateScrollToItem(filtered.size - 1)
            }
        }
    }
    LaunchedEffect(highlightedMsgId) {
        if (highlightedMsgId != null) {
            delay(1400L)
            highlightedMsgId = null
        }
    }
    LaunchedEffect(playingVoicePath) {
        val prevPath = lastPlayingVoicePath
        lastPlayingVoicePath = playingVoicePath
        if (prevPath != null && playingVoicePath == null && voiceAutoQueue && !manualStopVoice) {
            val voiceMsgs = filtered.filter { it.attachmentType == "VOICE" && it.attachmentPath.isNotBlank() }
            val idx = voiceMsgs.indexOfFirst { it.attachmentPath == prevPath }
            if (idx >= 0 && idx + 1 < voiceMsgs.size) {
                viewModel.toggleVoiceNotePlayback(voiceMsgs[idx + 1].attachmentPath)
            }
        }
        if (playingVoicePath != null) manualStopVoice = false
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !multiSelectMode,
        drawerContent = {
            val drawerPeerStatuses = remember(peers) {
                peers.filter { !it.alias.isNullOrBlank() && it.meshPublicKey.isNotBlank() }.take(8).map {
                    PeerStatusNote(
                        id = it.fingerprint,
                        author = it.alias,
                        text = "Online on Wi-Fi mesh · Tap to message or call",
                    )
                }
            }
            MeshChannelDrawerSheet(
                peers = peers,
                trustedPeers = trustedPeers,
                meshChannels = meshChannels,
                activeChannel = activeChannel,
                targetFingerprint = targetFingerprint,
                showStarredOnly = showStarredOnly,
                hasStarred = hasStarred,
                channelMessageCounts = channelMessageCounts,
                peerMessageCounts = peerMessageCounts,
                geohashRelayStates = geohashRelayStates,
                folderFilter = drawerFolderFilter,
                onSelectFolder = { drawerFolderFilter = it },
                lockedRoomKeys = lockedRoomKeys,
                isLockedFolderUnlocked = isLockedFolderUnlocked,
                onClickLockedFolder = {
                    if (isLockedFolderUnlocked) {
                        isLockedFolderUnlocked = false
                        if (activeChannel in lockedRoomKeys) activeChannel = ""
                    } else {
                        pendingLockRoomKey = null
                        lockedPinError = null
                        showLockedPinDialog = true
                    }
                },
                selfAlias = selfAlias,
                selfStatus = selfStatusNote,
                peerStatuses = drawerPeerStatuses,
                onPostStatus = {
                    scope.launch { drawerState.close() }
                    showPostStatusDialog = true
                },
                onViewStatus = { note ->
                    scope.launch { drawerState.close() }
                    viewingStatusNote = note
                },
                onSelectGeneral = {
                    activeChannel = ""
                    targetFingerprint = ""
                    showStarredOnly = false
                    replyTargetMsg = null
                    scope.launch { drawerState.close() }
                },
                onSelectChannel = { name ->
                    activeChannel = name
                    targetFingerprint = ""
                    showStarredOnly = false
                    replyTargetMsg = null
                    scope.launch { drawerState.close() }
                },
                onManageChannel = { ch ->
                    manageChannel = ch
                },
                onSelectPeer = { peer ->
                    targetFingerprint = peer.fingerprint
                    activeChannel = ""
                    showStarredOnly = false
                    replyTargetMsg = null
                    scope.launch { drawerState.close() }
                },
                onToggleStarred = {
                    showStarredOnly = !showStarredOnly
                    scope.launch { drawerState.close() }
                },
                onCreateChannel = {
                    channelDraft = ""
                    showCreateChannelDialog = true
                    scope.launch { drawerState.close() }
                },
                onJoinGeohash = {
                    showGeohashDialog = true
                    scope.launch { drawerState.close() }
                },
                onOpenWalkie = {
                    scope.launch { drawerState.close() }
                    viewModel.openWalkieScreen(
                        channelName = activeChannel,
                        targetFingerprint = targetFingerprint,
                        targetLabel = selectedPeer?.alias ?: activeChannel.ifBlank { "general" },
                    )
                },
            )
        },
    ) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .warmContourBackground(
                channelAccentColor(
                    key = targetFingerprint.ifBlank { activeChannel },
                    defaultPrimary = MaterialTheme.colorScheme.primary,
                ),
            )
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
                    val ownedSelectedCount = messages.count { it.msgId in selectedIds && viewModel.canDeleteMessage(it) }
                    IconButton(
                        onClick = {
                            val chosen = messages.filter { it.msgId in selectedIds }
                            viewModel.deleteMeshMessages(chosen)
                            multiSelectMode = false
                            selectedIds = emptySet()
                        },
                        enabled = ownedSelectedCount > 0,
                        modifier = Modifier.testTag("mesh_bulk_delete_button"),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete selected",
                            tint = if (ownedSelectedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Smooth filled drawer toggle (Discord-style channel menu)
                    Surface(
                        onClick = { scope.launch { drawerState.open() } },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp).testTag("mesh_drawer_toggle_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open channels menu",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    // Properly aligned unified active Channel / DM pill
                    val isGeoActive = Geohash.isGeohashChannel(activeChannel)
                    val activePillLabel = when {
                        showStarredOnly -> "starred"
                        targetFingerprint.isNotBlank() -> selectedPeer?.alias ?: "Direct"
                        isGeoActive -> Geohash.displayHash(activeChannel)
                        activeChannel.isNotBlank() -> activeChannel
                        else -> "general"
                    }
                    val activePillSub = when {
                        showStarredOnly -> "Saved messages"
                        targetFingerprint.isNotBlank() -> if (selectedPeerVerified) "E2E · Verified" else "Direct E2E"
                        isGeoActive -> {
                            val st = geohashRelayStates[Geohash.displayHash(activeChannel)] ?: RelayConnState.OFFLINE
                            if (st == RelayConnState.CONNECTED) "Live relay" else "Online geohash"
                        }
                        else -> if (peers.isEmpty()) "Listening · 0 nodes" else "${peers.size} node(s) · 3-hop"
                    }
                    Surface(
                        onClick = { scope.launch { drawerState.open() } },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_active_channel_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        showStarredOnly -> Icons.Rounded.Star
                                        isGeoActive -> Icons.Rounded.Public
                                        targetFingerprint.isNotBlank() -> Icons.Rounded.Lock
                                        else -> Icons.Rounded.Tag
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activePillLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = activePillSub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Switch channel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    // WhatsApp-style combined Voice & Video call menu + QR scan
                    Box {
                        Surface(
                            onClick = { callMenuOpen = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.height(48.dp).testTag("mesh_call_menu_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = "Call options",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(19.dp),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = callMenuOpen,
                            onDismissRequest = { callMenuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Voice call") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    callMenuOpen = false
                                    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        viewModel.startCall(
                                            peerAlias = selectedPeer?.alias.orEmpty(),
                                            peerFingerprint = targetFingerprint,
                                            channelName = activeChannel,
                                            isVideo = false,
                                        )
                                    } else {
                                        pendingCallIsVideo = false
                                        callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                    }
                                },
                                modifier = Modifier.testTag("mesh_voice_call_button"),
                            )
                            DropdownMenuItem(
                                text = { Text("Video call") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    callMenuOpen = false
                                    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic && hasCam) {
                                        viewModel.startCall(
                                            peerAlias = selectedPeer?.alias.orEmpty(),
                                            peerFingerprint = targetFingerprint,
                                            channelName = activeChannel,
                                            isVideo = true,
                                        )
                                    } else {
                                        pendingCallIsVideo = true
                                        callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                                    }
                                },
                                modifier = Modifier.testTag("mesh_video_call_button"),
                            )
                        }
                    }
                    Surface(
                        onClick = { showQrScanner = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp).testTag("mesh_scan_qr_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = "Scan QR code",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Box {
                        Surface(
                            onClick = { exportMenuOpen = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(48.dp).testTag("mesh_more_menu_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More chat options",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        DropdownMenu(expanded = exportMenuOpen, onDismissRequest = { exportMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (showSearch) "Hide search" else "Search messages") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                onClick = {
                                    exportMenuOpen = false
                                    showSearch = !showSearch
                                    if (!showSearch) searchQuery = ""
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Create poll") },
                                leadingIcon = { Icon(Icons.Rounded.Poll, contentDescription = null) },
                                onClick = {
                                    exportMenuOpen = false
                                    showCreatePollDialog = true
                                },
                            )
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
                                if (viewModel.canDeleteChannel(currentChEntity)) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (Geohash.isGeohashChannel(currentChEntity.name)) "Leave #${Geohash.displayHash(currentChEntity.name)}"
                                                else stringResource(R.string.mesh_delete_channel, currentChEntity.name),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            exportMenuOpen = false
                                            viewModel.deleteMeshChannel(currentChEntity.name)
                                            activeChannel = ""
                                        },
                                    )
                                }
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

            // In-chat Search bar + Quick Filter pills (All / Media / Links / Pins / Polls)
            AnimatedVisibility(visible = showSearch) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextField(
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
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("mesh_search_input"),
                    )
                    ChatFilterPillRow(selected = activeFilter, onSelect = { activeFilter = it })
                }
            }

            // Bookmark collections bar when browsing Starred messages
            AnimatedVisibility(visible = showStarredOnly) {
                BookmarkCollectionChips(selected = bookmarkCollection, onSelect = { bookmarkCollection = it })
            }

            // Scheduled messages queue pill
            AnimatedVisibility(visible = scheduledMessages.isNotEmpty()) {
                ScheduledMessageBanner(
                    count = scheduledMessages.size,
                    nextLabel = scheduledMessages.firstOrNull()?.label.orEmpty(),
                    onCancelAll = { viewModel.cancelAllScheduledMessages() },
                )
            }

            // Collapsible swipeable carousel for all pinned messages in this room
            val roomPinned = remember(filtered) { filtered.filter { it.isPinned }.reversed() }
            AnimatedVisibility(visible = roomPinned.isNotEmpty() && !multiSelectMode) {
                PinnedCarouselBanner(
                    pinnedMessages = roomPinned,
                    selfAlias = selfAlias,
                    onJumpTo = { pMsg ->
                        val idx = filtered.indexOfFirst { it.msgId == pMsg.msgId }
                        if (idx >= 0) {
                            highlightedMsgId = pMsg.msgId
                            scope.launch { listState.animateScrollToItem(idx) }
                        }
                    },
                )
            }

            AnimatedVisibility(visible = showTopology && !showSearch) {
                MeshTopologyMap(
                    selfAlias = selfAlias,
                    peers = peers,
                    pendingQueueCount = pendingQueueCount,
                    bleNearbyCount = bleNearbyCount,
                    modifier = Modifier.padding(bottom = 6.dp),
                    onPeerTap = { peer ->
                        targetFingerprint = peer.fingerprint
                        activeChannel = ""
                        showStarredOnly = false
                        viewModel.showBanner("Opened direct chat with ${peer.alias}")
                    },
                )
            }

            // Channels & DMs now live inside the smooth Discord-style side drawer!
            val walkieLiveNow by viewModel.walkieLiveState.collectAsStateWithLifecycle()
            AnimatedVisibility(visible = walkieLiveNow.isReceiving || walkieLiveNow.isTalking) {
                LiveActivityQuickBanner(
                    label = if (walkieLiveNow.isReceiving) {
                        "${walkieLiveNow.activeSpeakerAlias.ifBlank { "Nearby" }} is live on Walkie-Talkie"
                    } else {
                        "Walkie-Talkie live session active"
                    },
                    isReceiving = walkieLiveNow.isReceiving,
                    onClick = {
                        viewModel.openWalkieScreen(
                            channelName = activeChannel,
                            targetFingerprint = targetFingerprint,
                            targetLabel = selectedPeer?.alias ?: activeChannel.ifBlank { "general" },
                        )
                    },
                )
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
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = "$activeChannel|$targetFingerprint|$showStarredOnly",
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "roomCrossfade",
                    ) { _ ->
                        val albumSkipIndices = remember(filtered) {
                            val skip = mutableSetOf<Int>()
                            var i = 0
                            while (i < filtered.size) {
                                val m = filtered[i]
                                if (m.attachmentType == "IMAGE" && m.attachmentPath.isNotBlank() && !m.burnAfterRead && m.text.isBlank()) {
                                    var j = i + 1
                                    while (j < filtered.size) {
                                        val n = filtered[j]
                                        if (n.attachmentType == "IMAGE" && n.attachmentPath.isNotBlank() && !n.burnAfterRead && n.text.isBlank() &&
                                            n.isOutgoing == m.isOutgoing && n.senderFingerprint == m.senderFingerprint &&
                                            (n.timestampMs - m.timestampMs) in 0..60_000L
                                        ) {
                                            skip.add(j)
                                            j++
                                        } else break
                                    }
                                    i = j
                                } else {
                                    i++
                                }
                            }
                            skip
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                        ) {
                            items(filtered.size, key = { idx -> filtered[idx].msgId }) { idx ->
                                if (idx in albumSkipIndices) return@items
                                val msg = filtered[idx]
                                val albumImages = if (msg.attachmentType == "IMAGE" && msg.attachmentPath.isNotBlank() && !msg.burnAfterRead && msg.text.isBlank()) {
                                    val list = mutableListOf(msg.attachmentPath)
                                    var j = idx + 1
                                    while (j < filtered.size && j in albumSkipIndices) {
                                        list.add(filtered[j].attachmentPath)
                                        j++
                                    }
                                    list
                                } else emptyList()
                                val prev = if (idx > 0) filtered[idx - 1] else null
                                val dateLabel = formatChatDateDivider(msg.timestampMs)
                                val prevDateLabel = prev?.let { formatChatDateDivider(it.timestampMs) }
                                val showDateDivider = prevDateLabel != dateLabel
                                val showUnreadDivider = unreadAnchorMsgId == msg.msgId
                                val groupedWithPrev = prev != null && !showDateDivider && !showUnreadDivider &&
                                    prev.isOutgoing == msg.isOutgoing &&
                                    prev.senderFingerprint == msg.senderFingerprint &&
                                    (msg.timestampMs - prev.timestampMs) in 0..180_000L

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem()
                                        .padding(top = if (groupedWithPrev) 2.dp else 8.dp),
                                ) {
                                    if (showDateDivider) {
                                        DateDividerPill(label = dateLabel)
                                    }
                                    if (showUnreadDivider) {
                                        UnreadDividerLine()
                                    }
                                    val isSelected = msg.msgId in selectedIds
                                    val poll = remember(msg.text) { com.example.core.mesh.MeshPollCodec.decodePoll(msg.text) }
                                    if (poll != null) {
                                        val tally = pollTallies[poll.pollId] ?: com.example.core.mesh.MeshPollTally(emptyMap(), 0, null)
                                        MeshPollCard(
                                            senderAlias = if (msg.isOutgoing) selfAlias else msg.senderAlias,
                                            timeText = timeFmt.format(Date(msg.timestampMs)),
                                            poll = poll,
                                            tally = tally,
                                            onVote = { voteIdx ->
                                                viewModel.sendMeshPollVote(poll.pollId, voteIdx, targetFingerprint, activeChannel)
                                            },
                                            onLongPress = { actionTargetMsg = msg },
                                        )
                                    } else {
                                        MeshBubble(
                                            msg = msg,
                                            selfAlias = selfAlias,
                                            timeText = timeFmt.format(Date(msg.timestampMs)),
                                            groupedWithPrev = groupedWithPrev,
                                            albumImages = if (albumImages.size >= 2) albumImages else emptyList(),
                                            isHighlighted = highlightedMsgId == msg.msgId,
                                            isPlayingVoice = playingVoicePath == msg.attachmentPath && msg.attachmentPath.isNotBlank(),
                                            playbackProgress = if (playingVoicePath == msg.attachmentPath && msg.attachmentPath.isNotBlank()) voicePlaybackProgress else 0f,
                                            playbackSpeed = voicePlaybackSpeed,
                                            voiceAutoQueue = voiceAutoQueue,
                                            onToggleVoiceAutoQueue = { voiceAutoQueue = !voiceAutoQueue },
                                            onCycleSpeed = {
                                                val nextSpeed = when {
                                                    voicePlaybackSpeed < 1.25f -> 1.5f
                                                    voicePlaybackSpeed < 1.75f -> 2.0f
                                                    else -> 1.0f
                                                }
                                                viewModel.setVoicePlaybackSpeed(nextSpeed)
                                            },
                                            onSeekVoice = { frac ->
                                                voicePlaybackProgress = frac
                                                viewModel.seekVoicePlayback(frac)
                                            },
                                            multiSelectMode = multiSelectMode,
                                            isSelected = isSelected,
                                            onToggleVoice = {
                                                if (playingVoicePath == msg.attachmentPath) manualStopVoice = true
                                                viewModel.toggleVoiceNotePlayback(msg.attachmentPath)
                                            },
                                            onOpenImage = { path ->
                                                if (msg.burnAfterRead && !msg.isOutgoing) burnOnLightboxDismiss = msg
                                                lightboxImagePath = path
                                            },
                                            onPreviewDocument = { previewDocumentMsg = msg },
                                            onSenderClick = {
                                                if (!msg.isOutgoing && msg.senderFingerprint.isNotBlank()) {
                                                    profileTargetMsg = msg
                                                }
                                            },
                                            onQuoteClick = { snippet ->
                                                val matchIdx = filtered.indexOfFirst {
                                                    it.msgId != msg.msgId && it.text.contains(snippet, ignoreCase = true)
                                                }
                                                if (matchIdx >= 0) {
                                                    highlightedMsgId = filtered[matchIdx].msgId
                                                    scope.launch { listState.animateScrollToItem(matchIdx) }
                                                }
                                            },
                                            onJoinGeohashPin = { hash ->
                                                val joined = viewModel.joinGeohashChannel(hash)
                                                if (joined != null) {
                                                    activeChannel = joined
                                                    targetFingerprint = ""
                                                }
                                            },
                                            onSwipeReply = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                replyTargetMsg = msg
                                            },
                                            onDoubleTapReact = {
                                                viewModel.setMeshMessageReaction(msg, "❤️")
                                                burstEmoji = "❤️"
                                                burstTrigger++
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onTap = {
                                                if (multiSelectMode) {
                                                    selectedIds = if (isSelected) selectedIds - msg.msgId else selectedIds + msg.msgId
                                                } else if (msg.burnAfterRead && !msg.isOutgoing) {
                                                    burnParticleTrigger++
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                    }

                    ScrollToBottomPill(
                        visible = showScrollToBottom,
                        unreadCount = 0,
                        onClick = {
                            unreadAnchorMsgId = null
                            if (filtered.isNotEmpty()) {
                                scope.launch { listState.animateScrollToItem(filtered.size - 1) }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 10.dp),
                    )
                    FloatingEmojiBurst(emoji = burstEmoji, triggerKey = burstTrigger)
                    BurnDissolveParticleOverlay(triggerKey = burnParticleTrigger)
                }
            }

            // Animated rich presence typing/recording/sending indicator bubble
            AnimatedVisibility(visible = visibleTypingNames.isNotEmpty()) {
                PresenceTypingBubble(
                    who = visibleTypingNames.firstOrNull().orEmpty(),
                    mode = if (visibleTypingNames.any { it.contains("record", ignoreCase = true) }) "recording" else "typing",
                )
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
                                    .clickable {
                                        viewModel.openWalkieScreen(
                                            channelName = activeChannel,
                                            targetFingerprint = targetFingerprint,
                                            targetLabel = selectedPeer?.alias ?: activeChannel.ifBlank { "ALL" },
                                        )
                                    }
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

            // Live recording waveform strip with interactive slide-to-cancel & popping trash animation
            AnimatedVisibility(visible = isRecordingVoice) {
                val cancelProgress = (-voiceCancelDragOffset / 140f).coerceIn(0f, 1f)
                val trashScale by animateFloatAsState(
                    targetValue = 1f + cancelProgress * 0.55f,
                    label = "trashScale",
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (cancelProgress > 0.7f) MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .offset { IntOffset(voiceCancelDragOffset.roundToInt(), 0) }
                        .pointerInput(isRecordingVoice) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (voiceCancelDragOffset <= -110f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.cancelVoiceNoteRecording()
                                    }
                                    voiceCancelDragOffset = 0f
                                },
                                onDragCancel = { voiceCancelDragOffset = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    voiceCancelDragOffset = (voiceCancelDragOffset + dragAmount).coerceIn(-160f, 0f)
                                },
                            )
                        }
                        .testTag("mesh_recording_waveform"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (cancelProgress > 0.15f) Icons.Rounded.DeleteOutline
                            else if (voiceLocked) Icons.Rounded.Lock else Icons.Rounded.Mic,
                            contentDescription = "Recording",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = trashScale
                                    scaleY = trashScale
                                },
                        )
                        Text(
                            text = if (cancelProgress > 0.7f) "Release to cancel"
                            else String.format(Locale.getDefault(), "%02d:%02d", voiceElapsedSec / 60, voiceElapsedSec % 60),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error,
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
                        if (!voiceLocked) {
                            IconButton(onClick = { voiceLocked = true }, modifier = Modifier.size(36.dp).testTag("mesh_voice_lock_button")) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Lock hands-free recording", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        TextButton(onClick = {
                            voiceCancelDragOffset = 0f
                            viewModel.cancelVoiceNoteRecording()
                        }) {
                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Walkie-Talkie quick launcher removed in favor of dedicated full-screen live radio experience


            // Smart @mention / #channel autocomplete floating tray
            MentionAutocompleteTray(
                suggestions = autocompleteSuggestions,
                onPick = { picked ->
                    val prefix = if (draft.contains(" ")) draft.substringBeforeLast(" ") + " " else ""
                    draft = prefix + picked.insertText
                },
            )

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
                TextField(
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        errorIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.weight(1f).testTag("mesh_chat_input"),
                )
                val showMic = draft.isBlank()
                Box {
                    Surface(
                        shape = CircleShape,
                        color = if (isRecordingVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(50.dp)
                            .kiraPressScale(0.90f)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                },
                                onLongClick = {
                                    if (!showMic && !isRecordingVoice) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        sendMenuOpen = true
                                    }
                                },
                            )
                            .testTag(if (showMic) "mesh_voice_button" else "mesh_send_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = when {
                                    isRecordingVoice -> 2
                                    showMic -> 0
                                    else -> 1
                                },
                                transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                                label = "composerSendMorph",
                            ) { mode ->
                                Icon(
                                    imageVector = when (mode) {
                                        2 -> Icons.Rounded.Stop
                                        0 -> Icons.Rounded.Mic
                                        else -> Icons.AutoMirrored.Rounded.Send
                                    },
                                    contentDescription = when (mode) {
                                        2 -> "Stop and send voice note"
                                        0 -> "Record voice note"
                                        else -> "Send mesh message (long-press for options)"
                                    },
                                    tint = if (mode == 2) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    DropdownMenu(expanded = sendMenuOpen, onDismissRequest = { sendMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Send silently") },
                            onClick = {
                                sendMenuOpen = false
                                val finalPayload = draft
                                if (finalPayload.isNotBlank()) {
                                    viewModel.sendMeshMessage(finalPayload, targetFingerprint, ephemeralTimer, activeChannel)
                                    draft = ""
                                    replyTargetMsg = null
                                    viewModel.showBanner("Sent silently")
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Send with burn-after-read") },
                            onClick = {
                                sendMenuOpen = false
                                if (draft.isNotBlank()) {
                                    viewModel.sendMeshMessage(draft, targetFingerprint, EphemeralTimer.BURN_AFTER_READ, activeChannel)
                                    draft = ""
                                    replyTargetMsg = null
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Schedule message…") },
                            onClick = {
                                sendMenuOpen = false
                                if (draft.isNotBlank()) showScheduleDialog = true
                            },
                        )
                    }
                }
            }
        }
    }
    } // end ModalNavigationDrawer

    lightboxImagePath?.let { path ->
        MediaLightboxDialog(
            imagePath = path,
            onDismiss = {
                val burnMsg = burnOnLightboxDismiss
                burnOnLightboxDismiss = null
                lightboxImagePath = null
                if (burnMsg != null) {
                    burnParticleTrigger++
                    viewModel.burnMeshMessage(burnMsg)
                    viewModel.showBanner("View-once photo burned")
                }
            },
        )
    }

    actionTargetMsg?.let { msg ->
        MeshMessageActionsSheet(
            msg = msg,
            selfAlias = selfAlias,
            timeText = timeFmt.format(Date(msg.timestampMs)),
            context = context,
            canModify = viewModel.canDeleteMessage(msg),
            onReact = { emoji ->
                viewModel.setMeshMessageReaction(msg, emoji)
                burstEmoji = emoji
                burstTrigger++
                actionTargetMsg = null
            },
            onOpenEmojiPicker = {
                emojiPickerTargetMsg = msg
                actionTargetMsg = null
            },
            onReply = { replyTargetMsg = msg; actionTargetMsg = null },
            onReplyInThread = { threadRootMsg = msg; actionTargetMsg = null },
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

    emojiPickerTargetMsg?.let { msg ->
        CustomEmojiPickerDialog(
            onPick = { emoji ->
                viewModel.setMeshMessageReaction(msg, emoji)
                burstEmoji = emoji
                burstTrigger++
                emojiPickerTargetMsg = null
            },
            onDismiss = { emojiPickerTargetMsg = null },
        )
    }

    if (showScheduleDialog) {
        ScheduleSendDialog(
            onSchedule = { delayMs, label ->
                viewModel.scheduleMeshMessage(draft, targetFingerprint, activeChannel, ephemeralTimer, delayMs, label)
                draft = ""
                replyTargetMsg = null
                showScheduleDialog = false
            },
            onDismiss = { showScheduleDialog = false },
        )
    }

    threadRootMsg?.let { root ->
        ThreadSheetDialog(
            rootMessage = root,
            allMessages = messages,
            selfAlias = selfAlias,
            timeFmt = timeFmt,
            onSendReply = { formatted ->
                viewModel.sendMeshMessage(formatted, targetFingerprint, ephemeralTimer, root.channelName)
            },
            onDismiss = { threadRootMsg = null },
        )
    }

    profileTargetMsg?.let { msg ->
        val peerOnline = peers.firstOrNull { it.fingerprint == msg.senderFingerprint }
        val isVerified = trustedPeers.any { it.fingerprint == msg.senderFingerprint && it.safetyVerified }
        PeerProfileCardDialog(
            alias = peerOnline?.alias ?: msg.senderAlias,
            fingerprint = msg.senderFingerprint,
            isVerified = isVerified,
            hasE2e = (peerOnline?.meshPublicKey?.isNotBlank() == true) || msg.isEncrypted,
            isOnline = peerOnline != null,
            onOpenDm = {
                targetFingerprint = msg.senderFingerprint
                activeChannel = ""
                showStarredOnly = false
                profileTargetMsg = null
            },
            onVerify = peerOnline?.let { p -> { profileTargetMsg = null; safetyTargetPeer = p } },
            onVoiceCall = peerOnline?.let { p ->
                {
                    profileTargetMsg = null
                    val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (micOk) {
                        viewModel.startCall(peerAlias = p.alias, peerFingerprint = p.fingerprint, channelName = activeChannel, isVideo = false)
                    } else {
                        targetFingerprint = p.fingerprint
                        pendingCallIsVideo = false
                        callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    }
                }
            },
            onVideoCall = peerOnline?.let { p ->
                {
                    profileTargetMsg = null
                    val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (micOk && camOk) {
                        viewModel.startCall(peerAlias = p.alias, peerFingerprint = p.fingerprint, channelName = activeChannel, isVideo = true)
                    } else {
                        targetFingerprint = p.fingerprint
                        pendingCallIsVideo = true
                        callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                    }
                }
            },
            onDismiss = { profileTargetMsg = null },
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
        KiraBottomDrawer(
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
        KiraBottomDrawer(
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

    if (showQrScanner) {
        QrScannerDialog(
            title = "Scan QR to Connect",
            onQrScanned = { raw ->
                showQrScanner = false
                viewModel.handlePairingLink(
                    raw = raw,
                    onGeohashJoined = { hash ->
                        activeChannel = Geohash.channelNameFor(hash)
                    },
                )
            },
            onDismiss = { showQrScanner = false },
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
        val canDeleteCh = viewModel.canDeleteChannel(ch)
        val isGeoCh = Geohash.isGeohashChannel(ch.name)
        KiraBottomDrawer(
            onDismissRequest = { manageChannel = null },
            title = {
                Text(
                    if (isGeoCh) "Online #${Geohash.displayHash(ch.name)}"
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
                        Text("Pin to top of drawer", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = ch.isPinned,
                            onCheckedChange = { pinned ->
                                viewModel.setMeshChannelPinned(ch.name, pinned)
                                manageChannel = ch.copy(isPinned = pinned)
                            },
                            modifier = Modifier.testTag("mesh_channel_pin_switch"),
                        )
                    }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Hide behind PIN lock", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = ch.name in lockedRoomKeys,
                            onCheckedChange = {
                                if (!ChatLockPrefs.hasPin(context)) {
                                    pendingLockRoomKey = ch.name
                                    lockedPinError = null
                                    showLockedPinDialog = true
                                } else {
                                    lockedRoomKeys = ChatLockPrefs.toggleRoomLocked(context, ch.name)
                                    if (ch.name in lockedRoomKeys && activeChannel == ch.name && !isLockedFolderUnlocked) {
                                        activeChannel = ""
                                    }
                                }
                            },
                            modifier = Modifier.testTag("mesh_channel_lock_switch"),
                        )
                    }
                    if (canDeleteCh && !isGeoCh && peers.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Text("Roles & Ownership", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        peers.take(4).forEach { peer ->
                            val isMod = viewModel.isChannelModerator(ch, peer.fingerprint)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(peer.alias, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    viewModel.toggleMeshChannelModerator(ch.name, peer.fingerprint, peer.alias)
                                    manageChannel = null
                                }) {
                                    Text(if (isMod) "Remove mod" else "Make mod", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = {
                                    viewModel.transferMeshChannelOwner(ch.name, peer.fingerprint, peer.alias)
                                    manageChannel = null
                                }) {
                                    Text("Transfer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    if (canDeleteCh) {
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
                                    text = if (isGeoCh) "Leave #${Geohash.displayHash(ch.name)}"
                                    else stringResource(R.string.mesh_delete_channel, ch.name),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Only the creator of #${ch.name} can delete this channel.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { manageChannel = null }) { Text(stringResource(R.string.common_done)) }
            },
        )
    }

    if (showPostStatusDialog) {
        PostStatusDialog(
            currentStatus = selfStatusNote,
            onSave = {
                selfStatusNote = it
                showPostStatusDialog = false
                viewModel.showBanner("Status updated")
            },
            onClear = {
                selfStatusNote = ""
                showPostStatusDialog = false
            },
            onDismiss = { showPostStatusDialog = false },
        )
    }

    viewingStatusNote?.let { note ->
        ViewStatusDialog(
            note = note,
            isSelf = note.id == "self",
            onEditSelf = {
                viewingStatusNote = null
                showPostStatusDialog = true
            },
            onDismiss = { viewingStatusNote = null },
        )
    }

    if (showLockedPinDialog) {
        val hasPin = ChatLockPrefs.hasPin(context)
        LockedChatsPinDialog(
            hasExistingPin = hasPin,
            errorMessage = lockedPinError,
            onSubmitPin = { pin ->
                if (!hasPin) {
                    ChatLockPrefs.setPin(context, pin)
                    pendingLockRoomKey?.let { key ->
                        lockedRoomKeys = ChatLockPrefs.toggleRoomLocked(context, key)
                    }
                    isLockedFolderUnlocked = pendingLockRoomKey == null
                    pendingLockRoomKey = null
                    lockedPinError = null
                    showLockedPinDialog = false
                } else if (ChatLockPrefs.verifyPin(context, pin)) {
                    isLockedFolderUnlocked = true
                    lockedPinError = null
                    showLockedPinDialog = false
                } else {
                    lockedPinError = "Incorrect PIN. Try again."
                }
            },
            onDismiss = {
                pendingLockRoomKey = null
                lockedPinError = null
                showLockedPinDialog = false
            },
        )
    }

    previewDocumentMsg?.let { docMsg ->
        val isCode = docMsg.text.contains("```")
        val cleanBody = docMsg.text.removePrefix("```").removeSuffix("```").trim()
        val byteLen = cleanBody.toByteArray(Charsets.UTF_8).size
        val sizeStr = if (byteLen >= 1024) "${byteLen / 1024} KB" else "$byteLen B"
        DocumentPreviewSheet(
            title = if (isCode) "Code snippet" else "Document note",
            subtitle = if (docMsg.isOutgoing) selfAlias else docMsg.senderAlias,
            sizeLabel = sizeStr,
            contentPreview = cleanBody,
            onCopy = {
                copyMeshText(context, cleanBody)
                viewModel.showBanner("Copied content")
            },
            onDismiss = { previewDocumentMsg = null },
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
                        label = "Paste Clip",
                        highlighted = sharedClipboardEnabled,
                        modifier = Modifier.weight(1f).testTag("mesh_sync_clipboard_chip"),
                        onClick = {
                            showToolsSheet = false
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = if (cb != null && cb.hasPrimaryClip()) cb.primaryClip else null
                            val clipText = if (clip != null && clip.itemCount > 0) {
                                clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
                            } else {
                                ""
                            }
                            if (clipText.isNotEmpty()) {
                                draft = if (draft.isBlank()) clipText else "${draft.trimEnd()} $clipText"
                                viewModel.showBanner("Pasted into message box")
                            } else {
                                viewModel.showBanner("Clipboard is empty")
                            }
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
                        label = "Live Walkie",
                        highlighted = false,
                        modifier = Modifier.weight(1f).testTag("mesh_open_walkie_button"),
                        onClick = {
                            showToolsSheet = false
                            viewModel.openWalkieScreen(
                                channelName = activeChannel,
                                targetFingerprint = targetFingerprint,
                                targetLabel = selectedPeer?.alias ?: activeChannel.ifBlank { "ALL" },
                            )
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
                    MeshToolTile(
                        icon = Icons.Rounded.LocationOn,
                        label = "Area Pin",
                        modifier = Modifier.weight(1f).testTag("mesh_share_area_pin_button"),
                        onClick = {
                            showToolsSheet = false
                            val hash = if (Geohash.isGeohashChannel(activeChannel)) {
                                Geohash.displayHash(activeChannel)
                            } else {
                                "tdr1y"
                            }
                            viewModel.sendMeshMessage("geo://#$hash", targetFingerprint, ephemeralTimer, activeChannel)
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
                                                    val clean = snippet.text.trim()
                                                    draft = if (draft.isBlank()) clean else "${draft.trimEnd()} $clean"
                                                    showClipboardSheet = false
                                                    viewModel.showBanner("Pasted into message box")
                                                },
                                            ) {
                                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste snippet into message box", modifier = Modifier.size(18.dp))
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
        KiraBottomDrawer(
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
        KiraBottomDrawer(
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
    playbackSpeed: Float = 1.0f,
    onCycleSpeed: () -> Unit = {},
    onSeekVoice: (Float) -> Unit = {},
    multiSelectMode: Boolean,
    isSelected: Boolean,
    isHighlighted: Boolean = false,
    groupedWithPrev: Boolean = false,
    albumImages: List<String> = emptyList(),
    voiceAutoQueue: Boolean = true,
    onToggleVoiceAutoQueue: () -> Unit = {},
    onToggleVoice: () -> Unit,
    onOpenImage: (String) -> Unit = {},
    onPreviewDocument: () -> Unit = {},
    onSenderClick: () -> Unit = {},
    onQuoteClick: (String) -> Unit = {},
    onJoinGeohashPin: (String) -> Unit = {},
    onSwipeReply: () -> Unit,
    onDoubleTapReact: () -> Unit = {},
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dragOffset = remember { Animatable(0f) }
    var snappedReply by remember { mutableStateOf(false) }
    val align = if (msg.isOutgoing) Alignment.End else Alignment.Start
    val bubbleColor = when {
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        msg.isOutgoing -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
        msg.isOutgoing -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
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

    Box(modifier = Modifier.fillMaxWidth()) {
        // Spring-loaded curved reply arrow revealed behind bubble during swipe
        if (dragOffset.value > 18f) {
            val fraction = (dragOffset.value / 115f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(34.dp)
                    .graphicsLayer {
                        scaleX = 0.6f + fraction * 0.45f
                        scaleY = 0.6f + fraction * 0.45f
                        alpha = fraction
                    }
                    .clip(CircleShape)
                    .background(
                        if (fraction >= 0.95f) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Reply,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(msg.msgId, multiSelectMode) {
                    if (multiSelectMode) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragOffset.value >= 115f) onSwipeReply()
                            snappedReply = false
                            scope.launch { dragOffset.animateTo(0f, spring(dampingRatio = 0.72f)) }
                        },
                        onDragCancel = {
                            snappedReply = false
                            scope.launch { dragOffset.animateTo(0f, spring()) }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            val next = (dragOffset.value + dragAmount).coerceIn(0f, 155f)
                            if (next >= 115f && !snappedReply) {
                                snappedReply = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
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
                    border = when {
                        isHighlighted -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else -> null
                    },
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .clip(bubbleShape)
                        .combinedClickable(
                            onClick = onTap,
                            onLongClick = onLongPress,
                            onDoubleClick = onDoubleTapReact,
                        )
                        .testTag("mesh_message_bubble"),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = if (groupedWithPrev) 8.dp else 10.dp)) {
                        if (!groupedWithPrev) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = !msg.isOutgoing) { onSenderClick() },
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
                        }
                        if (albumImages.size >= 2) {
                            PhotoAlbumGrid(
                                imagePaths = albumImages,
                                onOpenImage = onOpenImage,
                            )
                            Spacer(Modifier.height(4.dp))
                        } else if (msg.attachmentType == "IMAGE" && msg.attachmentPath.isNotBlank()) {
                            if (msg.burnAfterRead && !msg.isOutgoing) {
                                ViewOnceBlurredImagePill(
                                    imagePath = msg.attachmentPath,
                                    onOpen = { onOpenImage(msg.attachmentPath) },
                                )
                            } else {
                                AsyncImage(
                                    model = File(msg.attachmentPath),
                                    contentDescription = "Mesh photo attachment (tap to zoom)",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(172.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenImage(msg.attachmentPath) },
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                        } else if (msg.attachmentType == "VOICE" && msg.attachmentPath.isNotBlank()) {
                            val speedLabel = when {
                                playbackSpeed >= 1.9f -> "2x"
                                playbackSpeed >= 1.4f -> "1.5x"
                                else -> "1x"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
                                    modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleVoice).testTag("mesh_voice_play_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            if (isPlayingVoice) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlayingVoice) "Stop voice note" else "Play voice note",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        // Mini live waveform bars
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            val heights = remember { listOf(6, 12, 9, 16, 11, 14, 7, 13, 10, 8) }
                                            heights.forEachIndexed { idx, h ->
                                                val barFrac = idx.toFloat() / heights.size.toFloat()
                                                val lit = isPlayingVoice && playbackProgress >= barFrac
                                                Box(
                                                    modifier = Modifier
                                                        .width(2.5.dp)
                                                        .height(h.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (lit) MaterialTheme.colorScheme.primary
                                                            else textColor.copy(alpha = 0.35f),
                                                        ),
                                                )
                                            }
                                        }
                                        Text("${msg.attachmentDurationSec.coerceAtLeast(1)}s", style = MaterialTheme.typography.labelSmall, color = textColor)
                                    }
                                }
                                Surface(
                                    onClick = onCycleSpeed,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                                    modifier = Modifier.testTag("mesh_voice_speed_pill"),
                                ) {
                                    Text(
                                        text = speedLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                                Surface(
                                    onClick = onToggleVoiceAutoQueue,
                                    shape = CircleShape,
                                    color = if (voiceAutoQueue) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                                    modifier = Modifier.testTag("mesh_voice_auto_queue_pill"),
                                ) {
                                    Text(
                                        text = if (voiceAutoQueue) "Auto" else "Single",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (voiceAutoQueue) MaterialTheme.colorScheme.primary else textColor.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    )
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
                            val trimmed = msg.text.trim()
                            val localCtx = LocalContext.current
                            if (trimmed.startsWith("↩ ") && trimmed.contains("\n")) {
                                val quoteLine = trimmed.substringBefore("\n")
                                val quoteSnippet = quoteLine.substringAfter("\"", "").substringBeforeLast("\"")
                                val body = trimmed.substringAfter("\n")
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { if (quoteSnippet.isNotBlank()) onQuoteClick(quoteSnippet) }
                                        .padding(bottom = 2.dp),
                                ) {
                                    Text(
                                        text = quoteLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(body, style = MaterialTheme.typography.bodyMedium, color = textColor)
                            } else when {
                                trimmed.startsWith("geo://#") -> {
                                    val hash = Geohash.normalize(trimmed.removePrefix("geo://#"))
                                    GeohashAreaPinCard(hash = hash.ifBlank { "tdr1y" }, onJoin = onJoinGeohashPin)
                                }
                                trimmed.startsWith("```") && trimmed.endsWith("```") && trimmed.length > 6 -> {
                                    val code = trimmed.removePrefix("```").removeSuffix("```").trim()
                                    CodeBlockCard(code = code, onCopy = { copyMeshText(localCtx, it) })
                                }
                                trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> {
                                    if (!trimmed.contains(" ") && !trimmed.contains("\n")) {
                                        PrivacySafeLinkPreviewCard(
                                            url = trimmed,
                                            onOpen = { url ->
                                                runCatching {
                                                    localCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                }
                                            },
                                            onCopy = { url -> copyMeshText(localCtx, url) },
                                        )
                                    } else {
                                        Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = textColor)
                                    }
                                }
                                else -> Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = textColor)
                            }
                            if (trimmed.length > 140 || trimmed.contains("```")) {
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    onClick = onPreviewDocument,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                                    modifier = Modifier.testTag("mesh_doc_preview_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Description,
                                            contentDescription = "Preview document",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Preview",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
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
                                AnimatedDeliveryStatusIcon(
                                    isPending = msg.isPending,
                                    isRead = msg.isRead,
                                    neutralTint = textColor.copy(alpha = 0.6f),
                                )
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

