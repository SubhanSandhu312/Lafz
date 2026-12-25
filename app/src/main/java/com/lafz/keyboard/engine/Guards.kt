package com.lafz.keyboard.engine

/** The "might sound rude" check. Runs on the device on every pause, so nothing is sent to find out. */
object ToneGuard {
    data class Warning(val reason: String, val words: List<String>)

    private val harsh = setOf(
        "stupid", "idiot", "idiotic", "dumb", "moron", "loser", "useless", "pathetic", "nonsense", "rubbish", "hate", "shut up", "get lost",
        "fool", "foolish", "liar", "lazy", "incompetent", "ridiculous", "disgusting", "trash", "hell", "ugly", "annoying", "worst",
        "bewakoof", "bewaqoof", "pagal", "ullu", "gadha", "gadhay", "gadhe", "kamina", "kaminay", "kamine", "jahil", "ghatiya", "bakwas", "bakwaas", "faltu",
        "nikamma", "nikammay", "nalaiq", "badtameez", "batameez", "jhoota", "jhootay", "dafa ho", "dafa", "chup kar", "chup karo", "bheja fry", "fazool", "manhoos",
        "بیوقوف", "بے وقوف", "پاگل", "گدھا", "گدھے", "کمینہ", "کمینے", "جاہل", "گھٹیا", "بکواس", "فالتو", "نکما", "نالائق", "بدتمیز", "جھوٹا", "دفع",
    )
    private val pushy = setOf(
        "asap", "right now", "do it now", "i told you", "how many times", "whats wrong with you", "what is wrong with you", "your problem", "dont you understand",
        "hurry up", "answer me", "why havent you", "why didnt you", "i dont care", "not my problem", "as i said", "send it now", "reply now", "you always", "you never",
        "jaldi karo", "kitni baar", "kitni dafa", "samajh nahi aati", "jawab do", "abhi karo", "tumhara masla", "mujhe parwah nahi", "tum hamesha", "tum kabhi",
        "فوراً کرو", "کتنی بار", "جواب دو", "سمجھ نہیں آتی",
    )

    fun check(text: String): Warning? {
        if (text.length < 4) return null
        val clean = " " + text.lowercase().replace("'", "").replace("’", "").replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim() + " "
        val hits = harsh.filter { " $it " in clean }
        if (hits.isNotEmpty()) return Warning("“${hits.first()}” may hurt the reader", hits)
        val pushes = pushy.filter { " $it " in clean }
        if (pushes.isNotEmpty()) return Warning("“${pushes.first()}” can sound pushy", pushes)
        val words = text.split(Regex("\\s+")).filter { w -> w.count { it in 'A'..'Z' } >= 3 && w.none { it in 'a'..'z' } }
        if (words.size >= 3) return Warning("Capital letters read like shouting", words)
        if ("!!!" in text || "???" in text) return Warning("That much punctuation can feel angry", listOf("!!!"))
        return null
    }
}

/** Flags suspicious links and messages the moment they are copied, before anyone taps them. */
object ScamGuard {
    enum class Level { Safe, Careful, Danger }
    data class Report(val level: Level, val reasons: List<String>)

