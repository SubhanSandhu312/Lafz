package com.lafz.keyboard.data

import android.content.Context
import com.lafz.keyboard.ime.Board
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

/** Keeps every setting in SharedPreferences. */
class Settings(context: Context) {
    private val sp = context.getSharedPreferences("lafz", Context.MODE_PRIVATE)

    /** All settings as they are now. */
    var now: Prefs = load()
        private set

    /** They run after every change. */
    val listeners = Listeners()

    /** Example: settings.update { it.copy(sound = true) } */
    fun update(change: (Prefs) -> Prefs) {
        now = change(now)
        save(now)
        listeners.tell()
    }

    /** Remembers the last contact chosen inside each app, so the tone follows the conversation. */
    fun lastContact(pkg: String): Long = sp.getLong("contact:$pkg", -1)
    fun setLastContact(pkg: String, id: Long) = sp.edit().putLong("contact:$pkg", id).apply()

    fun string(key: String): String? = sp.getString("x:$key", null)
    fun putString(key: String, value: String) = sp.edit().putString("x:$key", value).apply()

    /** Clears learned data, keeps only that setup was finished, the look, the shape of the keys and the login. */
    fun wipe() {
        val keep = Prefs(onboarded = now.onboarded, aiConsent = now.aiConsent, theme = now.theme, board = now.board.copy(reach = emptyMap()))
        val account = string(Account.KEY)
        sp.edit().clear().commit()
        save(keep)
        account?.let { putString(Account.KEY, it) }
        now = keep
        listeners.tell()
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

    private fun save(p: Prefs) {
        val editor = sp.edit()
        editor.putBoolean("onboarded", p.onboarded)
        editor.putBoolean("aiConsent", p.aiConsent)
        editor.putString("name", p.name)
        editor.putString("theme", p.theme)
        editor.putBoolean("haptics", p.haptics)
        editor.putBoolean("sound", p.sound)
        editor.putBoolean("autocorrect", p.autocorrect)
        editor.putBoolean("autoCapital", p.autoCapital)
        editor.putBoolean("rudeWarning", p.rudeWarning)
        editor.putBoolean("scamAlert", p.scamAlert)
        editor.putBoolean("clipboardAi", p.clipboardAi)
        editor.putBoolean("saveHistory", p.saveHistory)
        editor.putBoolean("learnStyle", p.learnStyle)
        editor.putString("styleNote", Crypto.seal(p.styleNote))
        editor.putBoolean("numberRow", p.numberRow)
        editor.putBoolean("largeKeys", p.largeKeys)
        editor.putString("board", p.board.toJson().toString())
        editor.putBoolean("keyPopup", p.keyPopup)
        editor.putBoolean("learnTyping", p.learnTyping)
        editor.putBoolean("dyslexiaFont", p.dyslexiaFont)
        editor.putBoolean("voiceFirst", p.voiceFirst)
        editor.putBoolean("smartReplies", p.smartReplies)
        editor.putStringSet("blockedApps", p.blockedApps)
        editor.putString("favourites", p.favourites.joinToString(","))
        editor.apply()
    }
}
