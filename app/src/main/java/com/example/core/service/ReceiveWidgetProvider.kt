package com.example.core.service

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.currentState
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Jetpack Glance home-screen widget for kiraDrop.
 * Shows live alias & Receive state with 1-tap Pause/Start toggle and quick Send/Receive launch.
 * Uses Glance ActionCallback instead of an exported custom broadcast action for security.
 */
class KiraDropGlanceWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences(ReceiveWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
        val storedActive = prefs.getBoolean(ReceiveWidgetProvider.KEY_ACTIVE, true)
        val storedAlias = prefs.getString(ReceiveWidgetProvider.KEY_ALIAS, "kiraDrop").orEmpty().ifBlank { "kiraDrop" }

        provideContent {
            val state = currentState<Preferences>()
            val active = state[ACTIVE_KEY] ?: storedActive
            val alias = state[ALIAS_KEY]?.takeIf { it.isNotBlank() } ?: storedAlias
            GlanceTheme {
                WidgetContent(context = context, active = active, alias = alias)
            }
        }
    }

    @Composable
    private fun WidgetContent(context: Context, active: Boolean, alias: String) {
        val receiveIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReceiveWidgetProvider.EXTRA_TARGET_ROUTE, "receive")
        }
        val sendIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReceiveWidgetProvider.EXTRA_TARGET_ROUTE, "send")
        }

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(20.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clickable(actionStartActivity(receiveIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = alias,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = context.getString(
                        if (active) R.string.widget_status_active else R.string.widget_status_paused,
                    ),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.width(8.dp))
            Button(
                text = context.getString(R.string.widget_action_send),
                onClick = actionStartActivity(sendIntent),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = GlanceTheme.colors.secondaryContainer,
                    contentColor = GlanceTheme.colors.onSecondaryContainer,
                ),
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Button(
                text = context.getString(
                    if (active) R.string.widget_action_pause else R.string.widget_action_start,
                ),
                onClick = actionRunCallback<ToggleReceiveAction>(
                    actionParametersOf(NEXT_ACTIVE_PARAM to !active),
                ),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = GlanceTheme.colors.primary,
                    contentColor = GlanceTheme.colors.onPrimary,
                ),
            )
        }
    }

    companion object {
        val ACTIVE_KEY = booleanPreferencesKey("receive_active")
        val ALIAS_KEY = stringPreferencesKey("device_alias")
        val NEXT_ACTIVE_PARAM = ActionParameters.Key<Boolean>("next_active")
    }
}

class ToggleReceiveAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val prefs = context.getSharedPreferences(ReceiveWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getBoolean(ReceiveWidgetProvider.KEY_ACTIVE, true)
        val next = parameters[KiraDropGlanceWidget.NEXT_ACTIVE_PARAM] ?: !current
        prefs.edit().putBoolean(ReceiveWidgetProvider.KEY_ACTIVE, next).apply()
        ReceiveQuickTileService.syncStored(context, next)
        ReceiveModeBus.requestToggle(next)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { state ->
            state.toMutablePreferences().apply {
                this[KiraDropGlanceWidget.ACTIVE_KEY] = next
            }
        }
        KiraDropGlanceWidget().update(context, glanceId)
    }
}

class ReceiveWidgetProvider : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = KiraDropGlanceWidget()

    companion object {
        const val EXTRA_TARGET_ROUTE = "kiradrop_target_route"
        internal const val PREFS_NAME = "kiradrop_widget_prefs"
        internal const val KEY_ACTIVE = "receive_active"
        internal const val KEY_ALIAS = "device_alias"

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun syncState(context: Context, active: Boolean, alias: String) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_ACTIVE, active).putString(KEY_ALIAS, alias).apply()
            pushUpdate(context.applicationContext, active = active, alias = alias)
        }

        fun syncActiveOnly(context: Context, active: Boolean) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_ACTIVE, active).apply()
            pushUpdate(context.applicationContext, active = active, alias = null)
        }

        fun refreshAll(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            pushUpdate(
                context.applicationContext,
                active = prefs.getBoolean(KEY_ACTIVE, true),
                alias = prefs.getString(KEY_ALIAS, "kiraDrop").orEmpty().ifBlank { "kiraDrop" },
            )
        }

        private fun pushUpdate(context: Context, active: Boolean, alias: String?) {
            widgetScope.launch {
                runCatching {
                    val widget = KiraDropGlanceWidget()
                    val ids = GlanceAppWidgetManager(context).getGlanceIds(KiraDropGlanceWidget::class.java)
                    ids.forEach { glanceId ->
                        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { state ->
                            state.toMutablePreferences().apply {
                                this[KiraDropGlanceWidget.ACTIVE_KEY] = active
                                if (alias != null) {
                                    this[KiraDropGlanceWidget.ALIAS_KEY] = alias
                                }
                            }
                        }
                        widget.update(context, glanceId)
                    }
                }
            }
        }
    }
}
