package com.emptysol.kiradrop.shared.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.emptysol.kiradrop.shared.model.AppTab
import com.emptysol.kiradrop.shared.model.CallPhase
import com.emptysol.kiradrop.shared.model.TransferDirection
import com.emptysol.kiradrop.shared.model.formatBytes
import com.emptysol.kiradrop.shared.state.KiraDropStore
import com.emptysol.kiradrop.shared.theme.KiraDropTheme

@Composable
fun KiraDropApp(
    store: KiraDropStore,
    platformName: String = "kiraDrop",
    supportsLocalServer: Boolean = true,
) {
    LaunchedEffect(Unit) {
        store.start()
    }

    val currentTab by store.currentTab.collectAsState()
    val settings by store.settings.collectAsState()
    val isServerRunning by store.isServerRunning.collectAsState()
    val localIp by store.localIp.collectAsState()
    val activePort by store.activePort.collectAsState()
    val fingerprint by store.fingerprint.collectAsState()
    val serverError by store.serverError.collectAsState()
    val peers by store.peers.collectAsState()
    val isScanning by store.isScanning.collectAsState()
    val queuedItems by store.queuedItems.collectAsState()
    val pendingIncoming by store.pendingIncoming.collectAsState()
    val activeTransfers by store.activeTransfers.collectAsState()
    val history by store.history.collectAsState()
    val meshMessages by store.meshMessages.collectAsState()
    val geoChannels by store.geoChannels.collectAsState()
    val bannerMessage by store.bannerMessage.collectAsState()
    val pinPromptPeer by store.pinPromptPeer.collectAsState()
    val updateInfo by store.updateInfo.collectAsState()
    val updateStatus by store.updateStatus.collectAsState()
    val showUpdatePopup by store.showUpdatePopup.collectAsState()
    val isDownloadingUpdate by store.isDownloadingUpdate.collectAsState()
    val updateDownloadPercent by store.updateDownloadPercent.collectAsState()
    val downloadedUpdatePath by store.downloadedUpdatePath.collectAsState()
    val callState by store.callState.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSmartConnect by remember { mutableStateOf(false) }
    var showQrInfo by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        store.clearBanner()
    }

    KiraDropTheme(
        themePreference = settings.themePreference,
        accentPalette = settings.accentPalette,
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                val useRail = maxWidth >= 600.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Spacer(Modifier.height(12.dp))
                            FluxDropEmblem(
                                size = 44.dp,
                                isActive = isServerRunning,
                                animationsEnabled = settings.animationsEnabled,
                            )
                            Spacer(Modifier.height(16.dp))
                            listOf(
                                Triple(AppTab.RECEIVE, Icons.Rounded.WifiTethering, "Receive"),
                                Triple(AppTab.SEND, Icons.AutoMirrored.Rounded.Send, "Send"),
                                Triple(AppTab.MESH, Icons.Rounded.Hub, "Mesh"),
                                Triple(AppTab.SETTINGS, Icons.Rounded.Settings, "Settings"),
                            ).forEach { (tab, icon, label) ->
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { store.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (currentTab) {
                            AppTab.RECEIVE -> ReceiveScreen(
                                settings = settings,
                                isRunning = isServerRunning,
                                localIp = localIp,
                                activePort = activePort,
                                fingerprint = fingerprint,
                                serverError = serverError,
                                peersCount = peers.size,
                                pendingIncoming = pendingIncoming,
                                activeTransfers = activeTransfers,
                                supportsLocalServer = supportsLocalServer,
                                onOpenSmartConnect = { showSmartConnect = true },
                                onOpenHistory = { showHistory = true },
                                onOpenInfoQr = { showQrInfo = true },
                                onRespondIncoming = store::respondIncoming,
                                onTogglePause = store::toggleTransferPause,
                                onCancelTransfer = store::cancelTransfer,
                                onOpenSaveFolder = { store.openFolder(settings.saveFolder) },
                                onDismissCompleted = store::dismissCompletedTransfers,
                            )
                            AppTab.SEND -> SendScreen(
                                queuedItems = queuedItems,
                                peers = peers,
                                isScanning = isScanning,
                                activeTransfers = activeTransfers,
                                pinPromptPeer = pinPromptPeer,
                                onPickFiles = store::pickFiles,
                                onAddNote = store::addTextNote,
                                onRemoveQueued = store::removeQueuedItem,
                                onClearQueue = store::clearQueue,
                                onRefreshPeers = store::triggerRescan,
                                onScanSubnet = store::scanSubnet,
                                onOpenSmartConnect = { showSmartConnect = true },
                                onSendToPeer = { store.sendToPeer(it) },
                                onSubmitPin = store::submitPinForPeer,
                                onDismissPin = store::dismissPinPrompt,
                                onTogglePause = store::toggleTransferPause,
                                onCancelTransfer = store::cancelTransfer,
                            )
                            AppTab.MESH -> MeshChatScreen(
                                peers = peers,
                                meshMessages = meshMessages,
                                geoChannels = geoChannels,
                                relayUrl = settings.geohashRelayUrl,
                                onSendMesh = store::sendMeshMessage,
                                onJoinGeo = store::joinGeohash,
                                onLeaveGeo = store::leaveGeohash,
                                onSendGeo = store::sendGeohash,
                                onOpenSmartConnect = { showSmartConnect = true },
                                onStartCall = store::startCall,
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                isServerRunning = isServerRunning,
                                supportsLocalServer = supportsLocalServer,
                                activePort = activePort,
                                platformName = platformName,
                                updateStatus = updateStatus,
                                updateInfo = updateInfo,
                                isDownloadingUpdate = isDownloadingUpdate,
                                updateDownloadPercent = updateDownloadPercent,
                                downloadedUpdatePath = downloadedUpdatePath,
                                onToggleServer = store::toggleServerRunning,
                                onUpdateSettings = store::updateSettings,
                                onCheckUpdates = { store.checkForUpdates(manual = true) },
                                onDownloadUpdate = store::downloadUpdate,
                                onInstallUpdate = store::installDownloadedUpdate,
                                onOpenSaveFolder = { store.openFolder(settings.saveFolder) },
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = if (useRail) 12.dp else 88.dp),
                        )

                        if (!useRail) {
                            FloatingSpringBottomBar(
                                currentTab = currentTab,
                                onSelect = store::selectTab,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }

        if (showSmartConnect) {
            SmartConnectDialog(
                defaultPort = activePort,
                onReadClipboard = store::readClipboard,
                onDismiss = { showSmartConnect = false },
                onConnect = { store.handleSmartConnect(it) },
            )
        }

        if (showQrInfo) {
            val pairUri = remember(localIp, activePort, fingerprint, settings.deviceAlias) {
                store.buildPairingUri()
            }
            val qrMatrix = remember(pairUri) { store.generateQr(pairUri) }
            val addressText = "http://$localIp:$activePort"
            AlertDialog(
                onDismissRequest = { showQrInfo = false },
                title = { Text("Device QR & Pairing") },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (qrMatrix != null) {
                            QrMatrixCanvas(matrix = qrMatrix)
                        }
                        Text(
                            text = "Scan with kiraDrop on Phone or Desktop to connect instantly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = addressText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = { store.copyText("Address", addressText) },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy address", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (fingerprint.isNotBlank()) {
                            Text(
                                text = "Fingerprint: ${fingerprint.take(16)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showQrInfo = false }) { Text("Close") }
                },
            )
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                title = { Text("Transfer History") },
                text = {
                    if (history.isEmpty()) {
                        Text("No completed transfers yet.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().size(width = 400.dp, height = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(history, key = { it.id }) { rec ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                        Text(
                                            text = rec.fileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${if (rec.direction == TransferDirection.SEND) "Sent to" else "From"} ${rec.peerAlias} · ${formatBytes(rec.sizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHistory = false }) { Text("Done") }
                },
            )
        }

        if (showUpdatePopup && updateInfo != null) {
            val info = updateInfo!!
            AlertDialog(
                onDismissRequest = store::dismissUpdatePopup,
                title = {
                    Text(
                        if (info.isUpdateAvailable) {
                            "Update Available · v${info.latestVersion}"
                        } else {
                            "Up to date (v${info.currentVersion})"
                        },
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (info.isUpdateAvailable) {
                                "Installed v${info.currentVersion} → Latest v${info.latestVersion}" +
                                    if (info.assetName.isNotBlank()) " · ${info.assetName} (${formatBytes(info.assetSizeBytes)})" else ""
                            } else {
                                "You are running the latest build for this platform (${info.assetName.ifBlank { platformName }})."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (updateStatus.isNotBlank()) {
                            Text(
                                text = updateStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (isDownloadingUpdate) {
                            LinearProgressIndicator(
                                progress = { updateDownloadPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (info.isUpdateAvailable && info.releaseNotes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = info.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    when {
                        downloadedUpdatePath.isNotBlank() -> {
                            Button(onClick = store::installDownloadedUpdate) {
                                Text("Install Now")
                            }
                        }
                        info.isUpdateAvailable && info.assetUrl.isNotBlank() -> {
                            Button(
                                onClick = store::downloadUpdate,
                                enabled = !isDownloadingUpdate,
                            ) {
                                Text(if (isDownloadingUpdate) "Downloading $updateDownloadPercent%" else "Download Update")
                            }
                        }
                        else -> {
                            TextButton(onClick = store::dismissUpdatePopup) { Text("OK") }
                        }
                    }
                },
                dismissButton = {
                    if (info.isUpdateAvailable) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (downloadedUpdatePath.isBlank() && !isDownloadingUpdate) {
                                TextButton(onClick = store::skipUpdateVersion) { Text("Skip") }
                            }
                            TextButton(onClick = store::dismissUpdatePopup) { Text("Later") }
                        }
                    }
                },
            )
        }

        if (callState.phase != CallPhase.IDLE) {
            KmpCallOverlay(
                state = callState,
                onAccept = store::acceptCall,
                onDecline = store::declineCall,
                onEnd = store::endCall,
                onToggleMute = store::toggleCallMute,
                onToggleVideo = store::toggleCallVideo,
            )
        }
    }
}
