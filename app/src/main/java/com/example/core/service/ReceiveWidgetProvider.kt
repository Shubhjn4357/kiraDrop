package com.example.core.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Lightweight zero-dependency home-screen widget to view kiraDrop status,
 * toggle Receive mode in 1 tap, or jump straight to Send.
 */
class ReceiveWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_RECEIVE) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val next = !prefs.getBoolean(KEY_ACTIVE, true)
            prefs.edit().putBoolean(KEY_ACTIVE, next).apply()
            ReceiveQuickTileService.syncStored(context, next)
            ReceiveModeBus.requestToggle(next)
            refreshAll(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_RECEIVE = "com.emptysol.kiradrop.ACTION_WIDGET_TOGGLE_RECEIVE"
        private const val PREFS_NAME = "kiradrop_widget_prefs"
        private const val KEY_ACTIVE = "receive_active"
        private const val KEY_ALIAS = "device_alias"

        fun syncState(context: Context, active: Boolean, alias: String) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_ACTIVE, active).putString(KEY_ALIAS, alias).apply()
            refreshAll(context)
        }

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ReceiveWidgetProvider::class.java))
            ids.forEach { id -> updateWidget(context, mgr, id) }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val active = prefs.getBoolean(KEY_ACTIVE, true)
            val alias = prefs.getString(KEY_ALIAS, "kiraDrop").orEmpty().ifBlank { "kiraDrop" }

            val views = RemoteViews(context.packageName, R.layout.widget_kiradrop)
            views.setTextViewText(R.id.widget_title, alias)
            views.setTextViewText(
                R.id.widget_status,
                if (active) "Receive active · Tap to pause" else "Receive paused · Tap to start",
            )
            views.setTextViewText(
                R.id.widget_toggle_btn,
                if (active) "Pause" else "Start",
            )

            val toggleIntent = Intent(context, ReceiveWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_RECEIVE
            }
            val togglePending = PendingIntent.getBroadcast(
                context,
                101,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePending)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                102,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_send_btn, openPending)

            mgr.updateAppWidget(widgetId, views)
        }
    }
}
