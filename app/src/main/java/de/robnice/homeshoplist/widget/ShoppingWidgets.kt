package de.robnice.homeshoplist.widget

import android.appwidget.AppWidgetManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import de.robnice.homeshoplist.MainActivity
import de.robnice.homeshoplist.R
import de.robnice.homeshoplist.model.labelRes
import de.robnice.homeshoplist.ui.theme.DarkColorScheme
import de.robnice.homeshoplist.ui.theme.LightColorScheme
import kotlin.math.roundToInt

private val WidgetColors = ColorProviders(light = LightColorScheme, dark = DarkColorScheme)

/** Same as widget_item_completed, for widgets with an own item colour in the other mode. */
private val CompletedItemLight = Color(0xFFD3D8D9)
private val CompletedItemDark = Color(0xFF586161)

private val ItemIdKey = ActionParameters.Key<String>("widget_item_id")

/** The wanted state instead of "toggle", so a quick second tap does not undo the first one. */
private val ItemCompleteKey = ActionParameters.Key<Boolean>("widget_item_complete")

/** Look of this widget, see [WidgetSettingsActivity]. */
@Composable
private fun widgetStyle(): WidgetStyle = WidgetStyle.from(currentState<Preferences>())

/** The chosen colour of each mode; where there is none, the [default] one of the app theme. */
private fun WidgetStyle.provider(
    color: WidgetColor,
    alpha: Float = 1f,
    default: (ColorScheme) -> Color
): androidx.glance.unit.ColorProvider = ColorProvider(
    day = color(color, dark = false)?.let { Color(it).copy(alpha = alpha) } ?: default(LightColorScheme),
    night = color(color, dark = true)?.let { Color(it).copy(alpha = alpha) } ?: default(DarkColorScheme)
)

/**
 * Text, icon or background colour of a plain RemoteViews part. Since Android 12 the launcher switches
 * between both modes itself. It also reuses its views there, so the default has to be set as
 * well or the previous colour would stay. Before, the mode is the one of the last redraw.
 */
private fun RemoteViews.setModeColor(
    context: Context,
    viewId: Int,
    method: String,
    style: WidgetStyle,
    color: WidgetColor,
    default: (ColorScheme) -> Color
) {
    val light = style.color(color, dark = false)
    val dark = style.color(color, dark = true)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setColorInt(
            viewId,
            method,
            light ?: default(LightColorScheme).toArgb(),
            dark ?: default(DarkColorScheme).toArgb()
        )
    } else {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        (if (night) dark else light)?.let { setInt(viewId, method, it) }
    }
}

private fun RemoteViews.setTextColor(context: Context, viewId: Int, style: WidgetStyle, default: (ColorScheme) -> Color) =
    setModeColor(context, viewId, "setTextColor", style, WidgetColor.TEXT, default)

private fun RemoteViews.setIconColor(context: Context, viewId: Int, style: WidgetStyle, default: (ColorScheme) -> Color) =
    setModeColor(context, viewId, "setColorFilter", style, WidgetColor.TEXT, default)

/** Colour and opacity of the background image of a pill; its text and icons stay as they are. */
private fun RemoteViews.setBackgroundStyle(
    context: Context,
    viewId: Int,
    style: WidgetStyle,
    default: (ColorScheme) -> Color
) {
    setModeColor(context, viewId, "setColorFilter", style, WidgetColor.BACKGROUND, default)
    setInt(viewId, "setImageAlpha", (style.backgroundOpacity * 255).roundToInt())
}

/** Whether a widget shows its completed items; kept for each widget, collapsed by default like in the app. */
private val CompletedExpandedState = booleanPreferencesKey("completed_expanded")

private val ExpandCompletedKey = ActionParameters.Key<Boolean>("widget_expand_completed")

/** Expands or collapses the completed items of one widget. */
class ExpandCompletedAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val expand = parameters[ExpandCompletedKey] ?: return
        updateAppWidgetState(context, glanceId) { it[CompletedExpandedState] = expand }
        WidgetUpdater.updateAll(context)
    }
}

