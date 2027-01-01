package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Folder filter tabs shown at the top of the Discord-style channel drawer.
 */
enum class DrawerFolderFilter(val label: String) {
    ALL("All"),
    LAN("LAN"),
    ONLINE("Online"),
    DMS("DMs"),
    VERIFIED("Verified"),
}

/**
 * Ephemeral status entry shown in the Story Rings strip.
 */
data class PeerStatusNote(
    val id: String,
    val author: String,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Lightweight local preferences store for Locked Chats PIN (SHA-256 hashed) and locked room keys.
 * No database schema migration required.
 */
object ChatLockPrefs {
    private const val PREFS_NAME = "kiradrop_chat_lock"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_LOCKED_ROOMS = "locked_rooms"
    private const val PBKDF2_ITERATIONS = 65_536

    private fun legacyHashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("kiradrop-lock:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun pbkdf2Hash(pin: String, salt: ByteArray): String {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        return derived.joinToString("") { "%02x".format(it) }
    }

    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        val ab = a.toByteArray(Charsets.UTF_8)
        val bb = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(ab, bb)
    }

    fun hasPin(context: Context): Boolean =
        !context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN_SALT, saltHex)
            .putString(KEY_PIN_HASH, pbkdf2Hash(pin, salt))
            .apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val saltHex = prefs.getString(KEY_PIN_SALT, null)
        return if (!saltHex.isNullOrBlank() && saltHex.length % 2 == 0) {
            constantTimeEquals(stored, pbkdf2Hash(pin, hexToBytes(saltHex)))
        } else {
            val matchedLegacy = constantTimeEquals(stored, legacyHashPin(pin))
            if (matchedLegacy) setPin(context, pin)
            matchedLegacy
        }
    }

    fun getLockedRooms(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_LOCKED_ROOMS, emptySet())
            ?.toSet()
            ?: emptySet()

    fun toggleRoomLocked(context: Context, roomKey: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_LOCKED_ROOMS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!updated.add(roomKey)) updated.remove(roomKey)
        prefs.edit().putStringSet(KEY_LOCKED_ROOMS, updated).apply()
        return updated.toSet()
    }
}

/**
 * Scrollable folder filter chips for the channel drawer (All / LAN / Online / DMs / Verified).
 */
