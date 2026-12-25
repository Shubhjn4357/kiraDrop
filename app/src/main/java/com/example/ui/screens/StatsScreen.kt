package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.formatBytes
import com.example.data.TransferRecordEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class DayBucket(val label: String, val bytes: Long)

@Composable
fun StatsScreen(
    records: List<TransferRecordEntity>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val summary = remember(records) {
        val total = records.size
        val completed = records.count { it.status == "COMPLETED" }
        val sentBytes = records.filter { it.direction == "SEND" && it.status == "COMPLETED" }.sumOf { it.sizeBytes }
        val recvBytes = records.filter { it.direction == "RECEIVE" && it.status == "COMPLETED" }.sumOf { it.sizeBytes }
        val successRate = if (total == 0) 100 else ((completed * 100f) / total).toInt()
        val topPeers = records.groupBy { it.peerAlias.ifBlank { "Nearby Device" } }
            .map { (alias, list) -> Triple(alias, list.size, list.sumOf { it.sizeBytes }) }
            .sortedByDescending { it.third }
            .take(5)

        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val cal = Calendar.getInstance()
        val buckets = (6 downTo 0).map { offset ->
            val dayStart = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -offset)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMs = dayStart.timeInMillis
            val endMs = startMs + 86_400_000L
            val bytes = records.filter { it.timestampMs in startMs until endMs && it.status == "COMPLETED" }
                .sumOf { it.sizeBytes }
            DayBucket(dayFmt.format(dayStart.time), bytes)
        }
        StatsSummary(total, completed, sentBytes, recvBytes, successRate, topPeers, buckets)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "stats_topbar") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("stats_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text("Transfer Analytics", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp))
                }
            }

            item(key = "stats_overview") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(label = "Sent", value = formatBytes(summary.sentBytes), modifier = Modifier.weight(1f))
                    StatTile(label = "Received", value = formatBytes(summary.recvBytes), modifier = Modifier.weight(1f))
                }
            }

            item(key = "stats_rates") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(label = "Transfers", value = "${summary.completed}/${summary.total}", modifier = Modifier.weight(1f))
                    StatTile(label = "Success rate", value = "${summary.successRate}%", modifier = Modifier.weight(1f))
                }
            }

            item(key = "stats_chart") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().testTag("stats_weekly_chart"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Last 7 Days Volume", style = MaterialTheme.typography.titleMedium)
                        val maxBytes = (summary.dailyBuckets.maxOfOrNull { it.bytes } ?: 0L).coerceAtLeast(1L)
                        val barColor = MaterialTheme.colorScheme.primary
                        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                            val count = summary.dailyBuckets.size.coerceAtLeast(1)
                            val slotW = size.width / count
                            val barW = slotW * 0.56f
                            summary.dailyBuckets.forEachIndexed { idx, bucket ->
                                val x = idx * slotW + (slotW - barW) / 2f
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barW, size.height),
                                    cornerRadius = CornerRadius(12f, 12f),
                                )
                                val ratio = (bucket.bytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
                                val h = if (bucket.bytes > 0L) (size.height * ratio).coerceAtLeast(10f) else 0f
                                if (h > 0f) {
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, size.height - h),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(12f, 12f),
                                    )
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            summary.dailyBuckets.forEach { bucket ->
                                Text(
                                    text = bucket.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "top_peers_header") {
                Text(
                    text = "Top Peers",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            if (summary.topPeers.isEmpty()) {
                item(key = "no_peers_stats") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No completed transfers yet. Stats stay 100% on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            } else {
                items(summary.topPeers, key = { it.first }) { (alias, count, bytes) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(alias, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "$count transfer${if (count == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = formatBytes(bytes),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

private data class StatsSummary(
    val total: Int,
    val completed: Int,
    val sentBytes: Long,
    val recvBytes: Long,
    val successRate: Int,
    val topPeers: List<Triple<String, Int, Long>>,
    val dailyBuckets: List<DayBucket>,
)

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
