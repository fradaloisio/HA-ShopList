package de.robnice.homeshoplist

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import de.robnice.homeshoplist.widget.WidgetColor
import de.robnice.homeshoplist.widget.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetStyleTest {
    private val red = 0xFFFF0000.toInt()
    private val white = -1
    private val custom = WidgetStyle(backgroundOpacity = 0.4f, itemBackgroundOpacity = 0.7f)
        .with(WidgetColor.BACKGROUND, dark = false, argb = white)
        .with(WidgetColor.TEXT, dark = false, argb = red)
        .with(WidgetColor.TEXT, dark = true, argb = white)
        .with(WidgetColor.CATEGORY, dark = true, argb = red)

    @Test
    fun `nothing saved means the default look`() {
        assertEquals(WidgetStyle(), WidgetStyle.from(null))
        assertEquals(WidgetStyle(), WidgetStyle.from(mutablePreferencesOf()))
    }

    @Test
    fun `style survives saving`() {
        val preferences = mutablePreferencesOf()
        custom.writeTo(preferences)
        assertEquals(custom, WidgetStyle.from(preferences))
    }

    @Test
    fun `light and dark mode have their own colours except for the category`() {
        assertEquals(red, custom.color(WidgetColor.TEXT, dark = false))
        assertEquals(white, custom.color(WidgetColor.TEXT, dark = true))
        assertEquals(white, custom.color(WidgetColor.BACKGROUND, dark = false))
        assertNull(custom.color(WidgetColor.BACKGROUND, dark = true))
        assertEquals(red, custom.color(WidgetColor.CATEGORY, dark = false))
        assertEquals(red, custom.color(WidgetColor.CATEGORY, dark = true))
    }

    @Test
    fun `a colour can go back to default in one mode only`() {
        val style = custom.with(WidgetColor.TEXT, dark = true, argb = null)
        assertNull(style.color(WidgetColor.TEXT, dark = true))
        assertEquals(red, style.color(WidgetColor.TEXT, dark = false))
    }

    @Test
    fun `reset removes the colours of both modes but keeps other widget state`() {
        val expanded = booleanPreferencesKey("completed_expanded")
        val preferences = mutablePreferencesOf(expanded to true)
        custom.writeTo(preferences)
        WidgetStyle().writeTo(preferences)

        assertEquals(WidgetStyle(), WidgetStyle.from(preferences))
        assertEquals(true, preferences[expanded])
    }
}
