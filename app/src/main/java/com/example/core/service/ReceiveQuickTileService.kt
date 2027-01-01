package com.example.core.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.core.protocol.FluxProtocol

/**
 * Android Quick Settings tile allowing one-tap toggle of kiraDrop Receive mode
 * right from the notification shade.
 */
class ReceiveQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile(readStoredEnabled())
    }

    override fun onClick() {
        super.onClick()
        val next = !readStoredEnabled()
        saveStoredEnabled(next)
        ReceiveWidgetProvider.syncActiveOnly(this, next)
        ReceiveModeBus.requestToggle(next)
        refreshTile(next)
    }

    private fun refreshTile(active: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "kiraDrop"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) "Receiving · :${FluxProtocol.DEFAULT_PORT}" else "Paused"
        }
        tile.updateTile()
    }

    private fun readStoredEnabled(): Boolean =
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    private fun saveStoredEnabled(enabled: Boolean) {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    companion object {
        const val PREFS = "kiradrop_tile_prefs"
        const val KEY_ENABLED = "receive_enabled"

        fun syncStored(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
            ReceiveModeBus.publishState(enabled)
            runCatching {
                requestListeningState(
                    context,
                    ComponentName(context, ReceiveQuickTileService::class.java),
                )
            }
        }
    }
}
