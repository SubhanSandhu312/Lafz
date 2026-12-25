package com.lafz.keyboard.ime

import com.lafz.keyboard.engine.Predictor.Script

enum class Act { Shift, Delete, Enter, Space, Symbols, MoreSymbols, Letters, Emoji, Language, Ai }

/**
 * One key. [alt] opens on long press; [width] is a share of the row, and [grow] is what the user made of it.
 * [id] stays the same in every language and on the symbol pages, so a moved key is moved everywhere.
 */
data class Key(
    val text: String = "", val alt: String = "", val act: Act? = null, val width: Float = 1f,
    val id: String = act?.let { "@${it.name}" } ?: text, val grow: Float = 1f,
)

enum class Layout(val label: String, val space: String, val script: Script, val upper: Boolean, val rows: List<String>, val alts: Map<Char, String>) {
    English("EN", "English · Roman Urdu", Script.Latin, true, listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"),
        mapOf('q' to "1", 'w' to "2", 'e' to "3éèê", 'r' to "4", 't' to "5", 'y' to "6", 'u' to "7üú", 'i' to "8í", 'o' to "9öó", 'p' to "0",
            'a' to "@áàä", 's' to "#$", 'd' to "&", 'f' to "_", 'g' to "-", 'h' to "+", 'j' to "(", 'k' to ")", 'l' to "/", 'z' to "*", 'x' to "\"", 'c' to "'ç", 'v' to ":", 'b' to ";", 'n' to "!ñ", 'm' to "?")),
    Urdu("اردو", "اردو", Script.Urdu, false, listOf("قوعرتےءیہپ", "اسدفگحجکلھ", "زشچطخبنمں"),
        mapOf('و' to "ؤ", 'ر' to "ڑ", 'ت' to "ٹةۃ", 'ے' to "ۓ", 'ی' to "ئ", 'ہ' to "ۂهة", 'پ' to "ُ", 'ا' to "آأ", 'س' to "ص", 'د' to "ڈ", 'ف' to "ّ", 'گ' to "غ", 'ج' to "ض", 'ز' to "ذژظ",
            'چ' to "ث", 'ش' to "ؒ", 'ط' to "ظ", 'ء' to "ئؤ", 'ع' to "غ", 'ق' to "ْ", 'م' to "ًٰ", 'ب' to "ِ", 'ل' to "ﷲ", 'ن' to "ں", 'ح' to "ھ", 'خ' to "َ")),
    Pashto("پښتو", "پښتو", Script.Other, false, listOf("ضصثقفغعهخحجچ", "شسیبلاتنمکګ", "ځظطزرذدړوږ"),
        mapOf('ش' to "ښ", 'ی' to "يېۍئ", 'ا' to "آأ", 'ت' to "ټ", 'ن' to "ڼ", 'د' to "ډ", 'ز' to "ژ", 'ځ' to "څ", 'ب' to "پ", 'ه' to "ۀة", 'و' to "ؤ")),
    Punjabi("پنجابی", "پنجابی", Script.Other, false, listOf("قوعرتےءیہپ", "اسدفگحجکلھ", "زشچطخبنمں"),
        mapOf('و' to "ؤ", 'ر' to "ڑ", 'ت' to "ٹ", 'د' to "ڈ", 'ن' to "ݨ", 'ا' to "آ", 'س' to "ص", 'ز' to "ذژظ", 'ج' to "ض", 'چ' to "ث", 'ی' to "ئ", 'گ' to "غ", 'ط' to "ظ")),
    Sindhi("سنڌي", "سنڌي", Script.Other, false, listOf("قصيرتٿعڳوپڇچ", "اسدفگهجڪلکڱ", "زخطڀبنمڻڙش"),
        mapOf('ي' to "ئی", 'ت' to "ٽٺث", 'د' to "ڌڊڏڍ", 'ج' to "ڄڃ", 'ا' to "آ", 'ف' to "ڦ", 'ه' to "ھح", 'ب' to "ٻ", 'ز' to "ذضظ", 'ع' to "غ", 'ن' to "ڃ", 'م' to "۾", 'س' to "ص", 'و' to "ؤ", 'خ' to "ح")),
    Hindi("हिन्दी", "हिन्दी", Script.Other, false, listOf("ौैाीूबहगदजड", "ोे्िुपरकतचट", "ंमनवलसयशखछ"),
        mapOf('ौ' to "औ", 'ै' to "ऐ", 'ा' to "आअ", 'ी' to "ई", 'ू' to "ऊ", 'ब' to "भ", 'ह' to "ः", 'ग' to "घ", 'द' to "ध", 'ज' to "झञ", 'ड' to "ढड़", 'ो' to "ओ", 'े' to "ए", '्' to "ॉ", 'ि' to "इ", 'ु' to "उ",
            'प' to "फ", 'र' to "ऋृ", 'क' to "ख", 'त' to "थ", 'च' to "छ", 'ट' to "ठ", 'ं' to "ँ", 'न' to "णङ", 'स' to "ष", 'श' to "ष", 'ल' to "ळ")),
    ;

    fun keys(numberRow: Boolean, enter: String): List<List<Key>> = buildList {
        if (numberRow) add((if (script == Script.Urdu) "۱۲۳۴۵۶۷۸۹۰" else "1234567890").map { Key("$it") })
        rows.take(2).forEach { row -> add(row.map(::letter)) }
        add(buildList {
            if (upper) add(Key(act = Act.Shift, width = 1.5f))
            rows[2].forEach { add(letter(it)) }
            add(Key(act = Act.Delete, width = if (upper) 1.5f else 1.3f))
        })
        add(bottom(this@Layout, false, enter))
    }

    private fun letter(c: Char) = Key("$c", alts[c].orEmpty())

    companion object {
        private val symbols = listOf("1234567890", "@#Rs&-+()/", "*\"':;!?")
        private val symbols2 = listOf("~`|•√π÷×§∆", "£€$¢^°={}", "\\©®™%[]")

        fun symbolKeys(layout: Layout, more: Boolean, enter: String): List<List<Key>> {
            val rtl = layout.script == Script.Urdu
            val rows = if (more) symbols2 else symbols
            return listOf(
                rows[0].map { Key("$it", if (it == '0') "°" else "") },
                if (more) rows[1].map { Key("$it") } else listOf("@", "#", "Rs", "&", "_", "-", "+", "(", ")", "/").map { Key(it, if (it == "Rs") "$€£¥" else if (it == "-") "–—" else "") },
                listOf(Key(act = if (more) Act.Symbols else Act.MoreSymbols, width = 1.5f, id = "@Shift")) +
                    rows[2].map { c -> Key(if (rtl && c == '?') "؟" else if (rtl && c == ';') "؛" else "$c") } + Key(act = Act.Delete, width = 1.5f),
                bottom(layout, true, enter),
            )
        }

        private fun bottom(layout: Layout, symbols: Boolean, enter: String): List<Key> {
            val urdu = layout.script == Script.Urdu
            return listOf(
                Key(act = if (symbols) Act.Letters else Act.Symbols, width = 1.4f, id = "@Symbols"),
                Key(if (urdu) "،" else ",", alt = if (urdu) "؛:" else ";:", id = ","),
                Key(act = Act.Language, width = 1.05f),
                Key(layout.space, act = Act.Space, width = 3.7f),
                Key(if (urdu) "۔" else if (layout == Hindi) "।" else ".", alt = if (urdu) "؟!…" else "?!…", id = "."),
                Key(act = Act.Emoji, width = 1.05f),
                Key(enter, act = Act.Enter, width = 1.6f),
            )
        }
    }
}
