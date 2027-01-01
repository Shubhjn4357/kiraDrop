package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.model.FluxSettings
import com.example.core.model.QueuedItem
import com.example.core.model.formatBytes
import com.example.core.nfc.NfcPairingHelper
import java.net.URLEncoder

@Composable
fun NfcSendScreen(
    settings: FluxSettings,
    localIp: String,
    activePort: Int,
    fingerprint: String,
    queuedItems: List<QueuedItem>,
    onBack: () -> Unit,
    onTagRead: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val nfcAvailable = remember { NfcPairingHelper.isAvailable(context) }
    var nfcEnabled by remember { mutableStateOf(NfcPairingHelper.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nfcEnabled = NfcPairingHelper.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var writeMode by remember { mutableStateOf(false) }
    var statusText by remember(nfcAvailable, nfcEnabled, writeMode) {
        mutableStateOf(
            when {
                !nfcAvailable -> "NFC hardware not detected on this device. You can still copy or share the pairing link below."
                !nfcEnabled -> "NFC is turned off. Enable it in system settings for tap-to-send."
                writeMode -> "Hold a writable NFC tag near the back of your phone to store this device's kiraDrop link."
                else -> "Tap another kiraDrop NFC tag or phone to pair and immediately send your queue."
            },
        )
    }

    val linkUrl = remember(settings.useHttps, localIp, activePort) {
        "${if (settings.useHttps) "https" else "http"}://$localIp:$activePort"
    }
    val pairingUri = remember(linkUrl, fingerprint, settings.deviceAlias) {
        val enc = runCatching { URLEncoder.encode(settings.deviceAlias, "UTF-8") }.getOrDefault(settings.deviceAlias)
        "kiradrop://pair?url=$linkUrl&fp=${fingerprint.take(16)}&alias=$enc"
    }

    DisposableEffect(nfcEnabled, writeMode, pairingUri) {
        var ctx = context
        while (ctx is android.content.ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val activity = ctx as? Activity
        val adapter = NfcAdapter.getDefaultAdapter(context)
        if (activity != null && adapter != null && adapter.isEnabled) {
            val flags = NfcAdapter.FLAG_READER_NFC_A or
                NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or
                NfcAdapter.FLAG_READER_NFC_V
            adapter.enableReaderMode(activity, { tag ->
                if (writeMode) {
                    val res = NfcPairingHelper.writePairingTag(tag, pairingUri)
                    activity.runOnUiThread {
                        if (res.isSuccess) {
                            statusText = "Saved kiraDrop link to NFC tag!"
                            onShowMessage("NFC tap-to-send tag ready")
                        } else {
                            statusText = "Write failed: ${res.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
                        }
                    }
                } else {
                    val found = NfcPairingHelper.readPairingTag(tag)
                    activity.runOnUiThread {
                        if (!found.isNullOrBlank()) {
                            statusText = "Paired via NFC tag!"
                            onTagRead(found)
                        } else {
                            statusText = "No kiraDrop pairing link found on that tag."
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

    val pulseTransition = rememberInfiniteTransition(label = "nfc_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "scale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("nfc_send_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Text(
                    text = "NFC Tap-to-Send",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .scale(if (nfcEnabled) pulseScale else 1f)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Nfc,
                            contentDescription = "NFC Tap-to-Send",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(46.dp),
                        )
                    }
                    Text(
                        text = if (writeMode) "Write NFC Tag" else "Ready to Tap",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (queuedItems.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "${queuedItems.size} file(s) ready · ${formatBytes(queuedItems.sumOf { it.sizeBytes })}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            if (nfcAvailable && nfcEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterChip(
                        selected = !writeMode,
                        onClick = { writeMode = false },
                        label = { Text("Read & Pair") },
                        modifier = Modifier.weight(1f).testTag("nfc_mode_read"),
                    )
                    FilterChip(
                        selected = writeMode,
                        onClick = { writeMode = true },
                        label = { Text("Write My Tag") },
                        modifier = Modifier.weight(1f).testTag("nfc_mode_write"),
                    )
                }
            }

            if (nfcAvailable && !nfcEnabled) {
                Button(
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                            .onFailure { onShowMessage("Open system Settings → NFC") }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("nfc_open_settings_button"),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Enable NFC in Settings")
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Your Tap Link", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = pairingUri,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("kiraDrop NFC Link", pairingUri))
                    onShowMessage("Copied pairing link")
                },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("nfc_copy_link_button"),
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Copy Pairing Link")
            }
        }
    }
}
