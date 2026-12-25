package com.lafz.keyboard.engine

/** Fancy fonts for bios: maps plain letters onto Unicode look-alikes, no network needed. */
object Fancy {
    data class Style(val name: String, val apply: (String) -> String)

    private fun shift(upper: Int, lower: Int, digit: Int? = null, fix: Map<Char, Int> = emptyMap()): (String) -> String = { s ->
        buildString {
            s.forEach { c ->
                val code = fix[c] ?: when (c) {
                    in 'A'..'Z' -> upper + (c - 'A')
                    in 'a'..'z' -> lower + (c - 'a')
                    in '0'..'9' -> digit?.plus(c - '0')
                    else -> null
                }
                if (code == null) append(c) else appendCodePoint(code)
            }
        }
    }

    private fun table(letters: String): (String) -> String {
        val map = ('a'..'z').zip(letters.codePoints().toArray().toList()).toMap()
        return { s -> buildString { s.forEach { c -> map[c.lowercaseChar()]?.let(::appendCodePoint) ?: append(c) } } }
    }

    private fun marks(mark: Char): (String) -> String = { s -> buildString { s.forEach { append(it); if (!it.isWhitespace()) append(mark) } } }

    val styles = listOf(
        Style("Bold", shift(0x1D5D4, 0x1D5EE, 0x1D7EC)),
        Style("Italic", shift(0x1D608, 0x1D622)),
        Style("Cursive", shift(0x1D4D0, 0x1D4EA)),
        Style("Serif bold", shift(0x1D400, 0x1D41A, 0x1D7CE)),
        Style("Elegant", shift(0x1D468, 0x1D482)),
        Style("Outline", shift(0x1D538, 0x1D552, 0x1D7D8, mapOf('C' to 0x2102, 'H' to 0x210D, 'N' to 0x2115, 'P' to 0x2119, 'Q' to 0x211A, 'R' to 0x211D, 'Z' to 0x2124))),
        Style("Gothic", shift(0x1D56C, 0x1D586)),
        Style("Typewriter", shift(0x1D670, 0x1D68A, 0x1D7F6)),
        Style("Bubbles", shift(0x24B6, 0x24D0, null, mapOf('0' to 0x24EA) + (1..9).associate { ('0' + it) to 0x2460 + it - 1 })),
        Style("Small caps", table("ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ")),
        Style("Wide") { s -> s.map { if (it in '!'..'~') it + 0xFEE0 else it }.joinToString("") },
        Style("Underline", marks('\u0332')),
        Style("Strike", marks('\u0336')),
        Style("Upside down") { s ->
            val map = "abcdefghijklmnopqrstuvwxyz.,?!'".zip("ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz˙'¿¡,").toMap()
            s.lowercase().reversed().map { map[it] ?: it }.joinToString("")
        },
        Style("Sparkle") { "✧･ﾟ $it ･ﾟ✧" },
    )
}

/** Emoji and GIF suggestions matched to the mood of the message. */
object Mood {
    private class Entry(words: String, val emojis: List<String>, val gif: String?) { val words = words.split(" ").toSet() }

    private val entries = listOf(
        Entry("eid ramadan ramzan mubarak iftar sehri عید رمضان مبارک", listOf("🌙", "🕌", "🤲", "✨"), "eid"),
        Entry("birthday bday salgirah cake سالگرہ", listOf("🎂", "🎉", "🎁", "🥳"), "party"),
        Entry("congrats congratulations passed won promotion kamyab proud mashallah masha", listOf("🎉", "👏", "🏆", "🥳"), "party"),
        Entry("thanks thank shukriya shukria meherbani jazakallah grateful شکریہ", listOf("🙏", "💚", "😊", "🌸"), "shukriya"),
        Entry("sorry maaf maazrat apologise apology معاف معذرت", listOf("🙏", "😔", "💐", "🥺"), "sorry"),
        Entry("love pyar mohabbat miss jaan محبت پیار", listOf("❤️", "🥰", "😘", "💕"), "love"),
        Entry("haha hahaha lol funny mazaq hans joke lmao", listOf("😂", "🤣", "😆", "💀"), "haha"),
        Entry("sad udaas dukh cry rona upset hurt اداس", listOf("😢", "💔", "🥺", "🫂"), "hug"),
        Entry("inna died death intiqal condolence passed-away انتقال", listOf("🤲", "🕊️", "🤍"), null),
        Entry("chai tea coffee doodh چائے", listOf("☕", "🫖", "😌", "🍪"), "chai"),
        Entry("food khana biryani hungry bhook pizza lunch dinner کھانا بریانی", listOf("🍛", "😋", "🍕", "🤤"), null),
        Entry("exam paper test study parhai assignment deadline submit امتحان", listOf("📚", "✍️", "😵‍💫", "🤞"), "luck"),
        Entry("luck best wishes dua duas inshallah insha دعا", listOf("🤞", "🍀", "🤲", "💪"), "luck"),
        Entry("angry gussa غصہ frustrated", listOf("😤", "😠", "🙄", "😮‍💨"), null),
        Entry("sleep neend tired thak thaka goodnight shab نیند", listOf("😴", "🌙", "🥱", "💤"), "night"),
        Entry("morning subah صبح", listOf("☀️", "🌅", "☕", "😊"), "chai"),
        Entry("cricket match babar shaheen psl کرکٹ", listOf("🏏", "🔥", "🇵🇰", "💚"), "party"),
        Entry("pakistan پاکستان", listOf("🇵🇰", "💚", "🤍", "🌙"), null),
        Entry("work meeting office project boss کام", listOf("💼", "📅", "✅", "💻"), "ok"),
        Entry("ok okay theek done sure haan yes ٹھیک", listOf("👍", "✅", "👌", "🙂"), "ok"),
        Entry("happy khush great amazing awesome zabardast khushi خوش", listOf("😄", "🤩", "✨", "🔥"), "party"),
        Entry("hello hi salam assalam aoa سلام", listOf("👋", "😊", "🌸", "🤝"), null),
    )

    private fun match(text: String): Entry? {
        val words = text.lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.isNotBlank() }.takeLast(14)
        return entries.map { e -> e to words.count { it in e.words } }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
    }

    fun emojis(text: String): List<String> = match(text)?.emojis.orEmpty()
    fun gif(text: String): String? = match(text)?.gif
}
