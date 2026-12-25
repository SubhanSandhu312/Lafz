package com.lafz.keyboard.engine

import com.lafz.keyboard.ime.Board
import com.lafz.keyboard.ime.KeyboardSize
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * One key press as the learner sees it. [near] holds the keys around it and how close the finger was to each,
 * in steps of a twentieth of the key: 0 is right at the edge, -1 is past it, [DEEP] is well inside.
 */
class Tap(val id: String, val near: Map<String, Int> = emptyMap()) {
    companion object {
        const val DEEP = 9
        const val STEPS = 5
        fun step(depth: Float) = Math.floor(depth * 20.0).toInt().let { if (it < 0) -1 else if (it >= STEPS) DEEP else it }
    }
}

/** A small change that should prevent slips, with the reason in plain words. */
data class Proposal(val board: Board, val reasons: List<String>, val slips: Int, val letters: Int) {
    val rate get() = if (letters == 0) 0f else slips / letters.toFloat()
}

/**
 * Learns where this person's fingers really land. A slip is a letter that was deleted and replaced by the key beside it.
 * For each pair of neighbouring keys it counts how far from the shared edge the slips were, and how far the good touches were.
 * The border then moves to the place that would have caught the most slips and spoiled the fewest good touches.
 *
 * Only these counts are kept. No word and no order of letters can be read back from them.
 */
class SlipLearner(saved: String = "") {
    private class Edge(val slips: IntArray = IntArray(Tap.STEPS), val good: IntArray = IntArray(Tap.STEPS), var deep: Int = 0, var over: Int = 0) {
        val all get() = slips.sum() + deep + over
    }

    var letters = 0
        private set
    var slips = 0
        private set
    private val edges = HashMap<String, Edge>()
    /** Counts that go on when the borders change, to compare a trial with the time before. */
    var totalLetters = 0
        private set
    var totalSlips = 0
        private set

    private val recent = ArrayDeque<Tap>()
    private val removed = ArrayDeque<Tap>()

    init { runCatching { read(JSONObject(saved)) } }

    @Synchronized
    fun tap(tap: Tap) {
        letters++; totalLetters++
        val old = removed.removeFirstOrNull()
        if (old != null && old.id != tap.id) {
            if (tap.id in old.near) slip(old, tap.id)
            removed.clear()
        }
        recent.addLast(tap)
        // A letter that has stayed for a while was meant.
        while (recent.size > 8) recent.removeFirst().let { t -> t.near.forEach { (n, step) -> if (step in 0 until Tap.STEPS) edge(t.id, n).good[step]++ } }
        if (letters > 6000) fade()
    }

    /** One letter was deleted. [text] is what the field lost, so a moved cursor is noticed and nothing wrong is learned. */
    @Synchronized
    fun back(text: Char?) {
        val last = recent.lastOrNull()
        if (last == null || text == null || last.id != (if (text == ' ') "@Space" else text.lowercase())) return forget()
        recent.removeLast()
        removed.addFirst(last)
        if (removed.size > 6) forget()
    }

    /** Autocorrect or a tapped suggestion changed exactly one letter to the key beside it: also a slip. */
    @Synchronized
    fun fixed(typed: String, fix: String) {
        if (typed.length != fix.length) return
        val at = typed.indices.singleOrNull { !typed[it].equals(fix[it], true) } ?: return
        // The space or full stop that finished the word may already be counted.
        val taps = listOf(0, 1).map { recent.dropLast(it).takeLast(typed.length) }
            .firstOrNull { t -> t.size == typed.length && t.indices.all { t[it].id == typed[it].lowercase() } } ?: return
        if (fix[at].lowercase() in taps[at].near) {
            slip(taps[at], fix[at].lowercase())
            recent.remove(taps[at])
        }
    }

    /** The cursor moved or the text changed in another way, so the last letters are no longer comparable. */
    @Synchronized
    fun forget() { recent.clear(); removed.clear() }

    /** The keys changed size or place: what was measured before no longer fits. */
    @Synchronized
    fun restart() { letters = 0; slips = 0; edges.clear(); forget() }

    private fun edge(typed: String, meant: String) = edges.getOrPut("$typed>$meant") { Edge() }

    private fun slip(typed: Tap, meant: String) {
        slips++; totalSlips++
        when (val step = typed.near.getValue(meant)) {
            -1 -> edge(meant, typed.id).over++ // The border was already moved, and too far.
            in 0 until Tap.STEPS -> edge(typed.id, meant).slips[step]++
            else -> edge(typed.id, meant).deep++
        }
    }

