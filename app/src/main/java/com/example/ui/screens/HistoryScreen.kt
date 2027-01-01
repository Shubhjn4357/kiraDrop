package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.files.FileUtils
import com.example.core.model.formatBytes
import com.example.data.TransferRecordEntity
import com.example.ui.components.fileCategoryIcon
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.FluxDropViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    RECEIVED("Received"),
    SENT("Sent"),
    IMAGES("Images"),
    DOCS("Docs"),
}

@Composable
fun HistoryScreen(
    viewModel: FluxDropViewModel,
    records: List<TransferRecordEntity>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenStats: () -> Unit = {},
    selfDestructTargets: Map<Long, Long> = emptyMap(),
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val timeFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) viewModel.exportHistoryJson(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importHistoryJson(uri) }

    val filtered = remember(records, query, filter) {
        records.filter { rec ->
            val matchFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.RECEIVED -> rec.direction == "RECEIVE"
                HistoryFilter.SENT -> rec.direction == "SEND"
                HistoryFilter.IMAGES -> rec.mimeType.startsWith("image/")
                HistoryFilter.DOCS -> rec.mimeType.contains("pdf") || rec.mimeType.startsWith("text/")
            }
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() || rec.fileName.lowercase().contains(q) || rec.peerAlias.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "topbar") {
                var historyMenuOpen by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("history_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                    if (records.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                multiSelectMode = !multiSelectMode
                                if (!multiSelectMode) selectedIds = emptySet()
                            },
                            modifier = Modifier.testTag("history_select_mode_button"),
                        ) {
                            Icon(
                                imageVector = if (multiSelectMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                                contentDescription = if (multiSelectMode) "Exit selection" else "Select multiple items",
                                tint = if (multiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(onClick = onOpenStats, modifier = Modifier.testTag("history_stats_button")) {
                        Icon(Icons.Rounded.BarChart, contentDescription = "Transfer analytics")
                    }
                    Box {
                        IconButton(onClick = { historyMenuOpen = true }, modifier = Modifier.testTag("history_more_menu")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More history options")
                        }
                        DropdownMenu(expanded = historyMenuOpen, onDismissRequest = { historyMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Import JSON") },
                                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                onClick = {
                                    historyMenuOpen = false
                                    importLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                            )
                            if (records.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Export JSON") },
                                    leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null) },
                                    onClick = {
                                        historyMenuOpen = false
                                        exportLauncher.launch("kiradrop_history.json")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear history") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        historyMenuOpen = false
                                        viewModel.clearHistory()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search file or device…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
                )
            }

            item(key = "chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HistoryFilter.entries) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = if (records.isEmpty()) "No history yet" else "No matching transfers",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Files you send or receive appear here locally with quick preview and share actions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { rec ->
                    var shredMenuOpen by remember(rec.id) { mutableStateOf(false) }
                    var thumbBounds by remember(rec.id) {
                        mutableStateOf<com.example.ui.viewmodel.PreviewSourceBounds?>(null)
                    }
                    val expiresAt = selfDestructTargets[rec.id] ?: 0L
                    val minsLeft = if (expiresAt > 0L) ((expiresAt - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L) else 0L
                    val isSelected = rec.id in selectedIds
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .clip(RoundedCornerShape(18.dp))
                            .combinedClickable(
                                onClick = {
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - rec.id else selectedIds + rec.id
                                    } else {
                                        viewModel.openHistoryPreview(rec, thumbBounds)
                                    }
                                },
                                onLongClick = {
                                    multiSelectMode = true
                                    selectedIds = selectedIds + rec.id
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AnimatedVisibility(visible = multiSelectMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + rec.id else selectedIds - rec.id
                                    },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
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
                                if (rec.mimeType.startsWith("image/") && rec.localUri != null) {
                                    AsyncImage(
                                        model = rec.localUri,
                                        contentDescription = rec.fileName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Icon(fileCategoryIcon(rec.mimeType, rec.fileName), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(rec.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        imageVector = if (rec.direction == "SEND") Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                        contentDescription = null,
                                        tint = if (rec.status == "COMPLETED") StatusSuccess else StatusError,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        "${rec.peerAlias} · ${formatBytes(rec.sizeBytes)} · ${timeFormatter.format(Date(rec.timestampMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (expiresAt > 0L) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = "Self-destruct armed",
                                            tint = StatusError,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = "Self-destructs in ~${minsLeft}m",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusError,
                                        )
                                    }
                                }
                            }
                            if (rec.localUri != null) {
                                IconButton(onClick = { FileUtils.shareToOtherApps(context, rec.localUri, rec.mimeType, rec.fileName) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.cd_share_file))
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { shredMenuOpen = true },
                                    modifier = Modifier.testTag("history_self_destruct_button"),
                                ) {
                                    Icon(
                                        imageVector = if (expiresAt > 0L) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Timer,
                                        contentDescription = "Self-destruct or shred file",
                                        tint = if (expiresAt > 0L) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                DropdownMenu(expanded = shredMenuOpen, onDismissRequest = { shredMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Self-destruct in 5 min") },
                                        onClick = {
                                            viewModel.setHistorySelfDestruct(rec.id, 5)
                                            shredMenuOpen = false
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Self-destruct in 1 hour") },
                                        onClick = {
                                            viewModel.setHistorySelfDestruct(rec.id, 60)
                                            shredMenuOpen = false
                                        },
                                    )
                                    if (expiresAt > 0L) {
                                        DropdownMenuItem(
                                            text = { Text("Clear self-destruct timer") },
                                            onClick = {
                                                viewModel.setHistorySelfDestruct(rec.id, 0)
                                                shredMenuOpen = false
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Shred file & entry now", color = StatusError) },
                                        onClick = {
                                            viewModel.shredHistoryItemNow(rec)
                                            shredMenuOpen = false
                                        },
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.deleteHistoryItem(rec.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item))
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(if (multiSelectMode) 88.dp else 16.dp)) }
        }

        AnimatedVisibility(
            visible = multiSelectMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            selectedIds = if (selectedIds.size == filtered.size) emptySet()
                            else filtered.map { it.id }.toSet()
                        },
                        modifier = Modifier.testTag("history_batch_select_all"),
                    ) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                    }
                    IconButton(
                        onClick = {
                            val items = filtered.filter { it.id in selectedIds && !it.localUri.isNullOrBlank() }
                            val uris = items.mapNotNull { runCatching { Uri.parse(it.localUri) }.getOrNull() }
                            if (uris.size == 1) {
                                val first = items.first()
                                FileUtils.shareToOtherApps(context, first.localUri!!, first.mimeType, first.fileName)
                            } else if (uris.size > 1) {
                                FileUtils.shareMultipleToOtherApps(context, uris)
                            }
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier.testTag("history_batch_share"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share selected")
                    }
                    IconButton(
                        onClick = {
                            viewModel.deleteHistoryItems(selectedIds)
                            selectedIds = emptySet()
                            multiSelectMode = false
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier.testTag("history_batch_delete"),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete selected",
                            tint = if (selectedIds.isNotEmpty()) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