    private val url = Regex("""(?:https?://|www\.)[^\s<>"]+|\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|net|org|pk|info|xyz|top|click|link|live|site|online|shop|icu|cc|tk|ml|ga|cf|gq|buzz|ly|gd|me|co)(?:/[^\s<>"]*)?""", RegexOption.IGNORE_CASE)
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.ly", "is.gd", "cutt.ly", "rb.gy", "shorturl.at", "goo.gl", "ow.ly", "rebrand.ly", "tiny.cc")
    private val riskyEndings = setOf("xyz", "top", "click", "icu", "tk", "ml", "ga", "cf", "gq", "buzz", "live", "site", "online", "cc")
    private val brands = mapOf(
        "hbl" to "hbl.com", "ubl" to "ubldigital.com", "meezan" to "meezanbank.com", "easypaisa" to "easypaisa.com.pk", "jazzcash" to "jazzcash.com.pk",
        "bisp" to "bisp.gov.pk", "ehsaas" to "pass.gov.pk", "paypal" to "paypal.com", "whatsapp" to "whatsapp.com", "facebook" to "facebook.com",
        "instagram" to "instagram.com", "netflix" to "netflix.com", "amazon" to "amazon.com", "daraz" to "daraz.pk", "google" to "google.com",
        "apple" to "apple.com", "microsoft" to "microsoft.com", "nadra" to "nadra.gov.pk", "leopards" to "leopardscourier.com", "tcs" to "tcsexpress.com",
    )
    private class Cue(val weight: Int, val reason: String, pattern: String) { val regex = Regex(pattern, RegexOption.IGNORE_CASE) }
    private val cues = listOf(
        Cue(3, "Asks for a secret code or PIN", """(share|send|tell|bata|bhej|forward|provide)\w*[^.]{0,40}\b(otp|m?pin|password|cvv|cnic|(verification|security|login|sms|whatsapp|\d.?digit) code)\b|\b(otp|m?pin|cvv|code)\b[^.]{0,20}(bata|bhej)"""),
        Cue(2, "Promises a prize or free money", """\b(won|winner|lottery|prize|inaam|inam|jeet|jeeta|mubarak ho aap|free (iphone|gift|cash|recharge)|lucky draw|cash reward|qura andazi)\b"""),
        Cue(2, "Threatens to block an account", """(account|card|sim|number)[^.]{0,40}(block|suspend|band|deactivat|expire|restrict)"""),
        Cue(2, "Uses a known aid-programme trick", """\b(bisp|ehsaas|benazir|jeeto pakistan|imdad|8171)\b[^.]{0,80}(call|click|send|contact|rabta|register|rs|rupees|https?)"""),
        Cue(1, "Pushes you to act fast", """\b(urgent|immediately|within 24 hours|act now|last chance|foran|abhi call|expires today)\b"""),
        Cue(1, "Asks you to verify or log in through a message", """\b(verify|confirm|update)\b[^.]{0,30}\b(account|details|identity|information|payment)\b"""),
        Cue(2, "Asks for money or a fee first", """(processing|registration|delivery|customs|advance) (fee|charges|payment)|send (rs|pkr|money)|easyload"""),
        Cue(1, "Offers easy earnings", """earn (rs|pkr|\$|\d|daily|money)|work from home[^.]{0,40}(rs|pkr|\d)|guaranteed (profit|income|return)|double your"""),
    )

    fun links(text: String): List<String> = url.findAll(text).map { it.value.trimEnd('.', ',', ')') }.toList()

    fun check(text: String): Report {
        var score = 0
        val reasons = linkedSetOf<String>()
        fun add(points: Int, why: String) { if (reasons.add(why)) score += points }

        for (link in links(text)) {
            val host = link.lowercase().substringAfter("://").removePrefix("www.").substringBefore('/').substringBefore('?').substringBefore(':')
            val plain = host.replace('0', 'o').replace('1', 'l').replace("rn", "m").replace('3', 'e').replace('5', 's')
            when {
                host.matches(Regex("""\d+(\.\d+){3}""")) -> add(3, "Link goes to a bare number address")
                '@' in link.substringAfter("://").substringBefore('/') -> add(3, "Link hides its real address")
                "xn--" in host -> add(3, "Link uses look-alike letters")
                host in shorteners -> add(2, "Short link hides where it leads")
            }
            brands.forEach { (brand, real) ->
                val official = host == real || host.endsWith(".$real")
                val label = Regex("(^|[.-])$brand(?=[.-]|bank|pk|pay|login|secure|verify|help|gift|$)")
                if (!official && host != brand + "." + host.substringAfterLast('.') && (label.containsMatchIn(host) || label.containsMatchIn(plain))) {
                    add(3, "Pretends to be ${brand.replaceFirstChar(Char::uppercase)}")
                } else if (!official && host != plain && plain == real) add(3, "Pretends to be ${brand.replaceFirstChar(Char::uppercase)}")
            }
            if (host.substringAfterLast('.') in riskyEndings) add(2, "Uses a web address ending scammers favour")
            if (link.startsWith("http://", true)) add(1, "Link is not secure")
        }
        cues.forEach { if (it.regex.containsMatchIn(text)) add(it.weight, it.reason) }
        val level = when { score >= 4 -> Level.Danger; score >= 2 -> Level.Careful; else -> Level.Safe }
        return Report(level, reasons.toList())
    }
}
