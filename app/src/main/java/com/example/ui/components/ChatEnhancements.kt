package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MeshMessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import kotlin.math.abs

/**
 * Subtle warm accent hue per channel or DM so every room feels distinct
 * while staying cohesive with kiraDrop's Espresso Dark & Amber-Gold palette.
 */
fun channelAccentColor(key: String, defaultPrimary: Color): Color {
    if (key.isBlank()) return defaultPrimary
    val palette = listOf(
        defaultPrimary,
        Color(0xFFE09F5A), // warm copper
        Color(0xFFB6C982), // muted sage
        Color(0xFF8AB8C9), // dusty teal
        Color(0xFFD99BB3), // warm rose
        Color(0xFFC2A3DF), // soft lavender
        Color(0xFFE5B567), // honey amber
    )
    return palette[abs(key.hashCode()) % palette.size]
}

/**
 * Collapsible swipeable carousel for multiple pinned messages with dot indicators.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PinnedCarouselBanner(
    pinnedMessages: List<MeshMessageEntity>,
    selfAlias: String,
    onJumpTo: (MeshMessageEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pinnedMessages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pinnedMessages.size })

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("mesh_pinned_carousel"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            HorizontalPager(state = pagerState) { page ->
                val pMsg = pinnedMessages[page]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onJumpTo(pMsg) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pinned ${if (pinnedMessages.size > 1) "${page + 1}/${pinnedMessages.size}" else ""} · ${if (pMsg.isOutgoing) selfAlias else pMsg.senderAlias}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Text(
                            text = pMsg.text.ifBlank { if (pMsg.attachmentType == "IMAGE") "Photo" else "Voice note" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (pinnedMessages.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    repeat(pinnedMessages.size.coerceAtMost(6)) { i ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(if (pagerState.currentPage == i) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pagerState.currentPage == i) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

private val EXTENDED_EMOJIS = listOf(
    "👍", "❤️", "😂", "🔥", "✅", "👀",
    "🎉", "🙌", "😮", "😢", "🙏", "💯",
    "⚡", "🚀", "🎯", "💡", "🤝", "⭐",
    "😎", "🤔", "👏", "🫶", "🔒", "📡",
)

@Composable
fun CustomEmojiPickerDialog(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Pick a reaction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EXTENDED_EMOJIS.chunked(6).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        row.forEach { emoji ->
                            Surface(
                                onClick = { onPick(emoji) },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 20.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ScheduleSendDialog(
    onSchedule: (delayMs: Long, label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        5 * 60_000L to "In 5 minutes",
        30 * 60_000L to "In 30 minutes",
        60 * 60_000L to "In 1 hour",
        24 * 60 * 60_000L to "Tomorrow (24h)",
    )
    KiraBottomDrawer(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Schedule message") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Your message waits in the local queue and sends automatically when the timer fires.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                options.forEach { (delayMs, label) ->
                    Surface(
                        onClick = { onSchedule(delayMs, label) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ScheduledMessageBanner(
    count: Int,
    nextLabel: String,
    onCancelAll: () -> Unit,
) {
    if (count <= 0) return
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("mesh_scheduled_banner"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(16.dp))
            Text(
                text = "$count scheduled · Next: $nextLabel",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCancelAll, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel scheduled messages", tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
            }
        }
    }
}

enum class BookmarkCollection(val label: String) {
    ALL("All"),
    MEDIA("Files & Media"),
    LINKS("Links"),
    CODE("Code"),
    POLLS("Polls"),
    NOTES("Notes"),
}

@Composable
fun BookmarkCollectionChips(
    selected: BookmarkCollection,
    onSelect: (BookmarkCollection) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = Modifier.fillMaxWidth().testTag("bookmark_collection_chips"),
    ) {
        items(BookmarkCollection.entries) { col ->
            val active = col == selected
            Surface(
                onClick = { onSelect(col) },
                shape = CircleShape,
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = col.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * Privacy-safe link preview card: never makes background requests automatically.
 * Only fetches the page <title> when the user explicitly taps "Preview".
 */
@Composable
fun PrivacySafeLinkPreviewCard(
    url: String,
    onOpen: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val domain = remember(url) {
        runCatching { URL(url).host.removePrefix("www.") }.getOrDefault(url.take(32))
    }
    var pageTitle by remember(url) { mutableStateOf<String?>(null) }
    var loading by remember(url) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().clickable { onOpen(url) },
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pageTitle ?: url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pageTitle == null && !loading) {
                    Surface(
                        onClick = {
                            loading = true
                            scope.launch {
                                pageTitle = fetchTitleSafely(url) ?: "No preview title"
                                loading = false
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                } else if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                }
                Surface(
                    onClick = { onCopy(url) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy link", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Copy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(
                    onClick = { onOpen(url) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open link", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Open", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun isSafePublicHost(host: String): Boolean {
    if (host.isBlank()) return false
    val lower = host.lowercase()
    if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".internal")) return false
    return runCatching {
        val addrs = InetAddress.getAllByName(host)
        addrs.isNotEmpty() && addrs.none { addr ->
            addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress
        }
    }.getOrDefault(false)
}

private suspend fun fetchTitleSafely(rawUrl: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val parsed = URL(rawUrl)
        val protocol = parsed.protocol.lowercase()
        if (protocol != "http" && protocol != "https") return@runCatching null
        if (!isSafePublicHost(parsed.host)) return@runCatching null

        val conn = (parsed.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 2500
            readTimeout = 2500
            setRequestProperty("User-Agent", "kiraDrop-LinkPreview/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            val contentType = conn.contentType.orEmpty().lowercase()
            if (contentType.isNotBlank() && !contentType.contains("text/html") && !contentType.contains("application/xhtml")) {
                return@runCatching null
            }
            val html = conn.inputStream.bufferedReader().use { r ->
                val buf = CharArray(8192)
                val n = r.read(buf)
                if (n > 0) String(buf, 0, n) else ""
            }
            val match = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)
            match?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()?.take(90)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
