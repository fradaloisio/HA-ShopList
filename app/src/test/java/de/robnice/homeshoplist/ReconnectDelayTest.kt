package de.robnice.homeshoplist

import de.robnice.homeshoplist.data.websocket.reconnectDelayMillis
import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectDelayTest {

    @Test
    fun openAppAlwaysRetriesQuickly() {
        assertEquals(listOf(2_000L, 2_000L, 2_000L), listOf(0, 3, 100).map { reconnectDelayMillis(false, it) })
    }

    @Test
    fun widgetsWaitLongerUpToOneMinute() {
        assertEquals(
            listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L),
            listOf(0, 1, 2, 3, 4, 5, 1_000).map { reconnectDelayMillis(true, it) }
        )
    }
}
