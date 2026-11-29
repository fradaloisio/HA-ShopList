package de.robnice.homeshoplist.data

import android.content.Context
import de.robnice.homeshoplist.model.ShoppingArea
import de.robnice.homeshoplist.model.ShoppingItem
import de.robnice.homeshoplist.util.Debug
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * The last known items of each Home Assistant list, only for the home screen widgets.
 *
 * Android often ends the app in the background. The next periodic widget update then starts it
 * again without network access, so there is nothing to show but "Loading…" until the app is
 * opened. The widgets show these items instead, until the repository is synced.
 *
 * On purpose not part of the repository: the app, the watch and "Clear completed" must never
 * take these possibly outdated items for the current list.
 */
object WidgetListCache {
    private const val PREFS = "widget_list_cache"

    /** Changes with every write, so shown widgets notice it. */
    private val revision = MutableStateFlow(0L)

    /** The last known items, or null if this list was never synced. */
    fun observe(context: Context, baseUrl: String, todoEntity: String): Flow<List<ShoppingItem>?> =
        revision.map { read(context, baseUrl, todoEntity) }.distinctUntilChanged()

    fun read(context: Context, baseUrl: String, todoEntity: String): List<ShoppingItem>? =
        prefs(context).getString(key(baseUrl, todoEntity), null)?.let(::decode)

    @Synchronized
    fun save(context: Context, baseUrl: String, todoEntity: String, items: List<ShoppingItem>) {
        prefs(context).edit().putString(key(baseUrl, todoEntity), encode(items)).apply()
        revision.update { it + 1 }
    }

    /** Shows a change made in the widget before the list is synced. */
    @Synchronized
    fun setComplete(context: Context, baseUrl: String, todoEntity: String, itemId: String, complete: Boolean) {
        val items = read(context, baseUrl, todoEntity) ?: return
        save(context, baseUrl, todoEntity, items.map { if (it.id == itemId) it.copy(complete = complete) else it })
    }

    /**
     * What a widget shows: the items of the repository once it is [synced], before that the
     * [cached] ones plus own new items that were not sent yet. Null if nothing is known.
     */
    fun visibleItems(
        synced: Boolean,
        repositoryItems: List<ShoppingItem>,
        cached: List<ShoppingItem>?
    ): List<ShoppingItem>? {
        if (synced) return repositoryItems
        if (cached == null) return repositoryItems.takeIf { it.isNotEmpty() }
        val cachedIds = cached.map { it.id }.toSet()
        return cached + repositoryItems.filter { it.id !in cachedIds }
    }

    internal fun encode(items: List<ShoppingItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("complete", item.complete)
                    .put("description", item.description ?: JSONObject.NULL)
                    .put("area", item.area?.key ?: JSONObject.NULL)
            )
        }
        return array.toString()
    }

    internal fun decode(raw: String): List<ShoppingItem>? = try {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            ShoppingItem(
                id = item.getString("id"),
                name = item.getString("name"),
                complete = item.getBoolean("complete"),
                description = if (item.isNull("description")) null else item.getString("description"),
                area = ShoppingArea.fromKey(if (item.isNull("area")) null else item.getString("area"))
            )
        }
    } catch (e: Exception) {
        Debug.log("WIDGET: cached list unreadable: ${e.message}")
        null
    }

    private fun key(baseUrl: String, todoEntity: String) = "${baseUrl.trim()}|${todoEntity.trim()}"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
