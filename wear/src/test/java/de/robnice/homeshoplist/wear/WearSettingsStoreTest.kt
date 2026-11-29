package de.robnice.homeshoplist.wear

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearSettingsStoreTest {

    private fun keeps(
        watchAt: Long = 200,
        phoneAt: Long? = 100,
        phoneEntity: String = "todo.a",
        sameServer: Boolean = true
    ) = WearSettingsStore.keepsWatchList(
        watchEntity = "todo.b",
        watchSelectedAt = watchAt,
        phoneEntity = phoneEntity,
        phoneSelectedAt = phoneAt,
        sameServer = sameServer
    )

    @Test
    fun `list chosen on the watch stays until the phone confirms it`() {
        assertTrue(keeps())
        assertTrue("never switched on the phone", keeps(phoneAt = 0))
        assertFalse("confirmed", keeps(phoneEntity = "todo.b"))
    }

    @Test
    fun `newer choice of the phone wins`() {
        assertFalse(keeps(phoneAt = 300))
        assertFalse(keeps(phoneAt = 200))
    }

    @Test
    fun `phone decides without a waiting choice, with another server or an older phone app`() {
        assertFalse(keeps(watchAt = 0))
        assertFalse(keeps(sameServer = false))
        assertFalse(keeps(phoneAt = null))
    }
}