/** Loads the list again. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetRefreshWorker.enqueue(context)
    }
}

/** Ticks an item off (or back on) right in the widget. */
class ToggleItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[ItemIdKey] ?: return
        val complete = parameters[ItemCompleteKey] ?: return
        WidgetConnection.setItemComplete(context, id, complete)
        // Redraw right away: the app process may be frozen before the debounced updater fires
        WidgetUpdater.updateAll(context)
        PendingSyncWorker.enqueueIfNeeded(context)
        // Connect last, it must not delay the feedback
        WidgetConnection.connect(context)
        LiveWidgets.syncInBackground(context, "widget tap")
    }
}

/** Shared base: live content from [WidgetDataSource], app colours. */
abstract class ShoppingWidgetBase : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetUpdater.ensureStarted(context)
        val data = WidgetDataSource.observe(context)
        provideContent {
            val state by data.collectAsState(initial = WidgetData.Initial)
            GlanceTheme(colors = WidgetColors) {
                Content(state)
            }
        }
    }

    @Composable
    protected abstract fun Content(data: WidgetData)
}

/** List with header (list switch) and input bar with category choice. */
class ShoppingListInputWidget : ShoppingWidgetBase() {
    @Composable
    override fun Content(data: WidgetData) {
        WidgetSurface {
            ListHeader(data, switchable = true)
            HeaderLine()
            Spacer(GlanceModifier.height(8.dp))
            InputBar(data, showListName = false)
            Spacer(GlanceModifier.height(4.dp))
            ItemList(data)
        }
    }
}

/** Just the list. */
class ShoppingListOnlyWidget : ShoppingWidgetBase() {
    @Composable
    override fun Content(data: WidgetData) {
        WidgetSurface {
            ListHeader(data, switchable = false)
            HeaderLine()
            Spacer(GlanceModifier.height(4.dp))
            ItemList(data)
        }
    }
}

/** Just the input bar with category choice. */
class QuickAddWidget : ShoppingWidgetBase() {
    @Composable
    override fun Content(data: WidgetData) {
        WidgetSurface(padding = 0, centerVertically = true, transparent = true) {
            if (data.status == WidgetData.Status.NOT_CONFIGURED) {
                Message(R.string.widget_not_configured)
            } else {
                InputBar(data, showListName = true, standalone = true)
            }
        }
    }
}

/** Just the list switch: current list and its open items. */
class ListSwitcherWidget : ShoppingWidgetBase() {
    @Composable
    override fun Content(data: WidgetData) {
        val context = LocalContext.current
        val colors = GlanceTheme.colors
        WidgetSurface(padding = 0, centerVertically = true, transparent = true) {
            if (data.status == WidgetData.Status.NOT_CONFIGURED) {
                Message(R.string.widget_not_configured)
                return@WidgetSurface
            }
            // Plain RemoteViews, so the list dialog opens right at the widget (see InputBar)
            val style = widgetStyle()
            val views = RemoteViews(context.packageName, R.layout.widget_list_switcher).apply {
                setBackgroundStyle(context, R.id.widget_list_switcher_background, style) { it.background }
                setTextColor(context, R.id.widget_list_title, style) { it.onSurface }
                setTextColor(context, R.id.widget_list_subtitle, style) { it.onSurfaceVariant }
                setIconColor(context, R.id.widget_list_icon, style) { it.primary }
                setIconColor(context, R.id.widget_list_dropdown, style) { it.onSurfaceVariant }
                setTextViewText(R.id.widget_list_title, data.listTitle.ifBlank { context.getString(R.string.app_name) })
                if (data.status == WidgetData.Status.READY) {
                    setTextViewText(
                        R.id.widget_list_subtitle,
                        context.resources.getQuantityString(R.plurals.widget_open_items, data.openCount, data.openCount)
                    )
                    setViewVisibility(R.id.widget_list_subtitle, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.widget_list_subtitle, View.GONE)
                }
                setContentDescription(R.id.widget_list_switcher, context.getString(R.string.list_switch))
                setOnClickPendingIntent(
                    R.id.widget_list_switcher,
                    dialogPendingIntent(context, WidgetDialogActivity.MODE_LIST)
                )
            }
            AndroidRemoteViews(remoteViews = views, modifier = GlanceModifier.fillMaxWidth().height(52.dp))
        }
    }
}

