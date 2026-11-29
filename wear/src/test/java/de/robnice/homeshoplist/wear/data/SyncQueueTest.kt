package de.robnice.homeshoplist.wear.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncQueueTest {

    @Test
    fun `requests during a run are combined into one`() = runTest {
        val runs = mutableListOf<Boolean>()
        val first = CompletableDeferred<Unit>()
        val queue = SyncQueue(this) { fetch ->
            runs += fetch
            if (runs.size == 1) first.await()
        }

        queue.request(fetch = false)
        runCurrent()
        queue.request(fetch = false)
        queue.request(fetch = true)
        queue.request(fetch = false)
        first.complete(Unit)
        runCurrent()

        assertEquals(listOf(false, true), runs)
    }

    @Test
    fun `periodic refresh is skipped during a run only`() = runTest {
        var runs = 0
        val first = CompletableDeferred<Unit>()
        val queue = SyncQueue(this) {
            runs++
            if (runs == 1) first.await()
        }

        queue.requestIfIdle(fetch = true)
        runCurrent()
        queue.requestIfIdle(fetch = true)
        first.complete(Unit)
        runCurrent()
        assertEquals(1, runs)

        queue.requestIfIdle(fetch = true)
        runCurrent()
        assertEquals(2, runs)
    }
}
