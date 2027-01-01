package com.emptysol.kiradrop.shared.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.emptysol.kiradrop.shared.model.AccentPalette
import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.GeoChannelState
import com.emptysol.kiradrop.shared.model.IncomingTransferRequest
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.ThemePreference
import com.emptysol.kiradrop.shared.model.TransferStatus
import com.emptysol.kiradrop.shared.model.UpdateInfo
import com.emptysol.kiradrop.shared.model.formatBytes
import com.emptysol.kiradrop.shared.protocol.FluxProtocol
import com.emptysol.kiradrop.shared.theme.StatusSuccess

@Composable
fun ReceiveScreen(
    settings: AppSettings,
    isRunning: Boolean,
    localIp: String,
    activePort: Int,
    fingerprint: String,
    serverError: String?,
    peersCount: Int,
    pendingIncoming: List<IncomingTransferRequest>,
    activeTransfers: List<ActiveTransfer>,
    supportsLocalServer: Boolean,
    onOpenSmartConnect: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenInfoQr: () -> Unit,
    onRespondIncoming: (String, Boolean) -> Unit,
    onTogglePause: (String) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onOpenSaveFolder: () -> Unit,
    onDismissCompleted: () -> Unit,
) {
    val scroll = rememberScrollState()
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top bar matching Android ReceiveScreen
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "kiraDrop",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onOpenSmartConnect) {
                        Icon(Icons.Rounded.Link, contentDescription = "Smart Connect / Paste link")
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Rounded.History, contentDescription = "Transfer history")
                    }
                    IconButton(onClick = onOpenInfoQr) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = "Show QR & Info")
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            FluxDropEmblem(
                size = 152.dp,
                isActive = isRunning || peersCount > 0,
                animationsEnabled = settings.animationsEnabled,
            )

            Text(
                text = settings.deviceAlias,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = settings.shortTag.ifBlank { "#${fingerprint.take(4).uppercase()}" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // Live Node Status Pill
            val statusColor = when {
                serverError != null -> MaterialTheme.colorScheme.error
                isRunning -> StatusSuccess
                else -> MaterialTheme.colorScheme.primary
            }
            val statusLabel = when {
                serverError != null -> serverError
                supportsLocalServer && isRunning -> "Ready · http://$localIp:$activePort · $peersCount peer(s)"
                supportsLocalServer && !isRunning -> "Receive paused"
                else -> "Web Drop Active · $peersCount reachable peer(s)"
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PulseHaloDot(active = isRunning, color = statusColor, animationsEnabled = settings.animationsEnabled)
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Action pills (Smart Connect / Show QR)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onOpenSmartConnect,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Smart Connect")
                }
                Button(
                    onClick = onOpenInfoQr,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Show QR")
                }
            }

            // Pending Incoming Approval Requests
            pendingIncoming.forEach { req ->
                IncomingTransferCard(
                    request = req,
                    onAccept = { onRespondIncoming(req.sessionId, true) },
                    onDecline = { onRespondIncoming(req.sessionId, false) },
                )
            }

            // Active & Finished Transfers
            if (activeTransfers.isNotEmpty()) {
                val hasCompleted = activeTransfers.any {
                    it.status != TransferStatus.IN_PROGRESS && it.status != TransferStatus.PAUSED
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Transfers", style = MaterialTheme.typography.titleMedium)
                    if (hasCompleted) {
                        TextButton(onClick = onDismissCompleted) { Text("Clear finished") }
                    }
                }
                activeTransfers.forEach { xfer ->
                    ActiveTransferCard(
                        transfer = xfer,
                        onTogglePause = { onTogglePause(xfer.id) },
                        onCancel = { onCancelTransfer(xfer.id) },
                        onOpenFolder = if (settings.saveFolder.isNotBlank()) onOpenSaveFolder else null,
                    )
                }
            }

            if (settings.saveFolder.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Save Directory", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = settings.saveFolder,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onOpenSaveFolder) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Open save folder")
                        }
                    }
                }
            }

            Spacer(Modifier.height(72.dp))
        }
    }
}

