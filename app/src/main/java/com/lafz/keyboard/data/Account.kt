package com.lafz.keyboard.data

import android.os.Build
import android.os.Handler
import android.os.Looper
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.net.ApiService
import com.lafz.keyboard.net.RetrofitClient
import com.lafz.keyboard.net.ServerAnswer
import com.lafz.keyboard.ui.theme.skins
import org.json.JSONException
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.util.concurrent.TimeUnit

data class User(val name: String, val email: String)

/**
 * The user's Lafz account. It keeps the name, the chosen look and the keyboard they arranged, so all come back on another phone.
 * Typed text, history and people are never part of it.
 *
 * The server answers later, so every function takes two others: one for "it worked" and one for "it failed".
 */
class Account(
    private val settings: Settings,
    private val boards: Boards,
    /** False in a build without a server. Lafz then works without accounts. */
    val available: Boolean = BuildConfig.SERVER_URL.isNotBlank(),
    private val api: ApiService = RetrofitClient.api,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var token = ""

    /** The user who is logged in, or null. */
    var user: User? = null
        private set
    val listeners = Listeners()

    private val handler = Handler(Looper.getMainLooper())
    private var synced = 0L
    private var tried = 0L

    init {
        restore()
        if (available) follow()
    }

    fun signUp(name: String, email: String, password: String, onFail: (String) -> Unit, onDone: () -> Unit) {
        val body = aboutPhone()
        body["name"] = name.trim()
        body["email"] = email.trim()
        body["password"] = password
        call("signup", body, { message, _ -> onFail(message) }) { answer ->
            enter(answer, false)
            onDone()
        }
    }

    fun logIn(email: String, password: String, onFail: (String) -> Unit, onDone: () -> Unit) {
        val body = aboutPhone()
        body["email"] = email.trim()
        body["password"] = password
        call("login", body, { message, _ -> onFail(message) }) { answer ->
            enter(answer, true)
            onDone()
        }
    }

    /** After a login the look and the keyboard of the account are used, after a sign-up those of this phone. */
    private fun enter(answer: ServerAnswer, login: Boolean) {
        val person = answer.user ?: return
        keep(answer.token ?: "", User(person.name, person.email))
        val hasLook = login && skins.any { it.id == person.look }
        settings.update { it.copy(name = person.name, theme = if (hasLook) person.look!! else it.theme) }

        val someoneElse = boards.owner != null && boards.owner != person.email
        if (login && !person.board.isNullOrEmpty() && (someoneElse || person.boardAt > boards.state.at)) {
            take(person.board, person.boardAt)
        } else {
            if (someoneElse) boards.clear()
            boards.owner = person.email
            send()
        }
    }

    /** Uses the keyboard saved with the account. */
    private fun take(board: String?, at: Long) {
        if (board.isNullOrEmpty()) return
        boards.import(board, at)
        boards.owner = user?.email
        synced = boards.state.at
    }

    /** Saves the arranged keyboard with the account. When another phone changed it later, that one comes back instead. */
    private fun send() {
        val at = boards.state.at
        if (user == null || at == 0L || at == synced) return
        call("board", hashMapOf("board" to boards.export(), "at" to at), { _, _ -> }) { answer ->
            if (answer.board != null) take(answer.board, answer.boardAt) else synced = at
        }
    }

    /** Tells the server that the app was opened, or that the name or look changed. Being offline is fine. */
    fun report(opened: Boolean = false) {
        if (user == null) return
        tried = clock()
        val body = aboutPhone()
        body["opened"] = opened
        body["name"] = settings.now.name.trim()
        body["boardAt"] = boards.state.at
        call("me", body, { _, _ -> }) { answer ->
            val person = answer.user
            val now = user
            if (person != null && now != null) {
                keep(token, now.copy(name = person.name))
                if (boards.owner == null) boards.owner = now.email
                if (person.board != null) take(person.board, person.boardAt)
                else if (person.boardAt < boards.state.at) send()
                else synced = boards.state.at
            }
        }
    }

    /**
     * Runs whenever the keyboard or the app comes up. Android keeps both alive for days, so a keyboard that was saved
     * without internet is sent again here, and a change made on another phone arrives.
     */
    fun catchUp() {
        val waited = clock() - tried
        if (waited > 6 * HOUR || boards.state.at != synced && waited > HOUR / 12) report()
    }

    /** Sends changes a moment after the last one, so ten quick changes make one request. */
    private fun follow() {
        var look = settings.now.theme + settings.now.name.trim()
        val reportLater = Runnable { report() }
        settings.listeners.add {
            val now = settings.now.theme + settings.now.name.trim()
            if (now != look) {
                look = now
                handler.removeCallbacks(reportLater)
                handler.postDelayed(reportLater, 2000)
            }
        }
        val sendLater = Runnable { send() }
        boards.listeners.add {
            handler.removeCallbacks(sendLater)
            handler.postDelayed(sendLater, 3000)
        }
    }

    fun changePassword(current: String, next: String, onFail: (String) -> Unit, onDone: () -> Unit) {
        call("password", hashMapOf("current" to current, "next" to next), { message, _ -> onFail(message) }) { onDone() }
    }

    /** The user is signed out here even when the server cannot be reached. */
    fun logOut(onDone: () -> Unit) {
        call("logout", HashMap(), { _, _ -> forget(); onDone() }) { forget(); onDone() }
    }

    /** Unlike logging out, this has to reach the server. */
    fun delete(onFail: (String) -> Unit, onDone: () -> Unit) {
        call("me/delete", HashMap(), { message, _ -> onFail(message) }) { forget(); onDone() }
    }

    /** One AI request. The server holds the AI keys, so they are not inside the app. A status of 0 means the server was not reached. */
    fun ai(body: HashMap<String, Any>, onFail: (String, Int) -> Unit, onDone: (ServerAnswer) -> Unit) = call("ai", body, onFail, onDone, 55)

    private fun call(path: String, body: HashMap<String, Any>, onFail: (String, Int) -> Unit, onDone: (ServerAnswer) -> Unit) = call(path, body, onFail, onDone, 20)

    private fun call(path: String, body: HashMap<String, Any>, onFail: (String, Int) -> Unit, onDone: (ServerAnswer) -> Unit, seconds: Long) {
        val sent = token
        val request = api.lafz(path, if (sent.isEmpty()) null else "Bearer $sent", body)
        request.timeout().timeout(seconds, TimeUnit.SECONDS)
        request.enqueue(object : Callback<ServerAnswer> {
            override fun onResponse(call: Call<ServerAnswer>, response: Response<ServerAnswer>) {
                val answer = response.body()
                if (response.isSuccessful && answer != null) {
                    onDone(answer)
                } else {
                    // The session ended: the password was reset, or the account was deleted on another phone.
                    if (response.code() == 401 && sent.isNotEmpty() && sent == token) forget()
                    onFail(errorText(response), response.code())
                }
            }

            override fun onFailure(call: Call<ServerAnswer>, t: Throwable) {
                onFail("Lafz cannot reach its server. Check your internet and try again.", 0)
            }
        })
    }

    /** The server explains a mistake as {"error": "..."}. */
    private fun errorText(response: Response<ServerAnswer>): String {
        val silent = "The Lafz server is not answering. Please try again in a moment."
        return try {
            JSONObject(response.errorBody()?.string() ?: "").optString("error").ifBlank { silent }
        } catch (e: JSONException) {
            silent
        }
    }

    private fun aboutPhone(): HashMap<String, Any> = hashMapOf(
        "device" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        "android" to Build.VERSION.RELEASE,
        "app" to BuildConfig.VERSION_NAME,
        "look" to settings.now.theme,
    )

    /** The token proves to the server who is asking. It is stored encrypted. */
    private fun keep(newToken: String, newUser: User) {
        token = newToken
        user = newUser
        val saved = JSONObject().put("token", newToken).put("name", newUser.name).put("email", newUser.email)
        settings.putString(KEY, Crypto.seal(saved.toString()))
        listeners.tell()
    }

    private fun forget() {
        token = ""
        user = null
        settings.putString(KEY, "")
        listeners.tell()
    }

    private fun restore() {
        if (!available) return
        try {
            val saved = JSONObject(Crypto.open(settings.string(KEY)))
            token = saved.getString("token")
            user = User(saved.getString("name"), saved.getString("email"))
        } catch (e: JSONException) {
            // Nobody has logged in on this phone yet.
        }
    }

    companion object {
        const val KEY = "account"
        private const val HOUR = 3_600_000L
    }
}
