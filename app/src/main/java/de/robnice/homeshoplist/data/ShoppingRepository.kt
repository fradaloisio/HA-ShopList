package de.robnice.homeshoplist.data

import de.robnice.homeshoplist.model.ShoppingArea
import de.robnice.homeshoplist.model.ShoppingItem
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the shopping screen needs from a list source: either Home Assistant
 * ([HaWebSocketRepository]) or the purely local offline list ([LocalShoppingRepository]).
 */
interface ShoppingRepository {
    val items: StateFlow<List<ShoppingItem>>
    val loaded: StateFlow<Boolean>
    /**
     * True once [items] is based on the real list. Unlike [loaded] it stays false while there are
     * only own changes that were not sent yet, and it never goes back to false.
     */
    val synced: StateFlow<Boolean>
    val authFailed: StateFlow<Boolean>
    val connectionErrors: StateFlow<Boolean>
    val isOffline: StateFlow<Boolean>
    val isConnecting: StateFlow<Boolean>
    val newItems: SharedFlow<ShoppingItem>
    val remoteActivity: SharedFlow<Unit>
    val reconnected: StateFlow<Long>

    fun addItem(name: String, area: ShoppingArea?, atTop: Boolean = false)
    fun toggleItem(item: ShoppingItem)
    /**
     * Ticks an item off (or back on) by its id. Also works before the list is synced, when the
     * item itself is not known yet.
     */
    fun setItemComplete(itemId: String, complete: Boolean)
    fun updateItem(item: ShoppingItem, newName: String, area: ShoppingArea?)
    fun moveItem(itemId: String, previousItemId: String?, area: ShoppingArea? = null)
    fun clearCompleted()
    fun ensureConnected()
    fun setReconnectAllowed(allowed: Boolean)

    /** See [HaRealtimeClient.setBackgroundMode]. */
    fun setBackgroundMode(background: Boolean) {}

    /** See [HaRealtimeClient.checkConnection]. */
    fun checkConnection() {}
    fun disconnect()
}
