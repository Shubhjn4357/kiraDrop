package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import com.example.ui.components.KiraBottomDrawer
import com.example.ui.components.QrScannerDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.ActiveTransfer
import com.example.core.model.FluxSettings
import com.example.core.model.IncomingTransferRequest
import com.example.core.model.TransferStatus
import com.example.core.model.formatBytes
import com.example.core.model.formatSpeed
import com.example.core.security.TlsIdentityManager
import com.example.ui.components.AmbientDriftGlow
import com.example.ui.components.AnimatedTickerText
import com.example.ui.components.FluxDropEmblem
import com.example.ui.components.LiquidTransferOrb
import com.example.ui.components.PulseHaloDot
import com.example.ui.components.SpeedSparkline
import com.example.ui.components.TransferCompleteCelebration
import com.example.ui.components.kiraPressScale
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.viewmodel.FluxDropViewModel

@Composable
fun ReceiveScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    fingerprint: String,
    localIp: String,
    activePort: Int,
    isServerRunning: Boolean,
    serverError: String?,
    pendingRequests: List<IncomingTransferRequest>,
    activeTransfers: List<ActiveTransfer>,
    speedHistory: Map<String, List<Long>> = emptyMap(),
    visibilityRemainingSec: Int = 0,
    peerCount: Int = 0,
    isAutoScanning: Boolean = false,
    hasLocalNetworkPermission: Boolean = true,
    onRequestLocalNetwork: () -> Unit = {},
    onOpenHistory: () -> Unit,
    onOpenReceiveViaLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showInfoDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var completedIdsSeen by remember { mutableStateOf(setOf<String>()) }
    var celebrationKey by remember { mutableIntStateOf(0) }
    var celebrationFileName by remember { mutableStateOf("") }
    var celebrationTitle by remember { mutableStateOf("Transfer Complete") }

    LaunchedEffect(activeTransfers) {
        val newlyDone = activeTransfers.firstOrNull {
            it.status == TransferStatus.COMPLETED && it.id !in completedIdsSeen
        }
        if (newlyDone != null) {
            completedIdsSeen = completedIdsSeen + newlyDone.id
            celebrationFileName = newlyDone.fileName
            celebrationTitle = if (newlyDone.direction == com.example.core.model.TransferDirection.RECEIVE) {
                "File Received"
            } else {
                "Transfer Complete"
            }
            celebrationKey += 1
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AmbientDriftGlow(
            active = pendingRequests.isNotEmpty() || activeTransfers.any { it.status == TransferStatus.IN_PROGRESS },
            enabled = settings.animationsEnabled,
        )
        // Minimal top-right action bar matching reference screenshot
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = { showQrScanner = true },
                modifier = Modifier.testTag("receive_header_scan_qr_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = "Scan QR code",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier.testTag("receive_history_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.cd_history),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(
                onClick = { showInfoDialog = true },
                modifier = Modifier.testTag("receive_info_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = stringResource(R.string.cd_info),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Centered Signature Emblem + Alias + Tag + Receive via link pill
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))

            FluxDropEmblem(
                size = 160.dp,
                color = if (isServerRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                animate = settings.animationsEnabled && isServerRunning,
            )

            Spacer(Modifier.height(26.dp))

            Text(
                text = settings.deviceAlias,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Normal,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { showInfoDialog = true },
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (isServerRunning) settings.shortTag else stringResource(R.string.status_offline),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Normal,
                ),
                color = if (isServerRunning) MaterialTheme.colorScheme.onBackground else StatusError,
            )

            // Silent inline local network auto-scan / connection pill (zero startup popups)
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = CircleShape,
                color = when {
                    !hasLocalNetworkPermission -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    !isServerRunning -> StatusError.copy(alpha = 0.14f)
                    peerCount > 0 -> StatusSuccess.copy(alpha = 0.14f)
                    isAutoScanning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        when {
                            !hasLocalNetworkPermission -> onRequestLocalNetwork()
                            !isServerRunning -> viewModel.toggleServerRunning()
                            else -> viewModel.refreshNetwork()
                        }
                    }
                    .testTag("receive_network_status_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasLocalNetworkPermission && isServerRunning && isAutoScanning) {
                        CircularProgressIndicator(
                            strokeWidth = 1.8.dp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                    } else {
                        PulseHaloDot(
                            color = when {
                                !hasLocalNetworkPermission -> MaterialTheme.colorScheme.primary
                                !isServerRunning -> StatusError
                                peerCount > 0 -> StatusSuccess
                                else -> MaterialTheme.colorScheme.primary
                            },
                            pulsing = settings.animationsEnabled && isServerRunning && hasLocalNetworkPermission,
                            dotSize = 7.dp,
                        )
                    }
                    Text(
                        text = when {
                            !hasLocalNetworkPermission -> stringResource(R.string.status_tap_enable_wifi)
                            !isServerRunning -> stringResource(R.string.status_receive_paused)
                            isAutoScanning && peerCount > 0 -> stringResource(R.string.status_scanning_count, peerCount)
                            isAutoScanning -> stringResource(R.string.status_scanning_wifi, localIp)
                            peerCount > 0 -> stringResource(R.string.status_connected_count, peerCount)
                            else -> stringResource(R.string.status_ready_ip, localIp)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            !hasLocalNetworkPermission -> MaterialTheme.colorScheme.primary
                            !isServerRunning -> StatusError
                            peerCount > 0 -> StatusSuccess
                            isAutoScanning -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Timed privacy visibility pill (1-tap to start/cancel 10-min countdown)
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = CircleShape,
                color = if (visibilityRemainingSec > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        if (visibilityRemainingSec > 0) {
                            viewModel.updateVisibilityTimer(0)
                            viewModel.showBanner("Visibility timer cancelled — always on")
                        } else {
                            viewModel.updateVisibilityTimer(10)
                            viewModel.showBanner("Visible for 10 min, then auto-pauses")
                        }
                    }
                    .testTag("visibility_timer_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (visibilityRemainingSec > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (visibilityRemainingSec > 0) {
                            val mm = visibilityRemainingSec / 60
                            val ss = visibilityRemainingSec % 60
                            stringResource(R.string.visible_countdown, String.format("%02d:%02d", mm, ss))
                        } else stringResource(R.string.visible_for_10_min),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (visibilityRemainingSec > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (serverError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = serverError,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError,
                )
            }

            // Inline incoming approval cards (appear dynamically only when receiving!)
            AnimatedVisibility(
                visible = pendingRequests.isNotEmpty(),
                enter = fadeIn(tween(220)) + slideInVertically(
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it / 2 },
                ) + scaleIn(initialScale = 0.94f),
                exit = fadeOut(tween(180)) + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pendingRequests.forEach { req ->
                        IncomingApprovalCard(
                            request = req,
                            onAccept = { viewModel.respondIncoming(req.sessionId, true) },
                            onDecline = { viewModel.respondIncoming(req.sessionId, false) },
                        )
                    }
                }
            }

            // Celebratory checkmark + sparkle burst when a transfer finishes
            AnimatedVisibility(
                visible = celebrationKey > 0,
                enter = fadeIn(tween(220)) + expandVertically() + scaleIn(initialScale = 0.92f),
                exit = fadeOut(tween(260)) + shrinkVertically(),
            ) {
                TransferCompleteCelebration(
                    fileName = celebrationFileName,
                    title = celebrationTitle,
                    triggerKey = celebrationKey,
                    onDismiss = { celebrationKey = 0 },
                    modifier = Modifier.padding(top = 14.dp),
                )
            }

            // Live transfers progress with Pause/Resume, Cancel, MB/s speed & TLS Verified badge
            val visibleTransfers = activeTransfers.filter {
                it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED
            }
            AnimatedVisibility(
                visible = visibleTransfers.isNotEmpty(),
                enter = fadeIn(tween(220)) + expandVertically() + slideInVertically { it / 3 },
                exit = fadeOut(tween(180)) + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    visibleTransfers.take(3).forEach { t ->
                        val isPaused = t.status == TransferStatus.PAUSED
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    LiquidTransferOrb(
                                        progress = t.progress,
                                        size = 48.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(t.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                            if (t.isEncrypted) {
                                                Icon(
                                                    imageVector = Icons.Rounded.VerifiedUser,
                                                    contentDescription = "TLS encrypted",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        AnimatedTickerText(
                                            text = if (isPaused) "Paused · ${(t.progress * 100).toInt()}%"
                                            else if (t.speedBytesPerSec > 0) "${formatSpeed(t.speedBytesPerSec)} · ${(t.progress * 100).toInt()}%"
                                            else "${(t.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.toggleTransferPause(t.id) },
                                        modifier = Modifier.testTag("transfer_pause_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = if (isPaused) "Resume transfer" else "Pause transfer",
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.cancelTransfer(t.id) },
                                        modifier = Modifier.testTag("transfer_cancel_button"),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel transfer")
                                    }
                                }
                                val animatedProgress by animateFloatAsState(
                                    targetValue = t.progress.coerceIn(0f, 1f),
                                    animationSpec = tween(durationMillis = 220),
                                    label = "receive_transfer_progress",
                                )
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                )
                                val samples = speedHistory[t.id].orEmpty()
                                if (samples.size >= 2) {
                                    SpeedSparkline(
                                        samplesBytesPerSec = samples,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1.15f))

            // Primary action pills floating cleanly above the floating dock
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 104.dp),
            ) {
                Button(
                    onClick = { showQrScanner = true },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    modifier = Modifier
                        .kiraPressScale()
                        .testTag("receive_scan_qr_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Scan QR",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                OutlinedButton(
                    onClick = onOpenReceiveViaLink,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    modifier = Modifier
                        .kiraPressScale()
                        .testTag("receive_via_link_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.receive_via_link),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            title = "Scan kiraDrop QR",
            onQrScanned = { raw ->
                showQrScanner = false
                viewModel.handlePairingLink(raw)
            },
            onDismiss = { showQrScanner = false },
        )
    }

    if (showInfoDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showInfoDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(stringResource(R.string.device_info_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("Alias", "${settings.deviceAlias} (${settings.shortTag})")
                    InfoRow("Address", "${if (settings.useHttps) "https" else "http"}://$localIp:$activePort")
                    InfoRow("Multicast", settings.multicastAddress)
                    InfoRow("Platform", settings.deviceType.displayLabel)
                    InfoRow("Status", if (isServerRunning) "Listening" else "Stopped")
                    InfoRow("Fingerprint", TlsIdentityManager.formatFingerprintGrouped(fingerprint).ifBlank { "Generating…" })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        TextButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("Fingerprint", fingerprint))
                                viewModel.showBanner("Copied SHA-256 fingerprint")
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy FP")
                        }
                        TextButton(onClick = { viewModel.regenerateFingerprint() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerate")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun IncomingApprovalCard(
    request: IncomingTransferRequest,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "${request.senderAlias} wants to send ${request.files.size} file(s)",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "${request.senderModel} · ${formatBytes(request.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f).testTag("decline_incoming_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Decline")
                }
                Button(onClick = onAccept, modifier = Modifier.weight(1f).testTag("accept_incoming_button")) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Accept")
                }
            }
        }
    }
}
