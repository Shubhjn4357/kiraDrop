package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import com.example.ui.components.KiraBottomDrawer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.ActiveTransfer
import com.example.core.protocol.DevicePlatform
import com.example.core.model.FluxSettings
import com.example.core.model.IncomingTransferRequest
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.ThemePreference
import com.example.core.model.TransferStatus
import com.example.core.model.formatBytes
import com.example.core.model.formatSpeed
import com.example.core.protocol.FluxProtocol
import com.example.data.TransferRecordEntity
import com.example.ui.components.PairingMatrixCode
import com.example.ui.viewmodel.FluxDropViewModel

private enum class TvTab(val label: String, val icon: ImageVector, val testTag: String) {
    RECEIVE("Receive", Icons.Rounded.Wifi, "tv_nav_receive"),
    DEVICES("Devices", Icons.Rounded.Devices, "tv_nav_devices"),
    HISTORY("Files", Icons.Rounded.History, "tv_nav_history"),
    SETTINGS("Settings", Icons.Rounded.Settings, "tv_nav_settings"),
}

/**
 * 10-foot Android TV & Google TV experience for kiraDrop.
 * Uses TV overscan safe margins (48dp horizontal / 27dp vertical), high-contrast
 * D-pad focus rings, large QR code pairing for sending files from a phone or laptop
 * straight onto the TV, and full D-pad control over incoming transfers, files, and updates.
 */
