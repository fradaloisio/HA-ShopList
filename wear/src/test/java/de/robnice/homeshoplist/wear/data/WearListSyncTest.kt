package de.robnice.homeshoplist.wear.data

import android.content.SharedPreferences
import de.robnice.homeshoplist.wear.WearSettingsStore.WearSettings
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class WearListSyncTest {
    private val prefs = FakePreferences()
    private val server = FakeServer()

    private fun sync(entity: String = "todo.a") = WearListSync(prefs, WearSettings(URL, "token", entity))

    private fun client(entity: String = "todo.a") = HaWearClient(URL, "token", entity, server.http)

    private fun WearListSync.run(entity: String = "todo.a", fetch: Boolean = true) =
        runBlocking { sync(client(entity), fetch) }

    /** Loads the list once, so it is stored on the watch. */
    private fun loaded(entity: String = "todo.a"): WearListSync = sync(entity).also { it.run(entity) }

    @Test
    fun `ticking without connection stays and is sent later`() {
        val sync = loaded()
        server.offline = true
        sync.toggle(sync.cachedItems()!!.single(), complete = true)

        val offline = sync.run()
        assertFalse(offline.online)
        assertTrue(offline.items.single().complete)

        // Also after a restart of the app
        val restarted = sync()
        assertTrue(restarted.cachedItems()!!.single().complete)
        assertTrue(restarted.hasPendingChanges())

        server.offline = false
        assertTrue(restarted.run().items.single().complete)
        assertFalse(restarted.hasPendingChanges())
        assertTrue("todo.a/bread" in server.completed)
    }

    @Test
    fun `switching the list keeps unsent changes and sends them with the other list`() {
        val first = loaded("todo.a")
        server.offline = true
        first.toggle(first.cachedItems()!!.single(), complete = true)

        val other = sync("todo.b")
        assertNull(other.cachedItems())
        assertTrue(other.hasPendingChanges())
        assertTrue(sync("todo.a").cachedItems()!!.single().complete)

        server.offline = false
        other.run("todo.b")
        assertTrue("todo.a/bread" in server.completed)
        assertFalse("todo.b/bread" in server.completed)
        assertFalse(other.hasPendingChanges())
    }

    @Test
    fun `changes of another server are kept but never sent to this one`() {
        val sync = loaded()
        server.offline = true
        sync.toggle(sync.cachedItems()!!.single(), complete = true)
        server.offline = false

        val otherUrl = "http://other"
        val other = WearListSync(prefs, WearSettings(otherUrl, "token", "todo.a"))
        runBlocking { other.sync(HaWearClient(otherUrl, "token", "todo.a", server.http)) }

        assertTrue(server.completed.isEmpty())
        assertFalse(other.hasPendingChanges())
        assertTrue(sync().hasPendingChanges())
    }

    @Test
    fun `list and changes saved by older versions are taken over`() {
        prefs.values["owner"] = "$URL|todo.a"
        prefs.values["items"] = """[{"id":"bread","name":"Bread","complete":true,"area":null}]"""
        prefs.values["pending"] = """[{"type":"toggle","id":"bread","complete":true,"name":null,"area":null}]"""

        // Even if another list is opened first
        sync("todo.b")
        val sync = sync("todo.a")

        assertTrue(sync.cachedItems()!!.single().complete)
        assertTrue(sync.hasPendingChanges())
        assertFalse("owner" in prefs.values)
    }

    @Test
    fun `login page answers never count as sent`() {
        val sync = loaded()
        sync.toggle(sync.cachedItems()!!.single(), complete = true)

        for (code in listOf(200, 400, 404)) {
            server.loginPage = code
            val result = sync.run()
            assertFalse("HTTP $code", result.online)
            assertTrue("HTTP $code", result.items.single().complete)
            assertTrue("HTTP $code", sync.hasPendingChanges())
        }

        server.loginPage = null
        sync.run()
        assertTrue("todo.a/bread" in server.completed)
    }

    @Test
    fun `change is dropped if Home Assistant itself rejects it`() {
        val sync = loaded()
        sync.toggle(sync.cachedItems()!!.single(), complete = true)
        server.rejectUpdates = true

        assertTrue(sync.run().online)
        assertFalse(sync.hasPendingChanges())
    }

    @Test
    fun `an answer without list data does not replace the stored list`() {
        val sync = loaded()
        server.emptyAnswer = true

        val result = sync.run()
        assertFalse(result.online)
        assertEquals(1, result.items.size)
    }

    @Test
    fun `a dropped connection is retried once except when adding`() {
        val sync = loaded()
        server.failures += IOException("connection closed")
        assertTrue(sync.run().online)

        sync.toggle(sync.cachedItems()!!.single(), complete = true)
        server.failures += IOException("connection closed")
        assertTrue(sync.run().online)

        // The item could already have been added
        sync.add("Milk", null)
        server.failures += IOException("connection closed")
        assertFalse(sync.run().online)
        assertTrue(sync.hasPendingChanges())
    }

    @Test
    fun `a timeout is not retried right away`() {
        val sync = loaded()
        val before = server.calls
        server.failures += SocketTimeoutException("timeout")

        assertFalse(sync.run().online)
        assertEquals(before + 1, server.calls)
    }

    private companion object {
        const val URL = "http://ha"
    }
}

