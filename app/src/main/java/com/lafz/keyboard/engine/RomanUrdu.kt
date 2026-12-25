package com.lafz.keyboard.engine

/**
 * On-device Roman Urdu helper: a word list with common spelling variants,
 * and letter rules for words the list does not know.
 */
class RomanUrdu(lines: Sequence<String>) {
    private val toUrdu = HashMap<String, String>()
    private val toRoman = HashMap<String, String>()
    private val variants = HashMap<String, String>()
    val words = ArrayList<String>()

    init {
        lines.map { it.trim().split("|") }.filter { it.size >= 2 }.forEach { row ->
            val (roman, urdu) = row
            words += roman
            toUrdu[roman] = urdu
            toRoman.putIfAbsent(urdu, roman)
            row.getOrNull(2)?.split(" ")?.filter { it.isNotBlank() }?.forEach { variants.putIfAbsent(it, roman) }
        }
        variants.keys.removeAll(toUrdu.keys)
    }

    fun knows(word: String) = word.lowercase().let { it in toUrdu || it in variants }

    /** The usual spelling of a word typed a different way: "kesy" becomes "kaise". */
    fun canonical(word: String): String? = variants[word.lowercase()]

    /** Share of words that are Roman Urdu. Words English also uses count for less. */
    fun looksRoman(text: String): Boolean {
        val list = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (list.isEmpty()) return false
        val hits = list.count { it !in shared && knows(it) }
        return hits >= 1 && hits * 3 >= list.size
    }

    /** Cleans spelling without touching English words. Only acts when the sentence is Roman Urdu. */
    fun tidy(text: String): String {
        if (!looksRoman(text)) return text
        return word.replace(text) { m ->
            val fixed = if (m.value.lowercase() in shared) null else canonical(m.value)
            fixed?.let { if (m.value.first().isUpperCase()) it.replaceFirstChar(Char::uppercase) else it } ?: m.value
        }
    }

    fun toUrduScript(text: String): String = word.replace(text) { m ->
        val w = m.value.lowercase()
        toUrdu[w] ?: variants[w]?.let(toUrdu::get) ?: byRule(w)
    }.replace('?', '؟').replace(',', '،')

    fun toRomanScript(text: String): String = Regex("[\\u0600-\\u06FF]+").replace(text) { m ->
        toRoman[m.value] ?: m.value.map { letters[it] ?: "" }.joinToString("")
    }

    private fun byRule(w: String): String = buildString {
        var i = 0
        while (i < w.length) {
            if (i == 0 && w[0] in "aeiou") {
                val long = w.startsWith("aa")
                append(when { long -> "آ"; w[0] == 'i' || w[0] == 'e' -> "ا"; else -> "ا" })
                if (w.startsWith("oo") || w[0] == 'o') append("و")
                if (w.startsWith("ee")) append("ی")
                i += if (w.length > 1 && w[1] == w[0]) 2 else 1
                continue
            }
            val three = w.substring(i, minOf(i + 3, w.length))
            val two = w.substring(i, minOf(i + 2, w.length))
            val last = i + 1 == w.length
            when {
                three == "chh" -> { append("چھ"); i += 3 }
                two in pairs -> { append(pairs[two]); i += 2 }
                w[i] == 'a' -> { if (last) append("ا"); i++ }
                w[i] == 'i' -> { if (last) append("ی"); i++ }
                w[i] == 'e' -> { append(if (last) "ے" else "ی"); i++ }
                w[i] == 'u' -> { if (last) append("و"); i++ }
                else -> {
                    append(singles[w[i]] ?: w[i].toString())
                    i += if (i + 1 < w.length && w[i + 1] == w[i]) 2 else 1
                }
            }
        }
    }

    private companion object {
        val word = Regex("[A-Za-z]+(?:-[A-Za-z]+)?")
        /** Spelled like Roman Urdu but far more often English. */
        val shared = setOf("the", "he", "hey", "or", "to", "is", "in", "us", "do", "be", "say", "pay", "day", "lay", "sham", "rat", "bat", "bad", "am", "ho", "hi", "main", "band", "school", "sir", "university", "even", "un", "gay", "ore", "char", "teen", "din", "log", "uni", "ms", "tab", "chal", "bs", "hen", "khan", "lie", "der")
        val pairs = mapOf(
            "aa" to "ا", "ee" to "ی", "oo" to "و", "ai" to "ی", "ay" to "ے", "au" to "و", "kh" to "خ", "gh" to "غ", "ch" to "چ", "sh" to "ش", "ph" to "پھ",
            "bh" to "بھ", "th" to "تھ", "dh" to "دھ", "jh" to "جھ", "zh" to "ژ",
        )
        val singles = mapOf(
            'b' to "ب", 'c' to "ک", 'd' to "د", 'f' to "ف", 'g' to "گ", 'h' to "ہ", 'j' to "ج", 'k' to "ک", 'l' to "ل", 'm' to "م", 'n' to "ن", 'o' to "و",
            'p' to "پ", 'q' to "ق", 'r' to "ر", 's' to "س", 't' to "ت", 'v' to "و", 'w' to "و", 'x' to "کس", 'y' to "ی", 'z' to "ز",
        )
        val letters = mapOf(
            'ا' to "a", 'آ' to "aa", 'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "t", 'ث' to "s", 'ج' to "j", 'چ' to "ch", 'ح' to "h", 'خ' to "kh", 'د' to "d", 'ڈ' to "d",
            'ذ' to "z", 'ر' to "r", 'ڑ' to "r", 'ز' to "z", 'ژ' to "zh", 'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "z", 'ط' to "t", 'ظ' to "z", 'ع' to "a", 'غ' to "gh",
            'ف' to "f", 'ق' to "q", 'ک' to "k", 'گ' to "g", 'ل' to "l", 'م' to "m", 'ن' to "n", 'ں' to "n", 'و' to "o", 'ہ' to "h", 'ھ' to "h", 'ی' to "i", 'ے' to "e",
            'ئ' to "", 'ء' to "", 'ؤ' to "o", '؟' to "?", '،' to ",", '۔' to ".",
        )
    }
}
