package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.files.FileUtils
import com.example.core.model.FluxSettings
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.SendMode
import com.example.core.model.formatBytes
import com.example.core.protocol.DevicePlatform
import com.example.data.TrustedPeerEntity
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SkeletonPeerCard
import com.example.ui.components.fileCategoryIcon
import com.example.ui.viewmodel.FluxDropViewModel

private data class LaunchableAppEntry(val name: String, val packageName: String, val apkPath: String)

@Composable
fun SendScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    localIp: String,
    activePort: Int,
    queuedItems: List<QueuedItem>,
    peers: List<PeerDevice>,
    trustedPeers: List<TrustedPeerEntity>,
    isAddingManual: Boolean,
    modifier: Modifier = Modifier,
    selectedSwarmIds: Set<String> = emptySet(),
    isAutoScanning: Boolean = false,
    hasLocalNetworkPermission: Boolean = true,
    onRequestLocalNetwork: () -> Unit = {},
) {
    val context = LocalContext.current
    var showManualDialog by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showFavouritesDialog by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }
    var showTroubleshootDialog by remember { mutableStateOf(false) }
    var showAppsDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var manualIpText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris -> viewModel.addPickedUris(uris) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.addPickedUris(uris) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.addFolderAsZip(uri)
    }

    val launchableApps = remember(showAppsDialog) {
        if (!showAppsDialog) emptyList()
        else runCatching {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val ai = info.activityInfo.applicationInfo
                    val isUserApp = (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                    if (!isUserApp) return@mapNotNull null
                    LaunchableAppEntry(
                        name = info.loadLabel(pm).toString(),
                        packageName = ai.packageName,
                        apkPath = ai.sourceDir,
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Selection Title
            item(key = "selection_title") {
                Text(
                    text = "Selection",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
            }

            // Exact 2x3 Selection Tile Grid matching reference screenshot
            item(key = "selection_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SelectionGridTile(
                            icon = Icons.Rounded.Description,
                            label = "File",
                            modifier = Modifier.weight(1f).testTag("pick_files_button"),
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.Image,
                            label = "Media",
                            modifier = Modifier.weight(1f).testTag("pick_media_button"),
                            onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.ContentPaste,
                            label = "Paste",
                            modifier = Modifier.weight(1f).testTag("paste_clipboard_button"),
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clipText.isNotBlank()) viewModel.addTextNoteToQueue(clipText)
                                else viewModel.showBanner("Clipboard is empty")
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SelectionGridTile(
                            icon = Icons.AutoMirrored.Rounded.Sort,
                            label = "Text",
                            modifier = Modifier.weight(1f).testTag("pick_text_button"),
                            onClick = { showTextDialog = true },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.Folder,
                            label = "Folder",
                            modifier = Modifier.weight(1f).testTag("pick_folder_button"),
                            onClick = { folderPicker.launch(null) },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.Apps,
                            label = "App",
                            modifier = Modifier.weight(1f).testTag("pick_app_button"),
                            onClick = { showAppsDialog = true },
                        )
                    }
                }
            }

            // Selected Queue (only shown when files/text are picked)
            if (queuedItems.isNotEmpty()) {
                item(key = "queue_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${queuedItems.size} selected · ${formatBytes(queuedItems.sumOf { it.sizeBytes })}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        val shareableUris = remember(queuedItems) {
                            queuedItems.mapNotNull { it.uriString?.let(android.net.Uri::parse) }
                        }
                        if (shareableUris.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    FileUtils.shareMultipleToOtherApps(
                                        context = context,
                                        uris = shareableUris,
                                        mimeType = queuedItems.firstOrNull()?.mimeType ?: "*/*",
                                    )
                                },
                                modifier = Modifier.testTag("quick_share_handoff_button"),
                            ) {
                                Text("Quick Share")
                            }
                        }
                        TextButton(onClick = { viewModel.clearQueue() }, modifier = Modifier.testTag("clear_queue_button")) {
                            Text("Clear")
                        }
                    }
                }
                items(queuedItems, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openPreview(item) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.mimeType.startsWith("image/") && item.uriString != null) {
                                    AsyncImage(
                                        model = item.uriString,
                                        contentDescription = item.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Icon(
                                        fileCategoryIcon(item.mimeType, item.name),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatBytes(item.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.removeQueuedItem(item.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_item))
                            }
                        }
                    }
                }
            }

            // Nearby Devices Header Row with 4 icons matching reference screenshot
            item(key = "nearby_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Nearby devices",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.refreshNetwork() }, modifier = Modifier.testTag("rescan_devices_button")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_scan_devices))
                    }
                    IconButton(onClick = { showQrScanner = true }, modifier = Modifier.testTag("send_scan_qr_button")) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan pairing QR code")
                    }
                    IconButton(onClick = { showManualDialog = true }, modifier = Modifier.testTag("add_manual_peer_button")) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = stringResource(R.string.cd_add_manual))
                    }
                    IconButton(onClick = { showFavouritesDialog = true }, modifier = Modifier.testTag("favourites_button")) {
                        Icon(Icons.Rounded.Favorite, contentDescription = stringResource(R.string.cd_favourites))
                    }
                    IconButton(onClick = { showModeDialog = true }, modifier = Modifier.testTag("send_mode_button")) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.cd_send_mode))
                    }
                }
            }

            if (!hasLocalNetworkPermission) {
                item(key = "local_network_inline_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth().testTag("send_local_network_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Local Wi-Fi access required", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Android 17 asks once before apps can scan nearby devices on your Wi-Fi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = onRequestLocalNetwork,
                                modifier = Modifier.testTag("send_enable_local_network_button"),
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            } else if (peers.isEmpty()) {
                item(key = "inline_scan_status") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("send_auto_scan_status"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isAutoScanning) {
                            CircularProgressIndicator(
                                strokeWidth = 1.8.dp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Auto-scanning local Wi-Fi ($localIp)…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                text = "No devices found yet · Auto-discovery active",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item(key = "skeleton_peer") {
                    SkeletonPeerCard(animate = settings.animationsEnabled)
                }
                item(key = "troubleshoot") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 26.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Troubleshoot",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showTroubleshootDialog = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("troubleshoot_button"),
                        )
                        Text(
                            text = "Please ensure that the desired target is also on the same Wi-Fi network.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }
            } else {
                if (settings.sendMode == SendMode.MULTIPLE) {
                    item(key = "swarm_broadcast_bar") {
                        val selectedPeers = peers.filter { it.id in selectedSwarmIds }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (selectedPeers.isEmpty()) "Swarm Mode · Select devices"
                                    else "${selectedPeers.size} device(s) selected",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = { viewModel.sendToPeersSwarm(selectedPeers) },
                                    enabled = selectedPeers.isNotEmpty() && queuedItems.isNotEmpty(),
                                    modifier = Modifier.testTag("swarm_broadcast_button"),
                                ) {
                                    Text("Broadcast (${selectedPeers.size})")
                                }
                            }
                        }
                    }
                }
                items(peers, key = { it.id }) { peer ->
                    val isSwarmMode = settings.sendMode == SendMode.MULTIPLE
                    val isSelected = peer.id in selectedSwarmIds
                    ReferencePeerCard(
                        peer = peer,
                        isSwarmMode = isSwarmMode,
                        isSwarmSelected = isSelected,
                        onClick = {
                            if (isSwarmMode) viewModel.toggleSwarmPeerSelection(peer.id)
                            else viewModel.sendToPeer(peer)
                        },
                        onPushClipboard = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            viewModel.pushClipboardToPeer(peer, clipText)
                        },
                        onToggleFavourite = { viewModel.toggleTrustPeer(peer) },
                    )
                }
            }

            item { Spacer(Modifier.height(104.dp)) }
        }
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Manual Sending") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter an IP address (e.g. 192.168.1.42) or paste a kiradrop://pair?... QR link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = manualIpText,
                        onValueChange = { manualIpText = it },
                        label = { Text("IP[:Port] or Pairing Link") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manual_ip_input"),
                    )
                    if (isAddingManual) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Searching…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addManualPeer(manualIpText)
                        manualIpText = ""
                        showManualDialog = false
                    },
                    enabled = manualIpText.isNotBlank() && !isAddingManual,
                ) { Text("Connect") }
            },
            dismissButton = { TextButton(onClick = { showManualDialog = false }) { Text("Cancel") } },
        )
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Enter text") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Message, URL, or note") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("queue_text_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addTextNoteToQueue(noteText)
                        noteText = ""
                        showTextDialog = false
                    },
                    enabled = noteText.isNotBlank(),
                ) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { showTextDialog = false }) { Text("Cancel") } },
        )
    }

    if (showFavouritesDialog) {
        AlertDialog(
            onDismissRequest = { showFavouritesDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Favourites") },
            text = {
                if (trustedPeers.isEmpty()) {
                    Text(
                        "Tap the heart icon on any discovered device to save it here for quick access.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        trustedPeers.forEach { fav ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fav.alias, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${fav.lastIp}:${fav.lastPort} · ${fav.fingerprint.take(8)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            if (fav.autoAccept) "Auto-accept: ON" else "Auto-accept: Tap to enable",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (fav.autoAccept) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { viewModel.setPeerAutoAccept(fav.fingerprint, !fav.autoAccept) }
                                                .padding(vertical = 2.dp),
                                        )
                                    }
                                    IconButton(onClick = { viewModel.untrustPeer(fav.fingerprint) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFavouritesDialog = false }) { Text("Close") } },
        )
    }

    if (showModeDialog) {
        AlertDialog(
            onDismissRequest = { showModeDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Send mode") },
            text = {
                Column {
                    SendMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.updateSendMode(mode)
                                    showModeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.sendMode == mode, onClick = { viewModel.updateSendMode(mode); showModeDialog = false })
                            Spacer(Modifier.width(8.dp))
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModeDialog = false }) { Text("Close") } },
        )
    }

    if (showTroubleshootDialog) {
        AlertDialog(
            onDismissRequest = { showTroubleshootDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Troubleshoot Discovery") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• This device IP: $localIp:$activePort", style = MaterialTheme.typography.bodyMedium)
                    Text("• Multicast group: ${settings.multicastAddress}", style = MaterialTheme.typography.bodyMedium)
                    Text("• Make sure both devices are on the same Wi-Fi (not mobile data or guest AP isolation).", style = MaterialTheme.typography.bodyMedium)
                    Text("• Allow local network access on iOS/macOS or Windows Firewall for port $activePort.", style = MaterialTheme.typography.bodyMedium)
                    Text("• Or use Receive via link / Manual IP (+) to connect directly.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.scanSubnet()
                    showTroubleshootDialog = false
                }) { Text("Scan Subnet") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.restartServer()
                        showTroubleshootDialog = false
                    }) { Text("Restart") }
                    TextButton(onClick = { showTroubleshootDialog = false }) { Text("Close") }
                }
            },
        )
    }

    if (showAppsDialog) {
        AlertDialog(
            onDismissRequest = { showAppsDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Select App (APK)") },
            text = {
                if (launchableApps.isEmpty()) {
                    Text("No user-installed apps available to share.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(launchableApps, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewModel.addApkFileToQueue(app.name, app.apkPath)
                                        showAppsDialog = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(app.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppsDialog = false }) { Text("Close") } },
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { raw ->
                showQrScanner = false
                viewModel.handlePairingLink(raw)
            },
            onDismiss = { showQrScanner = false },
        )
    }
}

@Composable
private fun SelectionGridTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(90.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ReferencePeerCard(
    peer: PeerDevice,
    isSwarmMode: Boolean,
    isSwarmSelected: Boolean,
    onClick: () -> Unit,
    onPushClipboard: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    val icon = when (peer.deviceType) {
        DevicePlatform.DESKTOP -> Icons.Outlined.Computer
        DevicePlatform.TABLET -> Icons.Outlined.TabletAndroid
        DevicePlatform.WEB -> Icons.Outlined.Language
        else -> Icons.Outlined.PhoneAndroid
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSwarmMode && isSwarmSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (isSwarmMode && isSwarmSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("send_to_peer_button"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isSwarmMode) {
                Checkbox(
                    checked = isSwarmSelected,
                    onCheckedChange = { onClick() },
                )
            }
            Icon(icon, contentDescription = peer.deviceType.displayLabel, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(34.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(peer.alias, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text(peer.shortTag, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text(peer.channel.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    if (peer.protocol == "https") {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                            Text("TLS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    if (peer.meshPublicKey.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)) {
                            Text("E2E", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    if (peer.latencyMs > 0) {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                            Text("${peer.latencyMs}ms", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }
            IconButton(onClick = onPushClipboard, modifier = Modifier.testTag("push_clipboard_button")) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Push clipboard",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onToggleFavourite) {
                Icon(
                    imageVector = if (peer.isTrusted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favourite",
                    tint = if (peer.isTrusted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
