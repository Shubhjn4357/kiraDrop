package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.formatBytes
import com.example.core.protocol.FluxProtocol
import com.example.core.update.UpdateUiState

@Composable
fun UpdatePopupDialog(
    state: UpdateUiState,
    currentVersion: String = FluxProtocol.APP_VERSION,
    onDismiss: () -> Unit,
    onDownloadNow: () -> Unit,
    onOpenDownloaded: (String) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onSkipVersion: (String) -> Unit,
    onRetry: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            if (state !is UpdateUiState.Downloading) onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = when (state) {
                    is UpdateUiState.UpToDate, is UpdateUiState.Ready -> Icons.Rounded.CheckCircle
                    is UpdateUiState.Downloading -> Icons.Rounded.CloudDownload
                    else -> Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = when (state) {
                    is UpdateUiState.Checking -> "Checking for updates…"
                    is UpdateUiState.UpToDate -> "You're up to date"
                    is UpdateUiState.Available -> "Update available · v${state.info.version}"
                    is UpdateUiState.Downloading -> "Downloading v${state.info.version}"
                    is UpdateUiState.Ready -> "Update ready · v${state.info.version}"
                    is UpdateUiState.Error -> "Update check failed"
                    UpdateUiState.Idle -> "Software update"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            when (state) {
                is UpdateUiState.Checking -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                        Text(
                            text = "Checking latest GitHub release…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateUiState.UpToDate -> {
                    Text(
                        text = "kiraDrop v${state.currentVersion} is the latest available GitHub release.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is UpdateUiState.Available -> {
                    val info = state.info
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "v$currentVersion → v${info.version}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                if (info.assetSizeBytes > 0L) {
                                    Text(
                                        text = formatBytes(info.assetSizeBytes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                        if (info.publishedAt.isNotBlank()) {
                            Text(
                                text = "Released ${info.publishedAt} · ${info.assetName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (info.notes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                            ) {
                                Text(
                                    text = info.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp),
                                )
                            }
                        }
                        if (info.downloadUrl.isBlank()) {
                            Text(
                                text = "This release does not have a direct .apk asset attached — tap Release Page to download.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is UpdateUiState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        )
                        val pct = (state.progress * 100).toInt()
                        val detail = if (state.totalBytes > 0L) {
                            "${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)} ($pct%)"
                        } else {
                            formatBytes(state.downloadedBytes)
                        }
                        Text(
                            text = "Saving ${state.info.assetName} · $detail",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateUiState.Ready -> {
                    val res = state.result
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Saved to ${res.savedLocation}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (res.checksumVerified == true) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = "SHA-256 verified",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "SHA-256 checksum verified",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            Text(
                                text = "SHA-256: ${res.sha256Actual.take(16)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "Tap Open APK to install or view it in your Downloads folder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateUiState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                UpdateUiState.Idle -> Unit
            }
        },
        confirmButton = {
            when (state) {
                is UpdateUiState.Available -> {
                    if (state.info.downloadUrl.isNotBlank()) {
                        Button(
                            onClick = onDownloadNow,
                            modifier = Modifier.testTag("update_download_now_button"),
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download APK")
                        }
                    } else {
                        Button(
                            onClick = { onOpenReleasePage(state.info.htmlUrl) },
                            modifier = Modifier.testTag("update_open_release_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Release Page")
                        }
                    }
                }
                is UpdateUiState.Ready -> {
                    Button(
                        onClick = { onOpenDownloaded(state.result.uriString) },
                        modifier = Modifier.testTag("update_open_apk_button"),
                    ) {
                        Text("Open APK")
                    }
                }
                is UpdateUiState.Error -> {
                    Button(onClick = onRetry, modifier = Modifier.testTag("update_retry_button")) {
                        Text("Retry")
                    }
                }
                is UpdateUiState.Downloading -> Unit
                else -> {
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("update_close_button")) {
                        Text("OK")
                    }
                }
            }
        },
        dismissButton = {
            when (state) {
                is UpdateUiState.Available -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = { onSkipVersion(state.info.version) },
                            modifier = Modifier.testTag("update_skip_button"),
                        ) { Text("Skip") }
                        if (state.info.downloadUrl.isNotBlank()) {
                            TextButton(onClick = { onOpenReleasePage(state.info.htmlUrl) }) {
                                Text("Release")
                            }
                        }
                        TextButton(onClick = onDismiss) { Text("Later") }
                    }
                }
                is UpdateUiState.Ready -> {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                is UpdateUiState.Error -> {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                else -> Unit
            }
        },
        modifier = Modifier.testTag("update_popup_dialog"),
    )
}
