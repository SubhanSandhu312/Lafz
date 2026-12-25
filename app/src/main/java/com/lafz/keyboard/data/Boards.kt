package com.lafz.keyboard.data

import com.lafz.keyboard.engine.Proposal
import com.lafz.keyboard.engine.SlipLearner
import com.lafz.keyboard.ime.Board
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A keyboard the user had at some time. [rate] is the share of slips while it was tried, when Lafz made it. */
data class Version(val at: Long, val note: String, val board: Board, val learned: Boolean = false, val before: Float? = null, val after: Float? = null)

/** A learned change that is being tried in daily typing. Going back only takes away what the trial added. */
data class Trial(val reach: Map<String, Float>, val scale: Float, val tried: Float, val reasons: List<String>, val since: Long, val rate: Float, val letters: Int, val slips: Int)

data class BoardsState(val versions: List<Version> = emptyList(), val trial: Trial? = null, val offer: Proposal? = null, val at: Long = 0)

/** Keeps the user's own keyboard: its earlier versions, the change on trial, and the copy that travels with the account. */
class Boards(private val settings: Settings, private val clock: () -> Long = System::currentTimeMillis) {
    val learner = SlipLearner(runCatching { Crypto.open(settings.string(TOUCH)) }.getOrDefault(""))
    private val _state = MutableStateFlow(settings.string(KEY)?.let { runCatching { read(JSONObject(it)) }.getOrNull() } ?: BoardsState())
    val state: StateFlow<BoardsState> = _state.asStateFlow()

    /** Uses [board] at once. [save] writes it into the history when the user is done. */
    fun use(board: Board) {
        val old = settings.now.board
        if (board == old) return
        settings.update { it.copy(board = board) }
        // Moved keys make the old measurements wrong. New borders alone do not move anything.
        if (board.copy(reach = old.reach, letters = old.letters, round = old.round) != old) learner.restart()
        touch()
    }

    fun save(note: String) {
        val now = settings.now.board
        val s = _state.value
        val last = s.versions.firstOrNull()
        if (last?.board == now || last == null && now == Board()) return
        val fresh = Version(clock(), note, now)
        // Several small changes in a row are one version.
        val rest = if (last != null && !last.learned && last.note == note && clock() - last.at < 10 * MINUTE) s.versions.drop(1) else s.versions
        set(s.copy(versions = (listOf(fresh) + rest).take(MOST)))
    }

    fun restore(version: Version) { endTrial(); use(version.board) }
    fun remove(version: Version) = set(_state.value.copy(versions = _state.value.versions - version))
    fun normal() { endTrial(); use(Board()) }

    // region learning

    /** Looks for something worth offering. Called when the keyboard opens, so it never slows a key press. */
    fun look() {
        val s = _state.value
        if (!settings.now.learnTyping || s.trial != null || clock() < quietUntil) return
        val found = learner.propose(settings.now.board)
        if (found != s.offer) _state.value = s.copy(offer = found)
    }

    /** The offer may be shown above the keys now. After an answer Lafz stays quiet for a while. */
    val asks get() = _state.value.offer != null && clock() >= quietUntil

    fun tryOffer() {
        val offer = _state.value.offer ?: return
        val now = settings.now.board
        settings.update { it.copy(board = offer.board) }
        learner.restart()
        quiet(TRY_FOR)
        set(_state.value.copy(offer = null, trial = Trial(now.reach, now.scale, offer.board.scale, offer.reasons, clock(), offer.rate, learner.totalLetters, learner.totalSlips)))
    }

    fun declineOffer() {
        learner.restart()
        quiet(3 * DAY)
        _state.value = _state.value.copy(offer = null)
    }

    /** Letters typed and share of slips since the trial began. */
    fun trialSoFar(): Pair<Int, Float> {
        val t = _state.value.trial ?: return 0 to 0f
        val letters = (learner.totalLetters - t.letters).coerceAtLeast(0)
        return letters to if (letters == 0) 0f else (learner.totalSlips - t.slips).coerceAtLeast(0) / letters.toFloat()
    }

    /** Enough daily use to ask whether the change should stay. */
    val judges: Boolean get() {
        val t = _state.value.trial ?: return false
        if (clock() < quietUntil) return false
        return trialSoFar().first >= 300 || clock() - t.since > 4 * DAY
    }

    fun askLater() = quiet(DAY)

    fun keepTrial() {
        val t = _state.value.trial ?: return
        val (letters, rate) = trialSoFar()
        val version = Version(clock(), "Learned from your typing", settings.now.board, true, t.rate, rate.takeIf { letters >= 100 })
        quiet(2 * DAY)
        set(_state.value.copy(trial = null, versions = (listOf(version) + _state.value.versions).take(MOST)))
    }

    fun endTrial() {
        val t = _state.value.trial ?: return
        settings.update { p -> p.copy(board = p.board.copy(reach = t.reach, scale = if (p.board.scale == t.tried) t.scale else p.board.scale)) }
        learner.restart()
        quiet(3 * DAY)
        set(_state.value.copy(trial = null))
    }

    /** Saved when the keyboard closes, not at every key. */
    fun keepCounts() = settings.putString(TOUCH, Crypto.seal(learner.save()))

    /** Part of "delete everything": what was learned about the fingers goes too. */
    fun forgetLearned() {
        learner.restart()
        settings.putString(TOUCH, "")
        settings.update { it.copy(board = it.board.copy(reach = emptyMap())) }
        set(BoardsState())
    }

    /** The question was put above the keys. When it is typed away, it does not come back at every new message. */
    fun asked() { askedAt = clock() }
    private var askedAt = 0L
    val mayAsk get() = clock() - askedAt > 3 * 60 * MINUTE