abstract class ShoppingWidgetReceiverBase : GlanceAppWidgetReceiver() {
    /** Periodic system update or widget just placed: load the current state from Home Assistant. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // First, as the app may be ended at any time while drawing
        WidgetRedrawWorker.enqueue(context)
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetConnection.connectInBackground(context)
        LiveWidgets.syncInBackground(context, "widget update")
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        LiveWidgets.syncInBackground(context, "widget removed")
    }
}

class ShoppingListInputWidgetReceiver : ShoppingWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = ShoppingListInputWidget()
}

class ShoppingListOnlyWidgetReceiver : ShoppingWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = ShoppingListOnlyWidget()
}

class QuickAddWidgetReceiver : ShoppingWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

class ListSwitcherWidgetReceiver : ShoppingWidgetReceiverBase() {
    override val glanceAppWidget: GlanceAppWidget = ListSwitcherWidget()
}

// ---- building blocks ----

private fun dialogAction(mode: String): Action =
    actionStartActivity<WidgetDialogActivity>(
        actionParametersOf(ActionParameters.Key<String>(WidgetDialogActivity.EXTRA_MODE) to mode)
    )

private fun openAppAction(): Action = actionStartActivity<MainActivity>()

@Composable
private fun WidgetSurface(
    padding: Int = 10,
    centerVertically: Boolean = false,
    /** No card around the content: a launcher cell is never lower than one row, so slim widgets draw their own pill. */
    transparent: Boolean = false,
    content: @Composable () -> Unit
) {
    val base = GlanceModifier.fillMaxSize().appWidgetBackground()
    val opacity = widgetStyle().backgroundOpacity
    val background = ColorProvider(
        day = LightColorScheme.background.copy(alpha = opacity),
        night = DarkColorScheme.background.copy(alpha = opacity)
    )
    Column(
        verticalAlignment = if (centerVertically) Alignment.CenterVertically else Alignment.Top,
        modifier = (if (transparent) base else base.background(background).cornerRadius(20.dp))
            .padding(padding.dp)
    ) {
        content()
    }
}

@Composable
private fun Icon(res: Int, size: Int, tint: androidx.glance.unit.ColorProvider, modifier: GlanceModifier = GlanceModifier) {
    Image(
        provider = ImageProvider(res),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size.dp)
    )
}

/** Still version of the line in the app header; RemoteViews because Glance rows only know equal weights. */
@Composable
private fun HeaderLine() {
    val context = LocalContext.current
    Spacer(GlanceModifier.height(2.dp))
    AndroidRemoteViews(
        remoteViews = RemoteViews(context.packageName, R.layout.widget_header_line),
        modifier = GlanceModifier.fillMaxWidth().height(4.dp).padding(horizontal = 4.dp)
    )
}

