package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.PeerDevice
import com.example.core.model.formatSpeed
import com.example.core.network.SpeedTestClient
import com.example.core.network.SpeedTestResult
import kotlinx.coroutines.launch

@Composable
fun SpeedTestScreen(
    peers: List<PeerDevice>,
    onBack: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var selectedPeer by remember(peers) { mutableStateOf(peers.firstOrNull()) }
    var isRunning by remember { mutableStateOf(false) }
    var stageLabel by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<SpeedTestResult>>(emptyList()) }
    val latest = results.firstOrNull()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("speedtest_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text(
                        text = "LAN Speed Test",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 6.dp).weight(1f),
                    )
                }
            }

            item(key = "peer_picker") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Select target device", style = MaterialTheme.typography.titleMedium)
                        if (peers.isEmpty()) {
                            Text(
                                text = "No nearby devices discovered yet. Make sure both devices are on the same Wi-Fi with kiraDrop open.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = onRescan, modifier = Modifier.testTag("speedtest_rescan_button")) {
                                Text("Scan Wi-Fi")
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(peers, key = { it.id }) { peer ->
                                    FilterChip(
                                        selected = selectedPeer?.id == peer.id,
                                        onClick = { if (!isRunning) selectedPeer = peer },
                                        label = { Text(peer.alias, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val target = selectedPeer ?: return@Button
                                    isRunning = true
                                    errorText = null
                                    stageLabel = "Connecting to ${target.alias}…"
                                    scope.launch {
                                        val res = SpeedTestClient.runBenchmark(target) { stage -> stageLabel = stage }
                                        res.onSuccess { r ->
                                            results = (listOf(r) + results).take(6)
                                            stageLabel = "Complete"
                                        }.onFailure { err ->
                                            errorText = err.localizedMessage ?: "Benchmark failed"
                                            stageLabel = ""
                                        }
                                        isRunning = false
                                    }
                                },
                                enabled = selectedPeer != null && !isRunning,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("speedtest_run_button"),
                            ) {
                                if (isRunning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = stageLabel.ifBlank { "Testing…" },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Run 4 MB Benchmark")
                                }
                            }
                        }
                        if (errorText != null) {
                            Text(
                                text = errorText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            if (latest != null) {
                item(key = "latest_card") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().testTag("speedtest_latest_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(latest.peerAlias, style = MaterialTheme.typography.titleMedium)
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "${latest.latencyMs} ms RTT",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            val barScale = maxOf(
                                25f * 1024f * 1024f,
                                maxOf(latest.uploadBytesPerSec, latest.downloadBytesPerSec).toFloat() * 1.15f,
                            )
                            SpeedMeterRow(
                                icon = Icons.Rounded.ArrowUpward,
                                label = "Upload",
                                speedText = formatSpeed(latest.uploadBytesPerSec),
                                progress = (latest.uploadBytesPerSec / barScale).coerceIn(0.04f, 1f),
                            )
                            SpeedMeterRow(
                                icon = Icons.Rounded.ArrowDownward,
                                label = "Download",
                                speedText = formatSpeed(latest.downloadBytesPerSec),
                                progress = (latest.downloadBytesPerSec / barScale).coerceIn(0.04f, 1f),
                            )
                        }
                    }
                }
            }

            if (results.size > 1) {
                item(key = "history_title") {
                    Text(
                        text = "Recent runs",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                items(results.drop(1)) { r ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.peerAlias, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "↑ ${formatSpeed(r.uploadBytesPerSec)}  ·  ↓ ${formatSpeed(r.downloadBytesPerSec)}  ·  ${r.latencyMs} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SpeedMeterRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    speedText: String,
    progress: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = speedText,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
        )
    }
}
