package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AccentPalette
import com.example.core.model.AppLanguage
import com.example.core.model.DuplicateFileAction
import com.example.core.model.FluxSettings
import com.example.core.model.ReceiveChime
import com.example.core.model.SendMode
import com.example.core.model.ThemePreference
import com.example.core.model.VaultBackupSchedule
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.FluxProtocol
import com.example.core.protocol.LocalSendJsonCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.fluxSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "fluxdrop_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ALIAS = stringPreferencesKey("device_alias")
        val DEVICE_TYPE = stringPreferencesKey("device_type")
        val PORT = intPreferencesKey("server_port")
        val MULTICAST = stringPreferencesKey("multicast_address")
        val USE_HTTPS = booleanPreferencesKey("use_https")
        val QUICK_SAVE = booleanPreferencesKey("quick_save")
        val QUICK_SAVE_FAVS = booleanPreferencesKey("quick_save_favs")
        val REQUIRE_PIN = booleanPreferencesKey("require_pin")
        val RECEIVE_PIN = stringPreferencesKey("receive_pin")
        val DEST_LABEL = stringPreferencesKey("custom_destination_label")
        val DEST_URI = stringPreferencesKey("custom_destination_uri")
        val SAVE_GALLERY = booleanPreferencesKey("save_gallery")
        val AUTO_FINISH = booleanPreferencesKey("auto_finish")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val VERIFY_CHECKSUMS = booleanPreferencesKey("verify_checksums")
        val LINK_AUTO_ACCEPT = booleanPreferencesKey("link_auto_accept")
        val CREATE_CHECKSUMS = booleanPreferencesKey("create_checksums")
        val ANIMATIONS = booleanPreferencesKey("animations_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_feedback")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_feedback")
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture_signals")
        val WEB_PORTAL = booleanPreferencesKey("web_portal_enabled")
        val PARALLEL_STREAMS = intPreferencesKey("parallel_streams")
        val ADVANCED_VISIBLE = booleanPreferencesKey("advanced_settings_visible")
        val THEME = stringPreferencesKey("theme_preference")
        val ACCENT = stringPreferencesKey("accent_palette")
        val SEND_MODE = stringPreferencesKey("send_mode")
        val LANGUAGE = stringPreferencesKey("app_language")
        val RECEIVE_CHIME = stringPreferencesKey("receive_chime")
        val VISIBILITY_TIMER_MIN = intPreferencesKey("visibility_timer_minutes")
        val AUTO_CLEANUP_ZIPS = booleanPreferencesKey("auto_cleanup_temp_zips")
        val SHARED_CLIPBOARD = booleanPreferencesKey("shared_clipboard_sync")
        val BLE_DISCOVERY = booleanPreferencesKey("ble_discovery_enabled")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val VAULT_BACKUP_SCHEDULE = stringPreferencesKey("vault_backup_schedule")
        val VAULT_BACKUP_TARGET_FP = stringPreferencesKey("vault_backup_target_fp")
        val VAULT_BACKUP_TARGET_ALIAS = stringPreferencesKey("vault_backup_target_alias")
        val VAULT_BACKUP_TARGET_URL = stringPreferencesKey("vault_backup_target_url")
        val VAULT_BACKUP_LAST_MS = longPreferencesKey("vault_backup_last_ms")
        val DUPLICATE_GUARD = stringPreferencesKey("duplicate_guard_action")
        val BANDWIDTH_CAP_MBPS = intPreferencesKey("bandwidth_cap_mbps")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_HOURS_START = intPreferencesKey("quiet_hours_start_hour")
        val QUIET_HOURS_END = intPreferencesKey("quiet_hours_end_hour")
        val HISTORY_RETENTION_DAYS = intPreferencesKey("history_retention_days")
        val SHARED_FOLDER_ENABLED = booleanPreferencesKey("shared_folder_enabled")
        val SHARED_FOLDER_URI = stringPreferencesKey("shared_folder_uri")
        val SHARED_FOLDER_LABEL = stringPreferencesKey("shared_folder_label")
        val VAULT_BIOMETRIC = booleanPreferencesKey("vault_biometric_enabled")
        val PEER_CUSTOM_LABELS = stringPreferencesKey("peer_custom_labels_json")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val APP_LOCK_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val APP_LOCK_BIOMETRIC = booleanPreferencesKey("app_lock_biometric")
        val APP_LOCK_TIMEOUT = intPreferencesKey("app_lock_timeout_seconds")
        val SCHEDULED_DROPS = stringPreferencesKey("scheduled_drops_json")
        val PINNED_MESH_IDS = stringPreferencesKey("pinned_mesh_msg_ids_json")
        val AUTO_SORT_MODE = stringPreferencesKey("auto_sort_mode")
        val SAVED_SNIPPETS = stringPreferencesKey("saved_snippets_json")
        val SELF_DESTRUCT_TARGETS = stringPreferencesKey("self_destruct_targets_json")
        val SOUND_THEME = stringPreferencesKey("sound_theme")
        val SPLIT_CHUNK_MB = intPreferencesKey("split_chunk_mb")
        val WATCH_FOLDER_ENABLED = booleanPreferencesKey("watch_folder_enabled")
        val WATCH_FOLDER_URI = stringPreferencesKey("watch_folder_uri")
        val WATCH_FOLDER_LABEL = stringPreferencesKey("watch_folder_label")
        val WATCH_FOLDER_TARGET_FP = stringPreferencesKey("watch_folder_target_fp")
        val WATCH_FOLDER_TARGET_ALIAS = stringPreferencesKey("watch_folder_target_alias")
        val WATCH_FOLDER_TARGET_IP = stringPreferencesKey("watch_folder_target_ip")
        val WATCH_FOLDER_TARGET_PORT = intPreferencesKey("watch_folder_target_port")
        val WATCH_FOLDER_SEEN = stringPreferencesKey("watch_folder_seen_json")
        val WALKIE_AUTO_PLAY = booleanPreferencesKey("walkie_auto_play")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
        val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val GEOHASH_RELAY_URL = stringPreferencesKey("geohash_relay_url")
        val FINGERPRINT = stringPreferencesKey("device_fingerprint")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<FluxSettings> = context.fluxSettingsDataStore.data.map { prefs ->
        val deviceType = runCatching {
            DevicePlatform.valueOf(prefs[Keys.DEVICE_TYPE] ?: DevicePlatform.MOBILE.name)
        }.getOrDefault(DevicePlatform.MOBILE)
        val theme = runCatching {
            ThemePreference.valueOf(prefs[Keys.THEME] ?: ThemePreference.DARK.name)
        }.getOrDefault(ThemePreference.DARK)
        val accent = runCatching {
            AccentPalette.valueOf(prefs[Keys.ACCENT] ?: AccentPalette.AMBER.name)
        }.getOrDefault(AccentPalette.AMBER)
        val sendMode = runCatching {
            SendMode.valueOf(prefs[Keys.SEND_MODE] ?: SendMode.SINGLE.name)
        }.getOrDefault(SendMode.SINGLE)
        val language = runCatching {
            AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.SYSTEM.name)
        }.getOrDefault(AppLanguage.SYSTEM)
        val chime = runCatching {
            ReceiveChime.valueOf(prefs[Keys.RECEIVE_CHIME] ?: ReceiveChime.CRYSTAL.name)
        }.getOrDefault(ReceiveChime.CRYSTAL)
        val backupSchedule = runCatching {
            VaultBackupSchedule.valueOf(prefs[Keys.VAULT_BACKUP_SCHEDULE] ?: VaultBackupSchedule.OFF.name)
        }.getOrDefault(VaultBackupSchedule.OFF)
        val duplicateGuard = runCatching {
            DuplicateFileAction.valueOf(prefs[Keys.DUPLICATE_GUARD] ?: DuplicateFileAction.KEEP_BOTH.name)
        }.getOrDefault(DuplicateFileAction.KEEP_BOTH)

        FluxSettings(
            deviceAlias = prefs[Keys.ALIAS]?.takeIf { it.isNotBlank() } ?: LocalSendJsonCodec.generateFriendlyAlias(),
            deviceType = deviceType,
            port = (prefs[Keys.PORT] ?: FluxProtocol.DEFAULT_PORT).coerceIn(1024, 65535),
            multicastAddress = prefs[Keys.MULTICAST]?.takeIf { it.isNotBlank() } ?: FluxProtocol.MULTICAST_GROUP,
            useHttps = prefs[Keys.USE_HTTPS] ?: false,
            quickSave = prefs[Keys.QUICK_SAVE] ?: false,
            quickSaveFavourites = prefs[Keys.QUICK_SAVE_FAVS] ?: false,
            requirePin = prefs[Keys.REQUIRE_PIN] ?: false,
            receivePin = prefs[Keys.RECEIVE_PIN].orEmpty(),
            destinationLabel = prefs[Keys.DEST_LABEL]?.takeIf { it.isNotBlank() } ?: "(Downloads)",
            customDestinationUri = prefs[Keys.DEST_URI].orEmpty(),
            saveMediaToGallery = prefs[Keys.SAVE_GALLERY] ?: true,
            autoFinish = prefs[Keys.AUTO_FINISH] ?: false,
            saveToHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            verifyChecksums = prefs[Keys.VERIFY_CHECKSUMS] ?: true,
            shareViaLinkAutoAccept = prefs[Keys.LINK_AUTO_ACCEPT] ?: false,
            createChecksums = prefs[Keys.CREATE_CHECKSUMS] ?: false,
            animationsEnabled = prefs[Keys.ANIMATIONS] ?: true,
            soundFeedbackEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            autoCaptureSignals = prefs[Keys.AUTO_CAPTURE] ?: true,
            webPortalEnabled = prefs[Keys.WEB_PORTAL] ?: true,
            parallelStreams = (prefs[Keys.PARALLEL_STREAMS] ?: 3).coerceIn(1, 4),
            advancedSettingsVisible = prefs[Keys.ADVANCED_VISIBLE] ?: true,
            themePreference = theme,
            accentPalette = accent,
            sendMode = sendMode,
            language = language,
            receiveChime = chime,
            visibilityTimerMinutes = (prefs[Keys.VISIBILITY_TIMER_MIN] ?: 0).coerceIn(0, 120),
            autoCleanupTempZips = prefs[Keys.AUTO_CLEANUP_ZIPS] ?: true,
            sharedClipboardSync = prefs[Keys.SHARED_CLIPBOARD] ?: false,
            bleDiscoveryEnabled = prefs[Keys.BLE_DISCOVERY] ?: false,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH].orEmpty(),
            vaultPinSalt = prefs[Keys.VAULT_PIN_SALT].orEmpty(),
            vaultBackupSchedule = backupSchedule,
            vaultBackupTargetFp = prefs[Keys.VAULT_BACKUP_TARGET_FP].orEmpty(),
            vaultBackupTargetAlias = prefs[Keys.VAULT_BACKUP_TARGET_ALIAS].orEmpty(),
            vaultBackupTargetUrl = prefs[Keys.VAULT_BACKUP_TARGET_URL].orEmpty(),
            vaultBackupLastMs = prefs[Keys.VAULT_BACKUP_LAST_MS] ?: 0L,
            duplicateGuardAction = duplicateGuard,
            bandwidthCapMbps = (prefs[Keys.BANDWIDTH_CAP_MBPS] ?: 0).coerceIn(0, 500),
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietHoursStartHour = (prefs[Keys.QUIET_HOURS_START] ?: 22).coerceIn(0, 23),
            quietHoursEndHour = (prefs[Keys.QUIET_HOURS_END] ?: 7).coerceIn(0, 23),
            historyRetentionDays = (prefs[Keys.HISTORY_RETENTION_DAYS] ?: 0).coerceIn(0, 365),
            sharedFolderEnabled = prefs[Keys.SHARED_FOLDER_ENABLED] ?: false,
            sharedFolderUri = prefs[Keys.SHARED_FOLDER_URI].orEmpty(),
            sharedFolderLabel = prefs[Keys.SHARED_FOLDER_LABEL].orEmpty(),
            vaultBiometricEnabled = prefs[Keys.VAULT_BIOMETRIC] ?: false,
            peerCustomLabelsJson = prefs[Keys.PEER_CUSTOM_LABELS]?.takeIf { it.isNotBlank() } ?: "{}",
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            appLockPinHash = prefs[Keys.APP_LOCK_PIN_HASH].orEmpty(),
            appLockPinSalt = prefs[Keys.APP_LOCK_PIN_SALT].orEmpty(),
            appLockBiometricEnabled = prefs[Keys.APP_LOCK_BIOMETRIC] ?: true,
            appLockTimeoutSeconds = (prefs[Keys.APP_LOCK_TIMEOUT] ?: 0).coerceIn(0, 3600),
            scheduledDropsJson = prefs[Keys.SCHEDULED_DROPS]?.takeIf { it.isNotBlank() } ?: "[]",
            pinnedMeshMsgIdsJson = prefs[Keys.PINNED_MESH_IDS]?.takeIf { it.isNotBlank() } ?: "[]",
            autoSortMode = runCatching {
                com.example.core.model.AutoSortMode.valueOf(prefs[Keys.AUTO_SORT_MODE] ?: com.example.core.model.AutoSortMode.OFF.name)
            }.getOrDefault(com.example.core.model.AutoSortMode.OFF),
            savedSnippetsJson = prefs[Keys.SAVED_SNIPPETS]?.takeIf { it.isNotBlank() } ?: "[]",
            selfDestructTargetsJson = prefs[Keys.SELF_DESTRUCT_TARGETS]?.takeIf { it.isNotBlank() } ?: "{}",
            soundTheme = runCatching {
                com.example.core.model.SoundTheme.valueOf(prefs[Keys.SOUND_THEME] ?: com.example.core.model.SoundTheme.CLASSIC.name)
            }.getOrDefault(com.example.core.model.SoundTheme.CLASSIC),
            splitChunkMb = (prefs[Keys.SPLIT_CHUNK_MB] ?: 0).coerceIn(0, 1024),
            watchFolderEnabled = prefs[Keys.WATCH_FOLDER_ENABLED] ?: false,
            watchFolderUri = prefs[Keys.WATCH_FOLDER_URI].orEmpty(),
            watchFolderLabel = prefs[Keys.WATCH_FOLDER_LABEL].orEmpty(),
            watchFolderTargetFp = prefs[Keys.WATCH_FOLDER_TARGET_FP].orEmpty(),
            watchFolderTargetAlias = prefs[Keys.WATCH_FOLDER_TARGET_ALIAS].orEmpty(),
            watchFolderTargetIp = prefs[Keys.WATCH_FOLDER_TARGET_IP].orEmpty(),
            watchFolderTargetPort = (prefs[Keys.WATCH_FOLDER_TARGET_PORT] ?: FluxProtocol.DEFAULT_PORT).coerceIn(1024, 65535),
            watchFolderSeenJson = prefs[Keys.WATCH_FOLDER_SEEN]?.takeIf { it.isNotBlank() } ?: "[]",
            walkieAutoPlay = prefs[Keys.WALKIE_AUTO_PLAY] ?: false,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG]?.takeIf { it.isNotBlank() }
                ?: FluxProtocol.DEFAULT_GITHUB_REPO,
            skippedUpdateVersion = prefs[Keys.SKIPPED_UPDATE_VERSION].orEmpty(),
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            geohashRelayUrl = com.example.core.geo.GeohashRelayManager.sanitizeRelayBaseUrl(prefs[Keys.GEOHASH_RELAY_URL]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun getOrCreateFingerprint(generator: () -> String): String {
        var existing = ""
        context.fluxSettingsDataStore.edit { prefs ->
            val current = prefs[Keys.FINGERPRINT]
            if (current.isNullOrBlank()) {
                val created = generator()
                prefs[Keys.FINGERPRINT] = created
                existing = created
            } else existing = current
        }
        return existing
    }

    suspend fun regenerateFingerprint(generator: () -> String): String {
        val created = generator()
        context.fluxSettingsDataStore.edit { it[Keys.FINGERPRINT] = created }
        return created
    }

    suspend fun updateAlias(alias: String) {
        val clean = alias.trim().take(32)
        if (clean.isNotEmpty()) context.fluxSettingsDataStore.edit { it[Keys.ALIAS] = clean }
    }

    suspend fun updateDeviceType(type: DevicePlatform) { context.fluxSettingsDataStore.edit { it[Keys.DEVICE_TYPE] = type.name } }
    suspend fun updatePort(port: Int) { context.fluxSettingsDataStore.edit { it[Keys.PORT] = port.coerceIn(1024, 65535) } }
    suspend fun updateMulticast(addr: String) {
        val clean = addr.trim().ifBlank { FluxProtocol.MULTICAST_GROUP }
        context.fluxSettingsDataStore.edit { it[Keys.MULTICAST] = clean }
    }
    suspend fun updateUseHttps(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.USE_HTTPS] = v } }
    suspend fun updateQuickSave(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.QUICK_SAVE] = v } }
    suspend fun updateQuickSaveFavourites(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.QUICK_SAVE_FAVS] = v } }
    suspend fun updateRequirePin(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.REQUIRE_PIN] = v } }
    suspend fun updateReceivePin(pin: String) {
        context.fluxSettingsDataStore.edit { it[Keys.RECEIVE_PIN] = pin.filter(Char::isDigit).take(6) }
    }
    suspend fun updateCustomDestination(uri: String, label: String) {
        context.fluxSettingsDataStore.edit {
            it[Keys.DEST_URI] = uri
            it[Keys.DEST_LABEL] = label.ifBlank { "(Downloads)" }
        }
    }
    suspend fun updateSaveGallery(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.SAVE_GALLERY] = v } }
    suspend fun updateAutoFinish(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.AUTO_FINISH] = v } }
    suspend fun updateSaveHistory(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.SAVE_HISTORY] = v } }
    suspend fun updateVerifyChecksums(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.VERIFY_CHECKSUMS] = v } }
    suspend fun updateLinkAutoAccept(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.LINK_AUTO_ACCEPT] = v } }
    suspend fun updateCreateChecksums(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.CREATE_CHECKSUMS] = v } }
    suspend fun updateAnimations(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.ANIMATIONS] = v } }
    suspend fun updateSoundFeedback(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.SOUND_ENABLED] = v } }
    suspend fun updateHapticFeedback(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.HAPTIC_ENABLED] = v } }
    suspend fun updateAutoCapture(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.AUTO_CAPTURE] = v } }
    suspend fun updateWebPortal(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.WEB_PORTAL] = v } }
    suspend fun updateParallelStreams(count: Int) { context.fluxSettingsDataStore.edit { it[Keys.PARALLEL_STREAMS] = count.coerceIn(1, 4) } }
    suspend fun updateAdvancedVisible(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.ADVANCED_VISIBLE] = v } }
    suspend fun updateTheme(t: ThemePreference) { context.fluxSettingsDataStore.edit { it[Keys.THEME] = t.name } }
    suspend fun updateAccent(a: AccentPalette) { context.fluxSettingsDataStore.edit { it[Keys.ACCENT] = a.name } }
    suspend fun updateSendMode(m: SendMode) { context.fluxSettingsDataStore.edit { it[Keys.SEND_MODE] = m.name } }
    suspend fun updateLanguage(lang: AppLanguage) { context.fluxSettingsDataStore.edit { it[Keys.LANGUAGE] = lang.name } }
    suspend fun updateReceiveChime(chime: ReceiveChime) { context.fluxSettingsDataStore.edit { it[Keys.RECEIVE_CHIME] = chime.name } }
    suspend fun updateVisibilityTimer(minutes: Int) { context.fluxSettingsDataStore.edit { it[Keys.VISIBILITY_TIMER_MIN] = minutes.coerceIn(0, 120) } }
    suspend fun updateAutoCleanupZips(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.AUTO_CLEANUP_ZIPS] = v } }
    suspend fun updateSharedClipboard(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.SHARED_CLIPBOARD] = v } }
    suspend fun updateBleDiscovery(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.BLE_DISCOVERY] = v } }
    suspend fun updateVaultPin(hash: String, salt: String) {
        context.fluxSettingsDataStore.edit {
            it[Keys.VAULT_PIN_HASH] = hash
            it[Keys.VAULT_PIN_SALT] = salt
        }
    }
    suspend fun updateVaultBackupSchedule(schedule: VaultBackupSchedule) {
        context.fluxSettingsDataStore.edit { it[Keys.VAULT_BACKUP_SCHEDULE] = schedule.name }
    }
    suspend fun updateVaultBackupTarget(fp: String, alias: String, url: String) {
        context.fluxSettingsDataStore.edit {
            it[Keys.VAULT_BACKUP_TARGET_FP] = fp
            it[Keys.VAULT_BACKUP_TARGET_ALIAS] = alias
            it[Keys.VAULT_BACKUP_TARGET_URL] = url
        }
    }
    suspend fun updateVaultBackupLastMs(timestampMs: Long) {
        context.fluxSettingsDataStore.edit { it[Keys.VAULT_BACKUP_LAST_MS] = timestampMs }
    }
    suspend fun updateDuplicateGuardAction(action: DuplicateFileAction) {
        context.fluxSettingsDataStore.edit { it[Keys.DUPLICATE_GUARD] = action.name }
    }
    suspend fun updateBandwidthCapMbps(mbps: Int) {
        context.fluxSettingsDataStore.edit { it[Keys.BANDWIDTH_CAP_MBPS] = mbps.coerceIn(0, 500) }
    }
    suspend fun updateQuietHours(enabled: Boolean, startHour: Int, endHour: Int) {
        context.fluxSettingsDataStore.edit {
            it[Keys.QUIET_HOURS_ENABLED] = enabled
            it[Keys.QUIET_HOURS_START] = startHour.coerceIn(0, 23)
            it[Keys.QUIET_HOURS_END] = endHour.coerceIn(0, 23)
        }
    }
    suspend fun updateHistoryRetentionDays(days: Int) {
        context.fluxSettingsDataStore.edit { it[Keys.HISTORY_RETENTION_DAYS] = days.coerceIn(0, 365) }
    }
    suspend fun updateSharedFolder(uri: String, label: String, enabled: Boolean) {
        context.fluxSettingsDataStore.edit {
            it[Keys.SHARED_FOLDER_URI] = uri
            it[Keys.SHARED_FOLDER_LABEL] = label
            it[Keys.SHARED_FOLDER_ENABLED] = enabled
        }
    }
    suspend fun setSharedFolderEnabled(enabled: Boolean) {
        context.fluxSettingsDataStore.edit { it[Keys.SHARED_FOLDER_ENABLED] = enabled }
    }
    suspend fun updateVaultBiometricEnabled(enabled: Boolean) {
        context.fluxSettingsDataStore.edit { it[Keys.VAULT_BIOMETRIC] = enabled }
    }
    suspend fun updatePeerCustomLabel(
        peerKey: String,
        nickname: String,
        emoji: String,
        pinned: Boolean,
        autoAcceptOverride: Boolean? = null,
        bypassQuietHours: Boolean = false,
    ) {
        if (peerKey.isBlank()) return
        context.fluxSettingsDataStore.edit { prefs ->
            val root = runCatching { org.json.JSONObject(prefs[Keys.PEER_CUSTOM_LABELS] ?: "{}") }
                .getOrDefault(org.json.JSONObject())
            val cleanNick = nickname.trim().take(28)
            val cleanEmoji = emoji.trim().take(4)
            if (cleanNick.isEmpty() && cleanEmoji.isEmpty() && !pinned && autoAcceptOverride == null && !bypassQuietHours) {
                root.remove(peerKey)
            } else {
                root.put(
                    peerKey,
                    org.json.JSONObject().apply {
                        put("nick", cleanNick)
                        put("emoji", cleanEmoji)
                        put("pinned", pinned)
                        if (autoAcceptOverride != null) put("autoAccept", autoAcceptOverride)
                        put("bypassQuiet", bypassQuietHours)
                    },
                )
            }
            prefs[Keys.PEER_CUSTOM_LABELS] = root.toString()
        }
    }

    fun parsePeerLabels(rawJson: String): Map<String, com.example.core.model.PeerCustomLabel> {
        val map = mutableMapOf<String, com.example.core.model.PeerCustomLabel>()
        runCatching {
            val root = org.json.JSONObject(rawJson.ifBlank { "{}" })
            root.keys().forEach { key ->
                val obj = root.optJSONObject(key) ?: return@forEach
                val autoOverride = if (obj.has("autoAccept")) obj.optBoolean("autoAccept") else null
                map[key] = com.example.core.model.PeerCustomLabel(
                    nickname = obj.optString("nick", ""),
                    emoji = obj.optString("emoji", ""),
                    pinned = obj.optBoolean("pinned", false),
                    autoAcceptOverride = autoOverride,
                    bypassQuietHours = obj.optBoolean("bypassQuiet", false),
                )
            }
        }
        return map
    }

    suspend fun updateAppLockPin(hash: String, salt: String, enabled: Boolean) {
        context.fluxSettingsDataStore.edit {
            it[Keys.APP_LOCK_PIN_HASH] = hash
            it[Keys.APP_LOCK_PIN_SALT] = salt
            it[Keys.APP_LOCK_ENABLED] = enabled
        }
    }

    suspend fun updateAppLockEnabled(enabled: Boolean) {
        context.fluxSettingsDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun updateAppLockBiometric(enabled: Boolean) {
        context.fluxSettingsDataStore.edit { it[Keys.APP_LOCK_BIOMETRIC] = enabled }
    }

    suspend fun updateAppLockTimeout(seconds: Int) {
        context.fluxSettingsDataStore.edit { it[Keys.APP_LOCK_TIMEOUT] = seconds.coerceIn(0, 3600) }
    }

    suspend fun saveScheduledDrops(drops: List<com.example.core.model.ScheduledDrop>) {
        val arr = org.json.JSONArray()
        drops.takeLast(20).forEach { drop ->
            val itemsArr = org.json.JSONArray()
            drop.items.forEach { item ->
                itemsArr.put(org.json.JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("mime", item.mimeType)
                    put("size", item.sizeBytes)
                    put("kind", item.kind.name)
                    item.uriString?.let { put("uri", it) }
                    item.textPayload?.let { put("text", it) }
                })
            }
            arr.put(org.json.JSONObject().apply {
                put("id", drop.id)
                put("fp", drop.peerFingerprint)
                put("alias", drop.peerAlias)
                put("ip", drop.peerIp)
                put("port", drop.peerPort)
                put("triggerAt", drop.triggerAtMs)
                put("whenOnline", drop.sendWhenOnline)
                put("createdAt", drop.createdAtMs)
                put("items", itemsArr)
            })
        }
        context.fluxSettingsDataStore.edit { it[Keys.SCHEDULED_DROPS] = arr.toString() }
    }

    fun parseScheduledDrops(rawJson: String): List<com.example.core.model.ScheduledDrop> {
        val list = mutableListOf<com.example.core.model.ScheduledDrop>()
        runCatching {
            val arr = org.json.JSONArray(rawJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemsArr = obj.optJSONArray("items") ?: continue
                val items = mutableListOf<com.example.core.model.QueuedItem>()
                for (j in 0 until itemsArr.length()) {
                    val io = itemsArr.optJSONObject(j) ?: continue
                    val kind = runCatching {
                        com.example.core.model.QueuedItemKind.valueOf(io.optString("kind", "FILE"))
                    }.getOrDefault(com.example.core.model.QueuedItemKind.FILE)
                    items += com.example.core.model.QueuedItem(
                        id = io.optString("id"),
                        name = io.optString("name", "file"),
                        mimeType = io.optString("mime", "application/octet-stream"),
                        sizeBytes = io.optLong("size", 0L),
                        kind = kind,
                        uriString = io.optString("uri").takeIf { it.isNotBlank() },
                        textPayload = io.optString("text").takeIf { it.isNotBlank() },
                    )
                }
                if (items.isNotEmpty()) {
                    list += com.example.core.model.ScheduledDrop(
                        id = obj.optString("id"),
                        peerFingerprint = obj.optString("fp"),
                        peerAlias = obj.optString("alias", "Device"),
                        peerIp = obj.optString("ip"),
                        peerPort = obj.optInt("port", FluxProtocol.DEFAULT_PORT),
                        items = items,
                        triggerAtMs = obj.optLong("triggerAt", 0L),
                        sendWhenOnline = obj.optBoolean("whenOnline", false),
                        createdAtMs = obj.optLong("createdAt", 0L),
                    )
                }
            }
        }
        return list
    }

    suspend fun savePinnedMeshMsgIds(ids: Set<String>) {
        val arr = org.json.JSONArray(ids.take(50).toList())
        context.fluxSettingsDataStore.edit { it[Keys.PINNED_MESH_IDS] = arr.toString() }
    }

    fun parsePinnedMeshMsgIds(rawJson: String): Set<String> {
        val out = linkedSetOf<String>()
        runCatching {
            val arr = org.json.JSONArray(rawJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        }
        return out
    }

    suspend fun updateAutoSortMode(mode: com.example.core.model.AutoSortMode) {
        context.fluxSettingsDataStore.edit { it[Keys.AUTO_SORT_MODE] = mode.name }
    }

    suspend fun saveQuickSnippets(snippets: List<com.example.core.model.QuickSnippet>) {
        val arr = org.json.JSONArray()
        snippets.take(30).forEach { s ->
            arr.put(org.json.JSONObject().apply {
                put("id", s.id)
                put("title", s.title.trim().take(40))
                put("body", s.body.take(1000))
            })
        }
        context.fluxSettingsDataStore.edit { it[Keys.SAVED_SNIPPETS] = arr.toString() }
    }

    fun parseQuickSnippets(rawJson: String): List<com.example.core.model.QuickSnippet> {
        val list = mutableListOf<com.example.core.model.QuickSnippet>()
        runCatching {
            val arr = org.json.JSONArray(rawJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val body = obj.optString("body")
                if (body.isNotBlank()) {
                    list += com.example.core.model.QuickSnippet(
                        id = obj.optString("id"),
                        title = obj.optString("title").ifBlank { body.take(24) },
                        body = body,
                    )
                }
            }
        }
        return list
    }

    suspend fun saveSelfDestructTargets(targets: Map<Long, Long>) {
        val obj = org.json.JSONObject()
        targets.forEach { (id, expiresAt) -> obj.put(id.toString(), expiresAt) }
        context.fluxSettingsDataStore.edit { it[Keys.SELF_DESTRUCT_TARGETS] = obj.toString() }
    }

    fun parseSelfDestructTargets(rawJson: String): Map<Long, Long> {
        val out = mutableMapOf<Long, Long>()
        runCatching {
            val obj = org.json.JSONObject(rawJson.ifBlank { "{}" })
            obj.keys().forEach { key ->
                val id = key.toLongOrNull() ?: return@forEach
                out[id] = obj.optLong(key, 0L)
            }
        }
        return out
    }

    suspend fun updateSoundTheme(theme: com.example.core.model.SoundTheme) {
        context.fluxSettingsDataStore.edit { it[Keys.SOUND_THEME] = theme.name }
    }

    suspend fun updateSplitChunkMb(mb: Int) {
        context.fluxSettingsDataStore.edit { it[Keys.SPLIT_CHUNK_MB] = mb.coerceIn(0, 1024) }
    }

    suspend fun updateWatchFolder(
        uri: String,
        label: String,
        enabled: Boolean,
        targetFp: String,
        targetAlias: String,
        targetIp: String,
        targetPort: Int,
    ) {
        context.fluxSettingsDataStore.edit {
            it[Keys.WATCH_FOLDER_URI] = uri
            it[Keys.WATCH_FOLDER_LABEL] = label
            it[Keys.WATCH_FOLDER_ENABLED] = enabled
            it[Keys.WATCH_FOLDER_TARGET_FP] = targetFp
            it[Keys.WATCH_FOLDER_TARGET_ALIAS] = targetAlias
            it[Keys.WATCH_FOLDER_TARGET_IP] = targetIp
            it[Keys.WATCH_FOLDER_TARGET_PORT] = targetPort.coerceIn(1024, 65535)
        }
    }

    suspend fun setWatchFolderEnabled(enabled: Boolean) {
        context.fluxSettingsDataStore.edit { it[Keys.WATCH_FOLDER_ENABLED] = enabled }
    }

    suspend fun saveWatchFolderSeen(names: Set<String>) {
        val arr = org.json.JSONArray(names.take(500).toList())
        context.fluxSettingsDataStore.edit { it[Keys.WATCH_FOLDER_SEEN] = arr.toString() }
    }

    fun parseWatchFolderSeen(rawJson: String): Set<String> {
        val out = linkedSetOf<String>()
        runCatching {
            val arr = org.json.JSONArray(rawJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let(out::add)
            }
        }
        return out
    }

    suspend fun updateWalkieAutoPlay(enabled: Boolean) {
        context.fluxSettingsDataStore.edit { it[Keys.WALKIE_AUTO_PLAY] = enabled }
    }

    fun exportProfileJson(s: FluxSettings): String = org.json.JSONObject().apply {
        put("format", "kiradrop-profile-v1")
        put("deviceAlias", s.deviceAlias)
        put("themePreference", s.themePreference.name)
        put("accentPalette", s.accentPalette.name)
        put("language", s.language.name)
        put("receiveChime", s.receiveChime.name)
        put("animationsEnabled", s.animationsEnabled)
        put("soundFeedbackEnabled", s.soundFeedbackEnabled)
        put("hapticFeedbackEnabled", s.hapticFeedbackEnabled)
        put("quickSave", s.quickSave)
        put("verifyChecksums", s.verifyChecksums)
        put("autoCleanupTempZips", s.autoCleanupTempZips)
        put("duplicateGuardAction", s.duplicateGuardAction.name)
        put("bandwidthCapMbps", s.bandwidthCapMbps)
        put("quietHoursEnabled", s.quietHoursEnabled)
        put("quietHoursStartHour", s.quietHoursStartHour)
        put("quietHoursEndHour", s.quietHoursEndHour)
        put("historyRetentionDays", s.historyRetentionDays)
        put("sharedClipboardSync", s.sharedClipboardSync)
    }.toString(2)

    suspend fun importProfileJson(rawJson: String): Result<String> = runCatching {
        val obj = org.json.JSONObject(rawJson)
        require(obj.optString("format") == "kiradrop-profile-v1") { "Not a valid kiraDrop profile file" }
        context.fluxSettingsDataStore.edit { prefs ->
            obj.optString("deviceAlias").trim().take(32).takeIf { it.isNotEmpty() }?.let { prefs[Keys.ALIAS] = it }
            runCatching { ThemePreference.valueOf(obj.optString("themePreference")) }.getOrNull()?.let { prefs[Keys.THEME] = it.name }
            runCatching { AccentPalette.valueOf(obj.optString("accentPalette")) }.getOrNull()?.let { prefs[Keys.ACCENT] = it.name }
            runCatching { AppLanguage.valueOf(obj.optString("language")) }.getOrNull()?.let { prefs[Keys.LANGUAGE] = it.name }
            runCatching { ReceiveChime.valueOf(obj.optString("receiveChime")) }.getOrNull()?.let { prefs[Keys.RECEIVE_CHIME] = it.name }
            runCatching { DuplicateFileAction.valueOf(obj.optString("duplicateGuardAction")) }.getOrNull()?.let { prefs[Keys.DUPLICATE_GUARD] = it.name }
            if (obj.has("animationsEnabled")) prefs[Keys.ANIMATIONS] = obj.optBoolean("animationsEnabled", true)
            if (obj.has("soundFeedbackEnabled")) prefs[Keys.SOUND_ENABLED] = obj.optBoolean("soundFeedbackEnabled", true)
            if (obj.has("hapticFeedbackEnabled")) prefs[Keys.HAPTIC_ENABLED] = obj.optBoolean("hapticFeedbackEnabled", true)
            if (obj.has("quickSave")) prefs[Keys.QUICK_SAVE] = obj.optBoolean("quickSave", false)
            if (obj.has("verifyChecksums")) prefs[Keys.VERIFY_CHECKSUMS] = obj.optBoolean("verifyChecksums", true)
            if (obj.has("autoCleanupTempZips")) prefs[Keys.AUTO_CLEANUP_ZIPS] = obj.optBoolean("autoCleanupTempZips", true)
            if (obj.has("bandwidthCapMbps")) prefs[Keys.BANDWIDTH_CAP_MBPS] = obj.optInt("bandwidthCapMbps", 0).coerceIn(0, 500)
            if (obj.has("quietHoursEnabled")) prefs[Keys.QUIET_HOURS_ENABLED] = obj.optBoolean("quietHoursEnabled", false)
            if (obj.has("quietHoursStartHour")) prefs[Keys.QUIET_HOURS_START] = obj.optInt("quietHoursStartHour", 22).coerceIn(0, 23)
            if (obj.has("quietHoursEndHour")) prefs[Keys.QUIET_HOURS_END] = obj.optInt("quietHoursEndHour", 7).coerceIn(0, 23)
            if (obj.has("historyRetentionDays")) prefs[Keys.HISTORY_RETENTION_DAYS] = obj.optInt("historyRetentionDays", 0).coerceIn(0, 365)
            if (obj.has("sharedClipboardSync")) prefs[Keys.SHARED_CLIPBOARD] = obj.optBoolean("sharedClipboardSync", false)
        }
        obj.optString("deviceAlias").ifBlank { "Profile" }
    }

    suspend fun setOnboardingCompleted(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = v } }
    suspend fun updateAutoCheckUpdates(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = v } }
    suspend fun updateAutoUpdateEnabled(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = v } }
    suspend fun updateRepoSlug(slug: String) {
        val clean = slug.trim().ifBlank { FluxProtocol.DEFAULT_GITHUB_REPO }
        context.fluxSettingsDataStore.edit { it[Keys.UPDATE_REPO_SLUG] = clean }
    }
    suspend fun updateSkippedUpdateVersion(version: String) {
        context.fluxSettingsDataStore.edit { it[Keys.SKIPPED_UPDATE_VERSION] = version.trim() }
    }
    suspend fun updateLastUpdateCheckMs(ms: Long) {
        context.fluxSettingsDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = ms }
    }
    suspend fun updateGeohashRelayUrl(url: String) {
        val clean = com.example.core.geo.GeohashRelayManager.sanitizeRelayBaseUrl(url)
        context.fluxSettingsDataStore.edit { it[Keys.GEOHASH_RELAY_URL] = clean }
    }
}
