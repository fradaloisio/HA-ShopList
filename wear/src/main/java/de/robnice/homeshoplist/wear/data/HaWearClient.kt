package de.robnice.homeshoplist.wear.data

import de.robnice.homeshoplist.wear.model.WearShoppingItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit

private val JSON_MEDIA_TYPE = "application/json".toMediaType()

// Matches the phone app's AREA_NAME_SEPARATOR constant
private const val AREA_NAME_SEPARATOR = "\u0000 | "

class HaWearClient(
    private val baseUrl: String,
    private val token: String,
    private val entityId: String,
    private val client: OkHttpClient = buildHttpClient()
) {
    /** Same server, other list. */
    fun forEntity(entityId: String) = HaWearClient(baseUrl, token, entityId, client)

    /** Outcome of a change sent to Home Assistant. */
    enum class WriteResult {
        /** Applied. */
        OK,
        /** Rejected for good (e.g. the item was already removed elsewhere): do not retry. */
        GONE,
        /** Not reachable or temporary error: retry later. */
        FAILED
    }

    suspend fun fetchItems(): List<WearShoppingItem> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("entity_id", entityId)
            .put("status", JSONArray().put("needs_action").put("completed"))
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/services/todo/get_items?return_response")
            .addHeader("Authorization", "Bearer ${token.trim()}")
            .post(body)
            .build()

        // Throw instead of returning an empty list, so a failed load never replaces the cached list
        val answer = sendWithRetry(request)
        if (!answer.isSuccessful) throw IOException("HTTP ${answer.code}")
        parseItems(answer.body)
    }

    suspend fun toggleItem(id: String, complete: Boolean): WriteResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("entity_id", entityId)
            .put("item", id)
            .put("status", if (complete) "completed" else "needs_action")
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)

        execute(
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/services/todo/update_item")
                .addHeader("Authorization", "Bearer ${token.trim()}")
                .post(body)
                .build()
        )
    }

    /** Adds an item; the category is stored like the phone app does (name + separator + key). */
    suspend fun addItem(name: String, areaKey: String?): WriteResult = withContext(Dispatchers.IO) {
        val summary = if (areaKey.isNullOrBlank()) name else name + AREA_NAME_SEPARATOR + areaKey
        val body = JSONObject()
            .put("entity_id", entityId)
            .put("item", summary)
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)

        execute(
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/services/todo/add_item")
                .addHeader("Authorization", "Bearer ${token.trim()}")
                .post(body)
                .build(),
            // If only the answer got lost, a second request would add the item twice
            retry = false
        )
    }

    suspend fun removeItem(id: String): WriteResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("entity_id", entityId)
            .put("item", id)
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)

        execute(
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/services/todo/remove_item")
                .addHeader("Authorization", "Bearer ${token.trim()}")
                .post(body)
                .build()
        )
    }

    private class Answer(val code: Int, val body: String) {
        val isSuccessful get() = code in 200..299
    }

    private fun send(request: Request): Answer =
        client.newCall(request).execute().use { Answer(it.code, it.body?.string().orEmpty()) }

    /** Tries once more right away if the connection was dropped (e.g. an old one after waking up). */
    private fun sendWithRetry(request: Request): Answer = try {
        send(request)
    } catch (e: IOException) {
        // Without network or after a timeout a second try would only take longer
        if (e is InterruptedIOException || e is UnknownHostException || e is ConnectException) throw e
        send(request)
    }

    private fun execute(request: Request, retry: Boolean = true): WriteResult = try {
        val answer = if (retry) sendWithRetry(request) else send(request)
        when {
            // Any other page, e.g. the login page of a public Wi-Fi, can answer with 200 as well
            answer.isSuccessful -> if (isJson(answer.body)) WriteResult.OK else WriteResult.FAILED
            // Home Assistant answers 400 if the item no longer exists. Auth problems,
            // timeouts and rate limits are temporary from the queue's point of view. A login
            // page or proxy can send the same codes, then the change must not get lost.
            answer.code in 400..499 && answer.code !in RETRY_CODES ->
                if (isHomeAssistant()) WriteResult.GONE else WriteResult.FAILED
            else -> WriteResult.FAILED
        }
    } catch (e: IOException) {
        WriteResult.FAILED
    }

    private fun isJson(body: String): Boolean {
        val value = runCatching { JSONTokener(body).nextValue() }.getOrNull()
        return value is JSONArray || value is JSONObject
    }

    /** Whether it is really Home Assistant that answers: its API root sends a message as JSON. */
    private fun isHomeAssistant(): Boolean {
        val answer = send(
            Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/")
                .addHeader("Authorization", "Bearer ${token.trim()}")
                .build()
        )
        return answer.isSuccessful && runCatching { JSONObject(answer.body).has("message") }.getOrDefault(false)
    }

    private fun parseItems(json: String): List<WearShoppingItem> {
        // Anything else than a list, even an empty one, is not an answer of Home Assistant
        val items = JSONObject(json)
            .optJSONObject("service_response")
            ?.optJSONObject(entityId)
            ?.optJSONArray("items")
            ?: throw IOException("Unexpected response")

        val result = mutableListOf<WearShoppingItem>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val uid = item.optString("uid").takeIf { it.isNotBlank() } ?: continue
            val summary = item.optString("summary").takeIf { it.isNotBlank() } ?: continue
            if (summary.startsWith(".__ha_shoplist_meta__:")) continue
            val name = stripAreaSuffix(summary)
            val areaKey = parseAreaKey(summary)
            val complete = item.optString("status") == "completed"
            result += WearShoppingItem(id = uid, name = name, complete = complete, areaKey = areaKey)
        }
        return result
    }

    private fun stripAreaSuffix(summary: String): String {
        // Everything from the first NUL on is (a possibly mangled) area suffix, see phone app.
        val beforeNul = summary.substringBefore('\u0000').trim()
        return beforeNul.ifEmpty { summary.replace("\u0000", "").trim() }
    }

    private fun parseAreaKey(summary: String): String? {
        val idx = summary.lastIndexOf(AREA_NAME_SEPARATOR)
        if (idx <= 0) return null
        return summary.substring(idx + AREA_NAME_SEPARATOR.length).trim().takeIf { it.isNotBlank() }
    }
}

private fun buildHttpClient(): OkHttpClient {
    // Debug builds may accept self-signed certificates; release builds never do
    // (see src/debug and src/release).
    return baseHttpClientBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        // Limit for the whole request, also if the server has several addresses
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
}

private val RETRY_CODES = setOf(401, 403, 408, 429)
