package de.robnice.homeshoplist

import de.robnice.homeshoplist.model.WatchListSelection
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchListSelectionTest {
    private val known = listOf("todo.a", "todo.b")

    private fun decide(watchEntity: String, watchAt: Long, phoneAt: Long = 100, lists: List<String> = known) =
        WatchListSelection.of("todo.a", phoneAt, lists, watchEntity, watchAt)

    @Test
    fun `the newer choice wins`() {
        assertEquals(WatchListSelection.APPLY, decide("todo.b", watchAt = 200))
        assertEquals(WatchListSelection.OUTDATED, decide("todo.b", watchAt = 50))
    }

    @Test
    fun `choice of the watch wins if the list was never switched on the phone`() {
        assertEquals(WatchListSelection.APPLY, decide("todo.b", watchAt = 1, phoneAt = 0))
    }

    @Test
    fun `a choice that was already applied changes nothing when it arrives again`() {
        assertEquals(WatchListSelection.SAME, decide("todo.a", watchAt = 100))
        assertEquals(WatchListSelection.OUTDATED, decide("todo.b", watchAt = 100))
    }

    @Test
    fun `a deleted list is never selected`() {
        assertEquals(WatchListSelection.UNKNOWN, decide("todo.gone", watchAt = 200))
        assertEquals(WatchListSelection.APPLY, decide("todo.b", watchAt = 200, lists = emptyList()))
    }
}