    /** A small change worth trying on [board], or null while there is too little to go by. */
    @Synchronized
    fun propose(board: Board): Proposal? {
        if (letters < ENOUGH_LETTERS) return null
        val reach = board.reach.toMutableMap()
        val reasons = ArrayList<String>()
        edges.entries.sortedByDescending { it.value.all }.forEach { (pair, edge) ->
            val now = reach[pair] ?: 0f
            val (typed, meant) = pair.split(">")
            if (edge.over >= 3) {
                reach[pair] = now - STEP
                if (reach.getValue(pair) < STEP / 2) reach -= pair
                reasons += "${name(typed)} gets a little back from ${name(meant)}"
                return@forEach
            }
            if (edge.slips.sum() < ENOUGH_SLIPS) return@forEach
            // Try every border up to the limit and keep the one that helps most.
            var gain = 0; var best = 0; var bestGain = 0
            for (i in 0 until (Board.MOST_REACH / STEP).roundToInt()) {
                gain += edge.slips[i] - edge.good[i]
                if (gain > bestGain) { bestGain = gain; best = i + 1 }
            }
            val next = best * STEP
            if (bestGain >= 3 && next > now + STEP / 2) {
                reach[pair] = next
                reasons += "${name(meant)} reaches a little into ${name(typed)}, because you often hit ${name(typed)} when you want ${name(meant)}"
            }
        }
        // Many slips between rows mean the rows are too low for this thumb.
        val upDown = edges.filterKeys { k -> k.split(">").let { (a, b) -> row(a) != row(b) } }.values.sumOf { it.all }
        var taller = board.scale
        if (slips >= 12 && upDown * 2 >= slips && slips / letters.toFloat() >= 0.03f && board.scale <= KeyboardSize.SCALES.endInclusive - 0.1f) {
            taller = ((board.scale + 0.05f) * 100).roundToInt() / 100f
            reasons += "the rows get a little taller, because many slips land one row off"
        }
        if (reasons.isEmpty()) return null
        return Proposal(board.copy(reach = reach.mapValues { (it.value * 100).roundToInt() / 100f }, scale = taller), reasons, slips, letters)
    }

    /** The pairs that go wrong most, for the page that explains what was learned. */
    @Synchronized
    fun worst(count: Int): List<Pair<String, Int>> = edges.entries.map { (k, e) -> k to e.slips.sum() + e.deep }.filter { it.second > 0 }.sortedByDescending { it.second }.take(count)

    /** Old habits count half, so the newest typing matters most. */
    private fun fade() {
        letters /= 2; slips /= 2
        edges.values.forEach { e -> for (i in 0 until Tap.STEPS) { e.slips[i] /= 2; e.good[i] /= 2 }; e.deep /= 2; e.over /= 2 }
    }

    @Synchronized
    fun save(): String = JSONObject().apply {
        put("letters", letters); put("slips", slips); put("totalLetters", totalLetters); put("totalSlips", totalSlips)
        put("edges", JSONObject().also { o -> edges.forEach { (k, e) -> o.put(k, JSONArray((e.slips.toList() + e.good.toList() + e.deep + e.over))) } })
    }.toString()

    private fun read(o: JSONObject) {
        letters = o.getInt("letters"); slips = o.getInt("slips"); totalLetters = o.getInt("totalLetters"); totalSlips = o.getInt("totalSlips")
        val saved = o.getJSONObject("edges")
        saved.keys().forEach { k ->
            val n = saved.getJSONArray(k)
            edges[k] = Edge(IntArray(Tap.STEPS) { n.getInt(it) }, IntArray(Tap.STEPS) { n.getInt(it + Tap.STEPS) }, n.getInt(Tap.STEPS * 2), n.getInt(Tap.STEPS * 2 + 1))
        }
    }

    companion object {
        const val ENOUGH_LETTERS = 250
        private const val ENOUGH_SLIPS = 4
        private const val STEP = 0.05f
        private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        private fun row(id: String) = rows.indexOfFirst { it.contains(id) }.let { if (it < 0) 3 else it }
        fun name(id: String) = if (id == "@Space") "the space bar" else if (id == ",") "the comma" else if (id == ".") "the full stop" else id.uppercase()
    }
}
