package com.lafz.keyboard.ime

import kotlin.math.abs

/** Where a key of another keyboard is, as shares of the picture's width. */
data class Spot(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val x get() = (left + right) / 2
    val y get() = (top + bottom) / 2
    val width get() = right - left
}

/**
 * The shape of the keyboard someone used before. Android keeps keyboards apart, so it comes either from a list of
 * well-known ones or from a screenshot. [bottom] is the last row from left to right, with widths counted in letter keys.
 */
data class OldKeyboard(
    val letters: List<String> = emptyList(),
    val bottom: List<Pair<String, Float>>,
    val shift: Float = 1.5f,
    val delete: Float = 1.5f,
    val scale: Float = 1f,
    val gap: Float = Board.GAP,
    val round: Int = Board.ROUND,
    val left: Int = 0,
    val right: Int = 0,
    val numberRow: Boolean = false,
) {
    /** The same shape made of Lafz keys. Keys only Lafz has stay where they are, a little narrower. */
    fun board(): Board {
        val rows = Layout.English.keys(false, "")
        val normal = rows.flatten().associate { it.id to it.width }
        val swaps = ArrayList<Pair<String, String>>()
        fun order(now: List<String>, wanted: List<String>) {
            if (now.toSet() != wanted.toSet() || now.size != wanted.size) return
            val at = now.toMutableList()
            wanted.forEachIndexed { i, key -> if (at[i] != key) { swaps += at[i] to key; val j = at.indexOf(key); at[j] = at[i]; at[i] = key } }
        }
        order(rows.flatten().filter { it.act == null && it.text.single().isLetter() }.map { it.id }, letters)
        val last = rows.last().map { it.id }
        val known = bottom.filter { it.first in last }.distinctBy { it.first }
        order(last.filter { id -> known.any { it.first == id } }, known.map { it.first })

        val widths = HashMap<String, Float>()
        // The third row of Lafz is ten letters long, the last one eleven units on the same length.
        fun width(id: String, inLetters: Float, share: Float) {
            val grow = Math.round(inLetters / (normal.getValue(id) * share) * 20) / 20f
            if (abs(grow - 1f) > 0.07f) widths[id] = grow.coerceIn(Board.WIDTHS)
        }
        width("@Shift", shift, 1f); width("@Delete", delete, 1f)
        known.forEach { (id, w) -> width(id, w, 10f / rows.last().sumOf { it.width.toDouble() }.toFloat()) }
        last.filter { id -> known.none { it.first == id } }.forEach { widths[it] = 0.75f }
        return Board(scale.coerceIn(KeyboardSize.SCALES), left, right, gap.coerceIn(Board.GAPS), round.coerceIn(Board.ROUNDS), widths = widths, swaps = Board.tidy(swaps))
    }

    /** Close to how these look when they are new. */
    enum class Known(val label: String, val packages: List<String>, val shape: OldKeyboard) {
        Gboard("Gboard", listOf("com.google.android.inputmethod.latin"), OldKeyboard(bottom = row("@Symbols" to 1.5f, "," to 1f, "@Emoji" to 1f, "@Space" to 4f, "." to 1f, "@Enter" to 1.5f), round = 6, gap = 2.5f)),
        SwiftKey("SwiftKey", listOf("com.touchtype.swiftkey", "com.touchtype.swiftkey.beta"), OldKeyboard(bottom = row("@Symbols" to 1.5f, "@Emoji" to 1f, "," to 1f, "@Space" to 4f, "." to 1f, "@Enter" to 1.5f), round = 4, gap = 1.5f, scale = 1.05f)),
        Samsung("Samsung", listOf("com.samsung.android.honeyboard", "com.sec.android.inputmethod"), OldKeyboard(bottom = row("@Symbols" to 1.5f, "@Language" to 1f, "," to 1f, "@Space" to 4f, "." to 1f, "@Enter" to 1.5f), round = 8, gap = 2f, scale = 0.9f, numberRow = true)),
        IPhone("iPhone", emptyList(), OldKeyboard(bottom = row("@Symbols" to 1.25f, "@Emoji" to 1.25f, "@Space" to 5f, "." to 1f, "@Enter" to 2.4f), shift = 1.3f, delete = 1.3f, round = 5, gap = 3f, scale = 1f)),
    }

    companion object {
        private fun row(vararg keys: Pair<String, Float>) = keys.toList()

        /** What the keys are called in a description of a picture. */
        val names = mapOf(
            "shift" to "@Shift", "delete" to "@Delete", "symbols" to "@Symbols", "emoji" to "@Emoji", "language" to "@Language",
            "space" to "@Space", "enter" to "@Enter", "comma" to ",", "period" to ".",
        )

        /**
         * Measures the keys found in a screenshot. [spots] uses the names above and single letters, [screen] is the width in dp.
         * Null when too little was found to trust it.
         */
        fun measure(spots: Map<String, Spot>, screen: Int, round: Int = Board.ROUND): OldKeyboard? {
            val alphabet = ('a'..'z').map { "$it" }
            val found = spots.filterValues { it.width > 0.02f && it.bottom > it.top }
            val space = found["space"] ?: return null
            // A letter that was moved into the last row says nothing about the letter rows.
            val inRows = found.filterKeys { it in alphabet }.filterValues { it.bottom < space.y }
            val letters = inRows.values.toList()
            if (letters.size < 20) return null
            val lines = letters.map { it.y }.sorted().let { ys -> ys.fold(ArrayList<ArrayList<Float>>()) { all, y -> all.apply { if (isEmpty() || y - last().last() > 0.04f) add(arrayListOf(y)) else last().add(y) } } }.map { it.average().toFloat() }
            if (lines.size != 3) return null
            val top = inRows.values.filter { abs(it.y - lines[0]) < 0.04f }.sortedBy { it.x }
            if (top.size < 8) return null
            val step = (top.last().x - top.first().x) / (top.size - 1)
            val high = (lines[2] - lines[0]) / 2
            if (step <= 0.04f || high !in 0.08f..0.3f) return null
            val gap = (step - letters.map { it.width }.average().toFloat()).coerceAtLeast(0f)
            fun units(s: Spot) = (s.width + gap) / step
            val order = inRows.entries.sortedWith(compareBy({ e -> lines.indices.minBy { abs(lines[it] - e.value.y) } }, { it.value.x })).map { it.key }
            // Letters sit half a gap from the edge. More than that is space the user made, as in one-handed typing.
            fun side(free: Float) = ((free - gap / 2) * screen).toInt().let { if (it > 14) it.coerceAtMost(110) else 0 }
            return OldKeyboard(
                letters = order.takeIf { it.size == 26 }.orEmpty(),
                bottom = found.filter { (k, s) -> k in names && abs(s.y - space.y) < high / 2 }.entries.sortedBy { it.value.x }.map { names.getValue(it.key) to units(it.value) },
                shift = found["shift"]?.let(::units) ?: 1.5f, delete = found["delete"]?.let(::units) ?: 1.5f,
                scale = Math.round(high * screen / 54f * 20) / 20f, gap = Math.round(gap * screen).coerceAtLeast(1) / 2f, round = round,
                left = side(top.first().left), right = side(1f - top.last().right),
                numberRow = found["1"]?.let { lines[0] - it.y > high * 0.6f } == true,
            )
        }
    }
}
