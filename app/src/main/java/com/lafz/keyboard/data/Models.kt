package com.lafz.keyboard.data

/** How a message should sound. [hint] is what the language model is told. */
enum class Tone(val label: String, val emoji: String, val hint: String) {
    Auto("Auto", "✨", "whatever suits the recipient and the app"),
    Formal("Formal", "👔", "formal, courteous and professional"),
    Respectful("Respectful", "🤲", "warm and deeply respectful, as one writes to an elder; in Urdu always use 'aap'"),
    Friendly("Friendly", "😊", "friendly, natural and warm"),
    Casual("Casual", "😎", "casual and relaxed, like texting a close friend"),
    Confident("Confident", "💪", "confident, direct and clear without being rude"),
    Funny("Funny", "😄", "light and witty"),
}

enum class Relation(val label: String, val emoji: String, val tone: Tone) {
    Boss("Boss", "💼", Tone.Formal),
    Teacher("Teacher", "🎓", Tone.Formal),
    Elder("Elder", "🤲", Tone.Respectful),
    Family("Family", "🏡", Tone.Friendly),
    Friend("Friend", "🧃", Tone.Casual),
    Client("Client", "🤝", Tone.Confident),
}

data class Contact(
    val id: Long = 0,
    val name: String,
    val relation: Relation,
    val tone: Tone = relation.tone,
    val language: Lang? = null,
    val notes: String = "",
)

data class Shortcut(
    val id: Long = 0,
    val trigger: String,
    val body: String,
    val pack: String = "Mine",
)

data class HistoryItem(
    val id: Long = 0,
    val time: Long,
    val action: String,
    val before: String,
    val after: String,
    val app: String,
)

data class DayStat(val day: Long, val words: Int, val actions: Int)

data class Stats(val days: List<DayStat> = emptyList(), val today: Long = 0) {
    /** Oldest first, always seven entries ending today. */
    val week: List<DayStat> = (6 downTo 0).map { back ->
        days.find { it.day == today - back } ?: DayStat(today - back, 0, 0)
    }
    val wordsThisWeek = week.sumOf { it.words }
    val totalWords = days.sumOf { it.words }

    /** Consecutive active days; today may still be empty without breaking the run. */
    val streak: Int = run {
        val active = days.filter { it.actions > 0 }.map { it.day }.toSet()
        var day = if (today in active) today else today - 1
        var count = 0
        while (day in active) { count++; day-- }
        count
    }
}

/** The seven languages and scripts from the project report. */
enum class Lang(val label: String, val native: String, val code: String, val prompt: String, val rtl: Boolean = false) {
    English("English", "English", "en", "English"),
    RomanUrdu("Roman Urdu", "Roman Urdu", "ur-Latn", "Roman Urdu (Urdu written in Latin letters, the way Pakistanis text)"),
    Urdu("Urdu", "اردو", "ur", "Urdu in Urdu script", true),
    Pashto("Pashto", "پښتو", "ps", "Pashto in its Arabic-based script", true),
    Punjabi("Punjabi", "پنجابی", "pa", "Punjabi in Shahmukhi script", true),
    Sindhi("Sindhi", "سنڌي", "sd", "Sindhi in its Arabic-based script", true),
    Hindi("Hindi", "हिन्दी", "hi", "Hindi in Devanagari script"),
}