    private var quietUntil: Long
        get() = settings.string(QUIET)?.toLongOrNull() ?: 0
        set(value) = settings.putString(QUIET, "$value")
    private fun quiet(time: Long) { quietUntil = clock() + time }
    // endregion

    // region the copy that travels with the account

    /** Shape, switches and versions as text. No typed word is part of it. */
    fun export(): String = JSONObject().apply {
        val p = settings.now
        put("board", p.board.toJson())
        put("switches", JSONObject().apply { switches(p).forEach { (k, v) -> put(k, v) } })
        val s = write(_state.value)
        put("versions", s.getJSONArray("versions"))
        s.optJSONObject("trial")?.let { put("trial", it) }
    }.toString()

    fun import(text: String, at: Long) {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return
        val board = o.optJSONObject("board")?.let(Board::of) ?: return
        val on = o.optJSONObject("switches") ?: JSONObject()
        settings.update { p ->
            fun flag(name: String, now: Boolean) = on.optBoolean(name, now)
            p.copy(
                board = board, autocorrect = flag("autocorrect", p.autocorrect), keyPopup = flag("keyPopup", p.keyPopup), autoCapital = flag("autoCapital", p.autoCapital),
                haptics = flag("haptics", p.haptics), sound = flag("sound", p.sound), numberRow = flag("numberRow", p.numberRow), largeKeys = flag("largeKeys", p.largeKeys),
                dyslexiaFont = flag("dyslexiaFont", p.dyslexiaFont), learnTyping = flag("learnTyping", p.learnTyping),
            )
        }
        seen = switches(settings.now)
        learner.restart()
        // The counts of the trial belong to the other phone, so here the comparison starts again.
        val s = read(o).let { it.copy(trial = it.trial?.copy(letters = learner.totalLetters, slips = learner.totalSlips), at = at) }
        _state.value = s
        settings.putString(KEY, write(s).toString())
    }

    /** Whose keyboard this is. Another person who logs in on this phone starts with a normal one. */
    var owner: String?
        get() = settings.string(OWNER)?.takeIf { it.isNotEmpty() }?.let { runCatching { Crypto.open(it) }.getOrNull() }
        set(value) = settings.putString(OWNER, value?.let(Crypto::seal).orEmpty())

    fun clear() {
        settings.update { it.copy(board = Board()) }
        learner.restart()
        settings.putString(TOUCH, "")
        settings.putString(KEY, "")
        _state.value = BoardsState()
    }

    /** Something that travels has changed. */
    private fun touch() = set(_state.value)

    private var seen = switches(settings.now)
    /** A switch such as autocorrect was changed somewhere in the app. */
    fun notice() {
        val now = switches(settings.now)
        if (now != seen) { seen = now; touch() }
    }

    private fun set(next: BoardsState) {
        val s = next.copy(at = maxOf(clock(), _state.value.at + 1))
        _state.value = s
        settings.putString(KEY, write(s).toString())
    }
    // endregion

    companion object {
        private const val KEY = "boards"
        private const val TOUCH = "touch"
        private const val QUIET = "learnQuiet"
        private const val OWNER = "boardOwner"
        private const val MOST = 15
        private const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE
        /** A trial runs this long before Lafz asks about it. */
        const val TRY_FOR = DAY

        fun switches(p: Prefs) = mapOf(
            "autocorrect" to p.autocorrect, "keyPopup" to p.keyPopup, "autoCapital" to p.autoCapital, "haptics" to p.haptics, "sound" to p.sound,
            "numberRow" to p.numberRow, "largeKeys" to p.largeKeys, "dyslexiaFont" to p.dyslexiaFont, "learnTyping" to p.learnTyping,
        )

        private fun write(s: BoardsState) = JSONObject().apply {
            put("at", s.at)
            put("versions", JSONArray().also { a ->
                s.versions.forEach { v ->
                    a.put(JSONObject().put("at", v.at).put("note", v.note).put("board", v.board.toJson()).put("learned", v.learned).apply {
                        v.before?.let { put("before", it.toDouble()) }
                        v.after?.let { put("after", it.toDouble()) }
                    })
                }
            })
            s.trial?.let { t ->
                put("trial", JSONObject().put("board", Board(reach = t.reach, scale = t.scale).toJson()).put("tried", t.tried.toDouble()).put("reasons", JSONArray(t.reasons))
                    .put("since", t.since).put("rate", t.rate.toDouble()).put("letters", t.letters).put("slips", t.slips))
            }
        }

        private fun read(o: JSONObject): BoardsState {
            val list = o.optJSONArray("versions") ?: JSONArray()
            fun JSONObject.part(name: String) = if (has(name)) optDouble(name).toFloat().takeIf { !it.isNaN() } else null
            return BoardsState(
                (0 until minOf(list.length(), MOST)).mapNotNull { list.optJSONObject(it) }.mapNotNull { v ->
                    v.optJSONObject("board")?.let { Version(v.optLong("at"), v.optString("note").take(80), Board.of(it), v.optBoolean("learned"), v.part("before"), v.part("after")) }
                },
                o.optJSONObject("trial")?.let { t ->
                    val was = Board.of(t.optJSONObject("board") ?: JSONObject())
                    val why = t.optJSONArray("reasons") ?: JSONArray()
                    Trial(was.reach, was.scale, t.optDouble("tried", 1.0).toFloat(), (0 until minOf(why.length(), 12)).map { why.optString(it).take(160) }, t.optLong("since"), t.optDouble("rate", 0.0).toFloat(), t.optInt("letters"), t.optInt("slips"))
                },
                null, o.optLong("at"),
            )
        }
    }
}
