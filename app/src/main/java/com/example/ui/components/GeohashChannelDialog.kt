package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.geo.Geohash
import com.example.core.geo.GeohashRelayManager

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeohashChannelDialog(
    currentRelayUrl: String,
    onDismiss: () -> Unit,
    onJoin: (geohash: String, relayUrl: String) -> Unit,
) {
    val context = LocalContext.current
    var hashDraft by remember { mutableStateOf("") }
    var precision by remember { mutableIntStateOf(5) }
    var relayDraft by remember(currentRelayUrl) {
        mutableStateOf(currentRelayUrl.ifBlank { GeohashRelayManager.DEFAULT_RELAY_URL })
    }
    var helperNote by remember { mutableStateOf<String?>(null) }

    fun fillFromCoarseLocation() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            providers.firstNotNullOfOrNull { p ->
                runCatching { lm?.getLastKnownLocation(p) }.getOrNull()
            }
        }.getOrNull()
        if (loc != null) {
            hashDraft = Geohash.encode(loc.latitude, loc.longitude, precision)
            helperNote = "Detected coarse ${Geohash.precisionLabel(precision)} hash locally. Exact GPS is never sent."
        } else {
            helperNote = "No cached location available yet. Type any geohash (e.g. tdr1y or 9q8yy)."
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) fillFromCoarseLocation()
        else helperNote = "Location permission skipped. You can enter any geohash manually."
    }

    val normalized = Geohash.normalize(hashDraft)
    val isValid = Geohash.isValid(normalized)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("Online Geohash Channel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Connect with nearby people over a public internet relay using a coarse area code (geohash). Offline LAN mesh keeps working alongside it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = "Area size",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(4 to "Region", 5 to "City", 6 to "Local", 7 to "Block").forEach { (len, label) ->
                        FilterChip(
                            selected = precision == len,
                            onClick = {
                                precision = len
                                if (normalized.length > len) hashDraft = normalized.take(len)
                            },
                            label = { Text("$label ($len)") },
                            modifier = Modifier.testTag("geo_precision_$len"),
                        )
                    }
                }

                OutlinedTextField(
                    value = hashDraft,
                    onValueChange = { hashDraft = Geohash.normalize(it).take(8) },
                    label = { Text("Geohash (3–8 chars)") },
                    prefix = { Text("#") },
                    placeholder = { Text("e.g. tdr1y or 9q8yy") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    supportingText = {
                        Text(
                            if (normalized.isNotEmpty()) "${Geohash.precisionLabel(normalized.length)} · topic kiradrop-geo-$normalized"
                            else "Letters & digits except a, i, l, o",
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("geo_hash_input"),
                )

                OutlinedButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) fillFromCoarseLocation()
                        else locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("geo_use_location_btn"),
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use my coarse location")
                }

                OutlinedTextField(
                    value = relayDraft,
                    onValueChange = { relayDraft = it },
                    label = { Text("Public relay (HTTPS)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    placeholder = { Text(GeohashRelayManager.DEFAULT_RELAY_URL) },
                    modifier = Modifier.fillMaxWidth().testTag("geo_relay_input"),
                )

                helperNote?.let { note ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Public channels are unencrypted and routed over your chosen HTTPS relay.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onJoin(normalized, relayDraft.trim()) },
                enabled = isValid,
                modifier = Modifier.testTag("geo_join_confirm_btn"),
            ) {
                Text("Join #$normalized".ifBlank { "Join" })
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
