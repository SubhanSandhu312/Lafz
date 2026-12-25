package com.lafz.keyboard.engine

/** Word suggestions and gentle autocorrect from bundled frequency lists plus the user's own words. */
class Predictor(english: List<String>, urdu: List<String>, val roman: RomanUrdu, private val learned: () -> Map<String, Int> = { emptyMap() }) {
    private class Lexicon(words: List<String>) {
        val rank = HashMap<String, Int>(words.size * 2).apply { words.forEachIndexed { i, w -> putIfAbsent(w, i) } }
        val sorted = words.distinct().sorted()

        fun prefix(p: String, limit: Int): List<String> {
            var i = sorted.binarySearch(p).let { if (it < 0) -it - 1 else it }
            val found = ArrayList<String>()
            while (i < sorted.size && sorted[i].startsWith(p)) found += sorted[i++]
            return found.sortedBy { rank[it] }.take(limit)
        }
    }

    private val en = Lexicon(english)
    private val ur = Lexicon(urdu)
    private val ro = Lexicon(roman.words)

    fun known(word: String): Boolean = word.lowercase().let { it in en.rank || it in ur.rank || roman.knows(it) || it in learned() }

    fun suggest(before: String, script: Script): List<String> {
        val current = before.takeLastWhile { isWordChar(it) }
        val context = before.dropLast(current.length).trimEnd()
        if (current.isEmpty()) return next(context, script)
        val key = current.lowercase()
        val list = LinkedHashSet<String>()
        if (script == Script.Urdu) {
            list += ur.prefix(key, 5)
        } else if (script == Script.Latin) {
            learned().filter { it.key.startsWith(key) && it.key != key && it.value > 1 }.entries.sortedByDescending { it.value }.take(1).forEach { list += it.key }
            val romanFirst = roman.looksRoman(context.takeLast(60))
            roman.canonical(key)?.takeIf { romanFirst || key !in en.rank }?.let { list += it }
            fixed[key]?.let { list += it }
            val a = if (romanFirst) ro.prefix(key, 3) else en.prefix(key, 3)
            val b = if (romanFirst) en.prefix(key, 2) else ro.prefix(key, 1)
            list += a; list += b
            if (list.count { it != key } < 2 && key.length > 2) list += near(key).take(2)
        }
        list -= key
        val shape: (String) -> String = when {
            current.length > 1 && current.all { it.isUpperCase() } -> { s -> s.uppercase() }
            current.first().isUpperCase() -> { s -> s.replaceFirstChar(Char::uppercase) }
            else -> { s -> if (s == "i" || s.startsWith("i'")) s.replaceFirstChar(Char::uppercase) else s }
        }
        return list.map(shape).distinct().take(3)
    }

    /** Returns a replacement only when it is very likely a slip, and never inside Roman Urdu. */
    fun autocorrect(word: String, context: String): String? {
        val key = word.lowercase()
        fixed[key]?.let { return match(word, it) }
        if (key.length < 4 || known(key) || word.drop(1).any { it.isUpperCase() } || !key.all { it in 'a'..'z' }) return null
        if (roman.looksRoman(context.takeLast(60))) return null
        val best = near(key).firstOrNull() ?: return null
        return if (en.rank.getValue(best) < 4000) match(word, best) else null
    }

    private fun match(typed: String, fix: String) =
        if (typed.first().isUpperCase() || fix.startsWith("i'") || fix == "i") fix.replaceFirstChar(Char::uppercase) else fix

