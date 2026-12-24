package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AccentPalette
import com.example.core.model.FluxSettings
import com.example.core.model.SendMode
import com.example.core.model.ThemePreference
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

        FluxSettings(
            deviceAlias = prefs[Keys.ALIAS]?.takeIf { it.isNotBlank() } ?: LocalSendJsonCodec.generateFriendlyAlias(),
            deviceType = deviceType,
            port = (prefs[Keys.PORT] ?: FluxProtocol.DEFAULT_PORT).coerceIn(1024, 65535),
            multicastAddress = prefs[Keys.MULTICAST]?.takeIf { it.isNotBlank() } ?: FluxProtocol.MULTICAST_GROUP,
            useHttps = prefs[Keys.USE_HTTPS] ?: false,
            quickSave = prefs[Keys.QUICK_SAVE] ?: true,
            quickSaveFavourites = prefs[Keys.QUICK_SAVE_FAVS] ?: false,
            requirePin = prefs[Keys.REQUIRE_PIN] ?: false,
            receivePin = prefs[Keys.RECEIVE_PIN].orEmpty(),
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
    suspend fun setOnboardingCompleted(v: Boolean) { context.fluxSettingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = v } }
}
