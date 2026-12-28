package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.BorderStroke
import com.example.ui.components.KiraBottomDrawer
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.files.FileUtils
import com.example.core.model.FailedTransferBatch
import com.example.core.model.FluxSettings
import com.example.core.model.PeerCustomLabel
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.QuickSnippet
import com.example.core.model.ScheduledDrop
import com.example.core.model.SendMode
import com.example.core.model.formatBytes
import com.example.core.protocol.DevicePlatform
import com.example.data.TrustedPeerEntity
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SkeletonPeerCard
import com.example.ui.components.fileCategoryIcon
import com.example.ui.components.kiraPressScale
import com.example.ui.components.kiraStaggeredEntrance
import com.example.ui.viewmodel.FluxDropViewModel

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class LaunchableAppEntry(
    val name: String,
    val packageName: String,
    val apkPath: String,
    val sizeBytes: Long,
    val isSystem: Boolean,
)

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
    failedTransfers: List<FailedTransferBatch> = emptyList(),
    peerCustomLabels: Map<String, PeerCustomLabel> = emptyMap(),
    scheduledDrops: List<ScheduledDrop> = emptyList(),
    isAutoScanning: Boolean = false,
    hasLocalNetworkPermission: Boolean = true,
    onRequestLocalNetwork: () -> Unit = {},
    quickSnippets: List<QuickSnippet> = emptyList(),
    onOpenRadar: () -> Unit = {},
    onOpenNfcSend: () -> Unit = {},
) {
    val context = LocalContext.current
    var showManualDialog by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showFavouritesDialog by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }
    var showTroubleshootDialog by remember { mutableStateOf(false) }
    var showAppsDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showSnippetsDialog by remember { mutableStateOf(false) }
    var editingLabelPeer by remember { mutableStateOf<PeerDevice?>(null) }
    var queueSelectMode by remember { mutableStateOf(false) }
    var selectedQueueIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var manualIpText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    LaunchedEffect(queuedItems.size) {
        if (queuedItems.isEmpty()) {
            queueSelectMode = false
            selectedQueueIds = emptySet()
        } else {
            val validIds = queuedItems.map { it.id }.toSet()
            selectedQueueIds = selectedQueueIds.intersect(validIds)
        }
    }

    val sortedPeers = remember(peers, peerCustomLabels) {
        peers.sortedWith(
            compareByDescending<PeerDevice> {
                val key = it.fingerprint.ifBlank { it.ip }
                peerCustomLabels[key]?.pinned == true
            }.thenByDescending { it.isTrusted }
                .thenBy { it.alias.lowercase() },
        )
    }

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

    var appSearchQuery by remember { mutableStateOf("") }
    var includeSystemApps by remember { mutableStateOf(false) }
    var launchableApps by remember { mutableStateOf<List<LaunchableAppEntry>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(false) }
    var loadedSystemFlag by remember { mutableStateOf<Boolean?>(null) }
    val appIconCache = remember { mutableStateMapOf<String, ImageBitmap>() }

    LaunchedEffect(showAppsDialog, includeSystemApps) {
        if (!showAppsDialog) return@LaunchedEffect
        if (loadedSystemFlag == includeSystemApps && launchableApps.isNotEmpty()) return@LaunchedEffect
        isLoadingApps = true
        val scanned = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { info ->
                        val ai = info.activityInfo.applicationInfo
                        val apkPath = ai.sourceDir ?: return@mapNotNull null
                        val apkFile = File(apkPath)
                        if (!apkFile.exists() || !apkFile.canRead()) return@mapNotNull null
                        val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                            (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                        if (isSystem && !includeSystemApps) return@mapNotNull null
                        LaunchableAppEntry(
                            name = info.loadLabel(pm).toString(),
                            packageName = ai.packageName,
                            apkPath = apkPath,
                            sizeBytes = apkFile.length(),
                            isSystem = isSystem,
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
        }
        launchableApps = scanned
        loadedSystemFlag = includeSystemApps
        isLoadingApps = false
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.selection_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(
                        onClick = { showSnippetsDialog = true },
                        modifier = Modifier.testTag("open_snippets_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmarks,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        val snipLabel = stringResource(R.string.snippets_label)
                        Text(if (quickSnippets.isEmpty()) snipLabel else "$snipLabel (${quickSnippets.size})")
                    }
                }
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
                            label = stringResource(R.string.tile_file),
                            modifier = Modifier.weight(1f).kiraStaggeredEntrance(0, enabled = settings.animationsEnabled).testTag("pick_files_button"),
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.Image,
                            label = stringResource(R.string.tile_media),
                            modifier = Modifier.weight(1f).kiraStaggeredEntrance(1, enabled = settings.animationsEnabled).testTag("pick_media_button"),
                            onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.ContentPaste,
                            label = stringResource(R.string.tile_paste),
                            modifier = Modifier.weight(1f).kiraStaggeredEntrance(2, enabled = settings.animationsEnabled).testTag("paste_clipboard_button"),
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
                            label = stringResource(R.string.tile_text),
                            modifier = Modifier.weight(1f).kiraStaggeredEntrance(3, enabled = settings.animationsEnabled).testTag("pick_text_button"),
                            onClick = { showTextDialog = true },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.Folder,
                            label = stringResource(R.string.tile_folder),
                            modifier = Modifier.weight(1f).kiraStaggeredEntrance(4, enabled = settings.animationsEnabled).testTag("pick_folder_button"),
                            onClick = { folderPicker.launch(null) },
                        )
                        SelectionGridTile(
                            icon = Icons.Rounded.Apps,
                            label = stringResource(R.string.tile_app),
                            modifier = Modifier.weight(1f).kiraStaggeredEntrance(5, enabled = settings.animationsEnabled).testTag("pick_app_button"),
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
                item(key = "queue_tools_row") {
                    val hasImages = remember(queuedItems) { queuedItems.any { it.mimeType.startsWith("image/") && it.uriString != null } }
                    val effectiveSplitBytes = (settings.splitChunkMb.takeIf { it > 0 } ?: 25) * 1024L * 1024L
                    val canSplit = remember(queuedItems, effectiveSplitBytes) {
                        queuedItems.any {
                            it.kind == QueuedItemKind.FILE &&
                                it.uriString != null &&
                                it.sizeBytes > effectiveSplitBytes
                        }
                    }
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "tool_select_reorder") {
                            FilterChip(
                                selected = queueSelectMode,
                                onClick = {
                                    queueSelectMode = !queueSelectMode
                                    if (!queueSelectMode) selectedQueueIds = emptySet()
                                },
                                label = { Text(if (queueSelectMode) "Done" else "Reorder / Select") },
                                leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("queue_select_reorder_chip"),
                            )
                        }
                        item(key = "tool_schedule") {
                            FilterChip(
                                selected = false,
                                onClick = { showScheduleDialog = true },
                                label = { Text("Schedule") },
                                leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("schedule_drop_chip"),
                            )
                        }
                        item(key = "tool_rename") {
                            FilterChip(
                                selected = false,
                                onClick = { showBatchRenameDialog = true },
                                label = { Text("Batch Rename") },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("batch_rename_chip"),
                            )
                        }
                        if (canSplit) {
                            item(key = "tool_split") {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.splitQueuedLargeFiles() },
                                    label = { Text("Split Parts") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("split_parts_chip"),
                                )
                            }
                        }
                        if (hasImages) {
                            item(key = "tool_compress") {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.compressQueuedImagesAndStripExif() },
                                    label = { Text("Compress & Strip EXIF") },
                                    modifier = Modifier.testTag("compress_exif_chip"),
                                )
                            }
                            item(key = "tool_pdf") {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.mergeQueuedImagesToPdf() },
                                    label = { Text("Merge to PDF") },
                                    modifier = Modifier.testTag("merge_pdf_chip"),
                                )
                            }
                        }
                    }
                }
                items(queuedItems, key = { it.id }) { item ->
                    val idx = queuedItems.indexOfFirst { it.id == item.id }
                    val isSelected = item.id in selectedQueueIds
                    var thumbBounds by remember(item.id) {
                        mutableStateOf<com.example.ui.viewmodel.PreviewSourceBounds?>(null)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .kiraPressScale(0.98f, enabled = settings.animationsEnabled)
                            .combinedClickable(
                                onClick = {
                                    if (queueSelectMode) {
                                        selectedQueueIds = if (isSelected) selectedQueueIds - item.id else selectedQueueIds + item.id
                                    } else {
                                        viewModel.openPreview(item, thumbBounds)
                                    }
                                },
                                onLongClick = {
                                    queueSelectMode = true
                                    selectedQueueIds = selectedQueueIds + item.id
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AnimatedVisibility(visible = queueSelectMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedQueueIds = if (checked) selectedQueueIds + item.id else selectedQueueIds - item.id
                                    },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .onGloballyPositioned { coords ->
                                        val pos = coords.positionInRoot()
                                        thumbBounds = com.example.ui.viewmodel.PreviewSourceBounds(
                                            left = pos.x,
                                            top = pos.y,
                                            width = coords.size.width.toFloat(),
                                            height = coords.size.height.toFloat(),
                                        )
                                    }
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
                            if (queueSelectMode) {
                                IconButton(
                                    onClick = { viewModel.moveQueuedItem(item.id, -1) },
                                    enabled = idx > 0,
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    onClick = { viewModel.moveQueuedItem(item.id, 1) },
                                    enabled = idx >= 0 && idx < queuedItems.lastIndex,
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                }
                            } else {
                                IconButton(onClick = { viewModel.removeQueuedItem(item.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_remove_item))
                                }
                            }
                        }
                    }
                }
            }

            if (scheduledDrops.isNotEmpty()) {
                item(key = "scheduled_drops_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth().testTag("scheduled_drops_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Text("${scheduledDrops.size} scheduled drop(s)", style = MaterialTheme.typography.titleSmall)
                            }
                            scheduledDrops.forEach { drop ->
                                val timingLabel = if (drop.sendWhenOnline) {
                                    "When ${drop.peerAlias} is online"
                                } else {
                                    val minsLeft = ((drop.triggerAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                                    "In ~${minsLeft}m to ${drop.peerAlias}"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${drop.items.size} item(s)", style = MaterialTheme.typography.bodySmall)
                                        Text(timingLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { viewModel.sendScheduledDropNow(drop) }) { Text("Send now") }
                                    IconButton(onClick = { viewModel.cancelScheduledDrop(drop.id) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel scheduled drop")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (failedTransfers.isNotEmpty()) {
                item(key = "failed_transfers_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("failed_transfers_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "${failedTransfers.size} failed transfer(s)",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                                Button(
                                    onClick = { viewModel.retryAllFailedTransfers() },
                                    modifier = Modifier.testTag("retry_all_failed_button"),
                                ) {
                                    Text("Retry all")
                                }
                            }
                            failedTransfers.forEach { batch ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${batch.peer.alias} · ${batch.items.size} item(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = batch.errorMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.retryFailedTransfer(batch) },
                                        modifier = Modifier.testTag("retry_single_failed_button"),
                                    ) {
                                        Text("Retry")
                                    }
                                    IconButton(
                                        onClick = { viewModel.dismissFailedTransfer(batch.id) },
                                        modifier = Modifier.testTag("dismiss_failed_button"),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss failed transfer")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Nearby Devices Header Row (compact to avoid crushing title on 360.dp phones)
            item(key = "nearby_header") {
                var headerMenuOpen by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.nearby_devices),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    var rescanSpinTarget by remember { mutableFloatStateOf(0f) }
                    val rescanSpin by animateFloatAsState(
                        targetValue = rescanSpinTarget,
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                        label = "send_rescan_spin",
                    )
                    IconButton(
                        onClick = {
                            rescanSpinTarget += 360f
                            viewModel.refreshNetwork()
                        },
                        modifier = Modifier.testTag("rescan_devices_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_scan_devices),
                            modifier = Modifier.graphicsLayer { rotationZ = rescanSpin },
                        )
                    }
                    IconButton(onClick = { showQrScanner = true }, modifier = Modifier.testTag("send_scan_qr_button")) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan pairing QR code")
                    }
                    IconButton(onClick = { showManualDialog = true }, modifier = Modifier.testTag("add_manual_peer_button")) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = stringResource(R.string.cd_add_manual))
                    }
                    Box {
                        IconButton(onClick = { headerMenuOpen = true }, modifier = Modifier.testTag("send_more_menu_button")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More nearby options")
                        }
                        DropdownMenu(expanded = headerMenuOpen, onDismissRequest = { headerMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_device_radar)) },
                                leadingIcon = { Icon(Icons.Rounded.Radar, contentDescription = null) },
                                onClick = {
                                    headerMenuOpen = false
                                    onOpenRadar()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_nfc_send)) },
                                leadingIcon = { Icon(Icons.Rounded.Nfc, contentDescription = null) },
                                onClick = {
                                    headerMenuOpen = false
                                    onOpenNfcSend()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_favourites)) },
                                leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null) },
                                onClick = {
                                    headerMenuOpen = false
                                    showFavouritesDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_send_mode)) },
                                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                onClick = {
                                    headerMenuOpen = false
                                    showModeDialog = true
                                },
                            )
                        }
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
                                text = stringResource(R.string.auto_scanning_wifi, localIp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.no_devices_found),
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
                            text = stringResource(R.string.troubleshoot_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showTroubleshootDialog = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("troubleshoot_button"),
                        )
                        Text(
                            text = stringResource(R.string.same_wifi_hint),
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
                items(sortedPeers, key = { it.id }) { peer ->
                    val isSwarmMode = settings.sendMode == SendMode.MULTIPLE
                    val isSelected = peer.id in selectedSwarmIds
                    val labelKey = peer.fingerprint.ifBlank { peer.ip }
                    val customLabel = peerCustomLabels[labelKey]
                    ReferencePeerCard(
                        peer = peer,
                        customLabel = customLabel,
                        isSwarmMode = isSwarmMode,
                        isSwarmSelected = isSelected,
                        modifier = Modifier
                            .animateItem()
                            .kiraStaggeredEntrance(
                                index = sortedPeers.indexOf(peer).coerceAtMost(6),
                                enabled = settings.animationsEnabled,
                            ),
                        onClick = {
                            if (isSwarmMode) viewModel.toggleSwarmPeerSelection(peer.id)
                            else viewModel.sendToPeer(peer)
                        },
                        onPushClipboard = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            viewModel.pushClipboardToPeer(peer, clipText)
                        },
                        onEditLabel = { editingLabelPeer = peer },
                        onToggleFavourite = { viewModel.toggleTrustPeer(peer) },
                    )
                }
            }

            item { Spacer(Modifier.height(if (queueSelectMode) 154.dp else 104.dp)) }
        }

        AnimatedVisibility(
            visible = queueSelectMode && queuedItems.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 92.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (selectedQueueIds.isEmpty()) "Tap or ↑↓ reorder" else "${selectedQueueIds.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            selectedQueueIds = if (selectedQueueIds.size == queuedItems.size) emptySet()
                            else queuedItems.map { it.id }.toSet()
                        },
                        modifier = Modifier.testTag("queue_batch_select_all"),
                    ) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = "Select all queued items")
                    }
                    IconButton(
                        onClick = {
                            viewModel.removeQueuedItems(selectedQueueIds)
                            selectedQueueIds = emptySet()
                        },
                        enabled = selectedQueueIds.isNotEmpty(),
                        modifier = Modifier.testTag("queue_batch_remove"),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove selected items",
                            tint = if (selectedQueueIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        val detectedSmart = remember(manualIpText, activePort) {
            com.example.core.protocol.PairingLinkParser.parseSmart(manualIpText, activePort)
        }
        val detectedLabel = when (detectedSmart?.kind) {
            com.example.core.protocol.SmartTargetKind.LOCAL_DEVICE -> "Local device · ${detectedSmart.host}:${detectedSmart.port}"
            com.example.core.protocol.SmartTargetKind.P2P_ROOM -> "P2P Room · ${detectedSmart.roomCode}"
            com.example.core.protocol.SmartTargetKind.GEOHASH_CHANNEL -> "Chat Channel · #${detectedSmart.geohash}"
            null -> null
        }
        KiraBottomDrawer(
            onDismissRequest = { showManualDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Smart Connect") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter an IP address, link, kiradrop:// code, P2P room code, or #geohash channel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = manualIpText,
                        onValueChange = { manualIpText = it },
                        label = { Text("IP, URL, room code, or #geohash") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manual_ip_input"),
                    )
                    if (detectedLabel != null) {
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        ) {
                            Text(
                                text = "Detected: $detectedLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clip.isNotBlank()) manualIpText = clip.trim()
                            },
                            modifier = Modifier.testTag("smart_connect_paste_button"),
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste")
                        }
                        TextButton(
                            onClick = {
                                showManualDialog = false
                                showQrScanner = true
                            },
                            modifier = Modifier.testTag("smart_connect_scan_button"),
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan QR")
                        }
                    }
                    if (isAddingManual) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Connecting…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.handlePairingLink(manualIpText, autoSendQueue = queuedItems.isNotEmpty())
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
        KiraBottomDrawer(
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
        KiraBottomDrawer(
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
        KiraBottomDrawer(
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
        KiraBottomDrawer(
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
        val filteredApps = remember(launchableApps, appSearchQuery) {
            val q = appSearchQuery.trim().lowercase()
            if (q.isEmpty()) launchableApps
            else launchableApps.filter {
                it.name.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        KiraBottomDrawer(
            onDismissRequest = { showAppsDialog = false; appSearchQuery = "" },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(stringResource(R.string.select_app_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text(stringResource(R.string.search_apps_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("app_picker_search"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${filteredApps.size} app(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterChip(
                            selected = includeSystemApps,
                            onClick = { includeSystemApps = !includeSystemApps },
                            label = { Text(stringResource(R.string.system_apps_chip)) },
                            modifier = Modifier.testTag("app_picker_system_chip"),
                        )
                    }
                    if (isLoadingApps) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                        }
                    } else if (filteredApps.isEmpty()) {
                        Text(
                            text = if (appSearchQuery.isBlank()) "No shareable apps found." else "No apps match \"$appSearchQuery\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val iconBitmap = appIconCache[app.packageName]
                                LaunchedEffect(app.packageName) {
                                    if (!appIconCache.containsKey(app.packageName)) {
                                        val loaded = withContext(Dispatchers.IO) {
                                            runCatching {
                                                context.packageManager
                                                    .getApplicationIcon(app.packageName)
                                                    .toBitmap(width = 72, height = 72)
                                                    .asImageBitmap()
                                            }.getOrNull()
                                        }
                                        if (loaded != null) {
                                            appIconCache[app.packageName] = loaded
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            viewModel.addApkFileToQueue(app.name, app.apkPath)
                                            showAppsDialog = false
                                            appSearchQuery = ""
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (iconBitmap != null) {
                                        Image(
                                            bitmap = iconBitmap,
                                            contentDescription = app.name,
                                            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Apps,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${formatBytes(app.sizeBytes)} · ${app.packageName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppsDialog = false; appSearchQuery = "" }) { Text("Close") }
            },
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

    if (showScheduleDialog) {
        var selectedPeer by remember { mutableStateOf(sortedPeers.firstOrNull()) }
        var sendWhenOnline by remember { mutableStateOf(true) }
        var delayMinutes by remember { mutableStateOf(15) }
        KiraBottomDrawer(
            onDismissRequest = { showScheduleDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Schedule Drop") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sortedPeers.isEmpty()) {
                        Text(
                            "No nearby devices discovered yet. Connect or discover a peer first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text("Recipient", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(sortedPeers, key = { it.id }) { peer ->
                                FilterChip(
                                    selected = selectedPeer?.id == peer.id,
                                    onClick = { selectedPeer = peer },
                                    label = { Text(peer.alias, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                        Text("When to send", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = sendWhenOnline,
                                    onClick = { sendWhenOnline = true },
                                    label = { Text("When online") },
                                )
                            }
                            items(listOf(5, 15, 60)) { mins ->
                                FilterChip(
                                    selected = !sendWhenOnline && delayMinutes == mins,
                                    onClick = {
                                        sendWhenOnline = false
                                        delayMinutes = mins
                                    },
                                    label = { Text(if (mins == 60) "In 1h" else "In ${mins}m") },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedPeer?.let { viewModel.scheduleDrop(it, delayMinutes, sendWhenOnline) }
                        showScheduleDialog = false
                    },
                    enabled = selectedPeer != null,
                    modifier = Modifier.testTag("confirm_schedule_drop_button"),
                ) { Text("Schedule") }
            },
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) { Text("Cancel") }
            },
        )
    }

    editingLabelPeer?.let { targetPeer ->
        val labelKey = targetPeer.fingerprint.ifBlank { targetPeer.ip }
        val existing = peerCustomLabels[labelKey] ?: PeerCustomLabel()
        var nicknameDraft by remember(targetPeer.id) { mutableStateOf(existing.nickname) }
        var emojiDraft by remember(targetPeer.id) { mutableStateOf(existing.emoji) }
        var pinnedDraft by remember(targetPeer.id) { mutableStateOf(existing.pinned) }
        var autoAcceptOverride by remember(targetPeer.id) { mutableStateOf(existing.autoAcceptOverride) }
        var bypassQuietDraft by remember(targetPeer.id) { mutableStateOf(existing.bypassQuietHours) }
        val emojiChoices = listOf("", "💻", "📱", "🏠", "⚡", "🎬", "🔒", "⭐")

        KiraBottomDrawer(
            onDismissRequest = { editingLabelPeer = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Device Rules & Label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = targetPeer.alias,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = nicknameDraft,
                        onValueChange = { nicknameDraft = it.take(32) },
                        label = { Text("Custom nickname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("peer_nickname_input"),
                    )
                    Text("Badge emoji", style = MaterialTheme.typography.labelMedium)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(emojiChoices, key = { it }) { emoji ->
                            val selected = emojiDraft == emoji
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { emojiDraft = emoji }
                                    .testTag("peer_emoji_${emoji.ifEmpty { "none" }}"),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(if (emoji.isEmpty()) "—" else emoji)
                                    }
                                }
                            }
                        }
                    }
                    Text("Incoming auto-accept rule", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(null to "Global", true to "Always", false to "Ask").forEach { (value, label) ->
                            FilterChip(
                                selected = autoAcceptOverride == value,
                                onClick = { autoAcceptOverride = value },
                                label = { Text(label) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Bypass Quiet Hours", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = bypassQuietDraft,
                            onCheckedChange = { bypassQuietDraft = it },
                            modifier = Modifier.testTag("peer_bypass_quiet_switch"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Pin to top", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = pinnedDraft,
                            onCheckedChange = { pinnedDraft = it },
                            modifier = Modifier.testTag("peer_pin_switch"),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePeerCustomLabel(
                            peer = targetPeer,
                            nickname = nicknameDraft.trim(),
                            emoji = emojiDraft,
                            pinned = pinnedDraft,
                            autoAcceptOverride = autoAcceptOverride,
                            bypassQuietHours = bypassQuietDraft,
                        )
                        editingLabelPeer = null
                    },
                    modifier = Modifier.testTag("save_peer_label_button"),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingLabelPeer = null }) { Text("Cancel") }
            },
        )
    }

    if (showBatchRenameDialog) {
        var prefixDraft by remember { mutableStateOf("") }
        var addNumbering by remember { mutableStateOf(true) }
        val previewRows = remember(queuedItems, prefixDraft, addNumbering) {
            val clean = prefixDraft.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val padWidth = queuedItems.size.toString().length.coerceAtLeast(2)
            queuedItems.take(4).mapIndexed { idx, item ->
                val dot = item.name.lastIndexOf('.')
                val ext = if (dot > 0 && dot < item.name.length - 1) item.name.substring(dot) else ""
                val origBase = if (dot > 0) item.name.substring(0, dot) else item.name
                val base = clean.ifEmpty { origBase }
                val num = if (addNumbering) "_${(idx + 1).toString().padStart(padWidth, '0')}" else ""
                item.name to "$base$num$ext"
            }
        }
        KiraBottomDrawer(
            onDismissRequest = { showBatchRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Batch Rename & Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = prefixDraft,
                        onValueChange = { prefixDraft = it.take(40) },
                        label = { Text("New prefix (optional)") },
                        placeholder = { Text("e.g. trip_photo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("batch_rename_prefix_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Append sequence numbers", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = addNumbering, onCheckedChange = { addNumbering = it })
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Preview", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            previewRows.forEach { (oldName, newName) ->
                                Text(
                                    text = "$oldName → $newName",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (queuedItems.size > 4) {
                                Text(
                                    text = "+${queuedItems.size - 4} more item(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.batchRenameQueuedItems(prefixDraft, addNumbering)
                        showBatchRenameDialog = false
                    },
                    enabled = prefixDraft.isNotBlank() || addNumbering,
                    modifier = Modifier.testTag("confirm_batch_rename_button"),
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchRenameDialog = false }) { Text("Cancel") }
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
                            text = "Save reusable text like Wi-Fi details, addresses, or links for 1-tap sending.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 190.dp),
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
                                            viewModel.queueQuickSnippet(s)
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
                        label = { Text("Title (e.g. Home Wi-Fi)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("snippet_title_input"),
                    )
                    OutlinedTextField(
                        value = snippetBody,
                        onValueChange = { snippetBody = it.take(1000) },
                        label = { Text("Text content") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("snippet_body_input"),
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
                    modifier = Modifier.testTag("save_snippet_button"),
                ) { Text("Save New") }
            },
            dismissButton = {
                TextButton(onClick = { showSnippetsDialog = false }) { Text("Close") }
            },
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
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .height(90.dp)
            .kiraPressScale(0.94f)
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReferencePeerCard(
    peer: PeerDevice,
    customLabel: PeerCustomLabel?,
    isSwarmMode: Boolean,
    isSwarmSelected: Boolean,
    onClick: () -> Unit,
    onPushClipboard: () -> Unit,
    onEditLabel: () -> Unit,
    onToggleFavourite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var peerMenuOpen by remember(peer.id) { mutableStateOf(false) }
    val icon = when (peer.deviceType) {
        DevicePlatform.DESKTOP -> Icons.Outlined.Computer
        DevicePlatform.TABLET -> Icons.Outlined.TabletAndroid
        DevicePlatform.WEB -> Icons.Outlined.Language
        else -> Icons.Outlined.PhoneAndroid
    }
    val displayTitle = buildString {
        if (!customLabel?.emoji.isNullOrBlank()) append("${customLabel?.emoji} ")
        append(customLabel?.nickname?.takeIf { it.isNotBlank() } ?: peer.alias)
    }
    val isPinned = customLabel?.pinned == true
    val cardBg by animateColorAsState(
        targetValue = if (isSwarmMode && isSwarmSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(200),
        label = "peer_card_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSwarmMode && isSwarmSelected -> MaterialTheme.colorScheme.primary
            isPinned -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else -> androidx.compose.ui.graphics.Color.Transparent
        },
        animationSpec = tween(200),
        label = "peer_card_border",
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = if (borderColor != androidx.compose.ui.graphics.Color.Transparent) {
            BorderStroke(if (isSwarmMode && isSwarmSelected) 1.5.dp else 1.dp, borderColor)
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .kiraPressScale(0.97f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("send_to_peer_button"),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isSwarmMode) {
                Checkbox(
                    checked = isSwarmSelected,
                    onCheckedChange = { onClick() },
                )
            }
            Icon(icon, contentDescription = peer.deviceType.displayLabel, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(displayTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
                    } else if (peer.protocol == "webrtc") {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                            Text("DTLS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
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
            IconButton(onClick = onToggleFavourite, modifier = Modifier.testTag("toggle_peer_favourite_button")) {
                Icon(
                    imageVector = if (peer.isTrusted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favourite",
                    tint = if (peer.isTrusted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { peerMenuOpen = true }, modifier = Modifier.testTag("peer_more_menu_button")) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More device options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = peerMenuOpen, onDismissRequest = { peerMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Pin, rename & rules") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            peerMenuOpen = false
                            onEditLabel()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Push clipboard") },
                        leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                        onClick = {
                            peerMenuOpen = false
                            onPushClipboard()
                        },
                    )
                }
            }
        }
    }
}