    /** Dictionary words one edit away. Swapped letters and neighbouring keys rank first. */
    private fun near(word: String): List<String> {
        val found = HashMap<String, Int>()
        fun offer(w: String, cost: Int) { en.rank[w]?.let { r -> found.merge(w, r * cost) { a, b -> minOf(a, b) } } }
        for (i in 0..word.length) {
            if (i < word.length) offer(word.removeRange(i, i + 1), 2)
            if (i + 1 < word.length) offer(word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2), 1)
            for (c in 'a'..'z') {
                if (i < word.length && c != word[i]) offer(word.substring(0, i) + c + word.substring(i + 1), if (c in neighbours[word[i]].orEmpty()) 1 else 5)
                offer(word.substring(0, i) + c + word.substring(i), 2)
            }
        }
        return found.entries.sortedBy { it.value }.map { it.key }.filter { it.length > 2 }
    }

    private fun next(context: String, script: Script): List<String> {
        val last = context.takeLastWhile { isWordChar(it) }.lowercase()
        val fresh = context.isEmpty() || context.last() in ".!?؟۔\n"
        return when (script) {
            Script.Urdu -> if (fresh) listOf("السلام علیکم", "میں", "آپ") else nextUrdu[last] ?: listOf("ہے", "میں", "اور")
            Script.Latin -> if (fresh) listOf("I", "Assalam", "Thank") else nextLatin[last]
                ?: if (roman.looksRoman(context.takeLast(60))) listOf("hai", "aur", "ka") else listOf("the", "and", "to")
            Script.Other -> emptyList()
        }
    }

    enum class Script { Latin, Urdu, Other }

    companion object {
        fun isWordChar(c: Char) = c.isLetter() || c == '\'' || c == '’' || Character.getType(c) == Character.NON_SPACING_MARK.toInt()

        private val fixed = mapOf(
            "i" to "i", "im" to "i'm", "ive" to "i've", "dont" to "don't", "cant" to "can't", "wont" to "won't", "didnt" to "didn't", "doesnt" to "doesn't", "isnt" to "isn't",
            "wasnt" to "wasn't", "arent" to "aren't", "couldnt" to "couldn't", "wouldnt" to "wouldn't", "shouldnt" to "shouldn't", "havent" to "haven't", "hasnt" to "hasn't",
            "youre" to "you're", "theyre" to "they're", "thats" to "that's", "whats" to "what's", "lets" to "let's", "teh" to "the", "adn" to "and", "recieve" to "receive",
            "becuase" to "because", "beacuse" to "because", "definately" to "definitely", "seperate" to "separate", "tommorow" to "tomorrow", "tomorow" to "tomorrow", "wich" to "which",
            "alot" to "a lot", "untill" to "until", "occured" to "occurred", "goverment" to "government", "enviroment" to "environment", "taht" to "that", "thier" to "their", "freind" to "friend",
        )
        private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        private val neighbours: Map<Char, Set<Char>> = buildMap {
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { i, c ->
                    put(c, buildSet {
                        for (dr in -1..1) rows.getOrNull(r + dr)?.let { other -> for (di in -1..1) other.getOrNull(i + di)?.let(::add) }
                    } - c)
                }
            }
        }
        private val nextLatin = mapOf(
            "i" to listOf("am", "have", "will"), "thank" to listOf("you", "God", "everyone"), "you" to listOf("are", "can", "have"), "how" to listOf("are", "is", "much"),
            "are" to listOf("you", "we", "they"), "can" to listOf("you", "we", "I"), "will" to listOf("be", "you", "send"), "good" to listOf("morning", "luck", "night"),
            "see" to listOf("you", "it", "the"), "let" to listOf("me", "us", "it"), "please" to listOf("send", "let", "find"), "happy" to listOf("birthday", "Eid", "to"), "the" to listOf("best", "same", "first"),
            "am" to listOf("not", "going", "sorry"), "is" to listOf("the", "not", "it"), "to" to listOf("the", "be", "you"), "in" to listOf("the", "my", "a"), "of" to listOf("the", "my", "course"),
            "assalam" to listOf("o", "alaikum", "u"), "o" to listOf("alaikum", "Alaikum", "ke"), "main" to listOf("ne", "theek", "abhi"), "aap" to listOf("kaise", "ka", "ko"), "kaise" to listOf("hain", "ho", "karein"),
            "kya" to listOf("haal", "aap", "hai"), "haal" to listOf("hai", "hain", "chaal"), "theek" to listOf("hai", "hoon", "ho"), "eid" to listOf("mubarak", "ki", "par"), "bohat" to listOf("shukriya", "acha", "zyada"),
            "mujhe" to listOf("nahi", "pata", "bhi"), "nahi" to listOf("hai", "pata", "ho"), "kal" to listOf("milte", "tak", "subah"), "allah" to listOf("hafiz", "ka", "aap"), "ho" to listOf("gaya", "raha", "sakta"),
            "pata" to listOf("nahi", "hai", "chala"), "inshallah" to listOf("kal", "zaroor", "jaldi"), "kar" to listOf("raha", "rahi", "do"), "dear" to listOf("Sir", "Madam", "all"), "miss" to listOf("you", "the", "it"),
        )
        private val nextUrdu = mapOf(
            "آپ" to listOf("کیسے", "کا", "کو"), "میں" to listOf("نے", "ٹھیک", "ہوں"), "کیا" to listOf("حال", "آپ", "ہے"), "شکریہ" to listOf("آپ", "بہت", "جناب"), "ٹھیک" to listOf("ہے", "ہوں", "ہیں"),
            "کیسے" to listOf("ہیں", "ہو", "کریں"), "عید" to listOf("مبارک", "کی", "پر"), "اللہ" to listOf("حافظ", "کا", "آپ"), "بہت" to listOf("شکریہ", "اچھا", "زیادہ"), "نہیں" to listOf("ہے", "ہوں", "معلوم"),
        )
    }
}