@Composable
fun DrawerFolderFilterChips(
    selected: DrawerFolderFilter,
    onSelect: (DrawerFolderFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DrawerFolderFilter.entries.forEach { folder ->
            val isSelected = selected == folder
            val bg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                label = "folderChipBg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "folderChipFg",
            )
            Surface(
                onClick = { onSelect(folder) },
                shape = CircleShape,
                color = bg,
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .testTag("drawer_folder_${folder.name.lowercase()}"),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = folder.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * View-Once blurred image overlay card. Tapping opens the lightbox and burns on close.
 */
@Composable
fun ViewOnceBlurredImagePill(
    imagePath: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumb = remember(imagePath) {
        runCatching {
            val f = File(imagePath)
            if (f.exists()) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()
            } else null
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .size(width = 212.dp, height = 132.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onOpen)
            .testTag("view_once_media_pill"),
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = "Blurred view-once photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(20.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x8814110D), Color(0xCC14110D)),
                    ),
                ),
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "View-once photo",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

/**
 * Compact 2x2 photo album mosaic with +N overflow badge for consecutive image messages.
 */
@Composable
fun PhotoAlbumGrid(
    imagePaths: List<String>,
    onOpenImage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = imagePaths.take(4)
    val overflow = (imagePaths.size - 4).coerceAtLeast(0)
    val rows = visible.chunked(2)

    Column(
        modifier = modifier
            .width(236.dp)
            .clip(RoundedCornerShape(16.dp))
            .testTag("photo_album_grid"),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        rows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                row.forEachIndexed { cIdx, path ->
                    val globalIdx = rIdx * 2 + cIdx
                    val showMoreBadge = overflow > 0 && globalIdx == 3
                    val bitmap = remember(path) {
                        runCatching {
                            val f = File(path)
                            if (f.exists()) {
                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()
                            } else null
                        }.getOrNull()
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(106.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onOpenImage(path) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "Shared photo ${globalIdx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "IMG",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showMoreBadge) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xA614110D)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+$overflow",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFEDE7DC),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Ephemeral Status / Story rings strip with segmented amber-gold rings.
 */
@Composable
fun StatusRingsStrip(
    selfAlias: String,
    selfStatus: String,
    peerStatuses: List<PeerStatusNote>,
    onPostStatus: () -> Unit,
    onViewStatus: (PeerStatusNote) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("status_rings_strip"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // My Status ring
        StatusRingAvatar(
            label = if (selfStatus.isNotBlank()) "My note" else "Status",
            initial = selfAlias.take(1).uppercase().ifBlank { "M" },
            hasActiveStatus = selfStatus.isNotBlank(),
            showAddBadge = true,
            onClick = {
                if (selfStatus.isNotBlank()) {
                    onViewStatus(PeerStatusNote("self", selfAlias.ifBlank { "You" }, selfStatus))
                } else {
                    onPostStatus()
                }
            },
            tag = "my_status_ring",
        )
        peerStatuses.forEach { note ->
            StatusRingAvatar(
                label = note.author,
                initial = note.author.take(1).uppercase().ifBlank { "?" },
                hasActiveStatus = true,
                showAddBadge = false,
                onClick = { onViewStatus(note) },
                tag = "peer_status_ring_${note.id.take(8)}",
            )
        }
    }
}

@Composable
private fun StatusRingAvatar(
    label: String,
    initial: String,
    hasActiveStatus: Boolean,
    showAddBadge: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val ringColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .width(56.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                if (hasActiveStatus) {
                    drawArc(color = ringColor, startAngle = -82f, sweepAngle = 158f, useCenter = false, style = stroke)
                    drawArc(color = ringColor.copy(alpha = 0.72f), startAngle = 98f, sweepAngle = 158f, useCenter = false, style = stroke)
                } else {
                    drawCircle(color = idleColor, style = stroke)
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (showAddBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add status",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PostStatusDialog(
    currentStatus: String,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(currentStatus) { mutableStateOf(currentStatus) }
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Ephemeral Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Share a quick note with nearby peers in your mesh session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 120) text = it },
                    placeholder = { Text("e.g. At library desk · open to files") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("save_status_button"),
            ) {
                Text("Post")
            }
        },
        dismissButton = {
            Row {
                if (currentStatus.isNotBlank()) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun ViewStatusDialog(
    note: PeerStatusNote,
    isSelf: Boolean,
    onEditSelf: () -> Unit,
    onDismiss: () -> Unit,
) {
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = note.author.take(1).uppercase().ifBlank { "?" },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(note.author, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = note.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(16.dp),
                )
            }
        },
        confirmButton = {
            if (isSelf) {
                Button(onClick = onEditSelf) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
            } else {
                Button(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (isSelf) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

/**
 * Rich typing/recording/sending presence bubble matching WhatsApp status cues.
 */
@Composable
fun PresenceTypingBubble(
    who: String,
    mode: String = "typing", // "typing", "recording", "sending_file"
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "presenceDots")
    val d1 by infinite.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "d1")
    val d2 by infinite.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = 140), RepeatMode.Reverse), label = "d2")
    val d3 by infinite.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = 280), RepeatMode.Reverse), label = "d3")

    val (icon, verb) = when {
        mode.contains("record", ignoreCase = true) || who.contains("recording", ignoreCase = true) ->
            Icons.Rounded.Mic to "recording audio"
        mode.contains("file", ignoreCase = true) || who.contains("sending", ignoreCase = true) ->
            Icons.Rounded.AttachFile to "sending file"
        else -> null to "typing"
    }

    val cleanWho = who
        .replace(" is recording audio", "")
        .replace(" is sending file", "")
        .trim()
        .ifBlank { "Peer" }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.testTag("presence_typing_bubble"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = "$cleanWho $verb",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(d1, d2, d3).forEach { alpha ->
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha)),
                    )
                }
            }
        }
    }
}

/**
 * In-chat document & code preview bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentPreviewSheet(
    title: String,
    subtitle: String,
    sizeLabel: String,
    contentPreview: String,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("document_preview_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$subtitle · $sizeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 360.dp),
            ) {
                Text(
                    text = contentPreview,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 19.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                )
            }
        }
    }
}

/**
 * 4-digit PIN dialog to unlock or configure Hidden / Locked Chats.
 */
@Composable
fun LockedChatsPinDialog(
    hasExistingPin: Boolean,
    errorMessage: String?,
    onSubmitPin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = if (hasExistingPin) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(if (hasExistingPin) "Unlock hidden chats" else "Set 4-digit chat PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hasExistingPin) {
                        "Enter your 4-digit PIN to reveal locked channels."
                    } else {
                        "Create a local 4-digit PIN to hide sensitive channels in your drawer."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { next ->
                        if (next.length <= 4 && next.all { it.isDigit() }) pin = next
                    },
                    label = { Text("4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = !errorMessage.isNullOrBlank(),
                    supportingText = if (!errorMessage.isNullOrBlank()) {
                        { Text(errorMessage, color = MaterialTheme.colorScheme.error) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("locked_chats_pin_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitPin(pin) },
                enabled = pin.length == 4,
                modifier = Modifier.testTag("locked_chats_pin_submit"),
            ) {
                Text(if (hasExistingPin) "Unlock" else "Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
