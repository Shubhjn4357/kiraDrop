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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.protocol.FluxProtocol
import com.example.core.update.UpdateUiState
import com.example.ui.components.KiraBottomDrawer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AccentPalette
import com.example.core.model.AppLanguage
import com.example.core.model.AppLockTimeoutOption
import com.example.core.model.AutoSortMode
import com.example.core.model.BandwidthCapOption
import com.example.core.model.DuplicateFileAction
import com.example.core.model.FluxSettings
import com.example.core.model.HistoryRetentionOption
import com.example.core.model.ReceiveChime
import com.example.core.model.SoundTheme
import com.example.core.model.SplitChunkOption
import com.example.core.model.ThemePreference
import com.example.core.model.VisibilityTimerOption
import com.example.core.protocol.DevicePlatform
import com.example.ui.components.CollapsibleSettingsGroup
import com.example.ui.components.FluxDropEmblem
import com.example.ui.components.ReferenceCapsuleSwitch
import com.example.ui.components.kiraPressScale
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
    onOpenStats: () -> Unit = {},
    onOpenStorageBackup: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenRadar: () -> Unit = {},
    onOpenSpeedTest: () -> Unit = {},
    onOpenNfcSend: () -> Unit = {},
    peers: List<com.example.core.model.PeerDevice> = emptyList(),
    bottomDockPadding: Dp = 112.dp,
) {
    var showAliasDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showAppLockPinDialog by remember { mutableStateOf(false) }
    var showPortDialog by remember { mutableStateOf(false) }
    var showMulticastDialog by remember { mutableStateOf(false) }
    var showFirewallDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var aliasDraft by remember(settings.deviceAlias) { mutableStateOf(settings.deviceAlias) }
    var pinDraft by remember(settings.receivePin) { mutableStateOf(settings.receivePin) }
    var appLockPinDraft by remember { mutableStateOf("") }
    var portDraft by remember(settings.port) { mutableStateOf(settings.port.toString()) }
    var multicastDraft by remember(settings.multicastAddress) { mutableStateOf(settings.multicastAddress) }

    val context = LocalContext.current
    var themeMenuOpen by remember { mutableStateOf(false) }
    var colorMenuOpen by remember { mutableStateOf(false) }
    var langMenuOpen by remember { mutableStateOf(false) }
    var chimeMenuOpen by remember { mutableStateOf(false) }
    var timerMenuOpen by remember { mutableStateOf(false) }
    var typeMenuOpen by remember { mutableStateOf(false) }
    var duplicateMenuOpen by remember { mutableStateOf(false) }
    var bandwidthMenuOpen by remember { mutableStateOf(false) }
    var quietStartMenuOpen by remember { mutableStateOf(false) }
    var quietEndMenuOpen by remember { mutableStateOf(false) }
    var retentionMenuOpen by remember { mutableStateOf(false) }
    var appLockTimeoutMenuOpen by remember { mutableStateOf(false) }
    var autoSortMenuOpen by remember { mutableStateOf(false) }
    var soundThemeMenuOpen by remember { mutableStateOf(false) }
    var splitMenuOpen by remember { mutableStateOf(false) }
    var showWatchTargetDialog by remember { mutableStateOf(false) }
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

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

    val sharedFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val label = treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Shared folder" } ?: "Shared folder"
            viewModel.updateSharedFolder(treeUri.toString(), label, enabled = true)
        }
    }

    val watchFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val label = treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Watch folder" } ?: "Watch folder"
            viewModel.updateWatchFolderConfig(
                uri = treeUri.toString(),
                label = label,
                enabled = settings.watchFolderTargetIp.isNotBlank(),
                targetPeer = null,
            )
            if (settings.watchFolderTargetIp.isBlank()) showWatchTargetDialog = true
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
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
            }

            // General group
            item(key = "general") {
                SettingsGroupCard(title = stringResource(R.string.settings_general)) {
                    SettingRow(label = stringResource(R.string.settings_theme)) {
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
                    SettingRow(label = stringResource(R.string.settings_color)) {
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
                    SettingRow(label = stringResource(R.string.settings_sound_feedback)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.soundFeedbackEnabled,
                            onCheckedChange = { viewModel.updateSoundEnabled(it) },
                            testTag = "settings_sound_switch",
                        )
                    }
                    if (settings.soundFeedbackEnabled) {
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
                        SettingRow(label = stringResource(R.string.settings_sound_theme)) {
                            Box {
                                PillDropdownButton(
                                    text = settings.soundTheme.label,
                                    onClick = { soundThemeMenuOpen = true },
                                    testTag = "settings_sound_theme_dropdown",
                                )
                                DropdownMenu(expanded = soundThemeMenuOpen, onDismissRequest = { soundThemeMenuOpen = false }) {
                                    SoundTheme.entries.forEach { theme ->
                                        DropdownMenuItem(
                                            text = { Text(theme.label) },
                                            onClick = {
                                                viewModel.updateSoundTheme(theme)
                                                soundThemeMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_haptic)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.hapticFeedbackEnabled,
                            onCheckedChange = { viewModel.updateHapticEnabled(it) },
                            testTag = "settings_haptic_switch",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_animations)) {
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
                SettingsGroupCard(title = stringResource(R.string.settings_receive)) {
                    SettingRow(label = stringResource(R.string.settings_quick_save)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.quickSave,
                            onCheckedChange = { viewModel.updateQuickSave(it) },
                            testTag = "settings_quicksave_switch",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_quick_save_fav)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.quickSaveFavourites,
                            onCheckedChange = { viewModel.updateQuickSaveFavourites(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_require_pin)) {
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
                    SettingRow(label = stringResource(R.string.settings_destination)) {
                        PillValueButton(
                            text = settings.destinationLabel,
                            onClick = { destinationPicker.launch(null) },
                            testTag = "settings_destination_button",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_auto_sort)) {
                        Box {
                            PillDropdownButton(
                                text = settings.autoSortMode.label,
                                onClick = { autoSortMenuOpen = true },
                                testTag = "settings_auto_sort_dropdown",
                            )
                            DropdownMenu(expanded = autoSortMenuOpen, onDismissRequest = { autoSortMenuOpen = false }) {
                                AutoSortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        onClick = {
                                            viewModel.updateAutoSortMode(mode)
                                            autoSortMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_auto_clean_zips)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.autoCleanupTempZips,
                            onCheckedChange = { viewModel.updateAutoCleanupZips(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_save_gallery)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.saveMediaToGallery,
                            onCheckedChange = { viewModel.updateSaveGallery(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_save_history)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.saveToHistory,
                            onCheckedChange = { viewModel.updateSaveHistory(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_verify_checksums)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.verifyChecksums,
                            onCheckedChange = { viewModel.updateVerifyChecksums(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_duplicate_guard)) {
                        Box {
                            PillDropdownButton(
                                text = settings.duplicateGuardAction.label,
                                onClick = { duplicateMenuOpen = true },
                                testTag = "settings_duplicate_guard_dropdown",
                            )
                            DropdownMenu(expanded = duplicateMenuOpen, onDismissRequest = { duplicateMenuOpen = false }) {
                                DuplicateFileAction.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            viewModel.updateDuplicateGuardAction(opt)
                                            duplicateMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_speed_cap)) {
                        Box {
                            val currentCap = BandwidthCapOption.entries.firstOrNull {
                                it.mbps == settings.bandwidthCapMbps
                            } ?: BandwidthCapOption.UNLIMITED
                            PillDropdownButton(
                                text = currentCap.label,
                                onClick = { bandwidthMenuOpen = true },
                                testTag = "settings_bandwidth_cap_dropdown",
                            )
                            DropdownMenu(expanded = bandwidthMenuOpen, onDismissRequest = { bandwidthMenuOpen = false }) {
                                BandwidthCapOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            viewModel.updateBandwidthCapMbps(opt.mbps)
                                            bandwidthMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_quiet_hours)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.quietHoursEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateQuietHours(
                                    enabled = enabled,
                                    startHour = settings.quietHoursStartHour,
                                    endHour = settings.quietHoursEndHour,
                                )
                            },
                            testTag = "settings_quiet_hours_switch",
                        )
                    }
                    if (settings.quietHoursEnabled) {
                        val hourChoices = listOf(0, 1, 2, 5, 6, 7, 8, 9, 12, 18, 20, 21, 22, 23)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Quiet hours window",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    PillDropdownButton(
                                        text = "From %02d:00".format(settings.quietHoursStartHour),
                                        onClick = { quietStartMenuOpen = true },
                                        testTag = "settings_quiet_start_dropdown",
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    DropdownMenu(expanded = quietStartMenuOpen, onDismissRequest = { quietStartMenuOpen = false }) {
                                        hourChoices.forEach { hr ->
                                            DropdownMenuItem(
                                                text = { Text("%02d:00".format(hr)) },
                                                onClick = {
                                                    viewModel.updateQuietHours(true, hr, settings.quietHoursEndHour)
                                                    quietStartMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    PillDropdownButton(
                                        text = "To %02d:00".format(settings.quietHoursEndHour),
                                        onClick = { quietEndMenuOpen = true },
                                        testTag = "settings_quiet_end_dropdown",
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    DropdownMenu(expanded = quietEndMenuOpen, onDismissRequest = { quietEndMenuOpen = false }) {
                                        hourChoices.forEach { hr ->
                                            DropdownMenuItem(
                                                text = { Text("%02d:00".format(hr)) },
                                                onClick = {
                                                    viewModel.updateQuietHours(true, settings.quietHoursStartHour, hr)
                                                    quietEndMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_auto_delete_history)) {
                        Box {
                            val currentRet = HistoryRetentionOption.entries.firstOrNull {
                                it.days == settings.historyRetentionDays
                            } ?: HistoryRetentionOption.NEVER
                            PillDropdownButton(
                                text = currentRet.label,
                                onClick = { retentionMenuOpen = true },
                                testTag = "settings_retention_dropdown",
                            )
                            DropdownMenu(expanded = retentionMenuOpen, onDismissRequest = { retentionMenuOpen = false }) {
                                HistoryRetentionOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            viewModel.updateHistoryRetentionDays(opt.days)
                                            retentionMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_share_folder_lan)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.sharedFolderEnabled && settings.sharedFolderUri.isNotBlank(),
                            onCheckedChange = { enabled ->
                                if (enabled && settings.sharedFolderUri.isBlank()) {
                                    sharedFolderPicker.launch(null)
                                } else {
                                    viewModel.setSharedFolderEnabled(enabled)
                                }
                            },
                            testTag = "settings_shared_folder_switch",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_shared_folder)) {
                        PillValueButton(
                            text = settings.sharedFolderLabel.ifBlank { "Choose folder" },
                            onClick = { sharedFolderPicker.launch(null) },
                            testTag = "settings_shared_folder_pick",
                        )
                    }
                    if (settings.sharedFolderUri.isNotBlank()) {
                        SettingRow(label = stringResource(R.string.settings_stop_sharing_folder)) {
                            PillValueButton(
                                text = stringResource(R.string.common_clear),
                                onClick = { viewModel.updateSharedFolder("", "", enabled = false) },
                                testTag = "settings_shared_folder_clear",
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                        SettingRow(label = stringResource(R.string.settings_notifications)) {
                            PillValueButton(
                                text = stringResource(R.string.common_allow),
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                testTag = "settings_notifications_button",
                            )
                        }
                    }
                }
            }

            // Send group
            item(key = "send") {
                SettingsGroupCard(title = stringResource(R.string.settings_send)) {
                    SettingRow(label = stringResource(R.string.settings_clear_queue)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.autoFinish,
                            onCheckedChange = { viewModel.updateAutoFinish(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_link_auto_accept)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.shareViaLinkAutoAccept,
                            onCheckedChange = { viewModel.updateLinkAutoAccept(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_create_checksums)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.createChecksums,
                            onCheckedChange = { viewModel.updateCreateChecksums(it) },
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_split_large)) {
                        Box {
                            val currentOpt = SplitChunkOption.entries.firstOrNull { it.sizeMb == settings.splitChunkMb }
                                ?: SplitChunkOption.OFF
                            PillDropdownButton(
                                text = currentOpt.label,
                                onClick = { splitMenuOpen = true },
                                testTag = "settings_split_chunk_dropdown",
                            )
                            DropdownMenu(expanded = splitMenuOpen, onDismissRequest = { splitMenuOpen = false }) {
                                SplitChunkOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            viewModel.updateSplitChunkMb(opt.sizeMb)
                                            splitMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_watch_folder)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.watchFolderEnabled && settings.watchFolderUri.isNotBlank(),
                            onCheckedChange = { enabled ->
                                if (enabled && settings.watchFolderUri.isBlank()) watchFolderPicker.launch(null)
                                else if (enabled && settings.watchFolderTargetIp.isBlank()) showWatchTargetDialog = true
                                else viewModel.setWatchFolderEnabled(enabled)
                            },
                            testTag = "settings_watch_folder_switch",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_watched_folder)) {
                        PillValueButton(
                            text = settings.watchFolderLabel.ifBlank { "Choose folder" },
                            onClick = { watchFolderPicker.launch(null) },
                            testTag = "settings_watch_folder_pick",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_auto_sync_target)) {
                        PillValueButton(
                            text = settings.watchFolderTargetAlias.ifBlank { "Choose device" },
                            onClick = { showWatchTargetDialog = true },
                            testTag = "settings_watch_target_pick",
                        )
                    }
                    if (settings.watchFolderUri.isNotBlank() || settings.watchFolderTargetIp.isNotBlank()) {
                        SettingRow(label = stringResource(R.string.settings_clear_watch_folder)) {
                            PillValueButton(
                                text = stringResource(R.string.common_clear),
                                onClick = { viewModel.clearWatchFolder() },
                                testTag = "settings_watch_folder_clear",
                            )
                        }
                    }
                }
            }

            // Network group
            item(key = "network") {
                SettingsGroupCard(title = stringResource(R.string.settings_network)) {
                    if (com.example.core.network.LocalNetworkAccess.isRequiredOnThisOs() && !hasLocalNetworkPermission) {
                        SettingRow(label = stringResource(R.string.settings_local_wifi_access)) {
                            PillValueButton(
                                text = stringResource(R.string.common_allow),
                                onClick = onRequestLocalNetwork,
                                testTag = "settings_local_network_button",
                            )
                        }
                    }
                    SettingRow(label = stringResource(R.string.settings_server)) {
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
                    SettingRow(label = stringResource(R.string.settings_device_name)) {
                        PillValueButton(
                            text = settings.deviceAlias,
                            onClick = { aliasDraft = settings.deviceAlias; showAliasDialog = true },
                            testTag = "settings_alias_button",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_shared_clipboard)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.sharedClipboardSync,
                            onCheckedChange = { viewModel.updateSharedClipboard(it) },
                            testTag = "settings_shared_clipboard_switch",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_ble_beacon)) {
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
                            SettingRow(label = stringResource(R.string.settings_device_type)) {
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
                            SettingRow(label = stringResource(R.string.settings_port)) {
                                PillValueButton(
                                    text = activePort.toString(),
                                    onClick = { portDraft = settings.port.toString(); showPortDialog = true },
                                )
                            }
                            SettingRow(label = stringResource(R.string.settings_encryption)) {
                                ReferenceCapsuleSwitch(
                                    checked = settings.useHttps,
                                    onCheckedChange = {
                                        viewModel.updateUseHttps(it)
                                        if (it) viewModel.showBanner("HTTPS/TLS 1.2–1.3 socket encryption enabled")
                                        else viewModel.showBanner("HTTP mode enabled (no browser cert warning)")
                                    },
                                )
                            }
                            SettingRow(label = stringResource(R.string.settings_multicast)) {
                                PillValueButton(
                                    text = settings.multicastAddress,
                                    onClick = { multicastDraft = settings.multicastAddress; showMulticastDialog = true },
                                )
                            }
                            NavigationSettingRow(
                                label = "Firewall guide (mDNS / TCP)",
                                onClick = { showFirewallDialog = true },
                                testTag = "settings_firewall_guide_button",
                            )
                        }
                    }
                }
            }

            // Updates group (auto-check & direct in-app Check / Download / Install buttons)
            item(key = "updates") {
                val updateStatusText = when (val u = updateState) {
                    is UpdateUiState.Checking -> "Checking for updates…"
                    is UpdateUiState.Available -> "Update v${u.info.version} available!"
                    is UpdateUiState.Downloading -> "Downloading v${u.info.version} (${(u.progress * 100).toInt()}%)…"
                    is UpdateUiState.Ready -> "Update v${u.info.version} ready to install"
                    is UpdateUiState.UpToDate -> "Up to date · v${u.currentVersion}"
                    is UpdateUiState.Error -> u.message
                    UpdateUiState.Idle -> "Current version v${FluxProtocol.APP_VERSION}"
                }
                SettingsGroupCard(title = stringResource(R.string.settings_updates)) {
                    SettingRow(label = stringResource(R.string.settings_auto_check_updates)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = { viewModel.updateAutoCheckUpdates(it) },
                            testTag = "settings_auto_check_updates_switch",
                        )
                    }
                    SettingRow(label = stringResource(R.string.settings_auto_update)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.autoUpdateEnabled,
                            onCheckedChange = { viewModel.updateAutoUpdateEnabled(it) },
                            testTag = "settings_auto_update_switch",
                        )
                    }
                    SettingRow(label = updateStatusText) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when (val u = updateState) {
                                is UpdateUiState.Available -> {
                                    Button(
                                        onClick = { viewModel.downloadAppUpdate() },
                                        modifier = Modifier.testTag("settings_direct_update_button"),
                                    ) {
                                        Text("Download")
                                    }
                                }
                                is UpdateUiState.Ready -> {
                                    Button(
                                        onClick = { viewModel.openDownloadedUpdate(u.result.uriString) },
                                        modifier = Modifier.testTag("settings_install_update_button"),
                                    ) {
                                        Text("Install")
                                    }
                                }
                                else -> Unit
                            }
                            PillValueButton(
                                text = "Check now",
                                onClick = { viewModel.checkForAppUpdates(manual = true) },
                                testTag = "settings_check_updates_button",
                            )
                        }
                    }
                    if (updateState is UpdateUiState.Downloading) {
                        val dl = updateState as UpdateUiState.Downloading
                        LinearProgressIndicator(
                            progress = { dl.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("settings_update_progress"),
                        )
                    }
                }
            }

            // Other group
            item(key = "other") {
                SettingsGroupCard(title = stringResource(R.string.settings_other)) {
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_storage_backup),
                        onClick = onOpenStorageBackup,
                        testTag = "settings_open_storage_backup_button",
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_encrypted_vault),
                        onClick = onOpenVault,
                        testTag = "settings_open_vault_button",
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_analytics),
                        onClick = onOpenStats,
                        testTag = "settings_open_stats_button",
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_speed_test),
                        onClick = onOpenSpeedTest,
                        testTag = "settings_open_speedtest_button",
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.menu_device_radar),
                        onClick = onOpenRadar,
                        testTag = "settings_open_radar_button",
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.menu_nfc_send),
                        onClick = onOpenNfcSend,
                        testTag = "settings_open_nfc_send_button",
                    )
                    SettingRow(label = stringResource(R.string.settings_app_lock)) {
                        ReferenceCapsuleSwitch(
                            checked = settings.appLockEnabled && settings.appLockPinHash.isNotBlank(),
                            onCheckedChange = { enabled ->
                                if (enabled && settings.appLockPinHash.isBlank()) {
                                    appLockPinDraft = ""
                                    showAppLockPinDialog = true
                                } else {
                                    viewModel.updateAppLockEnabled(enabled)
                                }
                            },
                            testTag = "settings_app_lock_switch",
                        )
                    }
                    if (settings.appLockEnabled && settings.appLockPinHash.isNotBlank()) {
                        SettingRow(label = stringResource(R.string.settings_app_lock_pin)) {
                            PillValueButton(
                                text = "Change",
                                onClick = {
                                    appLockPinDraft = ""
                                    showAppLockPinDialog = true
                                },
                                testTag = "settings_app_lock_pin_button",
                            )
                        }
                        SettingRow(label = stringResource(R.string.settings_unlock_bio)) {
                            ReferenceCapsuleSwitch(
                                checked = settings.appLockBiometricEnabled,
                                onCheckedChange = { viewModel.updateAppLockBiometric(it) },
                                testTag = "settings_app_lock_bio_switch",
                            )
                        }
                        SettingRow(label = stringResource(R.string.settings_auto_lock_timer)) {
                            Box {
                                val currentTimeout = AppLockTimeoutOption.entries.firstOrNull {
                                    it.seconds == settings.appLockTimeoutSeconds
                                } ?: AppLockTimeoutOption.IMMEDIATE
                                PillDropdownButton(
                                    text = currentTimeout.label,
                                    onClick = { appLockTimeoutMenuOpen = true },
                                    testTag = "settings_app_lock_timeout_dropdown",
                                )
                                DropdownMenu(
                                    expanded = appLockTimeoutMenuOpen,
                                    onDismissRequest = { appLockTimeoutMenuOpen = false },
                                ) {
                                    AppLockTimeoutOption.entries.forEach { opt ->
                                        DropdownMenuItem(
                                            text = { Text(opt.label) },
                                            onClick = {
                                                viewModel.updateAppLockTimeout(opt.seconds)
                                                appLockTimeoutMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_about),
                        onClick = { showAboutDialog = true },
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_onboarding),
                        onClick = { viewModel.setOnboardingCompleted(false) },
                        testTag = "settings_replay_onboarding",
                    )
                    NavigationSettingRow(
                        label = stringResource(R.string.settings_privacy),
                        onClick = { showPrivacyDialog = true },
                    )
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
                    Text(stringResource(R.string.settings_advanced), style = MaterialTheme.typography.titleSmall)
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

            item(key = "support_kiradrop_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenSupport)
                        .testTag("settings_support_kiradrop_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = "Support kiraDrop",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Support kiraDrop",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Free, open-source & ad-free — buy a coffee",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Branded footer matching Screenshot_20261224-182556
            item(key = "brand_footer") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = bottomDockPadding),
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
                        text = "Version: ${FluxProtocol.APP_VERSION}\n© 2026 @Shubhjn4357",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (showAliasDialog) {
        KiraBottomDrawer(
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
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

    if (showAppLockPinDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showAppLockPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (settings.appLockPinHash.isNotBlank()) "Change App Lock PIN" else "Set App Lock PIN") },
            text = {
                OutlinedTextField(
                    value = appLockPinDraft,
                    onValueChange = { appLockPinDraft = it.filter(Char::isDigit).take(6) },
                    label = { Text("4–6 digit PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("settings_app_lock_pin_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setAppLockPin(appLockPinDraft)
                        appLockPinDraft = ""
                        showAppLockPinDialog = false
                    },
                    enabled = appLockPinDraft.length >= 4,
                    modifier = Modifier.testTag("settings_app_lock_pin_save"),
                ) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (settings.appLockPinHash.isNotBlank()) {
                        TextButton(onClick = {
                            viewModel.clearAppLockPin()
                            showAppLockPinDialog = false
                        }) { Text("Remove") }
                    }
                    TextButton(onClick = { showAppLockPinDialog = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (showPortDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showPortDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Server Port") },
            text = {
                OutlinedTextField(
                    value = portDraft,
                    onValueChange = { portDraft = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port (default 53317)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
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
        KiraBottomDrawer(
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
        KiraBottomDrawer(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("About kiraDrop") },
            text = {
                Text(
                    "kiraDrop v${FluxProtocol.APP_VERSION} — Rebranded local file sharing by @Shubhjn4357.\n\n100% offline LAN sharing compatible with LocalSend v2 across Android, iOS, Windows, macOS, Linux, and Web browsers. Zero cloud accounts, zero ads, zero tracking, zero AI dependencies.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } },
        )
    }

    if (showFirewallDialog) {
        val clipboard = LocalClipboardManager.current
        val ufwCmd = "sudo ufw allow 5353/udp comment \"Quick Share mDNS\"\nsudo ufw allow 47130/tcp comment \"Quick Share Transfer\"\nsudo ufw allow $activePort/tcp comment \"kiraDrop Transfer\""
        val firewalldCmd = "sudo firewall-cmd --permanent --add-service=mdns\nsudo firewall-cmd --permanent --add-port=47130/tcp\nsudo firewall-cmd --permanent --add-port=$activePort/tcp\nsudo firewall-cmd --reload"
        val winExeCmd = "New-NetFirewallRule -DisplayName \"Google Quick Share\" -Direction Inbound -Program \"C:\\Program Files\\Google\\Quick Share\\quickshare.exe\" -Action Allow -Profile Private,Public"
        val winPortCmd = "New-NetFirewallRule -DisplayName \"Custom Quick Share mDNS\" -Direction Inbound -Protocol UDP -LocalPort 5353 -Action Allow\nNew-NetFirewallRule -DisplayName \"Custom Quick Share TCP\" -Direction Inbound -Protocol TCP -LocalPort 47130 -Action Allow\nNew-NetFirewallRule -DisplayName \"kiraDrop TCP\" -Direction Inbound -Protocol TCP -LocalPort $activePort -Action Allow"
        KiraBottomDrawer(
            onDismissRequest = { showFirewallDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Firewall Setup (mDNS / TCP)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Allow UDP 5353 (mDNS discovery) and TCP 47130 (Quick Share / custom binary) or TCP $activePort (kiraDrop) on your desktop host machine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FirewallSnippetBlock("Linux · ufw (Ubuntu / Debian)", ufwCmd) {
                        clipboard.setText(AnnotatedString(ufwCmd))
                        viewModel.showBanner("Copied ufw rules")
                    }
                    FirewallSnippetBlock("Linux · firewalld (Fedora / RHEL)", firewalldCmd) {
                        clipboard.setText(AnnotatedString(firewalldCmd))
                        viewModel.showBanner("Copied firewalld rules")
                    }
                    FirewallSnippetBlock("Windows PowerShell · Google Quick Share", winExeCmd) {
                        clipboard.setText(AnnotatedString(winExeCmd))
                        viewModel.showBanner("Copied PowerShell executable rule")
                    }
                    FirewallSnippetBlock("Windows PowerShell · Static Ports", winPortCmd) {
                        clipboard.setText(AnnotatedString(winPortCmd))
                        viewModel.showBanner("Copied PowerShell port rules")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFirewallDialog = false }) { Text("Close") } },
        )
    }


    if (showPrivacyDialog) {
        KiraBottomDrawer(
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

    if (showWatchTargetDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showWatchTargetDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Watch-Folder Target Device") },
            text = {
                if (peers.isEmpty()) {
                    Text(
                        "No nearby devices found yet. Discover a device on your Wi-Fi first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        peers.forEach { peer ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.updateWatchFolderConfig(
                                            uri = settings.watchFolderUri,
                                            label = settings.watchFolderLabel,
                                            enabled = settings.watchFolderUri.isNotBlank(),
                                            targetPeer = peer,
                                        )
                                        showWatchTargetDialog = false
                                    },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(peer.alias, style = MaterialTheme.typography.titleSmall)
                                    Text("${peer.ip}:${peer.port}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWatchTargetDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    CollapsibleSettingsGroup(
        title = title,
        initiallyExpanded = true,
        content = content,
    )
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
            .kiraPressScale(0.95f)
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
private fun NavigationSettingRow(
    label: String,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .kiraPressScale(0.98f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PillDropdownButton(
    text: String,
    onClick: () -> Unit,
    testTag: String? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .widthIn(min = 108.dp, max = 168.dp)
            .height(48.dp)
            .kiraPressScale(0.95f)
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
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(end = 4.dp),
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

@Composable
private fun FirewallSnippetBlock(
    title: String,
    command: String,
    onCopy: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onCopy) { Text("Copy") }
            }
            Text(
                text = command,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}


