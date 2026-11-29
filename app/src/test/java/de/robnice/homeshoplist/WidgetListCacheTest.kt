package de.robnice.homeshoplist

import de.robnice.homeshoplist.data.WidgetListCache
import de.robnice.homeshoplist.model.ShoppingArea
import de.robnice.homeshoplist.model.ShoppingItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetListCacheTest {
    private val bread = ShoppingItem("uid-1", "Bread", complete = false)
    private val milk = ShoppingItem("uid-2", "Milk", true, "2 l", ShoppingArea.DAIRY_EGGS)
    private val unsent = ShoppingItem("local:1", "Eggs", complete = false)

    @Test
    fun `items survive encoding`() {
        val items = listOf(bread, milk)
        assertEquals(items, WidgetListCache.decode(WidgetListCache.encode(items)))
        assertEquals(emptyList<ShoppingItem>(), WidgetListCache.decode(WidgetListCache.encode(emptyList())))
    }

    @Test
    fun `cached items are shown with unsent adds until synced`() {
        assertEquals(listOf(bread, milk), WidgetListCache.visibleItems(false, emptyList(), listOf(bread, milk)))
        assertEquals(listOf(bread, unsent), WidgetListCache.visibleItems(false, listOf(unsent), listOf(bread)))
    }

    @Test
    fun `synced items replace cached ones even when empty`() {
        assertEquals(emptyList<ShoppingItem>(), WidgetListCache.visibleItems(true, emptyList(), listOf(bread)))
    }

    @Test
    fun `nothing known means loading but a cached empty list does not`() {
        assertNull(WidgetListCache.visibleItems(false, emptyList(), null))
        assertEquals(emptyList<ShoppingItem>(), WidgetListCache.visibleItems(false, emptyList(), emptyList()))
    }
}
