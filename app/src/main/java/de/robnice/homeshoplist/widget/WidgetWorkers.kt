package de.robnice.homeshoplist.widget

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.robnice.homeshoplist.data.HaWebSocketRepository
import de.robnice.homeshoplist.util.Debug
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** True while the refresh button of the list widgets is loading the list. */
val RefreshingState = booleanPreferencesKey("refreshing")

/**
 * Starts right away and, unlike normal work, also gets the network in battery saver. Before
 * Android 12 this would need a notification, so it is normal work there.
 */
private fun OneTimeWorkRequest.Builder.expedited() = apply {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
    }
}

/**
 * Makes sure the widgets get drawn. After a restart of the phone, Android often ends the app while
 * Glance is still drawing. Glance starts its work again then, but does not draw anymore, so the
 * widget kept showing the loading circle. This work is also started again, and draws again. It
 * needs no network, as the last known list is stored.
 */
class WidgetRedrawWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val manager = GlanceAppWidgetManager(applicationContext)
        if (WidgetUpdater.widgets.none { manager.getGlanceIds(it.javaClass).isNotEmpty() }) return Result.success()
        Debug.log("LIVE: redraw work attempt=$runAttemptCount")
        WidgetUpdater.ensureStarted(applicationContext)
        WidgetUpdater.updateAll(applicationContext)
        // Glance draws later on its own: if the app is ended before that, this work has to run again
        delay(DRAW_MILLIS)
        Debug.log("LIVE: redraw work done")
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "widget-redraw"
        private const val DRAW_MILLIS = 10_000L

        fun enqueue(context: Context) {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<WidgetRedrawWorker>().expedited().build()
            )
        }
    }
}

/** Loads the list for the refresh button, also if Android blocks the network of the app in the background. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val startedAt = System.currentTimeMillis()
        Debug.log("LIVE: refresh work started attempt=$runAttemptCount")
        var loaded = false
        try {
            setRefreshing(true)
            val repo = WidgetConnection.connect(applicationContext) as? HaWebSocketRepository
            if (repo != null) {
                repo.checkConnection()
                loaded = withTimeoutOrNull(LOAD_TIMEOUT_MILLIS) { repo.loadedAt.first { it >= startedAt } } != null
            }
        } finally {
            withContext(NonCancellable) { setRefreshing(false) }
        }
        Debug.log("LIVE: refresh work done loaded=$loaded after=${System.currentTimeMillis() - startedAt}ms")
        // Time to draw the new list
        delay(DRAW_MILLIS)
        return Result.success()
    }

    private suspend fun setRefreshing(refreshing: Boolean) {
        val manager = GlanceAppWidgetManager(applicationContext)
        WidgetUpdater.listWidgets.forEach { widget ->
            manager.getGlanceIds(widget.javaClass).forEach { id ->
                updateAppWidgetState(applicationContext, id) {
                    if (refreshing) it[RefreshingState] = true else it.remove(RefreshingState)
                }
            }
        }
        WidgetUpdater.updateAll(applicationContext)
    }

    companion object {
        private const val WORK_NAME = "widget-refresh"
        private const val LOAD_TIMEOUT_MILLIS = 15_000L
        private const val DRAW_MILLIS = 2_000L

        /** Without a network, the list is loaded once there is one again. */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .expedited()
                    .build()
            )
        }
    }
}
