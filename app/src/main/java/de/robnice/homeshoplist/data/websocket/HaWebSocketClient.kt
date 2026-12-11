package de.robnice.homeshoplist.data.websocket

import de.robnice.homeshoplist.data.HaRealtimeClient
import de.robnice.homeshoplist.data.HaOkHttpFactory
import de.robnice.homeshoplist.util.Debug
import de.robnice.homeshoplist.util.normalizeHaUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
class HaWebSocketClient(

    private val baseUrl: String,
    private val token: String
) : HaRealtimeClient {

    private fun isStaleSocket(socket: WebSocket): Boolean {
        return socket !== webSocket
    }

    @Volatile
    private var reconnectAllowed = true

    private val client = HaOkHttpFactory.newBuilder().build()

    private var webSocket: WebSocket? = null
    private val messageId = AtomicInteger(1)
    private val pendingRequests = ConcurrentHashMap<Int, CompletableDeferred<JSONObject>>()

    private val _events = socketEventFlow<JSONObject>()

    override val events = _events.asSharedFlow()

    private val _ready = socketEventFlow<Unit>()
    override val ready = _ready.asSharedFlow()

    private var isConnected = false
    private var isAuthenticated = false

    private val _authFailed = socketEventFlow<Unit>()
    override val authFailed = _authFailed.asSharedFlow()

    private val _connectionErrors = socketEventFlow<String>()
    override val connectionErrors = _connectionErrors.asSharedFlow()

    private val _disconnected = socketEventFlow<Unit>()
    override val disconnected = _disconnected.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    @Volatile
    private var manualDisconnect = false

    @Volatile
    private var isConnecting = false
    @Volatile
    private var connectStartedAt = 0L
    private var connectWatchdogJob: Job? = null
    private val reconnectScheduled = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile
    private var lastServerMessageAt = 0L
    @Volatile
    private var backgroundMode = false
    private val failedReconnects = AtomicInteger(0)


    override fun connect() {
        if (!reconnectAllowed) {
            Debug.log("WS connect skipped (not allowed)")
            return
        }

        if (isConnected) {
            Debug.log("WS connect skipped (already connected)")
            return
        }

        if (isConnecting) {
            if (!isConnectAttemptStalled()) {
                Debug.log("WS connect skipped (already connecting)")
                return
            }
            abortStalledConnectAttempt()
        }

        if (webSocket != null) {
            Debug.log("WS connect skipped (socket already exists)")
            return
        }

        manualDisconnect = false
        isConnecting = true
        connectStartedAt = System.currentTimeMillis()

        val cleanedBase = normalizeHaUrl(baseUrl)
        val wsScheme = if (cleanedBase.startsWith("http://")) "ws://" else "wss://"
        val wsUrl = wsScheme + cleanedBase.substringAfter("://") + "api/websocket"

        Debug.log("WS URL: $wsUrl")

        val request = try {
            Request.Builder()
                .url(wsUrl)
                .header("Origin", baseUrl)
                .build()
        } catch (e: IllegalArgumentException) {
            isConnecting = false
            scope.launch { _connectionErrors.emit("Invalid URL: $baseUrl") }
            return
        }

        val socket = client.newWebSocket(request, socketListener)
        webSocket = socket
        startConnectWatchdog(socket)
    }

    /**
     * A connect attempt started while the network changes can hang (e.g. in DNS resolution) without
     * ever calling back. Without this, isConnecting stays true and every later connect is skipped.
     */
    private fun isConnectAttemptStalled(): Boolean =
        isConnecting && System.currentTimeMillis() - connectStartedAt > CONNECT_STALL_MILLIS

    private fun abortStalledConnectAttempt() {
        Debug.log("WS connect attempt stalled -> cancel and retry")
        val stalled = webSocket
        webSocket = null
        isConnecting = false
        isConnected = false
        isAuthenticated = false
        try {
            stalled?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun startConnectWatchdog(socket: WebSocket) {
        connectWatchdogJob?.cancel()
        connectWatchdogJob = scope.launch {
            delay(CONNECT_STALL_MILLIS + 500)
            if (webSocket === socket && isConnecting && !isConnected) {
                abortStalledConnectAttempt()
                _disconnected.tryEmit(Unit)
                _connectionErrors.tryEmit("Connection attempt timed out")
                scheduleReconnect()
            }
        }
    }

    private val socketListener = object : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (isStaleSocket(webSocket)) {
                Debug.log("WS OPEN ignored for stale socket")
                return
            }
            Debug.log("WS OPEN")
            Debug.log("WS HTTP CODE: ${response.code}")
            Debug.log("WS HTTP HEADERS: ${response.headers}")
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            if (isStaleSocket(webSocket)) {
                Debug.log("WS CLOSING ignored for stale socket")
                return
            }
            Debug.log("WS CLOSING $code $reason")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (isStaleSocket(webSocket)) {
                Debug.log("WS CLOSED ignored for stale socket")
                return
            }
            isConnected = false
            isAuthenticated = false
            isConnecting = false
            this@HaWebSocketClient.webSocket = null
            stopHeartbeat()
            failPendingRequests("WebSocket closed")
            Debug.log("WS CLOSED $code $reason")
            _disconnected.tryEmit(Unit)
            scheduleReconnect()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (isStaleSocket(webSocket)) {
                Debug.log("WS MESSAGE ignored for stale socket")
                return
            }
            Debug.log("WS MESSAGE: $text")

            val json = JSONObject(text)

            when (json.getString("type")) {

                "auth_required" -> {
                    Debug.log("WS AUTH REQUIRED")
                    val auth = JSONObject()
                        .put("type", "auth")
                        .put("access_token", token)

                    webSocket.send(auth.toString())
                }

                "auth_ok" -> {
                    Debug.log("WS WebSocket Auth OK")
                    isAuthenticated = true
                    isConnected = true
                    isConnecting = false
                    lastServerMessageAt = System.currentTimeMillis()
                    failedReconnects.set(0)
                    startHeartbeat()
                    _ready.tryEmit(Unit)
                }

                "auth_invalid" -> {
                    Debug.log("WS AUTH INVALID")
                    isAuthenticated = false
                    isConnected = false
                    isConnecting = false
                    stopHeartbeat()
                    failPendingRequests("WebSocket auth invalid")
                    try {
                        webSocket.close(1000, "Auth invalid")
                    } catch (_: Exception) {
                    }
                    this@HaWebSocketClient.webSocket = null
                    _disconnected.tryEmit(Unit)
                    _authFailed.tryEmit(Unit)
                }

                "pong" -> {
                    lastServerMessageAt = System.currentTimeMillis()
                    Debug.log("WS PONG")
                }

                else -> {
                    lastServerMessageAt = System.currentTimeMillis()
                    json.optInt("id")
                        .takeIf { it > 0 }
                        ?.let { id ->
                            pendingRequests.remove(id)?.complete(json)
                        }
                    _events.tryEmit(json)
                }
            }
        }

        override fun onFailure(
            webSocket: WebSocket,
            t: Throwable,
            response: Response?
        ) {
            if (isStaleSocket(webSocket)) {
                Debug.log("WS FAILURE ignored for stale socket")
                return
            }
            isConnected = false
            isAuthenticated = false
            isConnecting = false
            this@HaWebSocketClient.webSocket = null
            stopHeartbeat()
            failPendingRequests(t.message ?: "WebSocket failure")
            Debug.log("WS FAILURE")
            t.printStackTrace()

            _disconnected.tryEmit(Unit)
            _connectionErrors.tryEmit(
                t.message ?: "Connection failed"
            )
            scheduleReconnect()
        }
    }

    fun isConnected(): Boolean = isConnected

    /** False as soon as [disconnect] was called, even if the old socket is still closing. */
    override fun isReady(): Boolean =
        isConnected && isAuthenticated && webSocket != null && !manualDisconnect

    override fun sendWithId(type: String, payload: JSONObject): Int? {
        val id = messageId.getAndIncrement()
        return id.takeIf { sendInternal(id, type, payload) }
    }

    override suspend fun request(type: String, payload: JSONObject, timeoutMillis: Long): JSONObject? {
        if (!isReady()) {
            return null
        }

        val id = messageId.getAndIncrement()
        val deferred = CompletableDeferred<JSONObject>()
        pendingRequests[id] = deferred

        val sent = sendInternal(
            id = id,
            type = type,
            payload = payload
        )

        if (!sent) {
            pendingRequests.remove(id)
            return null
        }

        return try {
            withTimeoutOrNull(timeoutMillis) {
                deferred.await()
            }
        } finally {
            pendingRequests.remove(id)
        }
    }

    private fun sendInternal(id: Int, type: String, payload: JSONObject): Boolean {
        val msg = JSONObject()
            .put("id", id)
            .put("type", type)

        payload.keys().forEach { key ->
            msg.put(key, payload.get(key))
        }

        val sent = webSocket?.send(msg.toString()) == true
        if (!sent) {
            Debug.log("WS send failed for type=$type")
            isConnected = false
            isAuthenticated = false
        }

        return sent
    }

    override fun ensureConnected() {
        if (!reconnectAllowed) return
        if (isConnecting && !isConnectAttemptStalled()) return

        if (isReady()) return

        Debug.log("WS ensureConnected(): stale/not-ready socket -> reconnect")

        try {
            webSocket?.cancel()
        } catch (_: Exception) {
        }

        webSocket = null
        isConnected = false
        isAuthenticated = false
        isConnecting = false

        connect()
    }


    override fun setReconnectAllowed(allowed: Boolean) {
        reconnectAllowed = allowed
        Debug.log("WS reconnectAllowed=$allowed")

        if (!allowed) {
            resetReconnect()
            stopHeartbeat()
        } else if (isReady()) {
            // The socket stayed open in the background: check again whether it still works
            startHeartbeat()
        }
    }

    private fun resetReconnect() {
        reconnectJob?.cancel()
        reconnectScheduled.set(false)
        failedReconnects.set(0)
    }

    override fun setBackgroundMode(background: Boolean) {
        if (backgroundMode == background) return
        backgroundMode = background
        if (!background) {
            // Do not let the user wait for a long delay that started in the background
            val wasWaiting = reconnectScheduled.get()
            resetReconnect()
            if (wasWaiting) scheduleReconnect()
        }
        if (isReady()) {
            // Use the new interval right away
            stopHeartbeat()
            startHeartbeat()
        }
    }

    override fun checkConnection() {
        val socket = webSocket
        if (!isReady() || socket == null) {
            // Try now instead of waiting for a long delay
            if (reconnectAllowed) {
                resetReconnect()
                ensureConnected()
            }
            return
        }
        scope.launch {
            val sentAt = System.currentTimeMillis()
            val sent = send(type = "ping", payload = JSONObject())
            if (sent) delay(CHECK_TIMEOUT_MILLIS)
            val answered = sent && lastServerMessageAt >= sentAt
            if (webSocket !== socket || !reconnectAllowed || answered) return@launch
            markConnectionLost("Connection check failed")
            ensureConnected()
        }
    }

    override fun disconnect() {
        Debug.log("WS disconnect() called")
        manualDisconnect = true
        reconnectJob?.cancel()
        reconnectScheduled.set(false)
        connectWatchdogJob?.cancel()
        stopHeartbeat()
        if (isConnecting && !isConnected) {
            // Still connecting: no close handshake possible, drop the attempt so a later connect starts fresh
            abortStalledConnectAttempt()
        } else {
            webSocket?.close(1000, "Closing")
        }
    }

    private fun startHeartbeat() {
        if (heartbeatJob?.isActive == true) return

        heartbeatJob = scope.launch {
            while (reconnectAllowed && isReady()) {
                delay(if (backgroundMode) BACKGROUND_HEARTBEAT_MILLIS else HEARTBEAT_INTERVAL_MILLIS)
                if (!reconnectAllowed || !isReady()) {
                    return@launch
                }

                val pingSentAt = System.currentTimeMillis()
                val sent = send(
                    type = "ping",
                    payload = JSONObject()
                )
                if (!sent) {
                    markConnectionLost("Heartbeat ping send failed")
                    return@launch
                }

                delay(HEARTBEAT_TIMEOUT_MILLIS)
                if (reconnectAllowed && isReady() && lastServerMessageAt < pingSentAt) {
                    markConnectionLost("Heartbeat ping timed out")
                    return@launch
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun markConnectionLost(reason: String) {
        Debug.log("WS connection lost: $reason")
        isConnected = false
        isAuthenticated = false
        isConnecting = false

        try {
            webSocket?.cancel()
        } catch (_: Exception) {
        }

        webSocket = null
        failPendingRequests("WebSocket connection reset")
        _disconnected.tryEmit(Unit)
        _connectionErrors.tryEmit(reason)
        scheduleReconnect()
    }

    private fun failPendingRequests(reason: String) {
        if (pendingRequests.isEmpty()) {
            return
        }

        val error = CancellationException(reason)
        pendingRequests.values.forEach { deferred ->
            deferred.completeExceptionally(error)
        }
        pendingRequests.clear()
    }

    private fun scheduleReconnect() {
        if (manualDisconnect) return
        if (!reconnectAllowed) {
            Debug.log("WS reconnect skipped (background / not allowed)")
            return
        }
        // Not reconnectJob.isActive: a connect attempt can fail (e.g. without network) while the job
        // that started it is still finishing, and then no further reconnect would ever be scheduled.
        if (!reconnectScheduled.compareAndSet(false, true)) return

        val delayMillis = reconnectDelayMillis(backgroundMode, failedReconnects.getAndIncrement())
        reconnectJob = scope.launch {
            delay(delayMillis)
            reconnectScheduled.set(false)
            if (!manualDisconnect && reconnectAllowed) {
                connect()
            }
        }
    }

    companion object {
        private const val HEARTBEAT_INTERVAL_MILLIS = 10_000L
        private const val HEARTBEAT_TIMEOUT_MILLIS = 5_000L
        private const val BACKGROUND_HEARTBEAT_MILLIS = 60_000L
        private const val CHECK_TIMEOUT_MILLIS = 3_000L
        private const val CONNECT_STALL_MILLIS = 15_000L
    }
}
