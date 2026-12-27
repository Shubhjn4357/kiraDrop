package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.geo.Geohash
import com.example.core.geo.GeohashRelayManager
import kotlin.math.roundToInt

private fun radiusKmLabel(precision: Int): String = when (precision) {
    3 -> "~156 km"
    4 -> "~39 km"
    5 -> "~5 km"
    6 -> "~1.2 km"
    7 -> "~150 m"
    else -> "~5 km"
}

private fun areaSubtitle(precision: Int): String = when (precision) {
    3 -> "Wide region"
    4 -> "Metro area"
    5 -> "City"
    6 -> "Neighborhood"
    7 -> "Nearby block"
    else -> "Area"
}

@Composable
fun GeohashChannelDialog(
    currentRelayUrl: String,
    onDismiss: () -> Unit,
    onJoin: (geohash: String, relayUrl: String) -> Unit,
) {
    val context = LocalContext.current
    var hashDraft by remember { mutableStateOf("") }
    // Precision 3 (~156 km) to 7 (~150 m); default 5 (~5 km city radius).
    var precision by remember { mutableIntStateOf(5) }
    var lastCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var isLocating by remember { mutableStateOf(false) }
    var showManualSection by remember { mutableStateOf(false) }
    var relayDraft by remember(currentRelayUrl) {
        mutableStateOf(currentRelayUrl.ifBlank { GeohashRelayManager.DEFAULT_RELAY_URL })
    }
    var helperNote by remember { mutableStateOf<String?>(null) }
    var activeCancellation by remember { mutableStateOf<CancellationSignal?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            activeCancellation?.cancel()
            activeCancellation = null
        }
    }

    fun applyLocation(loc: Location, targetPrecision: Int = precision) {
        lastCoords = loc.latitude to loc.longitude
        hashDraft = Geohash.encode(loc.latitude, loc.longitude, targetPrecision)
        helperNote = "Coarse area detected locally. Exact GPS is never shared."
    }

    @SuppressLint("MissingPermission")
    fun detectCoarseLocation(expandOnMissing: Boolean = false) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: run {
            helperNote = "Location service unavailable. Enter a room ID manually below."
            if (expandOnMissing) showManualSection = true
            return
        }

        val cached = runCatching {
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
                LocationManager.GPS_PROVIDER,
            )
            providers.firstNotNullOfOrNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }
        }.getOrNull()

        if (cached != null) {
            applyLocation(cached)
            isLocating = false
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = when {
                runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.NETWORK_PROVIDER
                runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.GPS_PROVIDER
                else -> null
            }
            if (provider != null) {
                activeCancellation?.cancel()
                val signal = CancellationSignal()
                activeCancellation = signal
                isLocating = true
                helperNote = "Detecting your approximate area…"
                runCatching {
                    lm.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context),
                    ) { loc ->
                        isLocating = false
                        if (loc != null) {
                            applyLocation(loc)
                        } else {
                            helperNote = "Could not detect location yet. Open manual room ID below."
                            if (expandOnMissing) showManualSection = true
                        }
                    }
                }.onFailure {
                    isLocating = false
                    helperNote = "Location unavailable. Open manual room ID below."
                    if (expandOnMissing) showManualSection = true
                }
                return
            }
        }

        isLocating = false
        helperNote = "No cached location yet. Enter a room ID manually below."
        if (expandOnMissing) showManualSection = true
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            detectCoarseLocation(expandOnMissing = true)
        } else {
            helperNote = "Location skipped. Enter any room ID manually below."
            showManualSection = true
        }
    }

    // Auto-detect approximate location when the drawer opens if permission is already granted.
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            detectCoarseLocation(expandOnMissing = false)
        }
    }

    val normalized = Geohash.normalize(hashDraft)
    val isValid = Geohash.isValid(normalized)
    val chevronRotation by animateFloatAsState(
        targetValue = if (showManualSection) 180f else 0f,
        animationSpec = tween(220),
        label = "manual_chevron",
    )

    KiraBottomDrawer(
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
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Chat with nearby people over a public relay using a coarse area radius. Offline LAN mesh stays active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Live detected room summary + one-tap auto-detect / refresh
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (normalized.isNotEmpty()) "#$normalized" else "Area not set",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = if (normalized.isNotEmpty()) FontFamily.Monospace else FontFamily.Default,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (normalized.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (isLocating) {
                                    "Finding approximate area…"
                                } else if (normalized.isNotEmpty()) {
                                    "${areaSubtitle(normalized.length)} · ${radiusKmLabel(normalized.length)}"
                                } else {
                                    "Tap Detect to use your coarse area"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) detectCoarseLocation(expandOnMissing = true)
                                    else locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                                .testTag("geo_use_location_btn"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (isLocating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (lastCoords != null) Icons.Rounded.Refresh else Icons.Rounded.MyLocation,
                                        contentDescription = "Detect location",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = if (lastCoords != null) "Refresh" else "Detect",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }

                // Clean km radius slider (replaces chip grid)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Channel radius",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "${radiusKmLabel(precision)} · ${areaSubtitle(precision)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // Invert slider direction left->right so left = closer (~150 m) and right = wider (~156 km).
                    Slider(
                        value = (10 - precision).toFloat(),
                        onValueChange = { raw ->
                            val newPrecision = (10 - raw.roundToInt()).coerceIn(3, 7)
                            if (newPrecision != precision) {
                                precision = newPrecision
                                val coords = lastCoords
                                if (coords != null) {
                                    hashDraft = Geohash.encode(coords.first, coords.second, newPrecision)
                                } else if (normalized.isNotEmpty() && normalized.length > newPrecision) {
                                    hashDraft = normalized.take(newPrecision)
                                }
                            }
                        },
                        valueRange = 3f..7f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("geo_radius_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "150 m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "5 km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "156 km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                helperNote?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Collapsible manual Room ID & Relay settings
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable { showManualSection = !showManualSection }
                                .padding(horizontal = 14.dp)
                                .testTag("geo_manual_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Manual room ID & relay",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (showManualSection) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(chevronRotation),
                            )
                        }

                        AnimatedVisibility(
                            visible = showManualSection,
                            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = hashDraft,
                                    onValueChange = { input ->
                                        val clean = Geohash.normalize(input).take(8)
                                        hashDraft = clean
                                        lastCoords = null
                                        if (clean.length in 3..7) {
                                            precision = clean.length
                                        }
                                    },
                                    label = { Text("Room ID / Geohash") },
                                    prefix = { Text("#") },
                                    placeholder = { Text("e.g. tdr1y or 9q8yy") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                    supportingText = {
                                        Text(
                                            if (normalized.isNotEmpty()) "topic kiradrop-geo-$normalized"
                                            else "3–8 chars (except a, i, l, o)",
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("geo_hash_input"),
                                )

                                OutlinedTextField(
                                    value = relayDraft,
                                    onValueChange = { relayDraft = it },
                                    label = { Text("Public relay (HTTPS)") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    placeholder = { Text(GeohashRelayManager.DEFAULT_RELAY_URL) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("geo_relay_input"),
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Public channels are unencrypted and routed over your chosen HTTPS relay.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onJoin(normalized, relayDraft.trim()) },
                enabled = isValid,
                modifier = Modifier.testTag("geo_join_confirm_btn"),
            ) {
                Text(if (normalized.isNotEmpty()) "Join #$normalized" else "Join")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
