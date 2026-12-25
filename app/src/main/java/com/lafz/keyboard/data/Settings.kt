package com.lafz.keyboard.data

import android.content.Context
import androidx.core.content.edit
import com.lafz.keyboard.ime.Board
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class Prefs(
    val onboarded: Boolean = false,
    val aiConsent: Boolean = false,
    val name: String = "",
    val theme: String = "midnight",
    val haptics: Boolean = true,
    val sound: Boolean = false,
    val autocorrect: Boolean = true,
    val autoCapital: Boolean = true,
    val rudeWarning: Boolean = true,
    val scamAlert: Boolean = true,
    val clipboardAi: Boolean = true,
    val saveHistory: Boolean = true,
    val learnStyle: Boolean = true,
    val styleNote: String = "",
    val numberRow: Boolean = false,
    val largeKeys: Boolean = false,
    /** Size, spacing and places of the keys. */
    val board: Board = Board(),
    /** The enlarged letter above the finger. */
    val keyPopup: Boolean = true,
    /** Notice slips of the finger and offer small fixes. */
    val learnTyping: Boolean = true,
    val dyslexiaFont: Boolean = false,
    val voiceFirst: Boolean = false,
    val smartReplies: Boolean = true,
    val blockedApps: Set<String> = emptySet(),
    /** Tool ids on the keyboard's AI page, in order. Empty means the starting set. */
    val favourites: List<String> = emptyList(),
)

class Settings(context: Context) {
    private val sp = context.getSharedPreferences("lafz", Context.MODE_PRIVATE)
    private val _prefs = MutableStateFlow(load())
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()
    val now get() = _prefs.value

    @Synchronized
    fun update(change: (Prefs) -> Prefs) {
        val next = change(_prefs.value)
        save(next)
        _prefs.value = next
    }

    /** Remembers the last contact chosen inside each app, so the tone follows the conversation. */
    fun lastContact(pkg: String): Long = sp.getLong("contact:$pkg", -1)
    fun setLastContact(pkg: String, id: Long) = sp.edit { putLong("contact:$pkg", id) }

    fun string(key: String): String? = sp.getString("x:$key", null)
    fun putString(key: String, value: String) = sp.edit { putString("x:$key", value) }

    /** Clears learned data, keeps only that setup was finished, the look, the shape of the keys and the login. */
    @Synchronized
    fun wipe() {
        val keep = Prefs(onboarded = _prefs.value.onboarded, aiConsent = _prefs.value.aiConsent, theme = _prefs.value.theme, board = _prefs.value.board.copy(reach = emptyMap()))
        val account = string(Account.KEY)
        sp.edit(commit = true) { clear() }
        save(keep)
        account?.let { putString(Account.KEY, it) }
        _prefs.value = keep
    }

    private fun load(): Prefs {
        val d = Prefs()
        return Prefs(
            onboarded = sp.getBoolean("onboarded", d.onboarded),
            aiConsent = sp.getBoolean("aiConsent", d.aiConsent),
            name = sp.getString("name", d.name)!!,
            theme = sp.getString("theme", d.theme)!!,
            haptics = sp.getBoolean("haptics", d.haptics),
            sound = sp.getBoolean("sound", d.sound),
            autocorrect = sp.getBoolean("autocorrect", d.autocorrect),
            autoCapital = sp.getBoolean("autoCapital", d.autoCapital),
            rudeWarning = sp.getBoolean("rudeWarning", d.rudeWarning),
            scamAlert = sp.getBoolean("scamAlert", d.scamAlert),
            clipboardAi = sp.getBoolean("clipboardAi", d.clipboardAi),
            saveHistory = sp.getBoolean("saveHistory", d.saveHistory),
            learnStyle = sp.getBoolean("learnStyle", d.learnStyle),
            styleNote = Crypto.open(sp.getString("styleNote", null)),
            numberRow = sp.getBoolean("numberRow", d.numberRow),
            largeKeys = sp.getBoolean("largeKeys", d.largeKeys),
            // Version 1.1 kept only the size, under three names of its own.
            board = sp.getString("board", null)?.let { runCatching { Board.of(JSONObject(it)) }.getOrNull() }
                ?: Board(sp.getFloat("keyScale", 1f), sp.getInt("padLeft", 0), sp.getInt("padRight", 0)),
            keyPopup = sp.getBoolean("keyPopup", d.keyPopup),
            learnTyping = sp.getBoolean("learnTyping", d.learnTyping),
            dyslexiaFont = sp.getBoolean("dyslexiaFont", d.dyslexiaFont),
            voiceFirst = sp.getBoolean("voiceFirst", d.voiceFirst),
            smartReplies = sp.getBoolean("smartReplies", d.smartReplies),
            blockedApps = sp.getStringSet("blockedApps", emptySet())!!.toSet(),
            favourites = sp.getString("favourites", "")!!.split(",").filter { it.isNotEmpty() },
        )
    }

    private fun save(p: Prefs) = sp.edit {
        putBoolean("onboarded", p.onboarded)
        putBoolean("aiConsent", p.aiConsent)
        putString("name", p.name)
        putString("theme", p.theme)
        putBoolean("haptics", p.haptics)
        putBoolean("sound", p.sound)
        putBoolean("autocorrect", p.autocorrect)
        putBoolean("autoCapital", p.autoCapital)
        putBoolean("rudeWarning", p.rudeWarning)
        putBoolean("scamAlert", p.scamAlert)
        putBoolean("clipboardAi", p.clipboardAi)
        putBoolean("saveHistory", p.saveHistory)
        putBoolean("learnStyle", p.learnStyle)
        putString("styleNote", Crypto.seal(p.styleNote))
        putBoolean("numberRow", p.numberRow)
        putBoolean("largeKeys", p.largeKeys)
        putString("board", p.board.toJson().toString())
        putBoolean("keyPopup", p.keyPopup)
        putBoolean("learnTyping", p.learnTyping)
        putBoolean("dyslexiaFont", p.dyslexiaFont)
        putBoolean("voiceFirst", p.voiceFirst)
        putBoolean("smartReplies", p.smartReplies)
        putStringSet("blockedApps", p.blockedApps)
        putString("favourites", p.favourites.joinToString(","))
    }
}
