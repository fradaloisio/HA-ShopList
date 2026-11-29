package de.robnice.homeshoplist

import de.robnice.homeshoplist.data.websocket.socketEventFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SocketEventFlowTest {

    /** Home Assistant can send the new state and the new items of a list right after each other. */
    @Test
    fun `messages arriving right after each other are all delivered in order`() = runTest {
        val flow = socketEventFlow<String>()
        val received = mutableListOf<String>()
        backgroundScope.launch { flow.collect { received += it } }
        runCurrent()

        // No runCurrent in between: the collector has no chance to take the first one yet
        val accepted = listOf("state", "items", "more").map { flow.tryEmit(it) }
        runCurrent()

        assertEquals(listOf(true, true, true), accepted)
        assertEquals(listOf("state", "items", "more"), received)
    }

    @Test
    fun `a late collector still gets the last message`() = runTest {
        val flow = socketEventFlow<String>()
        flow.tryEmit("first")
        flow.tryEmit("last")

        val received = mutableListOf<String>()
        backgroundScope.launch { flow.collect { received += it } }
        runCurrent()

        assertEquals(listOf("last"), received)
    }
}
