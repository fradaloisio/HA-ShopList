package de.robnice.homeshoplist.data

import android.content.Context
import de.robnice.homeshoplist.model.ShoppingItem
import de.robnice.homeshoplist.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

interface ShoppingNotifier {
    fun showNewItemNotification(item: ShoppingItem)
}

class SystemShoppingNotifier(
    private val context: Context
) : ShoppingNotifier {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun showNewItemNotification(item: ShoppingItem) {
        scope.launch {
            // The widgets can stay connected in the background although notifications are off
            if (HaRuntime.uiVisible || SettingsDataStore(context).notificationsEnabled.first()) {
                NotificationHelper.showNewItemNotification(context, item)
            }
        }
    }
}
