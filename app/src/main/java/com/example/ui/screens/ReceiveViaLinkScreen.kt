package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.DisposableEffect
import com.example.ui.components.KiraBottomDrawer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.core.files.FileUtils
import com.example.core.model.ExpiringShareLink
import com.example.core.model.FluxSettings
import com.example.core.model.QueuedItem
import com.example.core.network.WifiDirectGroupState
import com.example.core.network.WifiDirectManager
import com.example.core.nfc.NfcPairingHelper
import com.example.ui.components.PairingMatrixCode
import com.example.ui.components.QrScannerDialog
import com.example.ui.viewmodel.FluxDropViewModel
import java.net.URLEncoder

@Composable
fun ReceiveViaLinkScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    fingerprint: String,
    localIp: String,
    activePort: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    wifiDirectState: WifiDirectGroupState = WifiDirectGroupState(),
    expiringLinks: List<ExpiringShareLink> = emptyList(),
    queuedItems: List<QueuedItem> = emptyList(),
) {
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshLocalIp()
            kotlinx.coroutines.delay(3000L)
        }
    }
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scheme = if (settings.useHttps) "https" else "http"
    val effectiveIp = if (wifiDirectState.isActive && wifiDirectState.groupOwnerIp.isNotBlank()) {
        wifiDirectState.groupOwnerIp
    } else localIp
    val linkUrl = "$scheme://$effectiveIp:$activePort"
    val isHotspotIp = effectiveIp.startsWith("192.168.43.") ||
        effectiveIp.startsWith("192.168.49.") ||
        effectiveIp.startsWith("192.168.137.") ||
        effectiveIp.startsWith("192.168.225.") ||
        effectiveIp.startsWith("172.20.10.") ||
        effectiveIp.startsWith("10.42.0.")
    var showQrDialog by remember { mutableStateOf(false) }
    var showHotspotQr by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var showNfcDialog by remember { mutableStateOf(false) }
    var nfcWriteMode by remember { mutableStateOf(false) }
    var nfcStatusText by remember { mutableStateOf("Hold an NFC tag against the back of this phone…") }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDraft by remember(settings.receivePin) { mutableStateOf(settings.receivePin) }
    var showCreateLinkDialog by remember { mutableStateOf(false) }
    var linkMaxDownloads by remember { mutableStateOf(1) }
    var linkTtlMinutes by remember { mutableStateOf(60) }

    val p2pPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.all { it }) viewModel.startWifiDirectGroup()
        else viewModel.showBanner("Nearby Wi-Fi permission needed for Wi-Fi Direct")
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("receive_link_back"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Receive via link",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Open this link in your browser:",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(Modifier.height(12.dp))

            // Rounded URL bar capsule with Copy / QR / Open actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = linkUrl,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("kiraDrop link", linkUrl))
                        viewModel.showBanner("Copied $linkUrl")
                    },
                    modifier = Modifier.testTag("link_copy_button"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.cd_copy_value))
                }
                IconButton(
                    onClick = { showQrDialog = true },
                    modifier = Modifier.testTag("link_qr_button"),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = stringResource(R.string.cd_show_qr))
                }
                IconButton(
                    onClick = { FileUtils.shareTextToOtherApps(context, linkUrl, "Share kiraDrop link") },
                    modifier = Modifier.testTag("link_share_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = stringResource(R.string.cd_share_file))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Inline QR code card so nearby devices can scan immediately without extra taps
            val inlineEncodedAlias = remember(settings.deviceAlias) {
                runCatching { URLEncoder.encode(settings.deviceAlias, "UTF-8") }.getOrDefault(settings.deviceAlias)
            }
            var inlineQrPairingMode by remember { mutableStateOf(false) }
            val inlinePayload = if (inlineQrPairingMode) {
                "kiradrop://pair?url=$linkUrl&fp=${fingerprint.take(16)}&alias=$inlineEncodedAlias"
            } else {
                linkUrl
            }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("inline_qr_card"),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = !inlineQrPairingMode,
                            onClick = { inlineQrPairingMode = false },
                            label = { Text("Web Portal") },
                            modifier = Modifier.testTag("inline_qr_mode_web"),
                        )
                        FilterChip(
                            selected = inlineQrPairingMode,
                            onClick = { inlineQrPairingMode = true },
                            label = { Text("App Pair") },
                            modifier = Modifier.testTag("inline_qr_mode_pair"),
                        )
                    }
                    PairingMatrixCode(
                        payload = inlinePayload,
                        modifier = Modifier.size(184.dp).testTag("inline_qr_code"),
                    )
                    Text(
                        text = when {
                            effectiveIp == "127.0.0.1" ->
                                "Turn on Wi-Fi or Mobile Hotspot to get a scannable network address."
                            inlineQrPairingMode ->
                                "Scan with another kiraDrop app or Web Companion to pair."
                            else ->
                                "Scan with any camera on the same Wi-Fi to open the web portal."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (effectiveIp == "127.0.0.1") {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            // Optional TLS warning banner for mobile browsers prompting on self-signed certs
            AnimatedVisibility(visible = settings.useHttps) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Browser TLS prompt notice",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Mobile browsers may warn about self-signed HTTPS certs. Tap HTTP below for zero-prompt browser sharing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                viewModel.updateUseHttps(false)
                                viewModel.showBanner("Switched to HTTP for easy browser access")
                            },
                            modifier = Modifier.testTag("tls_switch_http_button"),
                        ) {
                            Text("Use HTTP")
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            CheckboxOptionRow(
                label = "Encryption (TLS 1.2–1.3)",
                checked = settings.useHttps,
                onCheckedChange = {
                    viewModel.updateUseHttps(it)
                    if (it) viewModel.showBanner("HTTPS/TLS 1.2–1.3 socket encryption enabled.")
                    else viewModel.showBanner("HTTP mode enabled (no browser cert warning).")
                },
                testTag = "link_encryption_checkbox",
            )

            CheckboxOptionRow(
                label = "Automatically accept requests",
                checked = settings.quickSave,
                onCheckedChange = { viewModel.updateQuickSave(it) },
                testTag = "link_auto_accept_checkbox",
            )

            CheckboxOptionRow(
                label = "Require PIN",
                checked = settings.requirePin,
                onCheckedChange = { checked ->
                    if (checked) showPinDialog = true
                    else viewModel.updateRequirePin(false)
                },
                testTag = "link_pin_checkbox",
            )

            Spacer(Modifier.height(18.dp))

            // Wi-Fi Direct / Hotspot Router-Free QR Pairing Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiTethering,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Direct / Hotspot Mode (No Router)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = if (isHotspotIp) "Hotspot active at $localIp — scan QR to pair directly."
                                else "Turn on Mobile Hotspot or Wi-Fi Direct, let the other phone join, then scan the QR.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("open_hotspot_settings_button"),
                        ) {
                            Text("Hotspot")
                        }
                        Button(
                            onClick = { showHotspotQr = true },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("show_direct_qr_button"),
                        ) {
                            Text("Pairing QR")
                        }
                    }
                    // Automatic Wi-Fi Direct Group Negotiation
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Wi-Fi Direct: ${wifiDirectState.statusMessage}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (wifiDirectState.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (wifiDirectState.networkName.isNotBlank()) {
                                Text(
                                    text = "SSID: ${wifiDirectState.networkName}" +
                                        if (wifiDirectState.passphrase.isNotBlank()) " · Pass: ${wifiDirectState.passphrase}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (wifiDirectState.isActive) {
                                        viewModel.stopWifiDirectGroup()
                                    } else {
                                        val needed = WifiDirectManager.requiredPermissions()
                                        val missing = needed.any {
                                            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                                        }
                                        if (missing) p2pPermissionLauncher.launch(needed)
                                        else viewModel.startWifiDirectGroup()
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().testTag("wifi_direct_toggle_button"),
                            ) {
                                Text(if (wifiDirectState.isActive) "Stop Wi-Fi Direct Group" else "Start Wi-Fi Direct Group")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showScannerDialog = true },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("scan_pairing_qr_button"),
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan QR")
                        }
                        OutlinedButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clip.isNotBlank()) viewModel.handlePairingLink(clip)
                                else viewModel.showBanner("Copy a kiradrop://pair link first")
                            },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f).testTag("paste_pairing_link_button"),
                        ) {
                            Text("Paste Link")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (!NfcPairingHelper.isAvailable(context)) {
                                viewModel.showBanner("This device does not have NFC hardware")
                            } else if (!NfcPairingHelper.isEnabled(context)) {
                                viewModel.showBanner("Turn on NFC in system settings first")
                                runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                            } else {
                                nfcWriteMode = false
                                nfcStatusText = "Hold a kiraDrop NFC tag to pair, or switch to Write Tag."
                                showNfcDialog = true
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().testTag("nfc_tap_pair_button"),
                    ) {
                        Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("NFC Tap-to-Pair")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // One-Time Expiring Web Links Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("expiring_links_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "One-Time Expiring Links",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Share your currently queued files with a token URL that auto-expires by time or download count.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Button(
                        onClick = { showCreateLinkDialog = true },
                        enabled = queuedItems.isNotEmpty(),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().testTag("create_expiring_link_button"),
                    ) {
                        Text(
                            if (queuedItems.isEmpty()) "Queue files in Send tab first"
                            else "Create link for ${queuedItems.size} queued file(s)",
                        )
                    }
                    expiringLinks.forEach { link ->
                        val url = "$linkUrl/s/${link.token}"
                        val remMin = ((link.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                        val dlText = if (link.maxDownloads == 0) "${link.downloadsUsed} downloads" else "${link.downloadsUsed}/${link.maxDownloads} downloads"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(link.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "$dlText · ~${remMin}m left",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cb?.setPrimaryClip(ClipData.newPlainText("kiraDrop expiring link", url))
                                        viewModel.showBanner("Copied expiring link")
                                    },
                                    modifier = Modifier.testTag("copy_expiring_link_button"),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy expiring link")
                                }
                                IconButton(
                                    onClick = { viewModel.revokeExpiringShareLink(link.token) },
                                    modifier = Modifier.testTag("revoke_expiring_link_button"),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Revoke link")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    if (showQrDialog || showHotspotQr) {
        val encodedAlias = remember(settings.deviceAlias) {
            runCatching { URLEncoder.encode(settings.deviceAlias, "UTF-8") }.getOrDefault(settings.deviceAlias)
        }
        val payload = if (showHotspotQr) {
            "kiradrop://pair?url=$linkUrl&fp=${fingerprint.take(16)}&alias=$encodedAlias"
        } else {
            linkUrl
        }
        KiraBottomDrawer(
            onDismissRequest = { showQrDialog = false; showHotspotQr = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (showHotspotQr) "Direct Pairing QR" else "Scan to open Web Portal") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PairingMatrixCode(payload = payload, modifier = Modifier.size(196.dp))
                    Text(
                        text = linkUrl,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (showHotspotQr) {
                        Text(
                            text = "Ensure the other device is connected to your phone's hotspot or same Wi-Fi Direct group.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false; showHotspotQr = false }) { Text("Close") }
            },
        )
    }

    if (showScannerDialog) {
        QrScannerDialog(
            onQrScanned = { raw ->
                showScannerDialog = false
                viewModel.handlePairingLink(raw)
            },
            onDismiss = { showScannerDialog = false },
        )
    }

    if (showPinDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Require PIN") },
            text = {
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { pinDraft = it.filter(Char::isDigit).take(6) },
                    label = { Text("4–6 digit PIN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_pin_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateReceivePin(pinDraft)
                        viewModel.updateRequirePin(pinDraft.length >= 4)
                        showPinDialog = false
                    },
                    enabled = pinDraft.length >= 4,
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showNfcDialog) {
        val encodedAlias = remember(settings.deviceAlias) {
            runCatching { URLEncoder.encode(settings.deviceAlias, "UTF-8") }.getOrDefault(settings.deviceAlias)
        }
        val pairingUri = "kiradrop://pair?url=$linkUrl&fp=${fingerprint.take(16)}&alias=$encodedAlias"
        DisposableEffect(showNfcDialog, nfcWriteMode) {
            var ctx = context
            while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
                ctx = ctx.baseContext
            }
            val activity = ctx as? android.app.Activity
            val adapter = android.nfc.NfcAdapter.getDefaultAdapter(context)
            if (activity != null && adapter != null && adapter.isEnabled) {
                val flags = android.nfc.NfcAdapter.FLAG_READER_NFC_A or
                    android.nfc.NfcAdapter.FLAG_READER_NFC_B or
                    android.nfc.NfcAdapter.FLAG_READER_NFC_F or
                    android.nfc.NfcAdapter.FLAG_READER_NFC_V
                adapter.enableReaderMode(activity, { tag ->
                    if (nfcWriteMode) {
                        val res = NfcPairingHelper.writePairingTag(tag, pairingUri)
                        activity.runOnUiThread {
                            if (res.isSuccess) {
                                nfcStatusText = "Pairing link written to NFC tag!"
                                viewModel.showBanner("NFC pairing tag ready")
                            } else {
                                nfcStatusText = "Write failed: ${res.exceptionOrNull()?.localizedMessage}"
                            }
                        }
                    } else {
                        val found = NfcPairingHelper.readPairingTag(tag)
                        activity.runOnUiThread {
                            if (!found.isNullOrBlank()) {
                                viewModel.handlePairingLink(found)
                                showNfcDialog = false
                            } else {
                                nfcStatusText = "No kiraDrop pairing link found on that tag."
                            }
                        }
                    }
                }, flags, null)
            }
            onDispose {
                if (activity != null && adapter != null) {
                    runCatching { adapter.disableReaderMode(activity) }
                }
            }
        }
        KiraBottomDrawer(
            onDismissRequest = { showNfcDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (nfcWriteMode) "Write NFC Pairing Tag" else "Read NFC Pairing Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(nfcStatusText, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = pairingUri,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    OutlinedButton(
                        onClick = {
                            nfcWriteMode = !nfcWriteMode
                            nfcStatusText = if (nfcWriteMode) {
                                "Tap a blank or writable NFC sticker to save this device's pairing link."
                            } else {
                                "Hold a kiraDrop NFC tag against this phone to pair instantly."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("nfc_toggle_mode_button"),
                    ) {
                        Text(if (nfcWriteMode) "Switch to Read Mode" else "Switch to Write Tag Mode")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNfcDialog = false }) { Text("Close") }
            },
        )
    }

    if (showCreateLinkDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showCreateLinkDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Create Expiring Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Download limit", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "1x", 3 to "3x", 10 to "10x", 0 to "∞").forEach { (valCount, lbl) ->
                            FilterChip(
                                selected = linkMaxDownloads == valCount,
                                onClick = { linkMaxDownloads = valCount },
                                label = { Text(lbl) },
                            )
                        }
                    }
                    Text("Expires after", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10 to "10m", 60 to "1h", 1440 to "24h").forEach { (mins, lbl) ->
                            FilterChip(
                                selected = linkTtlMinutes == mins,
                                onClick = { linkTtlMinutes = mins },
                                label = { Text(lbl) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val created = viewModel.createExpiringShareLink(
                            label = if (queuedItems.size == 1) queuedItems.first().name else "${queuedItems.size} files",
                            items = queuedItems,
                            maxDownloads = linkMaxDownloads,
                            ttlMinutes = linkTtlMinutes,
                        )
                        if (created != null) {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("kiraDrop link", "$linkUrl/s/${created.token}"))
                        }
                        showCreateLinkDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_expiring_link"),
                ) { Text("Create & Copy") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateLinkDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CheckboxOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 4.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
