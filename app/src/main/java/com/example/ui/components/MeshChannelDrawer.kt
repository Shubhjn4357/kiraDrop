package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.geo.Geohash
import com.example.core.geo.RelayConnState
import com.example.core.model.PeerDevice
import com.example.data.MeshChannelEntity
import com.example.data.TrustedPeerEntity

/**
 * Discord-inspired channel & DM side drawer for kiraDrop Mesh Chat.
 * Smooth tonal Espresso Dark aesthetic with zero harsh borders, active left accent indicator,
 * live geohash relay status dots, and separate conversations per channel or peer.
 */
@Composable
fun MeshChannelDrawerSheet(
    peers: List<PeerDevice>,
    trustedPeers: List<TrustedPeerEntity>,
    meshChannels: List<MeshChannelEntity>,
    activeChannel: String,
    targetFingerprint: String,
    showStarredOnly: Boolean,
    hasStarred: Boolean,
    channelMessageCounts: Map<String, Int>,
    peerMessageCounts: Map<String, Int>,
    geohashRelayStates: Map<String, RelayConnState>,
    folderFilter: DrawerFolderFilter = DrawerFolderFilter.ALL,
    onSelectFolder: (DrawerFolderFilter) -> Unit = {},
    lockedRoomKeys: Set<String> = emptySet(),
    isLockedFolderUnlocked: Boolean = false,
    onClickLockedFolder: () -> Unit = {},
    selfAlias: String = "Me",
    selfStatus: String = "",
    peerStatuses: List<PeerStatusNote> = emptyList(),
    onPostStatus: () -> Unit = {},
    onViewStatus: (PeerStatusNote) -> Unit = {},
    onSelectGeneral: () -> Unit,
    onSelectChannel: (String) -> Unit,
    onManageChannel: (MeshChannelEntity) -> Unit,
    onSelectPeer: (PeerDevice) -> Unit,
    onToggleStarred: () -> Unit,
    onCreateChannel: () -> Unit,
    onJoinGeohash: () -> Unit,
    onOpenWalkie: () -> Unit,
) {
    val visibleChannels = if (isLockedFolderUnlocked) {
        meshChannels
    } else {
        meshChannels.filter { it.name !in lockedRoomKeys }
    }
    val lanChannels = visibleChannels.filter { !Geohash.isGeohashChannel(it.name) }
    val geoChannels = visibleChannels.filter { Geohash.isGeohashChannel(it.name) }
    val trustedFps = trustedPeers.map { it.fingerprint }.toSet()
    val filteredPeers = when (folderFilter) {
        DrawerFolderFilter.VERIFIED -> peers.filter { it.fingerprint in trustedFps }
        else -> peers
    }
    val showLanSection = folderFilter == DrawerFolderFilter.ALL || folderFilter == DrawerFolderFilter.LAN
    val showGeoSection = folderFilter == DrawerFolderFilter.ALL || folderFilter == DrawerFolderFilter.ONLINE
    val showDmSection = folderFilter == DrawerFolderFilter.ALL || folderFilter == DrawerFolderFilter.DMS || folderFilter == DrawerFolderFilter.VERIFIED

    ModalDrawerSheet(
        modifier = Modifier
            .width(304.dp)
            .fillMaxHeight()
            .testTag("mesh_channel_drawer"),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        drawerTonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            // Top Brand & Quick Walkie header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "kiraDrop Mesh",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "${peers.size} node(s) · ${geoChannels.size} online",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Surface(
                    onClick = onOpenWalkie,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.testTag("drawer_walkie_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = "Open live walkie-talkie",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Live",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Ephemeral Status / Story Rings Strip
            StatusRingsStrip(
                selfAlias = selfAlias,
                selfStatus = selfStatus,
                peerStatuses = peerStatuses,
                onPostStatus = onPostStatus,
                onViewStatus = onViewStatus,
            )

            // Folder Filter Chips (All / LAN / Online / DMs / Verified)
            DrawerFolderFilterChips(
                selected = folderFilter,
                onSelect = onSelectFolder,
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "sec_main") {
                    DrawerSectionHeader(title = "MESH ROOMS")
                }
                item(key = "ch_general") {
                    DrawerChannelRow(
                        label = "general",
                        isSelected = activeChannel.isBlank() && targetFingerprint.isBlank() && !showStarredOnly,
                        isGeo = false,
                        geoState = null,
                        isMuted = false,
                        countBadge = channelMessageCounts[""] ?: 0,
                        leadingIcon = Icons.Rounded.Tag,
                        onClick = onSelectGeneral,
                        onManage = null,
                        tag = "drawer_channel_general",
                    )
                }
                if (hasStarred || showStarredOnly) {
                    item(key = "ch_starred") {
                        DrawerChannelRow(
                            label = "starred",
                            isSelected = showStarredOnly,
                            isGeo = false,
                            geoState = null,
                            isMuted = false,
                            countBadge = 0,
                            leadingIcon = Icons.Rounded.Star,
                            onClick = onToggleStarred,
                            onManage = null,
                            tag = "drawer_channel_starred",
                        )
                    }
                }

                // Locked Chats Folder Pill (hidden until 4-digit PIN verified)
                if (lockedRoomKeys.isNotEmpty() || isLockedFolderUnlocked) {
                    item(key = "ch_locked_folder") {
                        DrawerChannelRow(
                            label = if (isLockedFolderUnlocked) "Lock hidden chats" else "Locked chats (${lockedRoomKeys.size})",
                            isSelected = isLockedFolderUnlocked,
                            isGeo = false,
                            geoState = null,
                            isMuted = false,
                            countBadge = if (isLockedFolderUnlocked) 0 else lockedRoomKeys.size,
                            leadingIcon = Icons.Rounded.Lock,
                            onClick = onClickLockedFolder,
                            onManage = null,
                            tag = "drawer_locked_chats_folder",
                        )
                    }
                }

                // Local LAN Channels
                if (showLanSection) {
                item(key = "sec_lan") {
                    Spacer(Modifier.height(10.dp))
                    DrawerSectionHeader(
                        title = "LAN CHANNELS",
                        actionIcon = Icons.Rounded.Add,
                        actionDesc = "Create LAN channel",
                        onAction = onCreateChannel,
                        actionTag = "drawer_add_channel_button",
                    )
                }
                if (lanChannels.isEmpty()) {
                    item(key = "empty_lan") {
                        Text(
                            text = "Tap + to create a private room",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    items(lanChannels, key = { "lan_${it.name}" }) { ch ->
                        DrawerChannelRow(
                            label = ch.name,
                            isSelected = activeChannel == ch.name && targetFingerprint.isBlank() && !showStarredOnly,
                            isGeo = false,
                            geoState = null,
                            isMuted = ch.isMuted,
                            isPinned = ch.isPinned,
                            countBadge = channelMessageCounts[ch.name] ?: 0,
                            leadingIcon = Icons.Rounded.Tag,
                            onClick = { onSelectChannel(ch.name) },
                            onManage = { onManageChannel(ch) },
                            tag = "drawer_channel_${ch.name}",
                        )
                    }
                }
                }

                // Online Geohash Channels
                if (showGeoSection) {
                item(key = "sec_geo") {
                    Spacer(Modifier.height(10.dp))
                    DrawerSectionHeader(
                        title = "ONLINE GEOHASH",
                        actionIcon = Icons.Rounded.Public,
                        actionDesc = "Join online geohash channel",
                        onAction = onJoinGeohash,
                        actionTag = "drawer_add_geohash_button",
                    )
                }
                if (geoChannels.isEmpty()) {
                    item(key = "empty_geo") {
                        Text(
                            text = "Connect with people in your area",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    items(geoChannels, key = { "geo_${it.name}" }) { ch ->
                        val hash = Geohash.displayHash(ch.name)
                        DrawerChannelRow(
                            label = hash,
                            isSelected = activeChannel == ch.name && targetFingerprint.isBlank() && !showStarredOnly,
                            isGeo = true,
                            geoState = geohashRelayStates[hash] ?: RelayConnState.OFFLINE,
                            isMuted = ch.isMuted,
                            isPinned = ch.isPinned,
                            countBadge = channelMessageCounts[ch.name] ?: 0,
                            leadingIcon = Icons.Rounded.Public,
                            onClick = { onSelectChannel(ch.name) },
                            onManage = { onManageChannel(ch) },
                            tag = "drawer_channel_${ch.name}",
                        )
                    }
                }
                }

                // Direct Messages (Nearby LAN Peers)
                if (showDmSection) {
                item(key = "sec_dm") {
                    Spacer(Modifier.height(10.dp))
                    DrawerSectionHeader(title = if (folderFilter == DrawerFolderFilter.VERIFIED) "VERIFIED PEERS" else "DIRECT MESSAGES")
                }
                if (filteredPeers.isEmpty()) {
                    item(key = "empty_dm") {
                        Text(
                            text = if (folderFilter == DrawerFolderFilter.VERIFIED) "No verified peers nearby yet" else "Scanning Wi-Fi for nearby devices…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    items(filteredPeers, key = { "dm_${it.id}" }) { peer ->
                        DrawerPeerRow(
                            peer = peer,
                            isSelected = targetFingerprint == peer.fingerprint,
                            isVerified = peer.fingerprint in trustedFps,
                            messageCount = peerMessageCounts[peer.fingerprint] ?: 0,
                            onClick = { onSelectPeer(peer) },
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionHeader(
    title: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    actionDesc: String = "",
    onAction: (() -> Unit)? = null,
    actionTag: String = "",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (actionIcon != null && onAction != null) {
            IconButton(
                onClick = onAction,
                modifier = if (actionTag.isNotEmpty()) Modifier.testTag(actionTag) else Modifier,
            ) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = actionDesc,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DrawerChannelRow(
    label: String,
    isSelected: Boolean,
    isGeo: Boolean,
    geoState: RelayConnState?,
    isMuted: Boolean,
    isPinned: Boolean = false,
    countBadge: Int,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onManage: (() -> Unit)?,
    tag: String,
) {
    val bg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        else Color.Transparent,
        label = "drawerRowBg",
    )
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (isMuted) 0.55f else 0.9f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = if (onManage != null) 0.dp else 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Discord-style left active pill bar
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(if (isSelected) 22.dp else 0.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            if (isGeo && geoState != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (geoState) {
                                RelayConnState.CONNECTED -> Color(0xFF4CAF50)
                                RelayConnState.CONNECTING -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.error
                            },
                        ),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isPinned) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Pinned channel",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        if (isMuted) {
            Icon(
                imageVector = Icons.Rounded.NotificationsOff,
                contentDescription = "Muted",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (countBadge > 0 && !isSelected) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = if (countBadge > 99) "99+" else countBadge.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        if (onManage != null) {
            IconButton(onClick = onManage) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Manage channel $label",
                    tint = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DrawerPeerRow(
    peer: PeerDevice,
    isSelected: Boolean,
    isVerified: Boolean,
    messageCount: Int,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        else Color.Transparent,
        label = "drawerPeerBg",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag("drawer_peer_${peer.fingerprint.take(8)}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.size(30.dp)) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = peer.alias.take(1).uppercase().ifBlank { "?" },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4CAF50)),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = peer.alias,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isVerified) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Verified peer",
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        if (peer.meshPublicKey.isNotBlank()) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "E2E encrypted",
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(13.dp),
            )
        }
        if (messageCount > 0 && !isSelected) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(
                    text = messageCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}
