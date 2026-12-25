package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.FluxSettings
import com.example.core.model.formatBytes
import com.example.core.security.EncryptedVaultManager
import com.example.core.security.VaultItem
import com.example.ui.components.fileCategoryIcon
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
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val hasPin = settings.vaultPinHash.isNotBlank()
    var unlocked by remember(hasPin) { mutableStateOf(!hasPin) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var newPinDraft by remember { mutableStateOf("") }
    var exportTarget by remember { mutableStateOf<VaultItem?>(null) }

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
                    Icon(Icons.Rounded.Add, contentDescription = "Encrypt & import file")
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
                        Text("Encrypted Vault", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "AES-256-GCM · ${vaultItems.size} sealed file(s)",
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
                            contentDescription = if (hasPin) "Change Vault PIN" else "Set Vault PIN",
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
                            modifier = Modifier.fillMaxWidth(),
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
                                Text("Vault Locked", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Enter your Vault PIN to decrypt and access protected files.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = {
                                        pinInput = it.filter(Char::isDigit).take(6)
                                        pinError = false
                                    },
                                    label = { Text("Vault PIN") },
                                    singleLine = true,
                                    isError = pinError,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth().testTag("vault_unlock_input"),
                                )
                                if (pinError) {
                                    Text(
                                        text = "Incorrect PIN. Try again.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                Button(
                                    onClick = {
                                        val ok = EncryptedVaultManager.verifyPin(
                                            pinInput,
                                            settings.vaultPinHash,
                                            settings.vaultPinSalt,
                                        )
                                        if (ok) {
                                            unlocked = true
                                            pinInput = ""
                                            pinError = false
                                        } else {
                                            pinError = true
                                        }
                                    },
                                    enabled = pinInput.length >= 4,
                                    modifier = Modifier.fillMaxWidth().testTag("vault_unlock_button"),
                                ) {
                                    Text("Unlock Vault")
                                }
                            }
                        }
                    }
                } else if (vaultItems.isEmpty()) {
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

    if (showSetPinDialog) {
        AlertDialog(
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
}