@Composable
fun SendScreen(
    queuedItems: List<QueuedItem>,
    peers: List<PeerDevice>,
    isScanning: Boolean,
    activeTransfers: List<ActiveTransfer>,
    pinPromptPeer: PeerDevice?,
    onPickFiles: () -> Unit,
    onAddNote: (String) -> Unit,
    onRemoveQueued: (String) -> Unit,
    onClearQueue: () -> Unit,
    onRefreshPeers: () -> Unit,
    onScanSubnet: () -> Unit,
    onOpenSmartConnect: () -> Unit,
    onSendToPeer: (PeerDevice) -> Unit,
    onSubmitPin: (String) -> Unit,
    onDismissPin: () -> Unit,
    onTogglePause: (String) -> Unit,
    onCancelTransfer: (String) -> Unit,
) {
    var showNoteDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Send", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Select files or a note, then tap a nearby device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row {
                        IconButton(onClick = onOpenSmartConnect) {
                            Icon(Icons.Rounded.Link, contentDescription = "Smart Connect")
                        }
                        IconButton(onClick = onRefreshPeers) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh nearby devices")
                        }
                    }
                }
            }

            // Selection Queue Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val totalBytes = queuedItems.sumOf { it.sizeBytes }
                            Text(
                                text = if (queuedItems.isEmpty()) "Selection Queue" else "${queuedItems.size} queued · ${formatBytes(totalBytes)}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (queuedItems.isNotEmpty()) {
                                TextButton(onClick = onClearQueue) {
                                    Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear")
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onPickFiles,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add Files")
                            }
                            OutlinedButton(
                                onClick = { showNoteDialog = true },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add Note")
                            }
                        }

                        queuedItems.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${formatBytes(item.sizeBytes)} · ${item.mimeType}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onRemoveQueued(item.id) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove ${item.name}")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Outgoing Active Transfers
            if (activeTransfers.isNotEmpty()) {
                items(activeTransfers, key = { it.id }) { xfer ->
                    ActiveTransferCard(
                        transfer = xfer,
                        onTogglePause = { onTogglePause(xfer.id) },
                        onCancel = { onCancelTransfer(xfer.id) },
                    )
                }
            }

            // Nearby Devices Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Nearby Devices (${peers.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    OutlinedButton(
                        onClick = onScanSubnet,
                        enabled = !isScanning,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Scanning…")
                        } else {
                            Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Subnet")
                        }
                    }
                }
            }

            if (peers.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.WifiTethering,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                            Text("Searching for nearby devices…", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Ensure both phone and computer are on the same Wi-Fi, or tap Smart Connect / Scan Subnet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            OutlinedButton(onClick = onOpenSmartConnect, modifier = Modifier.height(48.dp)) {
                                Text("Connect by IP or QR Link")
                            }
                        }
                    }
                }
            } else {
                items(peers, key = { it.id }) { peer ->
                    val platformIcon = when (peer.deviceType) {
                        DevicePlatform.DESKTOP -> Icons.Rounded.Computer
                        DevicePlatform.TABLET -> Icons.Rounded.TabletMac
                        DevicePlatform.WEB -> Icons.Rounded.Language
                        else -> Icons.Rounded.Smartphone
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSendToPeer(peer) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = platformIcon,
                                        contentDescription = peer.deviceType.displayLabel,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.alias, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${peer.deviceModel} · ${peer.ip}:${peer.port} · ${peer.channel.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = { onSendToPeer(peer) },
                                enabled = queuedItems.isNotEmpty(),
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                            ) {
                                Text("Send")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Add Text Note") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    placeholder = { Text("Type text or paste URL to share as .txt…") },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddNote(noteText)
                        showNoteDialog = false
                    },
                    enabled = noteText.isNotBlank(),
                ) {
                    Text("Queue Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (pinPromptPeer != null) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissPin,
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            title = { Text("PIN Required") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${pinPromptPeer.alias} requires a Receive PIN.")
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        singleLine = true,
                        label = { Text("Enter PIN") },
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onSubmitPin(pin) }, enabled = pin.isNotBlank()) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = onDismissPin) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeshChatScreen(
    peers: List<PeerDevice>,
    meshMessages: List<MeshMessage>,
    geoChannels: List<GeoChannelState>,
    relayUrl: String,
    onSendMesh: (text: String, targetFp: String, channelName: String) -> Unit,
    onJoinGeo: (String) -> Unit,
    onLeaveGeo: (String) -> Unit,
    onSendGeo: (String, String) -> Unit,
    onOpenSmartConnect: () -> Unit,
    onStartCall: (peer: PeerDevice, video: Boolean) -> Unit = { _, _ -> },
) {
    // mode: "local" | "geo:<hash>" | "dm:<fp>"
    var activeChannelKey by remember { mutableStateOf("local") }
    var draft by remember { mutableStateOf("") }
    var showGeoDialog by remember { mutableStateOf(false) }
    var showCallMenu by remember { mutableStateOf(false) }
    val activeCallPeer = remember(activeChannelKey, peers) {
        if (activeChannelKey.startsWith("dm:")) {
            val fp = activeChannelKey.removePrefix("dm:")
            peers.firstOrNull { it.fingerprint == fp }
        } else {
            peers.firstOrNull()
        }
    }

    val displayedMessages = remember(activeChannelKey, meshMessages, geoChannels) {
        when {
            activeChannelKey == "local" -> meshMessages.filter { it.targetFingerprint.isBlank() }
            activeChannelKey.startsWith("dm:") -> {
                val fp = activeChannelKey.removePrefix("dm:")
                meshMessages.filter { it.targetFingerprint == fp || it.senderFingerprint == fp }
            }
            activeChannelKey.startsWith("geo:") -> {
                val hash = activeChannelKey.removePrefix("geo:")
                geoChannels.firstOrNull { it.geohash == hash }?.messages.orEmpty()
            }
            else -> emptyList()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Mesh & Geohash", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Offline LAN multi-hop mesh + online geohash channels",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeCallPeer != null) {
                        Box {
                            IconButton(onClick = { showCallMenu = true }) {
                                Icon(Icons.Rounded.Call, contentDescription = "Start voice or video call")
                            }
                            DropdownMenu(
                                expanded = showCallMenu,
                                onDismissRequest = { showCallMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Voice call · ${activeCallPeer.alias}") },
                                    leadingIcon = { Icon(Icons.Rounded.Call, contentDescription = null) },
                                    onClick = {
                                        showCallMenu = false
                                        onStartCall(activeCallPeer, false)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Video call · ${activeCallPeer.alias}") },
                                    leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null) },
                                    onClick = {
                                        showCallMenu = false
                                        onStartCall(activeCallPeer, true)
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onOpenSmartConnect) {
                        Icon(Icons.Rounded.Link, contentDescription = "Smart Connect")
                    }
                    OutlinedButton(onClick = { showGeoDialog = true }, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Geohash")
                    }
                }
            }

            // Channel Selector Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = activeChannelKey == "local",
                    onClick = { activeChannelKey = "local" },
                    label = { Text("#local-mesh") },
                    leadingIcon = { Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                geoChannels.forEach { ch ->
                    val key = "geo:${ch.geohash}"
                    FilterChip(
                        selected = activeChannelKey == key,
                        onClick = { activeChannelKey = key },
                        label = { Text("#${ch.geohash} (${ch.status.lowercase()})") },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    onLeaveGeo(ch.geohash)
                                    if (activeChannelKey == key) activeChannelKey = "local"
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Leave #${ch.geohash}", modifier = Modifier.size(14.dp))
                            }
                        },
                    )
                }
                peers.take(6).forEach { peer ->
                    val key = "dm:${peer.fingerprint}"
                    FilterChip(
                        selected = activeChannelKey == key,
                        onClick = { activeChannelKey = key },
                        label = { Text("@${peer.alias}") },
                    )
                }
            }

            // Chat Feed
            Card(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                if (displayedMessages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (activeChannelKey.startsWith("geo:")) {
                                "Connected to online relay ($relayUrl). Say hello!"
                            } else {
                                "Messages here hop across nearby phones & computers on local Wi-Fi."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(displayedMessages, key = { it.msgId }) { msg ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (msg.isOutgoing) Alignment.End else Alignment.Start,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (msg.isOutgoing) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Column(modifier = Modifier.widthIn(max = 460.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(
                                            text = if (msg.isOutgoing) "You" else msg.senderAlias,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (msg.isOutgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Message Composer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Type message…") },
                )
                Button(
                    onClick = {
                        val txt = draft.trim()
                        if (txt.isEmpty()) return@Button
                        when {
                            activeChannelKey == "local" -> onSendMesh(txt, "", "")
                            activeChannelKey.startsWith("dm:") -> onSendMesh(txt, activeChannelKey.removePrefix("dm:"), "")
                            activeChannelKey.startsWith("geo:") -> onSendGeo(activeChannelKey.removePrefix("geo:"), txt)
                        }
                        draft = ""
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message", modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showGeoDialog) {
        var geoInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGeoDialog = false },
            title = { Text("Join Geohash Channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a 3–8 character geohash (e.g. tdr1y or 9q8yy). Routed over $relayUrl.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = geoInput,
                        onValueChange = { geoInput = it },
                        singleLine = true,
                        placeholder = { Text("tdr1y") },
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onJoinGeo(geoInput)
                        val clean = geoInput.trim().lowercase().removePrefix("#")
                        if (clean.length in 3..8) activeChannelKey = "geo:$clean"
                        showGeoDialog = false
                    },
                    enabled = geoInput.trim().removePrefix("#").length in 3..8,
                ) {
                    Text("Join")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGeoDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    isServerRunning: Boolean,
    supportsLocalServer: Boolean,
    activePort: Int,
    platformName: String,
    updateStatus: String,
    updateInfo: UpdateInfo?,
    isDownloadingUpdate: Boolean,
    updateDownloadPercent: Int,
    downloadedUpdatePath: String,
    onToggleServer: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenSaveFolder: () -> Unit,
) {
    val scroll = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.titleLarge)

            // Appearance Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Theme", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = settings.themePreference == pref,
                                onClick = { onUpdateSettings { it.copy(themePreference = pref) } },
                                label = { Text(pref.label) },
                            )
                        }
                    }
                    Text("Accent Color", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentPalette.entries.forEach { pal ->
                            FilterChip(
                                selected = settings.accentPalette == pal,
                                onClick = { onUpdateSettings { it.copy(accentPalette = pal) } },
                                label = { Text(pal.label) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ambient Animations", style = MaterialTheme.typography.bodyMedium)
                            Text("Orbital emblem & halo pulses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.animationsEnabled,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(animationsEnabled = enabled) } },
                        )
                    }
                }
            }

            // Network & Node Identity Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Device & Receiving", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    if (supportsLocalServer) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Local Receive Server", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (isServerRunning) "Listening on port $activePort" else "Server stopped",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = isServerRunning, onCheckedChange = { onToggleServer() })
                        }
                    }

                    OutlinedTextField(
                        value = settings.deviceAlias,
                        onValueChange = { next -> onUpdateSettings { it.copy(deviceAlias = next.take(36)) } },
                        label = { Text("Device Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (supportsLocalServer) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Quick Save (Auto-Accept)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "Save incoming files automatically without asking",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.quickSave,
                                onCheckedChange = { q -> onUpdateSettings { it.copy(quickSave = q) } },
                            )
                        }

                        OutlinedTextField(
                            value = settings.receivePin,
                            onValueChange = { pin -> onUpdateSettings { it.copy(receivePin = pin.take(12)) } },
                            label = { Text("Optional Receive PIN") },
                            placeholder = { Text("Leave blank for open receive") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = settings.geohashRelayUrl,
                        onValueChange = { url -> onUpdateSettings { it.copy(geohashRelayUrl = url.trim()) } },
                        label = { Text("Geohash Relay URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (settings.saveFolder.isNotBlank()) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Downloads Folder", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = settings.saveFolder,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = onOpenSaveFolder) { Text("Open") }
                        }
                    }
                }
            }

            // Updates & About Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("About & Updates", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        text = "$platformName · v${FluxProtocol.APP_VERSION} · LocalSend v2 Compatible",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Check Updates", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Notify in-app when a build for this platform is released",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoCheckUpdates = enabled) } },
                        )
                    }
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check Updates")
                        }
                        when {
                            downloadedUpdatePath.isNotBlank() && updateInfo != null -> {
                                Button(onClick = onInstallUpdate, modifier = Modifier.height(48.dp)) {
                                    Text("Install v${updateInfo.latestVersion}")
                                }
                            }
                            updateInfo?.isUpdateAvailable == true && updateInfo.assetUrl.isNotBlank() -> {
                                Button(
                                    onClick = onDownloadUpdate,
                                    enabled = !isDownloadingUpdate,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text(if (isDownloadingUpdate) "Downloading $updateDownloadPercent%" else "Download v${updateInfo.latestVersion}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
