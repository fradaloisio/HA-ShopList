package de.robnice.homeshoplist.widget

import androidx.annotation.StringRes
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import de.robnice.homeshoplist.R

/**
 * The colours that can be changed in the widget settings. Those with [perMode] have one value
 * for light and one for dark mode, as they need to fit the background of that mode.
 */
enum class WidgetColor(
    internal val key: String,
    @param:StringRes val label: Int,
    val perMode: Boolean = true
) {
    BACKGROUND("color_background", R.string.widget_background_color),
    TEXT("color_text", R.string.widget_text_color),
    ITEM_BACKGROUND("color_item_background", R.string.widget_item_background_color),
    ITEM_TEXT("color_item_text", R.string.widget_item_text_color),
    CATEGORY("color_category", R.string.widget_category_color, perMode = false);

    companion object {
        /** For the widgets with a list. */
        val LIST: List<WidgetColor> = listOf(TEXT, ITEM_BACKGROUND, ITEM_TEXT, CATEGORY)

        /** For "Quick add" and "List switch". */
        val BAR: List<WidgetColor> = listOf(BACKGROUND, TEXT)
    }
}

/**
 * Look of one placed widget, kept in its Glance state. A colour (ARGB) that is missing in
 * [colors] (by preference name) is the default one of the app for that mode.
 */
data class WidgetStyle(
    val backgroundOpacity: Float = 1f,
    /** Only the cards behind the items, not their text. */
    val itemBackgroundOpacity: Float = 1f,
    val colors: Map<String, Int> = emptyMap()
) {
    /** The chosen colour for light or [dark] mode, or null for the default one. */
    fun color(color: WidgetColor, dark: Boolean): Int? = colors[name(color, dark)]

    fun with(color: WidgetColor, dark: Boolean, argb: Int?): WidgetStyle {
        val name = name(color, dark)
        return copy(colors = if (argb == null) colors - name else colors + (name to argb))
    }

    fun writeTo(preferences: MutablePreferences) {
        preferences[OPACITY] = backgroundOpacity
        preferences[ITEM_OPACITY] = itemBackgroundOpacity
        NAMES.forEach { name ->
            val argb = colors[name]
            if (argb == null) preferences.remove(intPreferencesKey(name))
            else preferences[intPreferencesKey(name)] = argb
        }
    }

    companion object {
        private val OPACITY = floatPreferencesKey("background_opacity")
        private val ITEM_OPACITY = floatPreferencesKey("item_background_opacity")

        private fun name(color: WidgetColor, dark: Boolean): String = when {
            !color.perMode -> color.key
            dark -> "${color.key}_dark"
            else -> "${color.key}_light"
        }

        private val NAMES: Set<String> =
            WidgetColor.entries.flatMap { listOf(name(it, dark = false), name(it, dark = true)) }.toSet()

        fun from(preferences: Preferences?): WidgetStyle = WidgetStyle(
            backgroundOpacity = (preferences?.get(OPACITY) ?: 1f).coerceIn(0f, 1f),
            itemBackgroundOpacity = (preferences?.get(ITEM_OPACITY) ?: 1f).coerceIn(0f, 1f),
            colors = NAMES
                .mapNotNull { name -> preferences?.get(intPreferencesKey(name))?.let { name to it } }
                .toMap()
        )
    }
}
