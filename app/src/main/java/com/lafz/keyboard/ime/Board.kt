package com.lafz.keyboard.ime

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * The shape of one person's own keyboard. Colours are not part of it: those are the look.
 * Keys are named by [Key.id], so one arrangement also fits the other languages and the symbol pages.
 */
data class Board(
    /** Key height compared with normal, and free space beside the keys in dp. */
    val scale: Float = 1f,
    val left: Int = 0,
    val right: Int = 0,
    /** Space around each key in dp, corner size in dp, and letter size compared with normal. */
    val gap: Float = GAP,
    val round: Int = ROUND,
    val letters: Float = 1f,
    /** Keys that are wider or narrower than normal. The rest of the row makes room. */
    val widths: Map<String, Float> = emptyMap(),
    /** Keys that changed places, in the order it happened. */
    val swaps: List<Pair<String, String>> = emptyList(),
    /** Learned from slips: "r>t" to 0.1 means that the tenth of R nearest to T types T. Nothing moves on screen. */
    val reach: Map<String, Float> = emptyMap(),
) {
    val size get() = KeyboardSize(scale, left, right)
    fun with(size: KeyboardSize) = copy(scale = size.scale, left = size.left, right = size.right)

    fun widen(id: String, by: Float): Board {
        val next = (((widths[id] ?: 1f) + by) * 100).toInt().let { Math.round(it / 5f) * 5 / 100f }.coerceIn(WIDTHS)
        return copy(widths = if (next == 1f) widths - id else widths + (id to next))
    }

    /** Swaps are kept as short as possible, so moving a key back leaves nothing behind. */
    fun swap(a: String, b: String) = if (a == b) this else copy(swaps = tidy(swaps + (a to b)))

    /** Puts one key back to its normal width and place. */
    fun reset(id: String): Board {
        // Whichever key sits in its place now goes where this one was.
        val back = seats(swaps)[id]?.let { swap(id, it) } ?: this
        return back.copy(widths = back.widths - id)
    }

    fun changed(id: String) = id in widths || swaps.any { it.first == id || it.second == id }

    /** The rows as this person arranged them. A swap needs both keys on the page, so no key can get lost. */
    fun arrange(rows: List<List<Key>>): List<List<Key>> {
        if (swaps.isEmpty() && widths.isEmpty()) return rows
        val board = rows.map { it.toMutableList() }
        fun find(id: String): Pair<Int, Int>? {
            board.forEachIndexed { r, row -> row.forEachIndexed { i, key -> if (key.id == id) return r to i } }
            return null
        }
        swaps.forEach { (a, b) ->
            val from = find(a) ?: return@forEach
            val to = find(b) ?: return@forEach
            val key = board[from.first][from.second]
            board[from.first][from.second] = board[to.first][to.second]
            board[to.first][to.second] = key
        }
        return board.map { row -> row.map { key -> widths[key.id]?.let { key.copy(grow = it) } ?: key } }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("scale", scale.toDouble()); put("left", left); put("right", right)
        put("gap", gap.toDouble()); put("round", round); put("letters", letters.toDouble())
        put("widths", JSONObject().also { o -> widths.forEach { (k, v) -> o.put(k, v.toDouble()) } })
        put("swaps", JSONArray().also { a -> swaps.forEach { (x, y) -> a.put(JSONArray().put(x).put(y)) } })
        put("reach", JSONObject().also { o -> reach.forEach { (k, v) -> o.put(k, v.toDouble()) } })
    }

    companion object {
        const val GAP = 2.5f
        const val ROUND = 9
        val WIDTHS = 0.6f..2.2f
        val GAPS = 0.5f..5f
        val ROUNDS = 0..22
        val LETTERS = 0.8f..1.35f
        const val MOST_REACH = 0.2f

        /** Reads a saved board. Every number is brought into its range, so a damaged copy cannot break typing. */
        fun of(o: JSONObject): Board {
            fun number(name: String, normal: Float, range: ClosedFloatingPointRange<Float>) =
                o.optDouble(name, normal.toDouble()).toFloat().let { if (it.isNaN()) normal else it.coerceIn(range) }
            fun numbers(name: String, range: ClosedFloatingPointRange<Float>) = buildMap {
                o.optJSONObject(name)?.let { m -> m.keys().asSequence().take(80).forEach { k -> m.optDouble(k).toFloat().let { if (!it.isNaN()) put(k, it.coerceIn(range)) } } }
            }
            val pairs = o.optJSONArray("swaps") ?: JSONArray()
            return Board(
                number("scale", 1f, KeyboardSize.SCALES), o.optInt("left").coerceIn(0, 200), o.optInt("right").coerceIn(0, 200),
                number("gap", GAP, GAPS), o.optInt("round", ROUND).coerceIn(ROUNDS), number("letters", 1f, LETTERS),
                numbers("widths", WIDTHS),
                tidy((0 until minOf(pairs.length(), 80)).mapNotNull { i -> pairs.optJSONArray(i)?.takeIf { it.length() == 2 }?.let { it.optString(0) to it.optString(1) } }),
                numbers("reach", 0f..MOST_REACH),
            )
        }

        /** The same arrangement in the fewest swaps, always written the same way. */
        fun tidy(swaps: List<Pair<String, String>>): List<Pair<String, String>> {
            val wanted = seats(swaps).filter { it.key != it.value }.toSortedMap()
            val now = wanted.keys.toMutableList()
            return buildList {
                wanted.values.forEachIndexed { i, key -> if (now[i] != key) { add(now[i] to key); now.trade(now[i], key) } }
            }
        }

        /** Which key sits in the normal place of each moved key. */
        private fun seats(swaps: List<Pair<String, String>>): Map<String, String> {
            val homes = swaps.flatMap { listOf(it.first, it.second) }.distinct()
            return homes.zip(homes.toMutableList().apply { swaps.forEach { (a, b) -> trade(a, b) } }).toMap()
        }

        private fun MutableList<String>.trade(a: String, b: String) { val i = indexOf(a); val j = indexOf(b); this[i] = b; this[j] = a }
    }
}

