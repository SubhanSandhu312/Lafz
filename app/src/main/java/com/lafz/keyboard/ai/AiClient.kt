package com.lafz.keyboard.ai

import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.data.Account
import com.lafz.keyboard.data.AccountException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class AiException(message: String) : Exception(message)

data class AiImage(val mime: String, val base64: String)

/** Outcome of the last call, shown on the "AI engine" screen. */
data class EngineState(val provider: String = "", val millis: Long = 0, val calls: Int = 0, val backupCalls: Int = 0)

/** Sends one HTTP request. A seam so the fallback order can be tested without a network. */
fun interface Transport {
    fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): Pair<Int, String>
}

/**
 * Rotates four Gemini keys over two models, then falls back to OpenRouter.
 * A key that hits its limit rests for a while so later calls skip it straight away.
 */
class AiClient(
    private val keys: List<String> = BuildConfig.GEMINI_KEYS.split(",").filter { it.isNotBlank() },
    private val backupKey: String = BuildConfig.OPENROUTER_API_KEY,
    private val backupModel: String = BuildConfig.OPENROUTER_MODEL,
    private val backupUrl: String = BuildConfig.OPENROUTER_BASE_URL.trimEnd('/'),
    private val transport: Transport = HttpTransport,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Set in builds for sharing. Requests then go through the Lafz server, which holds the keys. */
    private val account: Account? = null,
) {
    private val turn = AtomicInteger(0)
    private val restUntil = LongArray(keys.size)
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state

    val keyCount get() = keys.size
    val shared get() = account != null
    val hasBackup get() = backupKey.isNotBlank()

    /** Losing requests of a race finish here on their own: a blocked socket cannot be interrupted, and nobody should wait for it. */
    private val lanes = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The first model gets a short head start. If it is slow the second one runs beside it and the quicker answer wins.
     * If both are overloaded the first gets one more go, and after that the backup answers.
     * [deep] work such as code starts with a stronger model, which may take longer.
     */
    suspend fun ask(system: String, user: String, json: Boolean = false, image: AiImage? = null, deep: Boolean = false): String {
        account?.let {
            try {
                return viaServer(it, system, user, json, image, deep)
            } catch (e: ServerAway) {
                // Only a build for the maker's own phone has keys to fall back on.
                if (keys.isEmpty()) throw AiException(e.message!!)
            }
        }
        if (keys.isEmpty() && !hasBackup) throw AiException("No API keys found. Add them to local.properties and rebuild.")
        val started = clock()
        if (keys.isNotEmpty()) {
            val body = geminiBody(system, user, json, image, deep)
            val wait = if (deep) 40_000 else if (image == null) 9_000 else 20_000
            val models = if (deep) DEEP else MODELS
            fun lane(model: String) = lanes.async { gemini(model, body, wait) }
            val first = lane(models[0])
            val early = withTimeoutOrNull(if (deep) HEAD_START_MS * 5 else if (image == null) HEAD_START_MS else HEAD_START_MS * 3) { first.await() }
            val answer = early?.takeIf { it.text != null } ?: if (early == null) race(first, lane(models[1])) else if (early.offline) null else lane(models[1]).await().takeIf { it.text != null } ?: lane(models[0]).await()
            answer?.text?.let { text ->
                done(answer.provider, started, backup = false)
                return text
            }
            if (early?.offline == true) throw AiException(OFFLINE)
        }
        return lanes.async { backup(system, user, image, started) }.await()
    }

    private class ServerAway : Exception("Lafz cannot reach its server. Check your internet and try again.")

    private suspend fun viaServer(account: Account, system: String, user: String, json: Boolean, image: AiImage?, deep: Boolean): String {
        if (account.user.value == null) throw AiException(LOG_IN)
        val started = clock()
        val body = JSONObject().put("system", system).put("user", user).put("json", json).put("deep", deep)
        image?.let { body.put("image", JSONObject().put("mime", it.mime).put("data", it.base64)) }
        val reply = try {
            lanes.async { runCatching { account.ai(body, 55_000) } }.await().getOrThrow()
        } catch (e: AccountException) {
            if (e.status == 0) throw ServerAway()
            throw AiException(if (e.status == 401) LOG_IN else e.message!!)
        }
        val engine = reply.optString("engine")
        done(engine, started, backup = "backup" in engine)
        return reply.getString("text")
    }

    private class Reply(val text: String? = null, val provider: String = "", val offline: Boolean = false)

    private suspend fun race(a: Deferred<Reply>, b: Deferred<Reply>): Reply {
        val (winner, other) = select {
            a.onAwait { it to b }
            b.onAwait { it to a }
        }
        return if (winner.text != null) winner else other.await()
    }

    /** One model, trying each key that is not resting. */
    private fun gemini(model: String, request: String, wait: Int): Reply {
        val first = turn.getAndIncrement()
        for (step in keys.indices) {
            val slot = Math.floorMod(first + step, keys.size)
            if (clock() < restUntil[slot]) continue
            val (code, body) = try {
                transport.post(
                    "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                    mapOf("x-goog-api-key" to keys[slot]), request, wait,
                )
            } catch (e: IOException) {
                return Reply(offline = e is UnknownHostException)
            }
            when (code) {
                200 -> return Reply(geminiText(body), "Gemini, key ${slot + 1}")
                429 -> restUntil[slot] = clock() + 60_000
                401, 403 -> restUntil[slot] = clock() + 600_000
                400 -> if ("API key" in body || "API_KEY" in body) restUntil[slot] = clock() + 600_000 else return Reply()
                else -> return Reply() // Model overloaded or gone: another key will not help.
            }
        }
        return Reply()
    }

    private fun backup(system: String, user: String, image: AiImage?, started: Long): String {
        var offline = false
        if (hasBackup) repeat(2) {
            val (code, body) = try {
                transport.post(
                    "$backupUrl/chat/completions",
                    mapOf("Authorization" to "Bearer $backupKey"),
                    openRouterBody(system, user, image), 40_000,
                )
            } catch (e: IOException) {
                offline = e is UnknownHostException
                0 to ""
            }
            if (code == 200) openRouterText(body)?.let {
                done("OpenRouter backup", started, backup = true)
                return it
            }
        }
        throw AiException(
            if (offline) OFFLINE
            else "The AI is busy right now. Please try again in a moment.",
        )
    }

    private fun done(provider: String, started: Long, backup: Boolean) {
        val s = _state.value
        _state.value = EngineState(provider, clock() - started, s.calls + 1, s.backupCalls + if (backup) 1 else 0)
    }

    private fun geminiBody(system: String, user: String, json: Boolean, image: AiImage?, deep: Boolean): String {
        val parts = JSONArray()
        image?.let { parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", it.mime).put("data", it.base64))) }
        parts.put(JSONObject().put("text", user))
        val config = JSONObject().put("temperature", if (deep) 0.2 else 0.7)
        if (json) config.put("responseMimeType", "application/json")
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", config)
            .toString()
    }

    private fun openRouterBody(system: String, user: String, image: AiImage?): String {
        val content: Any = if (image == null) user else JSONArray()
            .put(JSONObject().put("type", "text").put("text", user))
            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:${image.mime};base64,${image.base64}")))
        return JSONObject()
            .put("model", backupModel)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", content)))
            .toString()
    }

    private fun geminiText(body: String): String? = runCatching {
        val parts = JSONObject(body).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        (0 until parts.length()).map { parts.getJSONObject(it) }
            .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }.trim()
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun openRouterText(body: String): String? = runCatching {
        val message = JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        if (message.isNull("content")) null else message.getString("content").trim()
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val OFFLINE = "You are offline. Quick fixes still work without internet."
        const val LOG_IN = "Open the Lafz app and log in to use AI help."
        const val HEAD_START_MS = 2_500L
        val MODELS = listOf("gemini-flash-lite-latest", "gemini-3.1-flash-lite")
        val DEEP = listOf("gemini-flash-latest", "gemini-flash-lite-latest")
    }
}

object HttpTransport : Transport {
    override fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): Pair<Int, String> {
        val http = URL(url).openConnection() as HttpURLConnection
        try {
            http.requestMethod = "POST"
            http.connectTimeout = 8_000
            http.readTimeout = timeoutMs
            http.doOutput = true
            http.setRequestProperty("Content-Type", "application/json")
            headers.forEach(http::setRequestProperty)
            http.outputStream.use { it.write(body.toByteArray()) }
            val code = http.responseCode
            val stream = if (code < 400) http.inputStream else http.errorStream
            return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            http.disconnect()
        }
    }
}
