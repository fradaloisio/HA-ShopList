package de.robnice.homeshoplist.data.websocket

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Flow for messages and events of the socket. Its callbacks cannot wait and use tryEmit, which
 * silently drops a value if the buffer is full. With only replay = 1 that already happened when
 * Home Assistant sent two messages right after each other, e.g. the new state and the new items
 * of a list: the items got lost and the app kept showing the old ones. So it never gets full.
 */
internal fun <T> socketEventFlow(): MutableSharedFlow<T> =
    MutableSharedFlow(replay = 1, extraBufferCapacity = Channel.UNLIMITED)
