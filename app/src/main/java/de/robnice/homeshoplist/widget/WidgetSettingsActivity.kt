package de.robnice.homeshoplist.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import de.robnice.homeshoplist.R
import de.robnice.homeshoplist.ui.theme.BrandBlue
import de.robnice.homeshoplist.ui.theme.BrandGreen
import de.robnice.homeshoplist.ui.theme.BrandOrange
import de.robnice.homeshoplist.ui.theme.DarkColorScheme
import de.robnice.homeshoplist.ui.theme.HomeAsssistantShoppingListTheme
import de.robnice.homeshoplist.ui.theme.LightColorScheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Settings of one placed widget. The launcher opens them when a widget is added and, if it
 * supports that, later from the menu of the widget.
 */
class WidgetSettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        // Closed without saving: a new widget is not added, an existing one stays as it is
        setResult(RESULT_CANCELED, result)

        val widget = widgetFor(appWidgetId)
        if (widget == null) {
            finish()
            return
        }
        val hasList = widget is ShoppingListInputWidget || widget is ShoppingListOnlyWidget

        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@WidgetSettingsActivity).getGlanceIdBy(appWidgetId)
            val state = getAppWidgetState(this@WidgetSettingsActivity, PreferencesGlanceStateDefinition, glanceId)
            val saved = WidgetStyle.from(state)
            val savedLive = state[LiveUpdatesState] ?: false
            setContent {
                HomeAsssistantShoppingListTheme {
                    WidgetSettingsDialog(
                        initialStyle = saved,
                        initialLive = savedLive,
                        hasList = hasList,
                        onCancel = ::finish,
                        onSave = { style, live ->
                            lifecycleScope.launch {
                                updateAppWidgetState(this@WidgetSettingsActivity, glanceId) {
                                    style.writeTo(it)
                                    if (hasList) it[LiveUpdatesState] = live
                                }
                                widget.update(this@WidgetSettingsActivity, glanceId)
                                WidgetConnection.connectInBackground(applicationContext)
                                LiveWidgets.syncInBackground(applicationContext, "widget settings")
                                setResult(RESULT_OK, result)
                                finish()
                            }
                        }
                    )
                }
            }
        }
    }

    /** The widget with this id, or null if it does not exist or belongs to another app. */
    private fun widgetFor(appWidgetId: Int): GlanceAppWidget? {
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider
        if (provider?.packageName != packageName) return null
        return when (provider.className) {
            ShoppingListInputWidgetReceiver::class.java.name -> ShoppingListInputWidget()
            ShoppingListOnlyWidgetReceiver::class.java.name -> ShoppingListOnlyWidget()
            QuickAddWidgetReceiver::class.java.name -> QuickAddWidget()
            ListSwitcherWidgetReceiver::class.java.name -> ListSwitcherWidget()
            else -> null
        }
    }
}

/** Keeps unsaved changes when the screen is rotated. */
private val WidgetStyleSaver = Saver<WidgetStyle, ArrayList<String>>(
    save = { style ->
        ArrayList(
            listOf(style.backgroundOpacity, style.itemBackgroundOpacity).map { it.toString() } +
                style.colors.map { (name, argb) -> "$name=$argb" }
        )
    },
    restore = { saved ->
        WidgetStyle(
            backgroundOpacity = saved[0].toFloat(),
            itemBackgroundOpacity = saved[1].toFloat(),
            colors = saved.drop(2).associate { entry ->
                entry.substringBefore('=') to entry.substringAfter('=').toInt()
            }
        )
    }
)

private fun schemeOf(dark: Boolean): ColorScheme = if (dark) DarkColorScheme else LightColorScheme

/** The chosen colour or the default one, for the mode that is being edited (not the current one). */
private fun WidgetStyle.colorOrDefault(color: WidgetColor, dark: Boolean): Color =
    color(color, dark)?.let { Color(it) } ?: with(schemeOf(dark)) {
        when (color) {
            WidgetColor.BACKGROUND -> background
            WidgetColor.TEXT, WidgetColor.ITEM_TEXT -> onSurface
            WidgetColor.ITEM_BACKGROUND -> surfaceVariant
            WidgetColor.CATEGORY -> tertiary
        }
    }

