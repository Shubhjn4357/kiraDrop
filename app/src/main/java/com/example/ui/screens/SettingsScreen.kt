package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AccentPalette
import com.example.core.model.AppLanguage
import com.example.core.model.FluxSettings
import com.example.core.model.ReceiveChime
import com.example.core.model.ThemePreference
import com.example.core.model.VisibilityTimerOption
import com.example.core.protocol.DevicePlatform
import com.example.ui.components.FluxDropEmblem
import com.example.ui.components.ReferenceCapsuleSwitch
import com.example.ui.viewmodel.FluxDropViewModel

@Composable
fun SettingsScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    activePort: Int,
    isServerRunning: Boolean,
    modifier: Modifier = Modifier,
    hasLocalNetworkPermission: Boolean = true,
    onRequestLocalNetwork: () -> Unit = {},
    onOpenVault: () -> Unit = {},
) {
    var showAliasDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showPortDialog by remember { mutableStateOf(false) }
    var showMulticastDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var aliasDraft by remember(settings.deviceAlias) { mutableStateOf(settings.deviceAlias) }
    var pinDraft by remember(settings.receivePin) { mutableStateOf(settings.receivePin) }
    var portDraft by remember(settings.port) { mutableStateOf(settings.port.toString()) }
    var multicastDraft by remember(settings.multicastAddress) { mutableStateOf(settings.multicastAddress) }

    val context = LocalContext.current
    var themeMenuOpen by remember { mutableStateOf(false) }
    var colorMenuOpen by remember { mutableStateOf(false) }
    var langMenuOpen by remember { mutableStateOf(false) }
    var chimeMenuOpen by remember { mutableStateOf(false) }
    var timerMenuOpen by remember { mutableStateOf(false) }
    var typeMenuOpen by remember { mutableStateOf(false) }

    val destinationPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val label = treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Custom folder" } ?: "Custom folder"
            viewModel.updateCustomDestination(treeUri.toString(), label)
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val allGranted = grants.values.all { it }
        if (allGranted) {
            viewModel.updateBleDiscovery(true)
        } else {
            viewModel.showBanner("Bluetooth permission required for BLE discovery beacon")
        }
    }

    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
        if (granted) viewModel.showBanner("Transfer notifications enabled")
        else viewModel.showBanner("You can enable notifications anytime in system settings")
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "title") {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
            }

            // General group
            item(key = "general") {
                SettingsGroupCard(title = "General") {
                    SettingRow(label = "Theme") {
                        Box {
                            PillDropdownButton(
                                text = settings.themePreference.label,
                                onClick = { themeMenuOpen = true },
                                testTag = "settings_theme_dropdown",
                            )
                            DropdownMenu(expanded = themeMenuOpen, onDismissRequest = { themeMenuOpen = false }) {
                                ThemePreference.entries.forEach { pref ->
                                    DropdownMenuItem(
                                        text = { Text(pref.label) },
                                        onClick = { viewModel.updateTheme(pref); themeMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = "Color") {
                        Box {
                            PillDropdownButton(
                                text = settings.accentPalette.label,
                                onClick = { colorMenuOpen = true },
                                testTag = "settings_color_dropdown",
                            )
                            DropdownMenu(expanded = colorMenuOpen, onDismissRequest = { colorMenuOpen = false }) {
                                AccentPalette.entries.forEach { pal ->
                                    DropdownMenuItem(
                                        text = { Text(pal.label) },
                                        onClick = { viewModel.updateAccent(pal); colorMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_language)) {
                        Box {
                            PillDropdownButton(
                                text = settings.language.label,
                                onClick = { langMenuOpen = true },
                                testTag = "settings_language_dropdown",
                            )
                            DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                                AppLanguage.entries.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang.label) },
                                        onClick = { viewModel.updateLanguage(lang); langMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_chime)) {
                        Box {
                            PillDropdownButton(
                                text = settings.receiveChime.label,
                                onClick = { chimeMenuOpen = true },
                                testTag = "settings_chime_dropdown",
                            )
                            DropdownMenu(expanded = chimeMenuOpen, onDismissRequest = { chimeMenuOpen = false }) {
                                ReceiveChime.entries.forEach { ch ->
                                    DropdownMenuItem(
                                        text = { Text(ch.label) },
                                        onClick = { viewModel.updateReceiveChime(ch); chimeMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = "Sound feedback") {
                        ReferenceCapsuleSwitch(
                            checked = settings.soundFeedbackEnabled,
                            onCheckedChange = { viewModel.updateSoundEnabled(it) },
                            testTag = "settings_sound_switch",
                        )
                    }
                    SettingRow(label = "Haptic feedback") {
                        ReferenceCapsuleSwitch(
                            checked = settings.hapticFeedbackEnabled,
                            onCheckedChange = { viewModel.updateHapticEnabled(it) },
                            testTag = "settings_haptic_switch",
                        )
                    }
                    SettingRow(label = "Animations") {
                        ReferenceCapsuleSwitch(
                            checked = settings.animationsEnabled,
                            onCheckedChange = { viewModel.updateAnimations(it) },
                            testTag = "settings_animations_switch",
                        )
                    }
                }
            }

            // Receive group
            item(key = "receive") {
                SettingsGroupCard(title = "Receive") {
                    SettingRow(label = "Quick Save") {
                        ReferenceCapsuleSwitch(
                            checked = settings.quickSave,
                            onCheckedChange = { viewModel.updateQuickSave(it) },
                            testTag = "settings_quicksave_switch",
                        )
                    }
                    SettingRow(label = "Quick Save for \"Favourites\"") {
                        ReferenceCapsuleSwitch(
                            checked = settings.quickSaveFavourites,
                            onCheckedChange = { viewModel.updateQuickSaveFavourites(it) },
                        )
                    }
                    SettingRow(label = "Require PIN") {
                        ReferenceCapsuleSwitch(
                            checked = settings.requirePin,
                            onCheckedChange = { enabled ->
                                if (enabled && settings.receivePin.isBlank()) showPinDialog = true
                                else viewModel.updateRequirePin(enabled)
                            },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_visibility_timer)) {
                        Box {
                            val currentOpt = VisibilityTimerOption.entries.firstOrNull {
                                it.minutes == settings.visibilityTimerMinutes
                            } ?: VisibilityTimerOption.ALWAYS
                            PillDropdownButton(
                                text = currentOpt.label,
                                onClick = { timerMenuOpen = true },
                                testTag = "settings_visibility_timer_dropdown",
                            )
                            DropdownMenu(expanded = timerMenuOpen, onDismissRequest = { timerMenuOpen = false }) {
                                VisibilityTimerOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = { viewModel.updateVisibilityTimer(opt.minutes); timerMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = "Destination") {
                        PillValueButton(
                            text = settings.destinationLabel,
                            onClick = { destinationPicker.launch(null) },
                            testTag = "settings_destination_button",
                        )
                    }
                    SettingRow(label = "Auto-clean temp ZIPs") {
                        ReferenceCapsuleSwitch(
                            checked = settings.autoCleanupTempZips,
                            onCheckedChange = { viewModel.updateAutoCleanupZips(it) },
                        )
                    }
                    SettingRow(label = "Clean temp cache") {
                        PillValueButton(
                            text = "Clean now",
                            onClick = { viewModel.cleanupTempZipsNow() },
                            testTag = "settings_cleanup_cache_button",
                        )
                    }
                    SettingRow(label = "Save media to gallery") {
                        ReferenceCapsuleSwitch(
                            checked = settings.saveMediaToGallery,
                            onCheckedChange = { viewModel.updateSaveGallery(it) },
                        )
                    }
                    SettingRow(label = "Auto Finish") {
                        ReferenceCapsuleSwitch(
                            checked = settings.autoFinish,
                            onCheckedChange = { viewModel.updateAutoFinish(it) },
                        )
                    }
                    SettingRow(label = "Save to history") {
                        ReferenceCapsuleSwitch(
                            checked = settings.saveToHistory,
                            onCheckedChange = { viewModel.updateSaveHistory(it) },
                        )
                    }
                    SettingRow(label = "Verify checksums when receiving files") {
                        ReferenceCapsuleSwitch(
                            checked = settings.verifyChecksums,
                            onCheckedChange = { viewModel.updateVerifyChecksums(it) },
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        SettingRow(label = "Transfer notifications") {
                            PillValueButton(
                                text = if (notificationsGranted) "Allowed" else "Allow",
                                onClick = {
                                    if (!notificationsGranted) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.showBanner("Transfer notifications are already enabled")
                                    }
                                },
                                testTag = "settings_notifications_button",
                            )
                        }
                    }
                }
            }

            // Send group
            item(key = "send") {
                SettingsGroupCard(title = "Send") {
                    SettingRow(label = "Share via link: Auto accept") {
                        ReferenceCapsuleSwitch(
                            checked = settings.shareViaLinkAutoAccept,
                            onCheckedChange = { viewModel.updateLinkAutoAccept(it) },
                        )
                    }
                    SettingRow(label = "Create checksums when sending files") {
                        ReferenceCapsuleSwitch(
                            checked = settings.createChecksums,
                            onCheckedChange = { viewModel.updateCreateChecksums(it) },
                        )
                    }
                }
            }

            // Network group
            item(key = "network") {
                SettingsGroupCard(title = "Network") {
                    if (com.example.core.network.LocalNetworkAccess.isRequiredOnThisOs()) {
                        SettingRow(label = "Local Wi-Fi access") {
                            PillValueButton(
                                text = if (hasLocalNetworkPermission) "Allowed" else "Allow",
                                onClick = {
                                    if (!hasLocalNetworkPermission) onRequestLocalNetwork()
                                    else viewModel.showBanner("Local Wi-Fi access is already allowed")
                                },
                                testTag = "settings_local_network_button",
                            )
                        }
                    }
                    SettingRow(label = "Server") {
                        Row(
                            modifier = Modifier
                                .width(116.dp)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            IconButton(
                                onClick = { viewModel.restartServer() },
                                modifier = Modifier.testTag("settings_restart_server"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.cd_restart_server))
                            }
                            IconButton(
                                onClick = { viewModel.toggleServerRunning() },
                                modifier = Modifier.testTag("settings_toggle_server"),
                            ) {
                                Icon(
                                    imageVector = if (isServerRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_stop_server),
                                )
                            }
                        }
                    }
                    SettingRow(label = "Device name") {
                        PillValueButton(
                            text = settings.deviceAlias,
                            onClick = { aliasDraft = settings.deviceAlias; showAliasDialog = true },
                            testTag = "settings_alias_button",
                        )
                    }
                    SettingRow(label = "Shared LAN clipboard sync") {
                        ReferenceCapsuleSwitch(
                            checked = settings.sharedClipboardSync,
                            onCheckedChange = { viewModel.updateSharedClipboard(it) },
                            testTag = "settings_shared_clipboard_switch",
                        )
                    }
                    SettingRow(label = "BLE discovery beacon") {
                        ReferenceCapsuleSwitch(
                            checked = settings.bleDiscoveryEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled) {
                                    viewModel.updateBleDiscovery(false)
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    val perms = arrayOf(
                                        Manifest.permission.BLUETOOTH_SCAN,
                                        Manifest.permission.BLUETOOTH_ADVERTISE,
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                    )
                                    val missing = perms.any {
                                        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                                    }
                                    if (missing) blePermissionLauncher.launch(perms)
                                    else viewModel.updateBleDiscovery(true)
                                } else {
                                    viewModel.updateBleDiscovery(true)
                                }
                            },
                            testTag = "settings_ble_beacon_switch",
                        )
                    }
                    AnimatedVisibility(visible = settings.advancedSettingsVisible) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingRow(label = "Device type") {
                                Box {
                                    PillDropdownButton(
                                        text = when (settings.deviceType) {
                                            DevicePlatform.MOBILE -> "Mobile"
                                            DevicePlatform.TABLET -> "Tablet"
                                            DevicePlatform.DESKTOP -> "Desktop"
                                            DevicePlatform.WEB -> "Web"
                                            DevicePlatform.HEADLESS -> "Server"
                                        },
                                        onClick = { typeMenuOpen = true },
                                    )
                                    DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                                        listOf(DevicePlatform.MOBILE, DevicePlatform.TABLET, DevicePlatform.DESKTOP).forEach { dt ->
                                            DropdownMenuItem(
                                                text = { Text(dt.displayLabel) },
                                                onClick = { viewModel.updateDeviceType(dt); typeMenuOpen = false },
                                            )
                                        }
                                    }
                                }
                            }
                            SettingRow(label = "Port") {
                                PillValueButton(
                                    text = activePort.toString(),
                                    onClick = { portDraft = settings.port.toString(); showPortDialog = true },
                                )
                            }
                            SettingRow(label = "Encryption") {
                                ReferenceCapsuleSwitch(
                                    checked = settings.useHttps,
                                    onCheckedChange = {
                                        viewModel.updateUseHttps(it)
                                        if (it) viewModel.showBanner("HTTPS/TLS 1.2–1.3 socket encryption enabled")
                                        else viewModel.showBanner("HTTP mode enabled (no browser cert warning)")
                                    },
                                )
                            }
                            SettingRow(label = "Multicast") {
                                PillValueButton(
                                    text = settings.multicastAddress,
                                    onClick = { multicastDraft = settings.multicastAddress; showMulticastDialog = true },
                                )
                            }
                        }
                    }
                }
            }

            // Other group
            item(key = "other") {
                SettingsGroupCard(title = "Other") {
                    SettingRow(label = "Encrypted Vault") {
                        PillValueButton(
                            text = "Open",
                            onClick = onOpenVault,
                            testTag = "settings_open_vault_button",
                        )
                    }
                    SettingRow(label = "About kiraDrop") {
                        PillValueButton(text = "Open", onClick = { showAboutDialog = true })
                    }
                    SettingRow(label = "Welcome & Onboarding") {
                        PillValueButton(
                            text = "Replay",
                            onClick = { viewModel.setOnboardingCompleted(false) },
                            testTag = "settings_replay_onboarding",
                        )
                    }
                    SettingRow(label = "Privacy Policy") {
                        PillValueButton(text = "Open", onClick = { showPrivacyDialog = true })
                    }
                }
            }

            // Advanced settings checkbox matching reference screenshot
            item(key = "advanced_toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateAdvancedVisible(!settings.advancedSettingsVisible) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Advanced settings", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.width(8.dp))
                    Checkbox(
                        checked = settings.advancedSettingsVisible,
                        onCheckedChange = { viewModel.updateAdvancedVisible(it) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }

            // Branded footer matching Screenshot_20261224-182556
            item(key = "brand_footer") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 112.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FluxDropEmblem(
                        size = 112.dp,
                        animate = settings.animationsEnabled,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "kiraDrop",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = "Version: 2.0.0\n© 2026 @Shubhjn4357",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (showAliasDialog) {
        AlertDialog(
            onDismissRequest = { showAliasDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Device name") },
            text = {
                OutlinedTextField(
                    value = aliasDraft,
                    onValueChange = { aliasDraft = it },
                    label = { Text("Alias") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_alias_input"),
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.updateAlias(aliasDraft); showAliasDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAliasDialog = false }) { Text("Cancel") } },
        )
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Require PIN") },
            text = {
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { pinDraft = it.filter(Char::isDigit).take(6) },
                    label = { Text("4–6 digit PIN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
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
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } },
        )
    }

    if (showPortDialog) {
        AlertDialog(
            onDismissRequest = { showPortDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Server Port") },
            text = {
                OutlinedTextField(
                    value = portDraft,
                    onValueChange = { portDraft = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port (default 53317)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    portDraft.toIntOrNull()?.takeIf { it in 1024..65535 }?.let { viewModel.updatePort(it) }
                    showPortDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPortDialog = false }) { Text("Cancel") } },
        )
    }

    if (showMulticastDialog) {
        AlertDialog(
            onDismissRequest = { showMulticastDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Multicast Address") },
            text = {
                OutlinedTextField(
                    value = multicastDraft,
                    onValueChange = { multicastDraft = it },
                    label = { Text("Default: 224.0.0.167") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.updateMulticast(multicastDraft); showMulticastDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showMulticastDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("About kiraDrop") },
            text = {
                Text(
                    "kiraDrop v2.0.0 — Rebranded local file sharing by @Shubhjn4357.\n\n100% offline LAN sharing compatible with LocalSend v2 across Android, iOS, Windows, macOS, Linux, and Web browsers. Zero cloud accounts, zero ads, zero tracking, zero AI dependencies.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "All files, metadata, history, and preferences stay exclusively on your devices and local Wi-Fi network. kiraDrop contains no Firebase, no analytics, and sends zero data to external servers.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 2.dp),
            )
            content()
        }
    }
}

@Composable
private fun SettingRow(
    label: String,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        control()
    }
}

@Composable
private fun PillValueButton(
    text: String,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Box(
        modifier = Modifier
            .widthIn(min = 116.dp, max = 160.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PillDropdownButton(
    text: String,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Box(
        modifier = Modifier
            .width(116.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(start = 14.dp, end = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
