package com.lafz.keyboard.ime

import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.ClipboardList
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.HeartHandshake
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.ScanText
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.SpellCheck
import com.composables.icons.lucide.SquareSlash
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.WandSparkles
import com.lafz.keyboard.ai.Area
import com.lafz.keyboard.ai.Choice
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.ui.screens.toolIcon
import com.lafz.keyboard.ui.theme.skins

/**
 * One tool on the keyboard. Most wait above the keys while the text is typed in the app itself, and run when Go is pressed.
 * An [instant] tool has nothing to type for, so it opens at once.
 */
class KeyTool(
    val id: String,
    val name: String,
    val about: String,
    val icon: ImageVector,
    val area: Area,
    /** What to type, shown while the field is still empty. */
    val hint: String = "",
    val choices: List<Choice> = emptyList(),
    /** Follows the chosen person and tone. */
    val personal: Boolean = false,
    val optional: Boolean = false,
    val instant: Boolean = false,
)

object Belt {
    /** What a written message can come out in, whatever language the idea was typed in. */
    val writeLanguages = listOf(Lang.English, Lang.RomanUrdu, Lang.Urdu)
    private val writeIn = Choice("Language", writeLanguages.map { it.label })

    /** Names and notes short enough for a key. The longer ones belong to the app's own pages. */
    private val short = mapOf(
        "explain" to ("Explain" to "simple words"), "simplify" to ("Simplify" to "or paraphrase"), "assignment" to ("Assignment" to "outline, intro"),
        "math" to ("Maths" to "with steps"), "cv" to ("CV lines" to "or cover letter"), "linkedin" to ("LinkedIn" to "post, comment"),
        "subject" to ("Subject line" to "for an email"), "meeting" to ("To-do list" to "from notes"), "shayari" to ("Shayari" to "by mood"),
        "occasion" to ("Occasions" to "Eid, wedding"), "translate" to ("Convert" to "7 languages"), "caption" to ("Caption" to "and hashtags"),
        "bio" to ("Bio" to "about you"), "emoji" to ("Emojis" to "to and from"),
        "codefix" to ("Fix code" to "errors, logic"), "codewrite" to ("Write code" to "only the code"), "codeexplain" to ("Explain code" to "step by step"),
    )

    val all: List<KeyTool> = listOf(
        KeyTool("write", "Write for me", "from your idea", Lucide.Sparkles, Area.Writing, "Type your idea: tell sir I will be late", listOf(writeIn), personal = true),
        KeyTool("rewrite", "Rewrite", "3 versions", Lucide.WandSparkles, Area.Writing, "Type your message, then press Go", personal = true),
        KeyTool("fix", "Fix", "and explain", Lucide.SpellCheck, Area.Writing, "Type the sentence to correct"),
        KeyTool("soften", "Soften", "kinder words", Lucide.HeartHandshake, Area.Writing, "Type what you want to say more kindly", personal = true),
        KeyTool("roman", "Roman Urdu", "tidy spelling", Lucide.PenLine, Area.Writing, "Type in Roman Urdu, then press Go"),
        KeyTool("scam", "Scam check", "link or message", Lucide.ShieldAlert, Area.Writing, "Paste the message or link to check"),
    ) + Tools.all.map { t ->
        val (name, about) = short[t.id] ?: (t.title to t.about)
        KeyTool(t.id, name, about, toolIcon(t.id), t.area, t.hint, t.choices, optional = t.inputOptional)
    } + listOf(
        KeyTool("fonts", "Fancy fonts", "15 styles", Lucide.Type, Area.Social, instant = true),
        KeyTool("look", "Keyboard look", "${skins.size} styles", Lucide.Palette, Area.Writing, instant = true),
        KeyTool("board", "My keyboard", "move, resize", Lucide.Keyboard, Area.Writing, instant = true),
        KeyTool("units", "Units, money", "opens Lafz", Lucide.Coins, Area.Students, instant = true),
        KeyTool("read", "Read aloud", "what you typed", Lucide.Volume2, Area.Writing, instant = true),
        KeyTool("clipboard", "Clipboard", "recent copies", Lucide.ClipboardList, Area.Writing, instant = true),
        KeyTool("templates", "Templates", "your shortcuts", Lucide.SquareSlash, Area.Writing, instant = true),
        KeyTool("scan", "Scan", "opens Lafz", Lucide.ScanText, Area.Writing, instant = true),
    )

    /** The favourites until the user picks their own. */
    val starters = listOf("write", "rewrite", "fix", "soften", "translate", "roman")

    fun find(id: String) = all.find { it.id == id }
}

/** The tool waiting above the keys, with one picked option for each of its choices. */
data class Armed(val tool: KeyTool, val picks: List<String>)
