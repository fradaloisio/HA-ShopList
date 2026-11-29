package de.robnice.homeshoplist

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import de.robnice.homeshoplist.data.SettingsDataStore
import de.robnice.homeshoplist.data.WearSettingsPublisher
import de.robnice.homeshoplist.model.ShoppingList
import de.robnice.homeshoplist.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class WearSettingsSyncService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val store = SettingsDataStore(applicationContext)
        when (messageEvent.path) {
            "/request_settings" -> scope.launch {
                WearSettingsPublisher.publish(applicationContext, store)
            }

            // List switched on the watch: same as switching it in the phone's header
            WearSettingsPublisher.SELECT_LIST_PATH -> scope.launch {
                val entity = messageEvent.data.toString(Charsets.UTF_8).trim()
                if (entity.isEmpty()) return@launch
                val list = store.knownLists.first().firstOrNull { it.id == entity }
                    ?: ShoppingList(entity, entity)
                store.selectTodoList(list)
                WearSettingsPublisher.publish(applicationContext, store)
            }
        }
    }

    /** List switched on the watch, possibly a while ago without connection to the phone. */
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        dataEvents
            .filter {
                it.type == DataEvent.TYPE_CHANGED &&
                    it.dataItem.uri.path == WearSettingsPublisher.SELECTED_LIST_PATH
            }
            .map { DataMapItem.fromDataItem(it.dataItem).dataMap }
            .forEach { dataMap ->
                val entity = dataMap.getString("todo_entity")?.takeIf { it.isNotBlank() } ?: return@forEach
                // On a background thread. The service may be destroyed as soon as this returns and the
                // item only arrives once, so wait until the choice is saved
                runBlocking {
                    val store = SettingsDataStore(applicationContext)
                    val switched = store.selectTodoListFromWatch(entity, dataMap.getLong("selected_at", 0L))
                    // Also tells the watch which list counts now
                    WearSettingsPublisher.publish(applicationContext, store)
                    if (switched) WidgetUpdater.updateAll(applicationContext)
                }
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}