package de.robnice.homeshoplist

import de.robnice.homeshoplist.util.normalizeHaUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {
    @Test
    fun `normalizes only the scheme and trailing slash`() {
        assertEquals("https://ha.example/Path/", normalizeHaUrl(" Https://ha.example/Path// "))
        assertEquals("http://ha.local:8123/", normalizeHaUrl("HTTP://ha.local:8123"))
        assertEquals("https://ha.local:8123/", normalizeHaUrl("ha.local:8123"))
        assertEquals("", normalizeHaUrl(" "))
    }
}
