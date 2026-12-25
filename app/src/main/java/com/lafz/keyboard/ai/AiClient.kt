package com.lafz.keyboard.ai

import android.os.Handler
import android.os.Looper
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.data.Account
import com.lafz.keyboard.data.Listeners
import com.lafz.keyboard.net.ApiService
import com.lafz.keyboard.net.GeminiAnswer
import com.lafz.keyboard.net.RetrofitClient
import com.lafz.keyboard.net.RouterAnswer
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class AiImage(val mime: String, val base64: String)

/** How the last request went, shown on the "AI engine" screen. */
data class EngineState(val provider: String = "", val millis: Long = 0, val calls: Int = 0, val backupCalls: Int = 0)

/**
 * Sends a question to the AI and hands back its answer.
 * It takes turns between four Gemini keys and two models, and then falls back to OpenRouter.
 * A key that hits its limit rests for a while, so later questions skip it straight away.
 */
class AiClient(
    private val keys: List<String> = BuildConfig.GEMINI_KEYS.split(",").filter { it.isNotBlank() },
    private val backupKey: String = BuildConfig.OPENROUTER_API_KEY,
    private val backupModel: String = BuildConfig.OPENROUTER_MODEL,
    private val backupUrl: String = BuildConfig.OPENROUTER_BASE_URL.trimEnd('/'),
    private val api: ApiService = RetrofitClient.api,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Set in builds for sharing. Questions then go through the Lafz server, which holds the keys. */
    private val account: Account? = null,
) {
    private var turn = 0
    private val restUntil = LongArray(keys.size)
    private val handler = Handler(Looper.getMainLooper())

    var state = EngineState()
        private set
    val listeners = Listeners()

    val keyCount get() = keys.size
    val shared get() = account != null
    val hasBackup get() = backupKey.isNotBlank()

    /**
     * [system] tells the AI what to do and [user] is the text to work on.
     * [deep] work such as code starts with a stronger model, which may take longer.
     * Exactly one of [onFail] and [onDone] runs, later, on the main thread.
     */
    fun ask(system: String, user: String, json: Boolean = false, image: AiImage? = null, deep: Boolean = false, onFail: (String) -> Unit, onDone: (String) -> Unit) {
        val question = Question(system, user, json, image, deep, onFail, onDone)
        if (account != null) askServer(account, question)
        else question.start()
    }

    private fun askServer(account: Account, question: Question) {
        if (account.user == null) { question.onFail(LOG_IN); return }
        val body = hashMapOf<String, Any>("system" to question.system, "user" to question.user, "json" to question.json, "deep" to question.deep)
        if (question.image != null) body["image"] = mapOf("mime" to question.image.mime, "data" to question.image.base64)
        account.ai(body, { message, status ->
            // Only a build for the maker's own phone has keys to fall back on.
            if (status == 0 && keys.isNotEmpty()) question.start()
            else question.onFail(if (status == 401) LOG_IN else message)
        }) { answer ->
            val engine = answer.engine ?: ""
            question.done(engine, answer.text ?: "", "backup" in engine)
        }
    }

    /**
     * One question on its way to an answer.
     * The first model gets a short head start. If it is slow, the second one runs beside it and the quicker answer wins.
     * If both are overloaded the first gets one more go, and after that the backup answers.
     */
    private inner class Question(
        val system: String, val user: String, val json: Boolean, val image: AiImage?, val deep: Boolean,
        val onFail: (String) -> Unit, val onDone: (String) -> Unit,
    ) {
        private val started = clock()
        private val models = if (deep) listOf("gemini-flash-latest", "gemini-flash-lite-latest") else listOf("gemini-flash-lite-latest", "gemini-3.1-flash-lite")
        private val seconds = if (deep) 40L else if (image != null) 20L else 9L
        private val headStart = if (deep) 12_500L else if (image != null) 7_500L else 2_500L
        private var tries = 0
        private var running = 0
        private var sideBySide = false
        private var finished = false

        fun start() {
            if (keys.isEmpty()) {
                if (hasBackup) askBackup(1) else fail("No API keys found. Add them to local.properties and rebuild.")
                return
            }
            tryModel(models[0])
            handler.postDelayed({
                if (!finished && tries == 1) {
                    sideBySide = true
                    tryModel(models[1])
                }
            }, headStart)
        }

        private fun tryModel(model: String) {
            tries++
            running++
            askGemini(model, turn++, 0)
        }

        /** Tries the keys one after the other, beginning at another one each time. */
        private fun askGemini(model: String, first: Int, step: Int) {
            if (step == keys.size) { modelFailed(false); return }
            val slot = (first + step) % keys.size
            if (clock() < restUntil[slot]) { askGemini(model, first, step + 1); return }

            val call = api.gemini(model, keys[slot], geminiBody())
            call.timeout().timeout(seconds, TimeUnit.SECONDS)
            call.enqueue(object : Callback<GeminiAnswer> {
                override fun onResponse(call: Call<GeminiAnswer>, response: Response<GeminiAnswer>) {
                    if (response.isSuccessful) {
                        val text = textOf(response.body())
                        if (text.isEmpty()) modelFailed(false) else done("Gemini, key ${slot + 1}", text, false)
                        return
                    }
                    val code = response.code()
                    val badKey = code == 401 || code == 403 || code == 400 && "API" in (response.errorBody()?.string() ?: "")
                    if (code == 429) restUntil[slot] = clock() + 60_000
                    if (badKey) restUntil[slot] = clock() + 600_000
                    // For any other error the model is overloaded or gone, and another key will not help.
                    if (code == 429 || badKey) askGemini(model, first, step + 1) else modelFailed(false)
                }

                override fun onFailure(call: Call<GeminiAnswer>, t: Throwable) = modelFailed(t is UnknownHostException)
            })
        }

        private fun modelFailed(offline: Boolean) {
            running--
            if (finished) return
            if (sideBySide) {
                if (running == 0) askBackup(1)
            } else if (offline) fail(OFFLINE)
            else if (tries == 1) tryModel(models[1])
            else if (tries == 2) tryModel(models[0])
            else askBackup(1)
        }

        private fun askBackup(round: Int) {
            if (!hasBackup) { fail(BUSY); return }
            val call = api.openRouter("$backupUrl/chat/completions", "Bearer $backupKey", routerBody())
            call.timeout().timeout(40, TimeUnit.SECONDS)
            call.enqueue(object : Callback<RouterAnswer> {
                override fun onResponse(call: Call<RouterAnswer>, response: Response<RouterAnswer>) {
                    val text = response.body()?.choices?.firstOrNull()?.message?.content?.trim() ?: ""
                    if (text.isNotEmpty()) done("OpenRouter backup", text, true) else again(false)
                }

                override fun onFailure(call: Call<RouterAnswer>, t: Throwable) = again(t is UnknownHostException)

                private fun again(offline: Boolean) {
                    if (round == 1) askBackup(2) else fail(if (offline) OFFLINE else BUSY)
                }
            })
        }

        fun done(provider: String, text: String, backup: Boolean) {
            if (finished) return // The other model was quicker.
            finished = true
            state = EngineState(provider, clock() - started, state.calls + 1, state.backupCalls + if (backup) 1 else 0)
            listeners.tell()
            onDone(text)
        }

        private fun fail(message: String) {
            if (finished) return
            finished = true
            onFail(message)
        }

        /** The form of a question that Gemini expects. Gson turns the maps into JSON. */
        private fun geminiBody(): Map<String, Any> {
            val parts = ArrayList<Any>()
            if (image != null) parts.add(mapOf("inline_data" to mapOf("mime_type" to image.mime, "data" to image.base64)))
            parts.add(mapOf("text" to user))
            val config = HashMap<String, Any>()
            config["temperature"] = if (deep) 0.2 else 0.7
            if (json) config["responseMimeType"] = "application/json"
            return mapOf(
                "systemInstruction" to mapOf("parts" to listOf(mapOf("text" to system))),
                "contents" to listOf(mapOf("role" to "user", "parts" to parts)),
                "generationConfig" to config,
            )
        }

        /** The form of a question that OpenRouter expects. */
        private fun routerBody(): Map<String, Any> {
            var content: Any = user
            if (image != null) content = listOf(
                mapOf("type" to "text", "text" to user),
                mapOf("type" to "image_url", "image_url" to mapOf("url" to "data:${image.mime};base64,${image.base64}")),
            )
            return mapOf(
                "model" to backupModel,
                "messages" to listOf(mapOf("role" to "system", "content" to system), mapOf("role" to "user", "content" to content)),
            )
        }
    }

    /** Joins the parts of an answer and leaves out the thoughts of the model. */
    private fun textOf(answer: GeminiAnswer?): String {
        val parts = answer?.candidates?.firstOrNull()?.content?.parts ?: return ""
        return parts.filter { !it.thought }.joinToString("") { it.text ?: "" }.trim()
    }

    private companion object {
        const val OFFLINE = "You are offline. Quick fixes still work without internet."
        const val BUSY = "The AI is busy right now. Please try again in a moment."
        const val LOG_IN = "Open the Lafz app and log in to use AI help."
    }
}
