package de.robnice.homeshoplist.wear.tile

import android.content.Context
import androidx.wear.tiles.TileService
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.robnice.homeshoplist.wear.WearSettingsStore
import de.robnice.homeshoplist.wear.data.HaWearClient
import de.robnice.homeshoplist.wear.data.WearListSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/**
 * Sends changes made offline on the watch and fetches the open item count in the background
 * (e.g. after changes on the phone), then refreshes the tile when the count has changed.
 */
class TileRefreshWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val store = WearSettingsStore(applicationContext)
        val settings = store.getSettings() ?: return Result.success()
        return try {
            val sync = WearListSync(applicationContext, settings)
            val result = syncWithRetry(sync, HaWearClient(settings.url, settings.token, settings.entity))
            if (!result.online) return Result.retry()
            val items = result.items
            if (store.saveOpenCount(items.count { !it.complete }, items.size)) {
                TileService.getUpdater(applicationContext).requestUpdate(ShoppingTileService::class.java)
            }
            // Changes of another list could not be sent
            if (sync.hasPendingChanges()) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            // Stopped by the system, WorkManager starts it again
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    /**
     * If the app is still running in the background, WorkManager starts this work itself as soon
     * as there is a network. But Android only lets the app use it once its own job has started,
     * shortly after that. Giving up right away would end that job too, and the changes would wait
     * for the growing backoff. So keep running and try again.
     */
    private suspend fun syncWithRetry(sync: WearListSync, client: HaWearClient): WearListSync.Result {
        var result = sync.sync(client)
        for (delayMillis in RETRY_DELAYS_MILLIS) {
            if (result.online) break
            delay(delayMillis)
            result = sync.sync(client)
        }
        return result
    }

    companion object {
        /** The first one is longer than Android remembers a failed DNS lookup (2 seconds). */
        private val RETRY_DELAYS_MILLIS = longArrayOf(3_000, 5_000, 10_000, 15_000)

        private const val WORK_NAME = "tile_refresh_periodic"
        private const val SYNC_WORK_NAME = "pending_changes_sync"

        /**
         * Sends changes made offline as soon as the watch has a connection again
         * (via the phone, Wi-Fi or LTE), even if the app is closed by then.
         */
        fun scheduleSync(context: Context) {
            val request = OneTimeWorkRequestBuilder<TileRefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                // By default the waiting time doubles with every failed attempt, up to 5 hours
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                SYNC_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun schedule(context: Context) {
            // 15 minutes is the shortest interval WorkManager allows for periodic work
            val request = PeriodicWorkRequestBuilder<TileRefreshWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
