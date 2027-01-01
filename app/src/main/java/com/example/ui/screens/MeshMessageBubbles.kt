package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.geo.Geohash
import com.example.core.mesh.MeshPollPayload
import com.example.core.mesh.MeshPollTally
import com.example.data.MeshMessageEntity
import com.example.ui.components.AnimatedDeliveryStatusIcon
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GeohashAreaPinCard
import com.example.ui.components.PhotoAlbumGrid
import com.example.ui.components.PrivacySafeLinkPreviewCard
import com.example.ui.components.ViewOnceBlurredImagePill
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/**
 * Extracted message bubble, poll card, and tool tile composables from MeshChatScreen
 * to keep the screen orchestrator smaller and easier to maintain.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MeshPollCard(
    senderAlias: String,
    timeText: String,
    poll: MeshPollPayload,
    tally: MeshPollTally,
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
                    text = stringResource(R.string.mesh_poll_header, senderAlias),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = if (tally.totalVotes == 1) {
                        stringResource(R.string.mesh_poll_votes_one, timeText, tally.totalVotes)
                    } else {
                        stringResource(R.string.mesh_poll_votes_many, timeText, tally.totalVotes)
                    },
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
internal fun MeshBubble(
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
        msg.isOutgoing -> if (msg.targetFingerprint.isBlank()) {
            stringResource(R.string.mesh_hop_broadcast)
        } else {
            stringResource(R.string.mesh_hop_direct)
        }
        msg.hopCount > 0 -> if (msg.hopCount == 1) {
            stringResource(R.string.mesh_hop_relayed_one, msg.hopCount)
        } else {
            stringResource(R.string.mesh_hop_relayed_many, msg.hopCount)
        }
        msg.targetFingerprint.isNotBlank() -> stringResource(R.string.mesh_hop_direct)
        else -> stringResource(R.string.mesh_hop_lan)
    }
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (msg.isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (msg.isOutgoing) 4.dp else 18.dp,
    )

    Box(modifier = Modifier.fillMaxWidth()) {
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
                                    Icon(Icons.Rounded.PushPin, contentDescription = stringResource(R.string.mesh_cd_pinned), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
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
                                    contentDescription = stringResource(R.string.mesh_cd_photo),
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
                                            contentDescription = stringResource(
                                                if (isPlayingVoice) R.string.mesh_cd_stop_voice else R.string.mesh_cd_play_voice,
                                            ),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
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
                                        text = stringResource(
                                            if (voiceAutoQueue) R.string.mesh_voice_auto else R.string.mesh_voice_single,
                                        ),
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
                                            contentDescription = stringResource(R.string.mesh_cd_preview_doc),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.mesh_preview),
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
                            if (msg.isStarred) Icon(Icons.Rounded.Star, contentDescription = stringResource(R.string.mesh_cd_starred), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                            if (msg.isEncrypted) Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.mesh_cd_encrypted), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                            if (msg.burnAfterRead) Icon(Icons.Rounded.LocalFireDepartment, contentDescription = stringResource(R.string.mesh_cd_burn), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                            else if (msg.expiresAtMs > 0L) Icon(Icons.Rounded.Timer, contentDescription = stringResource(R.string.mesh_cd_disappearing), tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(12.dp))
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
internal fun MeshToolTile(
    icon: ImageVector,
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
