package com.lafz.keyboard.engine

/** Spots when the typed text describes a message instead of being one, such as "write a mail to sir about leave". */
object WriteRequest {
    private val thing = "(message|msg|text|email|e-mail|mail|letter|application|reply|note|caption|post|wish|invitation|apology|bio)"
    private val patterns = listOf(
        Regex("""^(please |plz |pls |can you |could you )?(write|draft|compose|type|make|create|generate)\b.*\b$thing\b"""),
        Regex("""^i (want|need|wanna|would like)( to)? (send|write|text|tell|ask|message|reply|inform|invite)\b"""),
        Regex("""^(please |plz |pls )?(tell|inform|remind|invite|congratulate|thank) (him|her|them|this person|my|sir|madam|ma'am|mam)\b"""),
        Regex("""\b(message|msg|mail|email|application) (likho|likh do|likhdo|likh dein|bana do|banao)\b"""),
        Regex("""\bko (bolo|kaho|batao|bata do|keh do|likho)\b"""),
    )

    fun matches(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.count { it == ' ' } >= 2 && patterns.any { it.containsMatchIn(t) }
    }
}
