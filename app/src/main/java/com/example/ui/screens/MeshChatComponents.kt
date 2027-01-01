package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ForwardToInbox
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import com.example.ui.components.KiraBottomDrawer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.MeshMessageEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "🔥", "✅", "👀")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeshMessageActionsSheet(
    msg: MeshMessageEntity,
    selfAlias: String,
    timeText: String,
    context: Context,
    canModify: Boolean,
    onReact: (String) -> Unit,
    onOpenEmojiPicker: () -> Unit = {},
    onReply: () -> Unit,
    onReplyInThread: () -> Unit,
    onEdit: () -> Unit,
    onPinToggle: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSaveVault: () -> Unit,
    onQueueSend: () -> Unit,
    onStarToggle: () -> Unit,
    onSelectMultiple: () -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("mesh_message_actions_sheet"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = "${if (msg.isOutgoing) selfAlias else msg.senderAlias} · $timeText",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = msg.text.ifBlank { if (msg.attachmentType == "IMAGE") "Photo" else "Voice note" },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                QUICK_REACTIONS.forEach { emoji ->
                    val selected = msg.reaction == emoji
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onReact(emoji) }
                            .testTag("mesh_react_$emoji"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, fontSize = 19.sp)
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onOpenEmojiPicker() }
                        .testTag("mesh_react_more"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = "+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            MeshSheetAction(Icons.AutoMirrored.Rounded.Reply, "Reply", testTag = "mesh_action_reply", onClick = onReply)
            MeshSheetAction(Icons.AutoMirrored.Rounded.Reply, "Reply in thread", testTag = "mesh_action_thread", onClick = onReplyInThread)
            if (canModify && msg.attachmentType.isBlank()) {
                MeshSheetAction(Icons.Rounded.Edit, "Edit message", testTag = "mesh_action_edit", onClick = onEdit)
            }
            MeshSheetAction(
                Icons.Rounded.PushPin,
                if (msg.isPinned) "Unpin message" else "Pin message",
                tint = if (msg.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                testTag = "mesh_action_pin",
                onClick = onPinToggle,
            )
            MeshSheetAction(Icons.Rounded.ContentCopy, "Copy text", testTag = "mesh_action_copy", onClick = onCopy)
            MeshSheetAction(Icons.Rounded.Share, "Share / Forward", testTag = "mesh_action_share", onClick = onShare)
            MeshSheetAction(Icons.Rounded.EnhancedEncryption, "Save to Encrypted Vault", testTag = "mesh_action_vault", onClick = onSaveVault)
            if (msg.text.isNotBlank()) {
                MeshSheetAction(Icons.AutoMirrored.Rounded.ForwardToInbox, "Queue for file transfer", testTag = "mesh_action_queue", onClick = onQueueSend)
            }
            MeshSheetAction(
                if (msg.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                if (msg.isStarred) "Remove star" else "Star message",
                tint = if (msg.isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                testTag = "mesh_action_star",
                onClick = onStarToggle,
            )
            MeshSheetAction(Icons.Rounded.CheckBox, "Select multiple", testTag = "mesh_action_select", onClick = onSelectMultiple)
            MeshSheetAction(Icons.Rounded.Info, "Message info", testTag = "mesh_action_info", onClick = onShowInfo)
            if (canModify) {
                MeshSheetAction(
                    Icons.Rounded.DeleteOutline,
                    "Delete for everyone",
                    tint = MaterialTheme.colorScheme.error,
                    testTag = "mesh_action_delete",
                    onClick = onDelete,
                )
            } else {
                Text(
                    text = "Only the sender can edit or delete this message",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun MeshSheetAction(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
internal fun MeshEditMessageDialog(
    originalText: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(originalText) { mutableStateOf(originalText) }
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Edit message") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("Updated message") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("mesh_edit_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) },
                enabled = draft.isNotBlank() && draft.trim() != originalText.trim(),
                modifier = Modifier.testTag("mesh_edit_save_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun MeshMessageInfoDialog(
    msg: MeshMessageEntity,
    selfAlias: String,
    fullTimeFmt: SimpleDateFormat,
    onDismiss: () -> Unit,
) {
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Message info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MeshInfoRow("Sender", if (msg.isOutgoing) "$selfAlias (You)" else msg.senderAlias)
                if (msg.senderIp.isNotBlank()) MeshInfoRow("IP address", msg.senderIp)
                MeshInfoRow("Time", fullTimeFmt.format(Date(msg.timestampMs)))
                MeshInfoRow("Security", if (msg.isEncrypted) "E2E AES-256-GCM (ECDH P-256)" else "Local LAN Mesh")
                MeshInfoRow(
                    "Routing",
                    when {
                        msg.isOutgoing && msg.targetFingerprint.isBlank() -> "Broadcast to nearby mesh"
                        msg.isOutgoing -> "Direct message"
                        msg.hopCount > 0 -> "Relayed (${msg.hopCount} hop${if (msg.hopCount > 1) "s" else ""})"
                        else -> "Direct peer"
                    },
                )
                MeshInfoRow(
                    "Delivery",
                    when {
                        msg.isPending -> "Queued (waiting for peer)"
                        msg.isRead -> "Delivered & acknowledged"
                        msg.burnAfterRead -> "Burn after reading"
                        msg.expiresAtMs > 0L -> "Auto-expiring"
                        else -> "Sent locally"
                    },
                )
                if (msg.isEdited) MeshInfoRow("Status", "Edited")
                if (msg.senderFingerprint.isNotBlank()) {
                    MeshInfoRow("Fingerprint", msg.senderFingerprint.take(16).uppercase(Locale.getDefault()))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun MeshInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun TypingIndicatorRow(names: List<String>) {
    val label = when (names.size) {
        0 -> return
        1 -> "${names.first()} is typing"
        else -> "${names.take(2).joinToString(", ")} are typing"
    }
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val pulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "typing_alpha",
    )
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.padding(vertical = 2.dp).testTag("mesh_typing_indicator"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .alpha(((pulse + idx * 0.25f) % 1f).coerceIn(0.25f, 1f))
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

internal fun copyMeshText(context: Context, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cb?.setPrimaryClip(ClipData.newPlainText("Mesh message", text))
}

internal fun shareMeshMessage(context: Context, msg: MeshMessageEntity) {
    runCatching {
        if (msg.attachmentPath.isNotBlank() && File(msg.attachmentPath).exists()) {
            val file = File(msg.attachmentPath)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = if (msg.attachmentType == "IMAGE") "image/jpeg" else "audio/*"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                if (msg.text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, msg.text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share message"))
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, msg.text)
            }
            context.startActivity(Intent.createChooser(intent, "Share message"))
        }
    }
}