@Composable
private fun ListHeader(data: WidgetData, switchable: Boolean) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val canSwitch = switchable && data.status != WidgetData.Status.NOT_CONFIGURED
    val style = widgetStyle()
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val title = data.listTitle.ifBlank { context.getString(R.string.app_name) }
        if (canSwitch) {
            // Plain RemoteViews, so the list dialog opens right at the list name (see InputBar)
            val views = RemoteViews(context.packageName, R.layout.widget_list_title).apply {
                setTextColor(context, R.id.widget_list_title, style) { it.onSurface }
                setIconColor(context, R.id.widget_list_icon, style) { it.primary }
                setIconColor(context, R.id.widget_list_dropdown, style) { it.onSurfaceVariant }
                setTextViewText(R.id.widget_list_title, title)
                setContentDescription(R.id.widget_list_title_row, context.getString(R.string.list_switch))
                setOnClickPendingIntent(
                    R.id.widget_list_title_row,
                    dialogPendingIntent(context, WidgetDialogActivity.MODE_LIST)
                )
            }
            AndroidRemoteViews(remoteViews = views, modifier = GlanceModifier.defaultWeight())
        } else {
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .clickable(openAppAction()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(R.drawable.ic_widget_list, size = 18, tint = style.provider(WidgetColor.TEXT) { it.primary })
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = title,
                    maxLines = 1,
                    style = TextStyle(
                        color = style.provider(WidgetColor.TEXT) { it.onSurface },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        // With live updates the list is always up to date; the offline list has nothing to load
        val live = currentState(LiveUpdatesState) ?: false
        if (!live && !data.offlineList && data.status != WidgetData.Status.NOT_CONFIGURED) {
            RefreshButton(
                refreshing = currentState(RefreshingState) ?: false,
                tint = style.provider(WidgetColor.TEXT) { it.onSurfaceVariant }
            )
        }
        // App logo + "open" icon, together one button that opens the app
        Row(
            modifier = GlanceModifier
                .padding(horizontal = 4.dp, vertical = 5.dp)
                .clickable(openAppAction()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(R.drawable.ic_widget_logo, size = 26, tint = colors.primary)
            Spacer(GlanceModifier.width(6.dp))
            Image(
                provider = ImageProvider(R.drawable.ic_widget_open),
                contentDescription = context.getString(R.string.widget_open_app),
                colorFilter = ColorFilter.tint(style.provider(WidgetColor.TEXT) { it.onSurfaceVariant }),
                modifier = GlanceModifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RefreshButton(refreshing: Boolean, tint: androidx.glance.unit.ColorProvider) {
    if (refreshing) {
        Box(modifier = GlanceModifier.size(40.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = GlanceModifier.size(20.dp), color = GlanceTheme.colors.primary)
        }
    } else {
        Box(
            modifier = GlanceModifier.size(40.dp).clickable(actionRunCallback<RefreshAction>()),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_refresh),
                contentDescription = LocalContext.current.getString(R.string.widget_refresh),
                colorFilter = ColorFilter.tint(tint),
                modifier = GlanceModifier.size(22.dp)
            )
        }
    }
}

/**
 * Input bar, same order as in the app: input field, category, add button.
 * Built as plain RemoteViews instead of Glance: Glance only creates immutable click intents,
 * into which the launcher cannot put the bounds of the tapped view. With these mutable ones
 * the dialog learns where the bar is and opens right over it.
 */
@Composable
private fun InputBar(data: WidgetData, showListName: Boolean, standalone: Boolean = false) {
    val context = LocalContext.current
    val hint = context.getString(R.string.new_item).let { base ->
        if (showListName && data.listTitle.isNotBlank()) "$base · ${data.listTitle}" else base
    }
    // Within a list the bar has its own opaque background and keeps its colours
    val style = if (standalone) widgetStyle() else WidgetStyle()
    val views = RemoteViews(context.packageName, R.layout.widget_input_bar).apply {
        setTextViewText(R.id.widget_input_hint, hint)
        setTextViewText(R.id.widget_input_area_emoji, data.selectedArea.emoji)
        setContentDescription(R.id.widget_input_add, context.getString(R.string.add))
        setImageViewResource(
            R.id.widget_input_bar_background,
            if (standalone) R.drawable.widget_input_bar_bg_standalone else R.drawable.widget_input_bar_bg
        )
        setBackgroundStyle(context, R.id.widget_input_bar_background, style) {
            if (standalone) it.background else it.surfaceVariant
        }
        setTextColor(context, R.id.widget_input_hint, style) { it.onSurfaceVariant }
        setIconColor(context, R.id.widget_input_area_dropdown, style) { it.onSurfaceVariant }
        val add = dialogPendingIntent(context, WidgetDialogActivity.MODE_ADD)
        setOnClickPendingIntent(R.id.widget_input_bar, add)
        setOnClickPendingIntent(R.id.widget_input_add, add)
        setOnClickPendingIntent(R.id.widget_input_area, dialogPendingIntent(context, WidgetDialogActivity.MODE_AREA))
    }
    AndroidRemoteViews(
        remoteViews = views,
        modifier = GlanceModifier.fillMaxWidth().height((if (standalone) 52 else 44).dp)
    )
}

/**
 * Mutable on purpose (see [InputBar]); the intent is explicit, so nothing but the fill-in
 * extras of the launcher (the source bounds) can be changed.
 */
private fun dialogPendingIntent(context: Context, mode: String): PendingIntent {
    val intent = Intent(context, WidgetDialogActivity::class.java)
        .setData(Uri.parse("homeshoplist-widget://dialog/$mode"))
        .putExtra(WidgetDialogActivity.EXTRA_MODE, mode)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    return PendingIntent.getActivity(context, mode.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
}

@Composable
private fun ItemList(data: WidgetData) {
    val completedExpanded = currentState(CompletedExpandedState) ?: false
    val hasCompleted = data.rows.any { it is WidgetRow.CompletedHeader }
    val appContext = LocalContext.current
    val glanceId = LocalGlanceId.current
    LaunchedEffect(data.status, hasCompleted, completedExpanded) {
        // Like the app: collapsed again once nothing is completed anymore
        if (data.status == WidgetData.Status.READY && !hasCompleted && completedExpanded) {
            updateAppWidgetState(appContext, glanceId) { it[CompletedExpandedState] = false }
            WidgetUpdater.updateAll(appContext)
        }
    }
    when {
        data.status == WidgetData.Status.NOT_CONFIGURED -> Message(R.string.widget_not_configured)
        data.status == WidgetData.Status.AUTH_FAILED -> Message(R.string.auth_failed_title)
        data.status == WidgetData.Status.LOADING -> Message(R.string.widget_loading)
        data.rows.isEmpty() -> Message(R.string.no_items)
        else -> {
            val rows = if (completedExpanded) data.rows
            else data.rows.filterNot { it is WidgetRow.Item && it.item.complete }
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(rows, itemId = { it.key }) { row ->
                    when (row) {
                        is WidgetRow.Header -> CategoryHeader(row)

                        is WidgetRow.CompletedHeader ->
                            CompletedHeader(row.count, completedExpanded, data.showClearCompleted)

                        is WidgetRow.Item -> ItemRow(row)
                    }
                }
            }
        }
    }
}

/** Category name between two lines, like in the app. */
@Composable
private fun CategoryHeader(row: WidgetRow.Header) {
    val context = LocalContext.current
    val style = widgetStyle()
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Divider(R.color.widget_category_divider, GlanceModifier.defaultWeight())
        Text(
            text = "${row.area.emoji}  ${context.getString(row.area.labelRes())}",
            maxLines = 1,
            style = TextStyle(
                color = style.provider(WidgetColor.CATEGORY) { it.tertiary },
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = GlanceModifier.padding(horizontal = 8.dp)
        )
        Divider(R.color.widget_category_divider, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun Divider(default: Int, modifier: GlanceModifier) {
    val line = modifier.height(1.dp)
    val category = widgetStyle().color(WidgetColor.CATEGORY, dark = false)
    Spacer(
        if (category != null) line.background(Color(category).copy(alpha = 0.45f))
        else line.background(default)
    )
}

/** Like in the app: a line above, the name expands or collapses the completed items. */
@Composable
private fun CompletedHeader(count: Int, expanded: Boolean, showClearCompleted: Boolean) {
    Column(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 10.dp)) {
        Divider(R.color.widget_section_divider, GlanceModifier.fillMaxWidth())
        CompletedHeaderRow(count, expanded, showClearCompleted)
    }
}

@Composable
private fun CompletedHeaderRow(count: Int, expanded: Boolean, showClearCompleted: Boolean) {
    val context = LocalContext.current
    val style = widgetStyle()
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${context.getString(R.string.completed)} ($count) ${if (expanded) "▲" else "▼"}",
            maxLines = 1,
            style = TextStyle(
                color = style.provider(WidgetColor.CATEGORY) { it.tertiary },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = GlanceModifier
                .defaultWeight()
                .padding(vertical = 8.dp)
                .clickable(
                    actionRunCallback<ExpandCompletedAction>(actionParametersOf(ExpandCompletedKey to !expanded))
                )
        )
        if (showClearCompleted) {
            val clearColor = style.provider(WidgetColor.TEXT) { it.primary }
            Row(
                modifier = GlanceModifier
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .clickable(dialogAction(WidgetDialogActivity.MODE_CLEAR_COMPLETED)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(R.drawable.ic_widget_delete, size = 16, tint = clearColor)
                Spacer(GlanceModifier.width(4.dp))
                Text(
                    text = context.getString(R.string.clear_completed),
                    maxLines = 1,
                    style = TextStyle(color = clearColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

@Composable
private fun ItemRow(row: WidgetRow.Item) {
    val colors = GlanceTheme.colors
    val item = row.item
    val style = widgetStyle()
    // Own colours also apply to completed items, these are only paler (and struck through)
    val hasBackground = listOf(false, true).any { style.color(WidgetColor.ITEM_BACKGROUND, dark = it) != null }
    val opacity = style.itemBackgroundOpacity
    val background = style.provider(WidgetColor.ITEM_BACKGROUND, alpha = opacity) { scheme ->
        when {
            !item.complete -> scheme.surfaceVariant
            scheme === DarkColorScheme -> CompletedItemDark
            else -> CompletedItemLight
        }.copy(alpha = opacity)
    }
    val card = if (opacity < 1f) {
        // A tint cannot make a drawable translucent, so this is a plain colour. It has no border,
        // and before Android 12 no rounded corners either
        GlanceModifier.background(background)
    } else {
        // A drawable, as rounded corners of plain colours need Android 12
        GlanceModifier.background(
            ImageProvider(
                if (item.complete && !hasBackground) R.drawable.widget_item_completed_bg
                else R.drawable.widget_item_bg
            ),
            colorFilter = if (hasBackground) ColorFilter.tint(background) else null
        )
    }
    val textAlpha = if (item.complete) 0.65f else 1f
    val checkboxColor = style.provider(WidgetColor.ITEM_TEXT, textAlpha) {
        if (item.complete) it.onSurfaceVariant else it.primary
    }
    val textColor = style.provider(WidgetColor.ITEM_TEXT, textAlpha) {
        if (item.complete) it.onSurfaceVariant else it.onSurface
    }
    // The outer box is the gap between the cards
    Box(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = card
                .fillMaxWidth()
                // Also clips the ripple
                .cornerRadius(12.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .clickable(actionRunCallback<ToggleItemAction>(
                        actionParametersOf(ItemIdKey to item.id, ItemCompleteKey to !item.complete)
                    )),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (item.complete) R.drawable.ic_widget_checkbox_checked else R.drawable.ic_widget_checkbox_blank,
                size = 20,
                tint = checkboxColor
            )
            Spacer(GlanceModifier.width(10.dp))
            Text(
                text = item.name,
                maxLines = 2,
                style = TextStyle(
                    color = textColor,
                    fontSize = 14.sp,
                    textDecoration = if (item.complete) TextDecoration.LineThrough else TextDecoration.None
                )
            )
        }
    }
}

@Composable
private fun Message(textRes: Int) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(openAppAction()),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = context.getString(textRes),
            style = TextStyle(
                color = widgetStyle().provider(WidgetColor.TEXT) { it.onSurfaceVariant },
                fontSize = 13.sp
            )
        )
    }
}
