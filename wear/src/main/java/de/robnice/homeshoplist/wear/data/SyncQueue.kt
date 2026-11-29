package de.robnice.homeshoplist.wear.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Runs one sync at a time. Requests during a run are combined into a single following one, so
 * they do not pile up on a slow network. Only use it from one thread (the main thread).
 */
class SyncQueue(
    private val scope: CoroutineScope,
    private val sync: suspend (fetch: Boolean) -> Unit
) {
    private var running = false

    /** Whether the next run loads the list as well; null if none is waiting. */
    private var waitingFetch: Boolean? = null

    fun request(fetch: Boolean) {
        if (running) {
            waitingFetch = fetch || waitingFetch == true
            return
        }
        running = true
        scope.launch {
            try {
                var next: Boolean? = fetch
                while (next != null) {
                    sync(next)
                    next = waitingFetch
                    waitingFetch = null
                }
            } finally {
                running = false
                waitingFetch = null
            }
        }
    }

    /** For the periodic refresh: there is no need for another one while a sync is running. */
    fun requestIfIdle(fetch: Boolean) {
        if (!running) request(fetch)
    }
}
