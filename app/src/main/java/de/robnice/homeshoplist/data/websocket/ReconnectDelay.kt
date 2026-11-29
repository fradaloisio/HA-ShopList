package de.robnice.homeshoplist.data.websocket

private const val FIRST_DELAY_MILLIS = 2_000L
private const val MAX_DELAY_MILLIS = 60_000L

/**
 * Always short while the app is open. For the widgets it doubles up to one minute, as Home
 * Assistant may not be reachable for hours, e.g. on the road.
 */
internal fun reconnectDelayMillis(background: Boolean, failedAttempts: Int): Long =
    if (!background) FIRST_DELAY_MILLIS
    else (FIRST_DELAY_MILLIS shl failedAttempts.coerceIn(0, 5)).coerceAtMost(MAX_DELAY_MILLIS)
