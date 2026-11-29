package de.robnice.homeshoplist.widget

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.robnice.homeshoplist.data.HaRuntime
import de.robnice.homeshoplist.data.HaWebSocketRepository
import de.robnice.homeshoplist.data.HaWebSocketRepository.PendingState
import de.robnice.homeshoplist.util.Debug
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Sends changes that are still waiting (e.g. made without network) as soon as there is a network,
 * even if Android ended the app in the meantime. Outside of such a job, Android blocks the
 * network of the app in the background, so they would wait until the app is opened.
 */
class PendingSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Nothing to send for the offline list or if the app is not set up (anymore)
        val repo = WidgetConnection.connect(applicationContext) as? HaWebSocketRepository
            ?: return Result.success()

        withTimeoutOrNull(SYNC_TIMEOUT_MILLIS) {
            combine(repo.pendingState, repo.authFailed) { pending, authFailed ->
                pending == PendingState.NONE || authFailed
            }.first { it }
        }
        WidgetUpdater.updateAll(applicationContext)

        val pending = repo.pendingState.value
        // Not every server confirms a change the way it was sent (Mealie drops the category), so
        // waiting for the confirmation only would never end: sent over a live connection is enough
        val sent = pending == PendingState.SENT &&
            repo.synced.value && !repo.isOffline.value && !repo.isConnecting.value
        Debug.log("SYNC WORKER: attempt=$runAttemptCount pending=$pending sent=$sent")
        return when {
            pending == PendingState.NONE || sent -> Result.success()
            repo.authFailed.value -> Result.failure() // retrying cannot help, the app shows the error
            else -> Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "pending-sync"

        /** Shorter than the time after which [WidgetConnection] releases the connection. */
        private const val SYNC_TIMEOUT_MILLIS = 30_000L

        /** Call after changes; does nothing if none are waiting. */
        fun enqueueIfNeeded(context: Context) {
            val repo = HaRuntime.repository as? HaWebSocketRepository ?: return
            if (repo.pendingState.value == PendingState.NONE) return

            val request = OneTimeWorkRequestBuilder<PendingSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.MINUTES)
                .build()
            // Replacing only stops waiting (the repository does the sending) and resets the backoff
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
