package de.robnice.homeshoplist.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import de.robnice.homeshoplist.data.ListConfig
import de.robnice.homeshoplist.data.SettingsDataStore
import de.robnice.homeshoplist.util.Debug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Whether live updates are turned on for a list widget; off by default. */
val LiveUpdatesState = booleanPreferencesKey("live_updates")

/** Starts and stops [LiveWidgetService]: it only runs if live updates are on for a list widget. */
object LiveWidgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** True while the service needs the connection, so nobody else releases it. */
    @Volatile
    var active: Boolean = false

    suspend fun hasLiveWidget(context: Context): Boolean {
        val manager = GlanceAppWidgetManager(context)
        return WidgetUpdater.listWidgets.any { widget ->
            manager.getGlanceIds(widget.javaClass).any { id ->
                getAppWidgetState(context, PreferencesGlanceStateDefinition, id)[LiveUpdatesState] == true
            }
        }
    }

    fun isUsable(config: ListConfig): Boolean =
        !config.offlineMode && config.haUrl.isNotBlank() && config.haToken.isNotBlank() &&
            config.todoEntity.isNotBlank()

    fun syncInBackground(context: Context, reason: String, onDone: () -> Unit = {}) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                sync(appContext, reason)
            } finally {
                onDone()
            }
        }
    }

    private suspend fun sync(context: Context, reason: String) {
        val config = ListConfig.observe(SettingsDataStore(context)).first()
        val wanted = isUsable(config) && hasLiveWidget(context)
        Debug.log("LIVE: sync reason=$reason wanted=$wanted running=${LiveWidgetService.running}")
        val intent = Intent(context, LiveWidgetService::class.java)
        if (!wanted) {
            if (LiveWidgetService.running) context.stopService(intent)
            return
        }
        if (LiveWidgetService.running) return
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: IllegalStateException) {
            // Not allowed from the background right now; it starts when the app is opened
            Debug.log("LIVE: start not allowed reason=$reason ${e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            Debug.log("LIVE: start failed reason=$reason ${e.javaClass.simpleName}")
        }
    }
}

/** Starts the live updates again after a restart of the phone or an update of the app. */
class LiveWidgetStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        WidgetRedrawWorker.enqueue(context)
        val pending = goAsync()
        LiveWidgets.syncInBackground(context, action.substringAfterLast('.')) { pending.finish() }
    }
}
