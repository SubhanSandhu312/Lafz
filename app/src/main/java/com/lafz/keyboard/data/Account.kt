package com.lafz.keyboard.data

import android.os.Build
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.ai.HttpTransport
import com.lafz.keyboard.ai.Transport
import com.lafz.keyboard.ui.theme.skins
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

data class User(val name: String, val email: String)

/** [status] is the server's answer code, or 0 when it could not be reached. */
class AccountException(message: String, val status: Int = 0) : Exception(message)

/**
 * The user's Lafz account. It keeps the name, the chosen look and the keyboard they arranged, so all come back on another phone.
 * Typed text, history and people are never part of it.
 */
class Account(
    private val settings: Settings,
    private val boards: Boards,
    base: String = BuildConfig.SERVER_URL,
    private val transport: Transport = HttpTransport,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val base = base.trimEnd('/')

    /** False in a build without a server. Lafz then works without accounts. */
    val available = base.isNotBlank()

    private var token = ""
    private val _user = MutableStateFlow(restore())
    val user: StateFlow<User?> = _user.asStateFlow()

    suspend fun signUp(name: String, email: String, password: String) =
        enter("signup", JSONObject().put("name", name.trim()).put("email", email.trim()).put("password", password), adopt = false)

    suspend fun logIn(email: String, password: String) =
        enter("login", JSONObject().put("email", email.trim()).put("password", password), adopt = true)

    private suspend fun enter(path: String, body: JSONObject, adopt: Boolean) {
        val reply = call(path, body.about())
        val user = reply.getJSONObject("user")
        keep(reply.getString("token"), User(user.getString("name"), user.getString("email")))
        settings.update { p ->
            val look = user.optString("look").takeIf { id -> adopt && skins.any { it.id == id } }
            p.copy(name = user.getString("name"), theme = look ?: p.theme)
        }
        val mail = user.getString("email")
        val other = boards.owner.let { it != null && it != mail }
        if (adopt && user.optString("board").isNotEmpty() && (other || user.optLong("boardAt") > boards.state.value.at)) take(user)
        else {
            if (other) boards.clear()
            boards.owner = mail
            send()
        }
    }

    /** Uses the keyboard saved with the account. */
    private fun take(reply: JSONObject) {
        val text = reply.optString("board").ifEmpty { return }
        boards.import(text, reply.optLong("boardAt"))
        boards.owner = _user.value?.email
        synced = boards.state.value.at
    }

    /** Saves the arranged keyboard with the account. When another phone changed it later, that one comes back instead. */
    private suspend fun send() {
        val at = boards.state.value.at
        if (_user.value == null || at == 0L || at == synced) return
        try {
            val reply = call("board", JSONObject().put("board", boards.export()).put("at", at))
            if (reply.has("board")) take(reply) else synced = at
        } catch (_: AccountException) {
        }
    }
    private var synced = 0L

    /** Tells the server that the app was opened, or that the name or look changed. Being offline is fine. */
    suspend fun report(opened: Boolean = false) {
        if (_user.value == null) return
        tried = clock()
        try {
            val user = call("me", JSONObject().put("opened", opened).put("name", settings.now.name.trim()).put("boardAt", boards.state.value.at).about()).getJSONObject("user")
            _user.value?.let { keep(token, it.copy(name = user.getString("name"))) }
            if (boards.owner == null) boards.owner = _user.value?.email
            if (user.has("board")) take(user) else if (user.optLong("boardAt") < boards.state.value.at) send() else synced = boards.state.value.at
        } catch (_: AccountException) {
        }
    }

    /**
     * Runs whenever the keyboard or the app comes up. Android keeps both alive for days, so a keyboard that was saved
     * without internet is sent again here, and a change made on another phone arrives.
     */
    suspend fun catchUp() {
        val waited = clock() - tried
        if (waited > 6 * HOUR || boards.state.value.at != synced && waited > HOUR / 12) report()
    }
    private var tried = 0L

    @OptIn(FlowPreview::class)
    fun follow(scope: CoroutineScope) {
        if (available) scope.launch {
            settings.prefs.map { it.theme to it.name.trim() }.distinctUntilChanged().drop(1).debounce(2_000).collect { report() }
        }
        if (available) scope.launch { boards.state.map { it.at }.distinctUntilChanged().drop(1).debounce(3_000).collect { send() } }
    }

    suspend fun changePassword(current: String, next: String) {
        call("password", JSONObject().put("current", current).put("next", next))
    }

    suspend fun logOut() {
        try { call("logout", JSONObject()) } catch (_: AccountException) { } // Signed out here even when offline.
        forget()
    }

    /** Unlike logging out, this has to reach the server. */
    suspend fun delete() {
        call("me/delete", JSONObject())
        forget()
    }

    /** One AI request. The server holds the AI keys, so they are not inside the app. */
    suspend fun ai(body: JSONObject, timeoutMs: Int): JSONObject = call("ai", body, timeoutMs)

    private suspend fun call(path: String, body: JSONObject, timeoutMs: Int = 20_000): JSONObject = withContext(Dispatchers.IO) {
        val sent = token
        val (code, text) = try {
            transport.post("$base/api/$path", if (sent.isEmpty()) emptyMap() else mapOf("Authorization" to "Bearer $sent"), body.toString(), timeoutMs)
        } catch (_: IOException) {
            throw AccountException("Lafz cannot reach its server. Check your internet and try again.")
        }
        val reply = runCatching { JSONObject(text) }.getOrNull()
        if (code in 200..299 && reply != null) return@withContext reply
        // The session ended: the password was reset, or the account was deleted on another phone.
        if (code == 401 && sent.isNotEmpty() && sent == token) forget()
        throw AccountException(reply?.optString("error")?.takeIf { it.isNotBlank() } ?: "The Lafz server is not answering. Please try again in a moment.", code)
    }

    private fun JSONObject.about() = put("device", "${Build.MANUFACTURER} ${Build.MODEL}".trim()).put("android", Build.VERSION.RELEASE).put("app", BuildConfig.VERSION_NAME).put("look", settings.now.theme)

    private fun keep(newToken: String, user: User) {
        token = newToken
        settings.putString(KEY, Crypto.seal(JSONObject().put("token", newToken).put("name", user.name).put("email", user.email).toString()))
        _user.value = user
    }

    private fun forget() {
        token = ""
        settings.putString(KEY, "")
        _user.value = null
    }

    private fun restore(): User? = runCatching {
        val saved = JSONObject(Crypto.open(settings.string(KEY)))
        token = saved.getString("token")
        User(saved.getString("name"), saved.getString("email"))
    }.getOrNull().takeIf { available }

    companion object {
        const val KEY = "account"
        private const val HOUR = 3_600_000L
    }
}
