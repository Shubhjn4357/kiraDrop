package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.foundation.clickable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import com.example.ui.components.KiraBottomDrawer
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.FluxSettings
import com.example.core.model.PeerDevice
import com.example.core.model.VaultBackupSchedule
import com.example.core.model.formatBytes
import com.example.core.security.BiometricAuthHelper
import com.example.core.security.EncryptedVaultManager
import com.example.core.security.VaultItem
import com.example.ui.components.UnlockShimmerSweep
import com.example.ui.components.fileCategoryIcon
import com.example.ui.components.kiraPressScale
import com.example.ui.components.kiraStaggeredEntrance
import com.example.ui.components.playErrorShake
import com.example.ui.viewmodel.FluxDropViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    vaultItems: List<VaultItem>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    peers: List<PeerDevice> = emptyList(),
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shakeOffset = remember { Animatable(0f) }
    var unlockShimmerKey by remember { mutableIntStateOf(0) }
    val activity = remember(context) { context.findHostActivity() }
    val biometricAvailable = remember(context) { BiometricAuthHelper.isAvailable(context) }
    val hasPin = settings.vaultPinHash.isNotBlank()
    var unlocked by remember(hasPin) { mutableStateOf(!hasPin) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var biometricError by remember { mutableStateOf<String?>(null) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var newPinDraft by remember { mutableStateOf("") }
    var exportTarget by remember { mutableStateOf<VaultItem?>(null) }
    var showBackupExportDialog by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
    var backupPassphraseDraft by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importFileToVault(uri)
    }

    val exportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val item = exportTarget
        exportTarget = null
        if (uri != null && item != null) {
            viewModel.exportVaultItem(item, uri)
        }
    }

    val backupExportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pass = backupPassphraseDraft
        backupPassphraseDraft = ""
        if (uri != null && pass.length >= 4) {
            viewModel.exportPortableVaultBackup(pass, uri)
        }
    }

    val backupRestorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            backupPassphraseDraft = ""
            showBackupRestoreDialog = true
        }
    }

    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (unlocked) {
                FloatingActionButton(
                    onClick = { importPicker.launch(arrayOf("*/*")) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("vault_import_fab"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.vault_cd_import))
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vault_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = stringResource(R.string.vault_subtitle, vaultItems.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { showSetPinDialog = true },
                        modifier = Modifier.testTag("vault_pin_settings_button"),
                    ) {
                        Icon(
                            imageVector = if (hasPin) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = stringResource(
                                if (hasPin) R.string.vault_cd_change_pin else R.string.vault_cd_set_pin,
                            ),
                            tint = if (hasPin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!unlocked) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .kiraStaggeredEntrance(0, offsetYPx = 24f)
                                .graphicsLayer { translationX = shakeOffset.value },
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text(stringResource(R.string.vault_locked_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = stringResource(R.string.vault_locked_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                val attemptVaultUnlock: () -> Unit = {
                                    if (pinInput.length >= 4) {
                                        val ok = EncryptedVaultManager.verifyPin(
                                            pinInput,
                                            settings.vaultPinHash,
                                            settings.vaultPinSalt,
                                        )
                                        if (ok) {
                                            unlocked = true
                                            unlockShimmerKey += 1
                                            pinInput = ""
                                            pinError = false
                                            biometricError = null
                                        } else {
                                            pinError = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            scope.launch { shakeOffset.playErrorShake() }
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = {
                                        pinInput = it.filter(Char::isDigit).take(6)
                                        pinError = false
                                    },
                                    label = { Text(stringResource(R.string.vault_pin_label)) },
                                    singleLine = true,
                                    isError = pinError,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { attemptVaultUnlock() }),
                                    modifier = Modifier.fillMaxWidth().testTag("vault_unlock_input"),
                                )
                                if (pinError) {
                                    Text(
                                        text = stringResource(R.string.app_lock_pin_error),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                Button(
                                    onClick = attemptVaultUnlock,
                                    enabled = pinInput.length >= 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .kiraPressScale(0.96f)
                                        .testTag("vault_unlock_button"),
                                ) {
                                    Text(stringResource(R.string.vault_unlock_button))
                                }
                                if (settings.vaultBiometricEnabled && biometricAvailable && activity != null) {
                                    OutlinedButton(
                                        onClick = {
                                            biometricError = null
                                            BiometricAuthHelper.authenticate(
                                                activity = activity,
                                                title = context.getString(R.string.vault_biometric_title),
                                                subtitle = context.getString(R.string.vault_biometric_subtitle),
                                                onSuccess = {
                                                    unlocked = true
                                                    unlockShimmerKey += 1
                                                    pinInput = ""
                                                    pinError = false
                                                    biometricError = null
                                                },
                                                onError = { err ->
                                                    if (err != "Cancelled") biometricError = err
                                                },
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("vault_biometric_unlock_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Fingerprint,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.vault_biometric_button))
                                    }
                                    biometricError?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Auto-backup card for encrypted snapshots to a trusted LAN companion
                    UnlockShimmerSweep(triggerKey = unlockShimmerKey)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .kiraStaggeredEntrance(0, enabled = settings.animationsEnabled)
                            .testTag("vault_backup_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Backup,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Encrypted LAN Auto-Backup",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    val targetLabel = settings.vaultBackupTargetAlias.ifBlank { "No companion selected" }
                                    val lastLabel = if (settings.vaultBackupLastMs > 0L) {
                                        "Last: ${dateFmt.format(Date(settings.vaultBackupLastMs))}"
                                    } else {
                                        "Never backed up"
                                    }
                                    Text(
                                        text = "$targetLabel · $lastLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VaultBackupSchedule.entries.forEach { sched ->
                                    FilterChip(
                                        selected = settings.vaultBackupSchedule == sched,
                                        onClick = { viewModel.setVaultBackupSchedule(sched) },
                                        label = { Text(sched.label) },
                                        modifier = Modifier.testTag("vault_backup_sched_${sched.name.lowercase()}"),
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = { showTargetPicker = true },
                                    modifier = Modifier.weight(1f).testTag("vault_pick_backup_target"),
                                ) {
                                    Text(
                                        text = if (settings.vaultBackupTargetAlias.isBlank()) "Choose device" else "Change",
                                        maxLines = 1,
                                    )
                                }
                                Button(
                                    onClick = { viewModel.backupVaultNow() },
                                    enabled = settings.vaultBackupTargetUrl.isNotBlank() && vaultItems.isNotEmpty(),
                                    modifier = Modifier.weight(1f).testTag("vault_backup_now_button"),
                                ) {
                                    Text("Back up now", maxLines = 1)
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        backupPassphraseDraft = ""
                                        showBackupExportDialog = true
                                    },
                                    enabled = vaultItems.isNotEmpty(),
                                    modifier = Modifier.weight(1f).testTag("vault_export_portable_button"),
                                ) {
                                    Text("Export .kdv", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { backupRestorePicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier.weight(1f).testTag("vault_restore_portable_button"),
                                ) {
                                    Text("Restore .kdv", maxLines = 1)
                                }
                            }
                        }
                    }
                    if (vaultItems.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text("Your Vault is empty", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Files stored here are encrypted at rest with Android Keystore AES-256-GCM. Tap + to seal any file, or lock received files from History.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                if (!hasPin) {
                                    OutlinedButton(onClick = { showSetPinDialog = true }) {
                                        Text("Set Vault PIN")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(vaultItems, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = fileCategoryIcon(item.mimeType, item.originalName),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.originalName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${formatBytes(item.sizeBytes)} · ${dateFmt.format(Date(item.storedAtMs))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { viewModel.shareVaultItem(context, item) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share decrypted file")
                                    }
                                    IconButton(onClick = {
                                        exportTarget = item
                                        exportPicker.launch(item.originalName)
                                    }) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Export decrypted file")
                                    }
                                    IconButton(onClick = { viewModel.deleteVaultItem(item.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_remove_item))
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    if (showSetPinDialog) {
        KiraBottomDrawer(
            onDismissRequest = { showSetPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (hasPin) "Change Vault PIN" else "Set Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Protect Vault decryption with a 4–6 digit PIN (stored only as a salted SHA-256 hash).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newPinDraft,
                        onValueChange = { newPinDraft = it.filter(Char::isDigit).take(6) },
                        label = { Text("4–6 digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("vault_set_pin_input"),
                    )
                    if (biometricAvailable) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Biometric unlock", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Use fingerprint or face to unlock Vault",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.vaultBiometricEnabled,
                                onCheckedChange = { viewModel.updateVaultBiometricEnabled(it) },
                                modifier = Modifier.testTag("vault_biometric_switch"),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setVaultPin(newPinDraft)
                        newPinDraft = ""
                        showSetPinDialog = false
                    },
                    enabled = newPinDraft.length >= 4,
                ) { Text("Save PIN") }
            },
            dismissButton = {
                Row {
                    if (hasPin) {
                        TextButton(onClick = {
                            viewModel.clearVaultPin()
                            unlocked = true
                            showSetPinDialog = false
                        }) { Text("Remove") }
                    }
                    TextButton(onClick = { showSetPinDialog = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (showTargetPicker) {
        KiraBottomDrawer(
            onDismissRequest = { showTargetPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Choose backup companion") },
            text = {
                if (peers.isEmpty()) {
                    Text(
                        "No nearby kiraDrop devices found right now. Keep your desktop companion open on the same Wi-Fi and try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        peers.forEach { peer ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (peer.baseUrl == settings.vaultBackupTargetUrl) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.setVaultBackupTarget(peer)
                                        showTargetPicker = false
                                    },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(peer.alias, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                    Text(
                                        "${peer.ip}:${peer.port} · ${peer.deviceType.displayLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (settings.vaultBackupTargetUrl.isNotBlank()) {
                    TextButton(onClick = {
                        viewModel.setVaultBackupTarget(null)
                        showTargetPicker = false
                    }) { Text("Clear") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showTargetPicker = false }) { Text("Close") }
            },
        )
    }

    if (showBackupExportDialog) {
        KiraBottomDrawer(
            onDismissRequest = {
                showBackupExportDialog = false
                backupPassphraseDraft = ""
            },
            title = { Text("Export Encrypted Vault Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Create a portable PBKDF2 + AES-256-GCM (.kdv) archive you can restore on any device. Remember this passphrase — it cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = backupPassphraseDraft,
                        onValueChange = { backupPassphraseDraft = it.take(64) },
                        label = { Text("Backup passphrase (4+ chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("vault_export_passphrase_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBackupExportDialog = false
                        backupExportPicker.launch("kiradrop_vault_backup.kdv")
                    },
                    enabled = backupPassphraseDraft.length >= 4,
                    modifier = Modifier.testTag("vault_export_passphrase_confirm"),
                ) { Text("Choose location") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackupExportDialog = false
                    backupPassphraseDraft = ""
                }) { Text("Cancel") }
            },
        )
    }

    if (showBackupRestoreDialog) {
        KiraBottomDrawer(
            onDismissRequest = {
                showBackupRestoreDialog = false
                pendingRestoreUri = null
                backupPassphraseDraft = ""
            },
            title = { Text("Restore Vault Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the passphrase used when exporting this .kdv vault archive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = backupPassphraseDraft,
                        onValueChange = { backupPassphraseDraft = it.take(64) },
                        label = { Text("Backup passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("vault_restore_passphrase_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = pendingRestoreUri
                        val pass = backupPassphraseDraft
                        showBackupRestoreDialog = false
                        pendingRestoreUri = null
                        backupPassphraseDraft = ""
                        if (uri != null) viewModel.restorePortableVaultBackup(pass, uri)
                    },
                    enabled = backupPassphraseDraft.length >= 4,
                    modifier = Modifier.testTag("vault_restore_passphrase_confirm"),
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackupRestoreDialog = false
                    pendingRestoreUri = null
                    backupPassphraseDraft = ""
                }) { Text("Cancel") }
            },
        )
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