/** Home Assistant with one item ("bread") in every list. */
private class FakeServer {
    val completed = mutableSetOf<String>()
    val failures = ArrayDeque<IOException>()
    var offline = false
    var loginPage: Int? = null
    var rejectUpdates = false
    var emptyAnswer = false
    var calls = 0

    val http: OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { answer(it.request()) }).build()

    private fun answer(request: Request): Response {
        calls++
        if (offline) throw IOException("no network")
        failures.removeFirstOrNull()?.let { throw it }
        loginPage?.let { return response(request, it, "<html>Login</html>", "text/html") }

        val path = request.url.encodedPath
        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
        val entity = Regex("\"entity_id\":\"([^\"]+)\"").find(body)?.groupValues?.get(1)
        return when {
            path == "/api/" -> response(request, 200, """{"message":"API running."}""")
            path.endsWith("/get_items") -> {
                val status = if ("$entity/bread" in completed) "completed" else "needs_action"
                val item = """{"uid":"bread","summary":"Bread","status":"$status"}"""
                response(
                    request,
                    200,
                    if (emptyAnswer) "{}" else """{"service_response":{"$entity":{"items":[$item]}}}"""
                )
            }
            path.endsWith("/update_item") && rejectUpdates -> response(request, 400, "400: Bad Request", "text/plain")
            path.endsWith("/update_item") -> {
                if ("\"completed\"" in body) completed += "$entity/bread" else completed -= "$entity/bread"
                response(request, 200, "[]")
            }
            else -> response(request, 200, "[]")
        }
    }

    private fun response(request: Request, code: Int, body: String, type: String = "application/json"): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("test")
            .body(body.toResponseBody(type.toMediaType()))
            .build()
}

/** Just what [WearListSync] needs. */
private class FakePreferences : SharedPreferences {
    val values = mutableMapOf<String, String?>()

    override fun getAll(): MutableMap<String, *> = values.toMutableMap()
    override fun getString(key: String, defValue: String?): String? = values[key] ?: defValue
    override fun contains(key: String): Boolean = key in values
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String, defValue: Int): Int = defValue
    override fun getLong(key: String, defValue: Long): Long = defValue
    override fun getFloat(key: String, defValue: Float): Float = defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = defValue
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val changes = mutableListOf<() -> Unit>()

        override fun putString(key: String, value: String?) = apply { changes += { values[key] = value } }
        override fun remove(key: String) = apply { changes += { values.remove(key) } }
        override fun clear() = apply { changes += { values.clear() } }
        override fun commit(): Boolean {
            changes.forEach { it() }
            return true
        }

        override fun apply() {
            commit()
        }

        override fun putStringSet(key: String, value: MutableSet<String>?) = throw UnsupportedOperationException()
        override fun putInt(key: String, value: Int) = throw UnsupportedOperationException()
        override fun putLong(key: String, value: Long) = throw UnsupportedOperationException()
        override fun putFloat(key: String, value: Float) = throw UnsupportedOperationException()
        override fun putBoolean(key: String, value: Boolean) = throw UnsupportedOperationException()
    }
}
