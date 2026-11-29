package de.robnice.homeshoplist.data

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/** Play services are only needed for the watch; everything else works without them. */
object WearAvailability {

    /**
     * Check this before every use of the watch API. If Play services are missing or disabled, the
     * Google library otherwise shows a notification that the app does not work without them
     * (older versions of it even crashed). The check itself never shows anything.
     */
    fun isAvailable(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context.applicationContext) == ConnectionResult.SUCCESS
    }.getOrDefault(false)
}
