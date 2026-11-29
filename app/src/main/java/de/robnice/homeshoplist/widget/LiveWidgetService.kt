package de.robnice.homeshoplist.widget

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.robnice.homeshoplist.MainActivity
import de.robnice.homeshoplist.R
import de.robnice.homeshoplist.data.HaRuntime
import de.robnice.homeshoplist.data.ListConfig
import de.robnice.homeshoplist.data.SettingsDataStore
import de.robnice.homeshoplist.util.Debug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps the widgets up to date while the phone is unlocked. Android does not tell an app whether
 * its widget is visible, so this is as close as it gets. While the phone is locked the service
 * only waits for the next unlock, and the connection is treated like with the app in the background.
 */
class LiveWidgetService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val unlocked = MutableStateFlow(false)
    private var observing = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Debug.log("LIVE: ${intent.action?.substringAfterLast('.')}")
            updateUnlocked(userPresent = intent.action == Intent.ACTION_USER_PRESENT)
        }
    }

    /** Reconnects as soon as there is a network again, or another one (e.g. mobile instead of Wi-Fi). */
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Debug.log("LIVE: network available active=${LiveWidgets.active}")
            if (LiveWidgets.active) HaRuntime.repository?.checkConnection()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // These actions can only be sent by the system, which also reaches a receiver that is not exported
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
        } catch (e: Exception) {
            // Android may restart the service at a time when it is not allowed to run
            Debug.log("LIVE: startForeground failed ${e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        Debug.log("LIVE: service started restarted=${intent == null}")
        running = true
        WidgetUpdater.ensureStarted(applicationContext)
        updateUnlocked()
        if (!observing) {
            observing = true
            observe()
        }
        return START_STICKY
    }

    private fun updateUnlocked(userPresent: Boolean = false) {
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        val locked = !userPresent && getSystemService(KeyguardManager::class.java).isKeyguardLocked
        unlocked.value = interactive && !locked
    }

    private fun observe() {
        val appContext = applicationContext
        scope.launch {
            combine(unlocked, ListConfig.observe(SettingsDataStore(appContext))) { isUnlocked, config ->
                isUnlocked to config
            }.collectLatest { (isUnlocked, config) ->
                if (!LiveWidgets.isUsable(config) || !LiveWidgets.hasLiveWidget(appContext)) {
                    Debug.log("LIVE: not needed anymore")
                    stopSelf()
                    return@collectLatest
                }
                if (isUnlocked) {
                    Debug.log("LIVE: connect")
                    LiveWidgets.active = true
                    WidgetConnection.connect(appContext)?.checkConnection()
                } else if (LiveWidgets.active) {
                    // Keeps the connection if the phone is only locked for a moment
                    delay(LOCK_GRACE_MILLIS)
                    Debug.log("LIVE: release")
                    LiveWidgets.active = false
                    WidgetConnection.release(appContext)
                }
            }
        }
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.live_widgets_title),
                    NotificationManager.IMPORTANCE_LOW
                ).apply { setShowBadge(false) }
            )
        }
        val openApp = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.live_widgets_title))
            .setContentText(getString(R.string.live_widgets_text))
            .setContentIntent(openApp)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        Debug.log("LIVE: service destroyed")
        running = false
        LiveWidgets.active = false
        unregisterReceiver(screenReceiver)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        scope.cancel()
        WidgetConnection.releaseInBackground(applicationContext)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "live_widgets"
        private const val NOTIFICATION_ID = 7301
        private const val LOCK_GRACE_MILLIS = 30_000L

        @Volatile
        var running: Boolean = false
            private set
    }
}