@Composable
private fun WidgetSettingsDialog(
    initialStyle: WidgetStyle,
    initialLive: Boolean,
    hasList: Boolean,
    onCancel: () -> Unit,
    onSave: (WidgetStyle, Boolean) -> Unit
) {
    var live by rememberSaveable { mutableStateOf(initialLive) }
    var style by rememberSaveable(stateSaver = WidgetStyleSaver) { mutableStateOf(initialStyle) }
    // The mode whose colours are edited and shown in the preview; starts with the current one
    val systemDark = isSystemInDarkTheme()
    var dark by rememberSaveable { mutableStateOf(systemDark) }
    // Only one colour is open at a time
    var openColor by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.widget_settings_title)) },
        text = {
            Column {
                // Stays visible while the settings below scroll
                StylePreview(style, hasList, dark)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(top = 12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (hasList) {
                        LiveSetting(live, onChange = { live = it })
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    }
                    OpacitySetting(
                        label = stringResource(R.string.widget_background_opacity),
                        value = style.backgroundOpacity,
                        onChange = { style = style.copy(backgroundOpacity = it) }
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(false to R.string.widget_mode_light, true to R.string.widget_mode_dark)
                            .forEach { (mode, label) ->
                                FilterChip(
                                    selected = dark == mode,
                                    onClick = { dark = mode },
                                    label = { Text(stringResource(label)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                    }
                    (if (hasList) WidgetColor.LIST else WidgetColor.BAR).forEach { color ->
                        HorizontalDivider()
                        // A new picker for the other mode, so its sliders show that colour
                        key(color, dark && color.perMode) {
                            ColorSetting(
                                label = stringResource(color.label),
                                hint = if (color.perMode) null else stringResource(R.string.widget_color_both_modes),
                                color = style.colorOrDefault(color, dark),
                                isDefault = style.color(color, dark) == null,
                                open = openColor == color.name,
                                onToggle = { openColor = if (openColor == color.name) null else color.name },
                                onChange = { style = style.with(color, dark, it) }
                            )
                        }
                        if (color == WidgetColor.ITEM_BACKGROUND) {
                            OpacitySetting(
                                label = stringResource(R.string.widget_item_background_opacity),
                                hint = stringResource(R.string.widget_color_both_modes),
                                value = style.itemBackgroundOpacity,
                                onChange = { style = style.copy(itemBackgroundOpacity = it) }
                            )
                        }
                    }
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = {
                            style = WidgetStyle()
                            openColor = null
                        },
                        enabled = style != WidgetStyle(),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    ) {
                        Text(stringResource(R.string.widget_reset_defaults))
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(style, live) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
private fun LiveSetting(live: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = live, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingLabel(
            label = stringResource(R.string.widget_live_title),
            hint = stringResource(R.string.widget_live_hint),
            modifier = Modifier.weight(1f)
        )
        Switch(checked = live, onCheckedChange = null)
    }
}

@Composable
private fun OpacitySetting(label: String, value: Float, onChange: (Float) -> Unit, hint: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SettingLabel(label, hint, Modifier.weight(1f))
        Text("${(value * 100).roundToInt()} %")
    }
    Slider(
        value = value,
        // Whole percent, so the shown value is exactly the saved one
        onValueChange = { onChange((it * 100).roundToInt() / 100f) },
        modifier = Modifier.semantics { contentDescription = label }
    )
}

@Composable
private fun SettingLabel(label: String, hint: String?, modifier: Modifier) {
    Column(modifier) {
        Text(label)
        if (hint != null) {
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** One colour: name and current colour; open, it shows the choices. */
@Composable
private fun ColorSetting(
    label: String,
    hint: String?,
    color: Color,
    isDefault: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    onChange: (Int?) -> Unit
) {
    val defaultLabel = stringResource(R.string.widget_color_default)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingLabel(label, hint, Modifier.weight(1f))
        if (isDefault) {
            Text(
                defaultLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Swatch(color, selected = false, modifier = Modifier.size(28.dp))
    }
    if (open) {
        Column(modifier = Modifier.padding(bottom = 8.dp)) {
            ColorPicker(color = color, isDefault = isDefault, onChange = onChange)
            TextButton(onClick = { onChange(null) }, enabled = !isDefault) { Text(defaultLabel) }
        }
    }
}

private val PresetColors = listOf(
    0xFFFFFFFF, 0xFFBDBDBD, 0xFF616161, 0xFF000000, 0xFFE53935, 0xFFFF9E1A,
    0xFFFDD835, 0xFF34C759, 0xFF00897B, 0xFF4EA8F6, 0xFF1F78E0, 0xFF8E5BD6
).map { it.toInt() }

private fun hsvOf(argb: Int): List<Float> =
    FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }.toList()

private fun argbOf(hsv: List<Float>): Int = android.graphics.Color.HSVToColor(hsv.toFloatArray())

@Composable
private fun ColorPicker(color: Color, isDefault: Boolean, onChange: (Int) -> Unit) {
    val argb = color.toArgb()
    // Kept separately: black, white and grey have no hue, so the sliders would jump otherwise
    var hsv by remember { mutableStateOf(hsvOf(argb)) }
    LaunchedEffect(argb) {
        if (argbOf(hsv) != argb) hsv = hsvOf(argb)
    }

    fun change(index: Int, value: Float) {
        hsv = hsv.toMutableList().also { it[index] = value }
        onChange(argbOf(hsv))
    }

    PresetColors.chunked(6).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            row.forEach { preset ->
                Swatch(
                    color = Color(preset),
                    selected = !isDefault && preset == argb,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { onChange(preset) }
                        .semantics { contentDescription = "#%06X".format(preset and 0xFFFFFF) }
                )
            }
        }
    }
    LabeledSlider(stringResource(R.string.widget_color_hue), hsv[0], 360f) { change(0, it) }
    LabeledSlider(stringResource(R.string.widget_color_saturation), hsv[1], 1f) { change(1, it) }
    LabeledSlider(stringResource(R.string.widget_color_brightness), hsv[2], 1f) { change(2, it) }
}

@Composable
private fun LabeledSlider(label: String, value: Float, max: Float, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = 0f..max,
        modifier = Modifier.semantics { contentDescription = label }
    )
}

@Composable
private fun Swatch(color: Color, selected: Boolean, modifier: Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
    )
}

/** The look of the widget in the edited mode, over a colourful stand-in for the wallpaper. */
@Composable
private fun StylePreview(style: WidgetStyle, hasList: Boolean, dark: Boolean) {
    val shape = RoundedCornerShape(if (hasList) 16.dp else 28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(BrandBlue, BrandGreen, BrandOrange)))
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    style.colorOrDefault(WidgetColor.BACKGROUND, dark).copy(alpha = style.backgroundOpacity)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(R.string.app_name),
                color = style.colorOrDefault(WidgetColor.TEXT, dark),
                style = MaterialTheme.typography.titleSmall
            )
            if (hasList) {
                val category = style.colorOrDefault(WidgetColor.CATEGORY, dark)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(Modifier.weight(1f), color = category.copy(alpha = 0.45f))
                    Text(
                        stringResource(R.string.widget_pick_area),
                        color = category,
                        style = MaterialTheme.typography.labelMedium
                    )
                    HorizontalDivider(Modifier.weight(1f), color = category.copy(alpha = 0.45f))
                }
                Text(
                    stringResource(R.string.widget_preview_item),
                    color = style.colorOrDefault(WidgetColor.ITEM_TEXT, dark),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            style.colorOrDefault(WidgetColor.ITEM_BACKGROUND, dark)
                                .copy(alpha = style.itemBackgroundOpacity)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}
