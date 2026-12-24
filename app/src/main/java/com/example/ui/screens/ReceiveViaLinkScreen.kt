package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.files.FileUtils
import com.example.core.model.FluxSettings
import com.example.ui.components.PairingMatrixCode
import com.example.ui.viewmodel.FluxDropViewModel

@Composable
fun ReceiveViaLinkScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    fingerprint: String,
    localIp: String,
    activePort: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scheme = if (settings.useHttps) "https" else "http"
    val linkUrl = "$scheme://$localIp:$activePort"
    var showQrDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDraft by remember(settings.receivePin) { mutableStateOf(settings.receivePin) }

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
                Text(
                    text = "Receive via link",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Open this link in your browser:",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(Modifier.height(14.dp))

            // Warm capsule URL bar matching reference Screenshot_20261224-182625
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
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
                    Icon(Icons.Rounded.OpenInNew, contentDescription = stringResource(R.string.cd_share_file))
                }
            }

            Spacer(Modifier.height(22.dp))

            CheckboxOptionRow(
                label = "Encryption",
                checked = settings.useHttps,
                onCheckedChange = {
                    viewModel.updateUseHttps(it)
                    if (it) viewModel.showBanner("HTTPS/TLS 1.2–1.3 socket encryption enabled (self-signed cert).")
                    else viewModel.showBanner("HTTP mode enabled (easiest for browsers without cert prompt).")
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
                    if (checked) {
                        showPinDialog = true
                    } else {
                        viewModel.updateRequirePin(false)
                    }
                },
                testTag = "link_pin_checkbox",
            )
        }
    }

    if (showQrDialog) {
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Scan to connect") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PairingMatrixCode(
                        payload = "$linkUrl|$fingerprint",
                        modifier = Modifier.size(196.dp),
                    )
                    Text(
                        text = linkUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) { Text("Close") }
            },
        )
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Set Receive PIN") },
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
                        viewModel.updateRequirePin(pinDraft.isNotBlank())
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
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                uncheckedColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
            ),
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}