@Composable
fun TvHomeScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    localIp: String,
    activePort: Int,
    fingerprint: String,
    isServerRunning: Boolean,
    pendingRequests: List<IncomingTransferRequest>,
    activeTransfers: List<ActiveTransfer>,
    peers: List<PeerDevice>,
    queuedItems: List<QueuedItem>,
    history: List<TransferRecordEntity>,
    onOpenFullUi: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(TvTab.RECEIVE) }
    var showAliasDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = activeTab != TvTab.RECEIVE) {
        activeTab = TvTab.RECEIVE
    }

    val safeIp = localIp.ifBlank { "127.0.0.1" }
    val browserUrl = "http://$safeIp:$activePort"
    val pairPayload = remember(safeIp, activePort, settings.deviceAlias, fingerprint) {
        "http://$safeIp:$activePort"
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 48.dp, vertical = 27.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // Left D-pad Navigation Rail
        Column(
            modifier = Modifier
                .width(210.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Tv,
                                contentDescription = "kiraDrop TV",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Android TV · v${FluxProtocol.APP_VERSION}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                TvTab.entries.forEach { tab ->
                    val badge = when (tab) {
                        TvTab.RECEIVE -> pendingRequests.size
                        TvTab.DEVICES -> peers.size
                        TvTab.HISTORY -> history.size
                        TvTab.SETTINGS -> 0
                    }
                    TvNavButton(
                        label = tab.label,
                        icon = tab.icon,
                        selected = activeTab == tab,
                        badgeCount = badge,
                        testTag = tab.testTag,
                        onClick = { activeTab = tab },
                    )
                }
            }

            TvNavButton(
                label = "Full App UI",
                icon = Icons.Rounded.Smartphone,
                selected = false,
                badgeCount = 0,
                testTag = "tv_open_full_ui",
                onClick = onOpenFullUi,
            )
        }

        // Main TV Content Pane
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            when (activeTab) {
                TvTab.RECEIVE -> TvReceivePane(
                    alias = settings.deviceAlias,
                    browserUrl = browserUrl,
                    pairPayload = pairPayload,
                    isServerRunning = isServerRunning,
                    peerCount = peers.size,
                    pendingRequests = pendingRequests,
                    activeTransfers = activeTransfers,
                    onToggleServer = { viewModel.toggleServerRunning() },
                    onRestartServer = { viewModel.restartServer() },
                    onRescan = { viewModel.refreshNetwork() },
                    onRespondIncoming = { sid, ok -> viewModel.respondIncoming(sid, ok) },
                )
                TvTab.DEVICES -> TvDevicesPane(
                    peers = peers,
                    queuedCount = queuedItems.size,
                    onRescan = { viewModel.refreshNetwork() },
                    onSendToPeer = { peer -> viewModel.sendToPeer(peer) },
                )
                TvTab.HISTORY -> TvHistoryPane(
                    records = history,
                    onOpen = { rec -> viewModel.openHistoryPreview(rec) },
                    onDelete = { rec -> viewModel.deleteHistoryItem(rec.id) },
                )
                TvTab.SETTINGS -> TvSettingsPane(
                    settings = settings,
                    activePort = activePort,
                    onEditAlias = { showAliasDialog = true },
                    onToggleQuickSave = { viewModel.updateQuickSave(it) },
                    onToggleRequirePin = { viewModel.updateRequirePin(it) },
                    onCycleTheme = {
                        val next = when (settings.themePreference) {
                            ThemePreference.DARK -> ThemePreference.LIGHT
                            ThemePreference.LIGHT -> ThemePreference.SYSTEM
                            ThemePreference.SYSTEM -> ThemePreference.DARK
                        }
                        viewModel.updateTheme(next)
                    },
                    onToggleAutoCheckUpdates = { viewModel.updateAutoCheckUpdates(it) },
                    onToggleAutoUpdate = { viewModel.updateAutoUpdateEnabled(it) },
                    onCheckUpdatesNow = { viewModel.checkForAppUpdates(manual = true) },
                )
            }
        }
    }

    if (showAliasDialog) {
        var draftAlias by remember(settings.deviceAlias) { mutableStateOf(settings.deviceAlias) }
        KiraBottomDrawer(
            onDismissRequest = { showAliasDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("TV Device Name") },
            text = {
                OutlinedTextField(
                    value = draftAlias,
                    onValueChange = { draftAlias = it.take(32) },
                    label = { Text("Device name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tv_alias_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = draftAlias.trim()
                        if (clean.isNotEmpty()) viewModel.updateAlias(clean)
                        showAliasDialog = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAliasDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TvReceivePane(
    alias: String,
    browserUrl: String,
    pairPayload: String,
    isServerRunning: Boolean,
    peerCount: Int,
    pendingRequests: List<IncomingTransferRequest>,
    activeTransfers: List<ActiveTransfer>,
    onToggleServer: () -> Unit,
    onRestartServer: () -> Unit,
    onRescan: () -> Unit,
    onRespondIncoming: (String, Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Big Scannable QR Pairing Card
        Surface(
            modifier = Modifier
                .width(340.dp)
                .fillMaxHeight(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Scan to Send to TV",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Point your phone camera to beam files over local Wi-Fi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                PairingMatrixCode(
                    payload = pairPayload,
                    modifier = Modifier.size(210.dp),
                )
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = browserUrl,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // Right Status, Controls & Live Transfers Column
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alias,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (isServerRunning) "Ready on Wi-Fi · $peerCount nearby device(s)" else "Receive paused",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isServerRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (isServerRunning) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                            ) {
                                Text(
                                    text = if (isServerRunning) "● ONLINE" else "● PAUSED",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isServerRunning) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionButton(
                                label = if (isServerRunning) "Pause" else "Resume",
                                icon = if (isServerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                primary = true,
                                testTag = "tv_toggle_server",
                                onClick = onToggleServer,
                            )
                            TvActionButton(
                                label = "Restart",
                                icon = Icons.Rounded.Refresh,
                                primary = false,
                                testTag = "tv_restart_server",
                                onClick = onRestartServer,
                            )
                            TvActionButton(
                                label = "Rescan",
                                icon = Icons.Rounded.Wifi,
                                primary = false,
                                testTag = "tv_rescan",
                                onClick = onRescan,
                            )
                        }
                    }
                }
            }

            if (pendingRequests.isNotEmpty()) {
                items(pendingRequests, key = { it.sessionId }) { req ->
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Incoming from ${req.senderAlias}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "${req.files.size} file(s) · ${formatBytes(req.totalBytes)} · ${req.senderIp}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TvActionButton(
                                    label = "Accept",
                                    icon = Icons.Rounded.Check,
                                    primary = true,
                                    testTag = "tv_accept_${req.sessionId}",
                                    onClick = { onRespondIncoming(req.sessionId, true) },
                                )
                                TvActionButton(
                                    label = "Decline",
                                    icon = Icons.Rounded.Close,
                                    primary = false,
                                    testTag = "tv_decline_${req.sessionId}",
                                    onClick = { onRespondIncoming(req.sessionId, false) },
                                )
                            }
                        }
                    }
                }
            }

            if (activeTransfers.isNotEmpty()) {
                items(activeTransfers.take(5), key = { it.id }) { transfer ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = transfer.fileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = when (transfer.status) {
                                        TransferStatus.IN_PROGRESS -> formatSpeed(transfer.speedBytesPerSec)
                                        TransferStatus.COMPLETED -> "Done"
                                        TransferStatus.FAILED -> "Failed"
                                        TransferStatus.CANCELLED -> "Cancelled"
                                        else -> transfer.status.name
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { transfer.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                            )
                            Text(
                                text = "${formatBytes(transfer.transferredBytes)} / ${formatBytes(transfer.totalBytes)} · ${transfer.peerAlias}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (pendingRequests.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Waiting for files…",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Open kiraDrop on your phone, tablet, or laptop on the same Wi-Fi network — or scan the QR code on the left. Saved files land in Downloads/kiraDrop.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvDevicesPane(
    peers: List<PeerDevice>,
    queuedCount: Int,
    onRescan: () -> Unit,
    onSendToPeer: (PeerDevice) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Nearby Devices",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (queuedCount > 0) "$queuedCount item(s) ready to send" else "Open Full App UI to pick files to send",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TvActionButton(
                label = "Rescan",
                icon = Icons.Rounded.Refresh,
                primary = true,
                testTag = "tv_devices_rescan",
                onClick = onRescan,
            )
        }

        if (peers.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "No nearby kiraDrop or LocalSend devices found yet. Make sure both devices share the same Wi-Fi or Ethernet LAN.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(28.dp),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 240.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(peers, key = { it.id }) { peer ->
                    TvFocusableCard(
                        onClick = { onSendToPeer(peer) },
                        testTag = "tv_peer_${peer.id}",
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = when (peer.deviceType) {
                                    DevicePlatform.DESKTOP -> Icons.Rounded.Computer
                                    DevicePlatform.WEB -> Icons.Rounded.Devices
                                    else -> Icons.Rounded.PhoneAndroid
                                },
                                contentDescription = peer.alias,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = peer.alias,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${peer.ip}:${peer.port}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvHistoryPane(
    records: List<TransferRecordEntity>,
    onOpen: (TransferRecordEntity) -> Unit,
    onDelete: (TransferRecordEntity) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Recent Files",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        if (records.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Received and sent files will appear here for quick viewing on your TV.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(28.dp),
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(records, key = { it.id }) { rec ->
                    TvFocusableCard(
                        onClick = { onOpen(rec) },
                        testTag = "tv_history_${rec.id}",
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Icon(
                                Icons.Rounded.OpenInNew,
                                contentDescription = "Open file",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.fileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${formatBytes(rec.sizeBytes)} · ${rec.direction} · ${rec.peerAlias}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = { onDelete(rec) },
                                modifier = Modifier.testTag("tv_del_${rec.id}"),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSettingsPane(
    settings: FluxSettings,
    activePort: Int,
    onEditAlias: () -> Unit,
    onToggleQuickSave: (Boolean) -> Unit,
    onToggleRequirePin: (Boolean) -> Unit,
    onCycleTheme: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onCheckUpdatesNow: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item {
            Text(
                text = "TV Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        item {
            TvSettingRow(
                title = "Device Name",
                subtitle = "${settings.deviceAlias} (Port $activePort)",
                testTag = "tv_setting_alias",
                onClick = onEditAlias,
            ) {
                Text("Edit", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            TvSettingRow(
                title = "Quick Save",
                subtitle = "Automatically accept incoming files without prompt",
                testTag = "tv_setting_quicksave",
                onClick = { onToggleQuickSave(!settings.quickSave) },
            ) {
                Switch(checked = settings.quickSave, onCheckedChange = onToggleQuickSave)
            }
        }
        item {
            TvSettingRow(
                title = "Require PIN",
                subtitle = "Ask senders for a PIN before receiving files",
                testTag = "tv_setting_pin",
                onClick = { onToggleRequirePin(!settings.requirePin) },
            ) {
                Switch(checked = settings.requirePin, onCheckedChange = onToggleRequirePin)
            }
        }
        item {
            TvSettingRow(
                title = "Theme",
                subtitle = settings.themePreference.name.lowercase().replaceFirstChar(Char::uppercase),
                testTag = "tv_setting_theme",
                onClick = onCycleTheme,
            ) {
                Text("Switch", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            TvSettingRow(
                title = "Auto-check updates",
                subtitle = "Checks GitHub Releases (${settings.updateRepoSlug})",
                testTag = "tv_setting_auto_check",
                onClick = { onToggleAutoCheckUpdates(!settings.autoCheckUpdates) },
            ) {
                Switch(checked = settings.autoCheckUpdates, onCheckedChange = onToggleAutoCheckUpdates)
            }
        }
        item {
            TvSettingRow(
                title = "Auto-update from GitHub",
                subtitle = "Automatically download latest APK to Downloads/kiraDrop",
                testTag = "tv_setting_auto_update",
                onClick = { onToggleAutoUpdate(!settings.autoUpdateEnabled) },
            ) {
                Switch(checked = settings.autoUpdateEnabled, onCheckedChange = onToggleAutoUpdate)
            }
        }
        item {
            TvSettingRow(
                title = "Check for updates",
                subtitle = "Current version v${FluxProtocol.APP_VERSION}",
                testTag = "tv_setting_check_updates",
                onClick = onCheckUpdatesNow,
            ) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TvNavButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    testTag: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "tv_nav_scale")
    val bg = when {
        focused -> MaterialTheme.colorScheme.primaryContainer
        selected -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> Color.Transparent
    }
    val border = if (focused) {
        BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
    } else if (selected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused || selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                color = if (focused || selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = badgeCount.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TvActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "tv_btn_scale")
    val modifier = Modifier
        .height(48.dp)
        .scale(scale)
        .onFocusChanged { focused = it.isFocused }
        .testTag(testTag)
    val border = if (focused) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onBackground) else null
    if (primary) {
        Button(
            onClick = onClick,
            border = border,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            border = border ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 18.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TvFocusableCard(
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, label = "tv_card_scale")
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        color = if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        content = content,
    )
}

@Composable
private fun TvSettingRow(
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    TvFocusableCard(onClick = onClick, testTag = testTag) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            trailing()
        }
    }
}