/** Ready-made arrangements to start from. */
enum class Preset(val label: String, val change: (Board) -> Board) {
    Big("Big keys", { it.copy(scale = 1.2f, letters = 1.15f, gap = 2f) }),
    Compact("Compact", { it.copy(scale = 0.85f, gap = 1.5f, round = 7) }),
    WideSpace("Wide space bar", { b -> b.copy(widths = b.widths + ("@Space" to 1.45f) + ("@Language" to 0.8f) + ("@Emoji" to 0.8f)) }),
    RightHand("Right hand", { it.copy(left = 76, right = 0) }),
    LeftHand("Left hand", { it.copy(left = 0, right = 76) }),
    Airy("Airy", { it.copy(gap = 4f, round = 16) }),
}

// region neighbours

/** Deeper into a key than any edge that learning looks at. */
const val FAR = 9f

enum class Side { Left, Right, Up, Down }

/** Where [b] touches [a], or null when they are not next to each other. */
fun sideOf(a: Rect, b: Rect): Side? = when {
    abs(a.top - b.top) < 1.5f -> when {
        abs(b.left - a.right) < 1.5f -> Side.Right
        abs(b.right - a.left) < 1.5f -> Side.Left
        else -> null
    }
    minOf(a.right, b.right) - maxOf(a.left, b.left) < 1.5f -> null
    abs(b.bottom - a.top) < 1.5f -> Side.Up
    abs(b.top - a.bottom) < 1.5f -> Side.Down
    else -> null
}

/** How deep [at] lies inside [a], counted from the edge it shares with [b], as a share of [a]. Negative means it is already in [b]. */
fun depth(at: Offset, a: Rect, b: Rect, side: Side): Float = when (side) {
    Side.Left -> (at.x - a.left) / a.width
    Side.Right -> (a.right - at.x) / a.width
    Side.Up -> if (at.x in b.left..b.right) (at.y - a.top) / a.height else FAR
    Side.Down -> if (at.x in b.left..b.right) (a.bottom - at.y) / a.height else FAR
}
// endregion
