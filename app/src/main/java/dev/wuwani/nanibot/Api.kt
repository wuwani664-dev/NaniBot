package dev.wuwani.nanibot

import org.json.JSONObject
import java.net.HttpURLConnection

/** Small HTTP client for the laptop: AutoFarmers' page server and the always-on helper. */
class Api(private val prefs: Prefs) {

    class Result(val code: Int, val body: ByteArray) {
        val ok get() = code in 200..299
        fun json(): JSONObject = try { JSONObject(String(body)) } catch (e: Exception) { JSONObject() }
    }

    private fun open(path: String, helper: Boolean, timeoutMs: Int): HttpURLConnection {
        val port = if (helper) prefs.helperPort else prefs.port
        val c = Tailnet.open("http://${prefs.host}:$port$path")
        Tailnet.timeouts(c, timeoutMs, timeoutMs)
        c.setRequestProperty("X-Key", prefs.key)
        if (prefs.ownerPin.isNotBlank()) c.setRequestProperty("X-Owner-Pin", prefs.ownerPin)
        c.useCaches = false
        return c
    }

    private fun read(c: HttpURLConnection): Result {
        return try {
            val code = c.responseCode
            Tailnet.check(c)
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            Result(code, stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally {
            // keep-alive: don't disconnect, the stream is fully read
        }
    }

    fun get(path: String, helper: Boolean = false, timeoutMs: Int = 5000): Result =
        read(open(path, helper, timeoutMs))

    fun post(path: String, data: JSONObject, helper: Boolean = false, timeoutMs: Int = 8000): Result {
        val c = open(path, helper, timeoutMs)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        val bytes = data.toString().toByteArray()
        c.setFixedLengthStreamingMode(bytes.size)
        c.outputStream.use { it.write(bytes) }
        return read(c)
    }

    /** Same as get/post but never throws: code 0 = couldn't reach the laptop. */
    fun tryGet(path: String, helper: Boolean = false, timeoutMs: Int = 5000): Result =
        try { get(path, helper, timeoutMs) } catch (e: Exception) { Result(0, ByteArray(0)) }

    fun tryPost(path: String, data: JSONObject, helper: Boolean = false, timeoutMs: Int = 8000): Result =
        try { post(path, data, helper, timeoutMs) } catch (e: Exception) { Result(0, ByteArray(0)) }
}

/** Coroutine helpers: run on the IO thread, never throw, give back the reply text. */
suspend fun Api.postMsg(path: String, data: JSONObject, helper: Boolean = false, timeoutMs: Int = 8000): String =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val r = tryPost(path, data, helper, timeoutMs)
        when {
            r.code == 0 -> if (Tailnet.needsLogin) "Sign in to Tailscale again in Settings." else "Couldn't reach the laptop."
            r.code == 403 -> "Wrong key - check Settings."
            else -> r.json().optString("msg", "Error ${r.code}")
        }
    }

suspend fun Api.getJson(path: String, helper: Boolean = false, timeoutMs: Int = 5000): Api.Result =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { tryGet(path, helper, timeoutMs) }

suspend fun Api.cmd(text: String): String = postMsg("/cmd", JSONObject().put("text", text), timeoutMs = 25000)
