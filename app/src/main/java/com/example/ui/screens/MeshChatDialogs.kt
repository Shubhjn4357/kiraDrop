package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.QuickSnippet
import com.example.data.ClipboardSnippetEntity
import com.example.ui.components.KiraBottomDrawer
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeshClipboardHistorySheet(
    clipboardHistory: List<ClipboardSnippetEntity>,
    timeFmt: SimpleDateFormat,
    onDismiss: () -> Unit,
    onClearAll: () -> Unit,
    onPaste: (String) -> Unit,
    onSend: (String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                Text(
                    stringResource(R.string.mesh_clipboard_history_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                if (clipboardHistory.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("clipboard_clear_all_button"),
                    ) { Text(stringResource(R.string.mesh_clear_all)) }
                }
            }
            if (clipboardHistory.isEmpty()) {
                Text(
                    stringResource(R.string.mesh_clipboard_empty),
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
                                        IconButton(onClick = { onPaste(snippet.text.trim()) }) {
                                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste snippet into message box", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onSend(snippet.text) }) {
                                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send snippet to chat", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDelete(snippet.id) }) {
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

@Composable
internal fun MeshCreatePollDialog(
    onDismiss: () -> Unit,
    onSendPoll: (question: String, options: List<String>) -> Unit,
) {
    var pollQuestion by remember { mutableStateOf("") }
    var opt1 by remember { mutableStateOf("") }
    var opt2 by remember { mutableStateOf("") }
    var opt3 by remember { mutableStateOf("") }
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(stringResource(R.string.mesh_create_poll_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pollQuestion,
                    onValueChange = { pollQuestion = it.take(120) },
                    label = { Text(stringResource(R.string.mesh_poll_question_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("poll_question_input"),
                )
                OutlinedTextField(
                    value = opt1,
                    onValueChange = { opt1 = it.take(60) },
                    label = { Text(stringResource(R.string.mesh_poll_option_1)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("poll_option1_input"),
                )
                OutlinedTextField(
                    value = opt2,
                    onValueChange = { opt2 = it.take(60) },
                    label = { Text(stringResource(R.string.mesh_poll_option_2)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("poll_option2_input"),
                )
                OutlinedTextField(
                    value = opt3,
                    onValueChange = { opt3 = it.take(60) },
                    label = { Text(stringResource(R.string.mesh_poll_option_3_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            val opts = listOf(opt1, opt2, opt3).map { it.trim() }.filter { it.isNotEmpty() }
            Button(
                onClick = { onSendPoll(pollQuestion.trim(), opts) },
                enabled = pollQuestion.isNotBlank() && opts.size >= 2,
                modifier = Modifier.testTag("poll_send_button"),
            ) { Text(stringResource(R.string.mesh_send_poll)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
internal fun MeshQuickSnippetsDialog(
    quickSnippets: List<QuickSnippet>,
    onDismiss: () -> Unit,
    onInsertSnippet: (String) -> Unit,
    onAddSnippet: (title: String, body: String) -> Unit,
    onDeleteSnippet: (String) -> Unit,
) {
    var snippetTitle by remember { mutableStateOf("") }
    var snippetBody by remember { mutableStateOf("") }
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(stringResource(R.string.mesh_quick_snippets_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (quickSnippets.isEmpty()) {
                    Text(
                        text = stringResource(R.string.mesh_snippets_empty),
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
                                    .clickable { onInsertSnippet(s.body) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(s.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onDeleteSnippet(s.id) }) {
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
                    label = { Text(stringResource(R.string.mesh_snippet_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = snippetBody,
                    onValueChange = { snippetBody = it.take(1000) },
                    label = { Text(stringResource(R.string.mesh_snippet_body_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAddSnippet(snippetTitle, snippetBody)
                    snippetTitle = ""
                    snippetBody = ""
                },
                enabled = snippetBody.isNotBlank(),
            ) { Text(stringResource(R.string.mesh_save_new)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}
