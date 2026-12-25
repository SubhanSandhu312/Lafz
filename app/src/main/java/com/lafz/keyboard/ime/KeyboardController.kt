package com.lafz.keyboard.ime

import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ai.AiException
import com.lafz.keyboard.ai.Correction
import com.lafz.keyboard.ai.LafzAi
import com.lafz.keyboard.ai.ToneCheck
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.ai.Versions
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Shortcut
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.engine.Mood
import com.lafz.keyboard.engine.Predictor
import com.lafz.keyboard.engine.Quick
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.engine.SensitiveGuard
import com.lafz.keyboard.engine.Tap
import com.lafz.keyboard.engine.ToneGuard
import com.lafz.keyboard.engine.WriteRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the keyboard needs from the app it types into. The real one wraps an InputConnection. */
interface Editor {
    fun before(count: Int): String
    fun after(count: Int): String
    fun selected(): String
    fun commit(text: String)
    fun delete(count: Int)
    fun deleteKey()
    fun enter()
    fun moveCursor(by: Int)
    /** Where the cursor, or the end of the selection, is in the whole text. -1 when the app does not say. */
    fun cursor(): Int
    fun select(from: Int, to: Int)
    /** Deletes this many characters before [end], whatever is highlighted now. */
    fun wipe(end: Int, count: Int)
    /** Replaces the selection, or the whole field when nothing is selected. [reach] is how far it looks on each side of the cursor. */
    fun replace(text: String, reach: Int = NEAR)
    fun sendGif(name: String): Boolean
    fun tap(heavy: Boolean = false)
    fun open(route: String)
    fun hide()
    fun speak(text: String)
    /** Stops reading aloud. */
    fun hush()
}

/** Letters read on each side of the cursor. Code may be longer than a message. */
const val NEAR = 4_000
const val FULL = 12_000

enum class Panel { Keys, Ai, Emoji, Clipboard, Voice, Languages, Fonts, Templates, Result, Resize, Tools, Looks }
enum class Shift { Off, Once, Lock }

sealed interface Hint {
    data class Word(val text: String) : Hint
    data class Emoji(val text: String) : Hint
    data class Gif(val name: String) : Hint
    data class Answer(val answer: Quick.Answer) : Hint
    data class Template(val shortcut: Shortcut) : Hint
    /** The text describes a message, so offer to write it. */
    data object Write : Hint
}

sealed interface Banner {
    data class Rude(val warning: ToneGuard.Warning) : Banner
    data class Scam(val report: ScamGuard.Report) : Banner
    data class Copied(val text: String) : Banner
    data class Undo(val label: String, val previous: String, val wiped: Boolean = false, val reach: Int = NEAR) : Banner
    /** A small change that should prevent slips. */
    data object Offer : Banner
    /** The change has been tried long enough to decide. */
    data object Judge : Banner
    data class Update(val name: String) : Banner
    data class Info(val text: String, val route: String? = null) : Banner
}

sealed interface Result {
    val source: String
    data class Rewrites(override val source: String, val versions: Versions) : Result
    data class Fixes(override val source: String, val correction: Correction) : Result
    data class Softer(override val source: String, val check: ToneCheck) : Result
    data class Options(override val source: String, val title: String, val options: List<String>, val insert: Boolean = false, val labels: List<String> = emptyList()) : Result
    data class Reading(override val source: String, val title: String, val body: String, val insert: Boolean = true) : Result
    /** Only [code] goes into the app. [notes] say what was wrong. */
    data class Code(override val source: String, val title: String, val code: String, val notes: String = "") : Result
    data class Failed(override val source: String, val message: String) : Result
}

/** All keyboard behaviour, free of Android views so it can be tested on its own. */
class KeyboardController(private val graph: Graph, private val editor: Editor, private val scope: CoroutineScope) {
    private val prefs get() = graph.settings.now

    var layout by mutableStateOf(Layout.English)
    var symbols by mutableStateOf(0)
    var shift by mutableStateOf(Shift.Off)
    private var page by mutableStateOf(Panel.Keys)
    /** The page shown above or instead of the keys. Leaving a page also stops reading aloud. */
    var panel: Panel
        get() = page
        set(next) {
            if (next != page) editor.hush()
            page = next
        }
    /** Tools instead of suggestions in the top bar while typing. The next typed letter brings suggestions back. */
    var tools by mutableStateOf(false)
        private set
    var hints by mutableStateOf<List<Hint>>(emptyList())
        private set
    var banner by mutableStateOf<Banner?>(null)
    var sensitive by mutableStateOf<SensitiveGuard.Reason?>(null)
        private set
    var mode by mutableStateOf(AppMode.General)
        private set
    var contact by mutableStateOf<Contact?>(null)
        private set
    var tone by mutableStateOf(Tone.Auto)
    var busy by mutableStateOf<String?>(null)
        private set
    var result by mutableStateOf<Result?>(null)
    private var fieldEnter by mutableStateOf("")
    /** While a tool waits, Enter runs it. Otherwise an unfinished idea could be sent to someone. */
    val enterLabel get() = if (armed != null && fieldEnter.isNotEmpty()) "Go" else fieldEnter
    /** The tool waiting for text. It runs only when Go is pressed. */
    var armed by mutableStateOf<Armed?>(null)
        private set
    /** The all tools page is choosing favourites instead of starting a tool. */
    var editing by mutableStateOf(false)
        private set
    /** The AI page should open at the people and tones. */
    var peopleFirst = false
        private set
    var typing by mutableStateOf(false)
        private set
    /** Words highlighted by the slide on backspace. They go when the finger lifts. */
    var marked by mutableIntStateOf(0)
        private set
    /** Recent copies, newest first. Memory only: nothing here is ever written to storage. */
    val clips = mutableStateListOf<String>()

    private var pkg = ""
    private var multiline = false
    private var learn = true
    private var lastFix: Pair<String, String>? = null
    private var lastSpace = 0L
    private var pause: Job? = null
    private var hinting: Job? = null
    private var work: Job? = null
    private var dismissedText = ""
    private var wipeFrom: String? = null
    private var span: Span? = null

    fun start(info: EditorInfo?) {
        val switched = info?.packageName.orEmpty() != pkg
        pkg = info?.packageName.orEmpty()
        sensitive = SensitiveGuard.check(info, prefs.blockedApps)
        learn = sensitive == null
        mode = AppMode.of(pkg, info?.inputType ?: 0)
        contact = graph.contactFor(pkg)
        if (switched) { tone = Tone.Auto; armed = null }
        if (sensitive != null) armed = null
        val action = info?.imeOptions ?: 0
        multiline = action and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        fieldEnter = if (multiline) "" else when (action and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> ""
        }
        cancelWork()
        dropSelection()
        tools = false
        symbols = 0
        result = null
        banner = null
        lastFix = null
        panel = if (prefs.voiceFirst && sensitive == null) Panel.Voice else Panel.Keys
        if (shift != Shift.Lock) shift = Shift.Off
        graph.boards.learner.forget()
        refresh()
        if (sensitive == null && prefs.onboarded) askSomething()
    }

    /** At most one question above the keys, and only when the keyboard opens: never in the middle of a sentence. */
    private fun askSomething() {
        val boards = graph.boards
        scope.launch { graph.account.catchUp() }
        scope.launch {
            withContext(Dispatchers.Default) { boards.look() }
            if (banner == null && !typing && boards.mayAsk) {
                if (boards.judges) banner = Banner.Judge else if (boards.asks) banner = Banner.Offer
                if (banner != null) boards.asked()
            }
            graph.updates.tick { release -> if (banner == null && !typing) { banner = Banner.Update(release.name); true } else false }
        }
    }

    fun tryOffer() { graph.boards.tryOffer(); banner = Banner.Info("Done. Type as always. I will ask you in a day.", "board") }
    fun keepTrial() { graph.boards.keepTrial(); banner = Banner.Info("Kept, and saved in your versions.", "board") }
    fun endTrial() { graph.boards.endTrial(); banner = Banner.Info("Your keys are back as they were.") }
    fun update() { banner = null; open("update/now") }

    // region typing

    /** Where a letter was touched. In password fields and on the symbol pages nothing is looked at. */
    fun touched(tap: Tap) { if (learn && prefs.learnTyping && symbols == 0) graph.boards.learner.tap(tap) }

    fun press(key: Key) {
        when (key.act) {
            null -> type(key.text)
            Act.Shift -> shift = when (shift) { Shift.Off -> Shift.Once; Shift.Once -> Shift.Lock; Shift.Lock -> Shift.Off }
            Act.Delete -> backspace()
            Act.Enter -> if (armed != null && fieldEnter.isNotEmpty()) go() else { endWord(); editor.enter(); refresh() }
            Act.Space -> space()
            Act.Symbols -> symbols = 1
            Act.MoreSymbols -> symbols = 2
            Act.Letters -> symbols = 0
            Act.Emoji -> show(Panel.Emoji)
            Act.Language -> show(Panel.Languages)
            Act.Ai -> show(Panel.Ai)
        }
    }

    fun type(text: String) {
        val out = if (shift != Shift.Off && layout.upper && symbols == 0) text.uppercase() else text
        if (out.length == 1 && !Predictor.isWordChar(out[0]) && out[0] != '/' && !out[0].isDigit()) endWord()
        editor.commit(out)
        if (shift == Shift.Once) shift = Shift.Off
        lastFix = null
        tools = false
        dropPassing()
        refresh()
    }

    private fun space() {
        tools = false
        dropPassing()
        val now = System.currentTimeMillis()
        val before = editor.before(80)
        val token = before.takeLastWhile { !it.isWhitespace() }
        graph.store.shortcuts.value.find { it.trigger == token.lowercase() }?.let { return expand(it) }
        if (now - lastSpace < 350 && before.endsWith(" ") && before.dropLast(1).lastOrNull()?.isLetterOrDigit() == true) {
            editor.delete(1)
            editor.commit(if (layout.script == Predictor.Script.Urdu) "۔ " else ". ")
            lastSpace = 0
        } else {
            endWord()
            editor.commit(" ")
            lastSpace = now
            if (symbols != 0) symbols = 0
        }
        refresh()
    }

    /** Corrects and remembers the word that was just finished. */
    private fun endWord() {
        lastFix = null
        if (!learn) return
        val before = editor.before(80)
        val word = before.takeLastWhile { Predictor.isWordChar(it) }
        if (word.isEmpty() || before.dropLast(word.length).lastOrNull() in listOf('@', '/', '.', '#')) return
        val predictor = graph.predictor
        val fix = if (prefs.autocorrect && layout == Layout.English) predictor.autocorrect(word, before.dropLast(word.length)) else null
        if (fix != null && fix != word) {
            editor.delete(word.length)
            editor.commit(fix)
            lastFix = word to fix
            graph.boards.learner.fixed(word, fix)
        } else if (word.length in 3..20 && !predictor.known(word) || word.lowercase() in graph.store.words.value) {
            graph.store.learnWord(word.lowercase())
        }
    }

    private fun backspace() {
        val fix = lastFix
        if (fix != null && editor.before(fix.second.length + 1).startsWith(fix.second)) {
            // First backspace after a correction puts back exactly what was typed.
            editor.delete(fix.second.length + 1)
            editor.commit(fix.first)
            lastFix = null
            graph.boards.learner.forget()
        } else {
            if (learn && prefs.learnTyping) graph.boards.learner.back(if (editor.selected().isEmpty()) editor.before(1).lastOrNull() else null)
            editor.deleteKey()
        }
        refresh()
    }

    /** Backspace is being held. Undo should also bring back letters deleted before the slide began. */
    fun startWipe() { wipeFrom = wholeText() }

    /** A finger slides left from backspace: highlights this many words before the cursor. Nothing is deleted yet. */
    fun selectWords(count: Int) {
        if (wipeFrom == null) startWipe()
        val s = span ?: Span(editor.cursor(), editor.before(4000) + editor.selected()).also { span = it }
        val (words, chars) = wordsBack(s.text, count)
        if (words == marked) return
        s.chars = chars
        marked = words
        if (s.end >= 0) editor.select(s.end - chars, s.end)
        editor.tap()
    }

    /** The finger is up, so the highlighted words go. It is easy to take too many, so they can be brought back. */
    fun endWipe() {
        val previous = wipeFrom ?: return
        val s = span
        val words = marked
        dropSelection()
        if (s != null) editor.wipe(s.end, s.chars)
        lastFix = null
        graph.boards.learner.forget()
        if (words > 1 && sensitive == null) {
            val offer = Banner.Undo("$words words deleted", previous, wiped = true)
            banner = offer
            // It covers the AI key, so it does not stay for long.
            scope.launch { delay(6000); if (banner === offer) banner = null }
        }
        refresh()
    }

    /** The keyboard goes away in the middle of a slide: keep every word. */
    fun cancelWipe() {
        span?.let { if (it.end >= 0) editor.select(it.end, it.end) }
        dropSelection()
    }

    private fun dropSelection() {
        wipeFrom = null
        span = null
        marked = 0
    }

    /** Banners that typing on answers by itself. */
    private fun dropPassing() {
        val b = banner
        if (b is Banner.Offer || b is Banner.Judge || b is Banner.Update || (b as? Banner.Undo)?.wiped == true) banner = null
    }

    fun use(hint: Hint) {
        editor.tap()
        dropPassing()
        when (hint) {
            is Hint.Word -> {
                val current = editor.before(40).takeLastWhile { Predictor.isWordChar(it) }
                graph.boards.learner.fixed(current, hint.text)
                graph.boards.learner.forget()
                editor.delete(current.length)
                editor.commit(hint.text + " ")
                if (shift == Shift.Once) shift = Shift.Off
            }
            is Hint.Emoji -> editor.commit(hint.text)
            is Hint.Gif -> sendGif(hint.name)
            is Hint.Answer -> {
                val typed = hint.answer.matched
                if (editor.before(typed.length) == typed) editor.delete(typed.length)
                editor.commit(hint.answer.value + " ")
            }
            is Hint.Template -> return expand(hint.shortcut)
            is Hint.Write -> return pick(Belt.find("write")!!)
        }
        refresh()
    }

    fun expand(shortcut: Shortcut) {
        val token = editor.before(40).takeLastWhile { !it.isWhitespace() }
        if (token.startsWith("/")) editor.delete(token.length)
        editor.commit(shortcut.body)
        panel = Panel.Keys
        refresh()
    }

    fun sendGif(name: String) {
        if (!editor.sendGif(name)) banner = Banner.Info("This app does not accept GIFs here.")
    }

    fun moveCursor(by: Int) = editor.moveCursor(by)

    /** Recomputes suggestions now and runs the heavier checks once typing pauses. */
    fun refresh() {
        // The highlight of a slide moves the cursor many times a second and changes no text.
        if (span != null) return
        val before = editor.before(200)
        typing = before.isNotBlank()
        if (layout.upper && shift != Shift.Lock && prefs.autoCapital && sensitive == null) {
            val tail = before.trimEnd(' ')
            val fresh = tail.isEmpty() || tail.last() == '\n' || (tail.length < before.length && tail.last() in ".!?")
            shift = if (fresh) Shift.Once else Shift.Off
        }
        if (sensitive != null) { hints = emptyList(); return }

        hinting?.cancel()
        val script = layout.script
        hinting = scope.launch {
            hints = withContext(Dispatchers.Default) { buildHints(before, script) }
        }
        pause?.cancel()
        pause = scope.launch {
            delay(600)
            val text = wholeText()
            val warning = if (prefs.rudeWarning && text != dismissedText) withContext(Dispatchers.Default) { ToneGuard.check(text) } else null
            when {
                warning != null && panel == Panel.Keys -> banner = Banner.Rude(warning)
                banner is Banner.Rude -> banner = null
            }
        }
        // An empty field usually means the message was sent. After a wipe it is the moment undo matters most.
        (banner as? Banner.Undo)?.let { if (before.isEmpty() && !it.wiped) banner = null }
    }

    private fun buildHints(before: String, script: Predictor.Script): List<Hint> = buildList {
        val token = before.takeLastWhile { !it.isWhitespace() }
        if (token.startsWith("/")) {
            graph.store.shortcuts.value.filter { it.trigger.startsWith(token.lowercase()) }.take(4).forEach { add(Hint.Template(it)) }
            if (isNotEmpty()) return@buildList
        }
        Quick.answer(before)?.let { add(Hint.Answer(it)); return@buildList }
        if (WriteRequest.matches(before)) add(Hint.Write)
        val words = graph.predictor.suggest(before, script)
        words.forEach { add(Hint.Word(it)) }
        // A finished word has nothing left to suggest. Offering the word itself keeps the bar from jumping to the tools and back.
        val current = before.takeLastWhile { Predictor.isWordChar(it) }
        if (words.isEmpty() && current.isNotEmpty() && script != Predictor.Script.Other) add(Hint.Word(current))
        if (before.isNotBlank()) {
            Mood.emojis(before).take(2).forEach { add(Hint.Emoji(it)) }
            Mood.gif(before)?.let { add(Hint.Gif(it)) }
        }
    }
    // endregion

    // region panels

    fun show(next: Panel) {
        if (sensitive != null && next !in listOf(Panel.Keys, Panel.Emoji, Panel.Languages)) {
            banner = Banner.Info(sensitive!!.message)
            return
        }
        peopleFirst = false
        editing = false
        panel = if (panel == next) Panel.Keys else next
        if (next != Panel.Result) cancelWork()
    }

    fun toggleTools() { editor.tap(); tools = !tools }

    fun back() {
        cancelWork()
        result = null
        panel = Panel.Keys
    }

    fun choose(next: Layout) {
        layout = next
        symbols = 0
        panel = Panel.Keys
        refresh()
    }

    fun choose(person: Contact?) {
        contact = person
        tone = Tone.Auto
        graph.settings.setLastContact(pkg, person?.id ?: -1)
    }

    fun dismissBanner() {
        when (banner) {
            is Banner.Rude -> dismissedText = wholeText()
            is Banner.Offer, is Banner.Judge -> graph.boards.askLater()
            is Banner.Update -> graph.updates.later()
            else -> Unit
        }
        banner = null
    }

    fun copied(text: String) {
        if (sensitive != null || text.isBlank()) return
        val secret = SensitiveGuard.isSecret(text)
        if (!secret) {
            clips.remove(text)
            clips.add(0, text.take(5000))
            while (clips.size > 12) clips.removeAt(clips.lastIndex)
        }
        val report = ScamGuard.check(text)
        banner = when {
            prefs.scamAlert && report.level != ScamGuard.Level.Safe -> Banner.Scam(report)
            prefs.clipboardAi && !secret && text.length > 8 -> Banner.Copied(text)
            else -> banner
        }
    }
    // endregion

    // region tools

    val favourites get() = prefs.favourites.mapNotNull(Belt::find).ifEmpty { Belt.starters.mapNotNull(Belt::find) }

    /** Puts a tool above the keys, so the text is typed in the app itself. */
    fun pick(tool: KeyTool) {
        if (sensitive != null) { panel = Panel.Keys; banner = Banner.Info(sensitive!!.message); return }
        when (tool.id) {
            "fonts" -> show(Panel.Fonts)
            "clipboard" -> show(Panel.Clipboard)
            "templates" -> show(Panel.Templates)
            "look" -> show(Panel.Looks)
            "read" -> speakField()
            "scan" -> open("scan")
            "units" -> open("convert")
            "board" -> open("board")
            else -> {
                val last = graph.settings.string("picks:${tool.id}").orEmpty().split("|")
                armed = Armed(tool, tool.choices.mapIndexed { i, c -> last.getOrNull(i)?.takeIf { it in c.options } ?: c.options.first() })
                cancelWork()
                result = null
                banner = null
                panel = Panel.Keys
            }
        }
    }

    fun set(choice: Int, option: String) {
        val now = armed ?: return
        val picks = now.picks.mapIndexed { i, old -> if (i == choice) option else old }
        armed = now.copy(picks = picks)
        graph.settings.putString("picks:${now.tool.id}", picks.joinToString("|"))
    }

    fun disarm() { armed = null }

    /** The shown result came from the waiting tool, so it can be asked again. */
    val canRepeat get() = result != null && armed?.tool?.name == lastAction

    /** Runs the waiting tool on whatever is typed in the app. */
    fun go() {
        val now = armed ?: return
        editor.tap()
        when (now.tool.id) {
            "write" -> compose(Belt.writeLanguages.first { it.label == now.picks[0] })
            "rewrite" -> rewrite()
            "fix" -> fix()
            "soften" -> soften()
            "roman" -> tidyRoman()
            "scam" -> checkScam()
            "codefix", "codewrite" -> code(now)
            else -> useTool(now)
        }
    }

    private fun code(now: Armed) {
        val write = now.tool.id == "codewrite"
        ask(if (write) "Writing the code" else "Looking for mistakes", now.tool.name, empty = now.tool.hint + ".", reach = FULL) {
            val made = if (write) graph.ai.writeCode(it, now.picks[0]) else graph.ai.fixCode(it, now.picks[0])
            Result.Code(it, if (write) "Only the code, ready to send" else "Corrected code", made.code, made.notes)
        }
    }

    private fun useTool(now: Armed) {
        val tool = Tools.find(now.tool.id)
        ask("Working on it", now.tool.name, empty = now.tool.hint + ".", optional = tool.inputOptional) {
            val answers = graph.ai.tool(tool, it, now.picks)
            if (tool.id == "explain") Result.Reading(it, "In simple words", answers.first()) else Result.Options(it, now.tool.name, answers)
        }
    }

    /** The phone's own check always answers. The model adds a second opinion when it can be reached. */
    private fun checkScam() = ask("Checking for tricks", "Scam check", empty = "Paste the message or link first.") {
        val local = ScamGuard.check(it)
        val second = try { graph.ai.scam(it) } catch (_: AiException) { null }
        val title = when {
            local.level == ScamGuard.Level.Danger || second?.verdict == "scam" -> "Very likely a scam"
            local.level == ScamGuard.Level.Careful || second?.verdict == "suspicious" -> "Be careful with this"
            else -> "No warning signs found"
        }
        val lines = local.reasons.map { r -> "• $r" } + listOfNotNull(second?.reason, second?.advice).filter { l -> l.isNotBlank() }
        Result.Reading(it, title, lines.joinToString("\n").ifEmpty { "That does not prove it is safe. Never share a code or PIN with anyone." }, insert = false)
    }

    fun showPeople() { show(Panel.Ai); peopleFirst = true }

    fun editFavourites() { show(Panel.Tools); editing = true }

    /** Adds a tool at the end or takes it away. One always stays, so the page is never empty. */
    fun toggleFavourite(tool: KeyTool) {
        val ids = favourites.map { it.id }
        val next = if (tool.id in ids) ids - tool.id else ids + tool.id
        if (next.isEmpty()) return
        editor.tap()
        graph.settings.update { it.copy(favourites = next) }
    }

    fun resetFavourites() = graph.settings.update { it.copy(favourites = emptyList()) }
    // endregion

    // region AI

    private fun wholeText(reach: Int = NEAR) = editor.selected().ifEmpty { editor.before(reach) + editor.after(reach) }

    /** Turns a request such as "tell sir I will be late" into the message itself. */
    fun compose(to: Lang? = null) = ask("Writing your message", "Write for me", empty = "Type your idea first, like: tell sir I will be late.") { Result.Rewrites(it, graph.ai.compose(it, context(), to)) }

    fun rewrite() = ask("Writing three versions", "Rewrite") { Result.Rewrites(it, graph.ai.versions(it, context())) }
    fun fix() = ask("Checking your grammar", "Fix") { Result.Fixes(it, graph.ai.correct(it)) }
    fun soften() = ask("Finding kinder words", "Soften") { Result.Softer(it, graph.ai.soften(it, context())) }
    fun explain() = ask("Making it simple", "Explain") { Result.Reading(it, "In simple words", graph.ai.explain(it)) }
    fun convert(to: Lang) = ask("Converting to ${to.label}", "Convert") { Result.Options(it, to.label, listOf(graph.ai.convert(it, to))) }

    /** Offline first: known spellings are fixed instantly, the model is only asked when online. */
    fun tidyRoman() = ask("Tidying Roman Urdu", "Roman Urdu") { text ->
        val quick = graph.roman.tidy(text)
        val full = runCatching { graph.ai.fixMixed(text) }.getOrNull()
        Result.Options(text, "Cleaned up", listOfNotNull(full, quick.takeIf { it != full && it != text }).ifEmpty { listOf(text) })
    }

    fun replyTo(message: String) = ask("Thinking of replies", "Reply", message) { Result.Options(it, "Replies", graph.ai.replies(it, context()), insert = true) }
    fun summarise(message: String) = ask("Summarising", "Summarise", message) { Result.Reading(it, "Summary", graph.ai.summarise(it)) }
    fun translateCopied(message: String) = ask("Translating", "Translate", message) {
        val to = if (graph.roman.looksRoman(it) || com.lafz.keyboard.ui.theme.isArabicScript(it)) Lang.English else Lang.Urdu
        Result.Reading(it, to.label, graph.ai.convert(it, to))
    }

    fun spoken(raw: String) = ask("Cleaning up what you said", "Voice", raw) {
        val clean = runCatching { graph.ai.polishVoice(it, context()) }.getOrNull()
        Result.Options(it, "You said", listOfNotNull(clean, raw.takeIf { r -> r != clean }), insert = true, labels = if (clean == null) emptyList() else listOf("Tidied", "Word for word"))
    }

    private fun context() = WritingContext(mode, contact, tone)

    private fun ask(label: String, action: String, input: String? = null, empty: String = "Type something first, then tap again.", optional: Boolean = false, reach: Int = NEAR, block: suspend (String) -> Result) {
        // Spaces at the start of a line mean something in code, so there only empty lines go.
        val text = (input ?: wholeText(reach)).let { if (reach == FULL) it.trimEnd().dropWhile { c -> c == '\n' } else it.trim() }
        this.reach = reach
        val problem = when {
            sensitive != null -> sensitive!!.message
            !prefs.aiConsent -> "Turn on AI in the Lafz app first."
            text.isEmpty() && !optional -> empty
            reach == FULL && text.length > LafzAi.MOST_CODE -> "That is too long for one go. Select a part of it, then press Go."
            SensitiveGuard.hasCardNumber(text) -> "That looks like a card number, so it was not sent."
            else -> null
        }
        if (problem != null) {
            panel = Panel.Keys
            banner = Banner.Info(problem, if (!prefs.aiConsent && sensitive == null) "privacy" else null)
            return
        }
        work?.cancel()
        editor.hush()
        banner = null
        result = null
        busy = label
        lastAction = action
        panel = Panel.Result
        work = scope.launch {
            val outcome = try {
                block(text)
            } catch (e: AiException) {
                Result.Failed(text, e.message.orEmpty())
            }
            // A cancelled tool must not show its answer over a newer one.
            ensureActive()
            result = outcome
            busy = null
        }
    }

    private var lastAction = ""
    private var reach = NEAR

    private fun cancelWork() {
        work?.cancel()
        busy = null
    }

    /** Puts a result into the app and offers a one-tap undo. */
    fun accept(text: String) {
        val r = result
        val previous = wholeText(reach)
        editor.tap(heavy = true)
        if ((r as? Result.Options)?.insert == true) {
            editor.commit(text)
        } else {
            editor.replace(text, reach)
            banner = Banner.Undo("$lastAction applied", previous, reach = reach)
            armed = null
        }
        dismissedText = text
        graph.store.record(lastAction, r?.source.orEmpty(), text, mode.label)
        result = null
        panel = Panel.Keys
        refresh()
    }

    fun undo(previous: String, reach: Int = NEAR) {
        editor.replace(previous, reach)
        banner = null
        refresh()
    }

    fun speak(text: String) = editor.speak(text)
    fun speakField() = wholeText().takeIf { it.isNotBlank() }?.let(editor::speak) ?: run { banner = Banner.Info("There is nothing to read yet.") }
    fun open(route: String) = editor.open(route)
    fun fieldText() = wholeText()
    fun replaceField(text: String) {
        val previous = wholeText()
        editor.replace(text)
        banner = Banner.Undo("Font applied", previous)
        panel = Panel.Keys
        refresh()
    }
    fun resetSize() = resize(KeyboardSize())
    fun resize(size: KeyboardSize) {
        graph.boards.use(prefs.board.with(size))
        graph.boards.save("Resized")
    }
    fun hide() = editor.hide()
    fun tap() = editor.tap()
    // endregion
}

/** The text before the point where a backspace slide began, and how much of it is highlighted. */
private class Span(val end: Int, val text: String, var chars: Int = 0)

/** Up to [count] words before the end of the text, as the number found and their length. */
fun wordsBack(text: String, count: Int): Pair<Int, Int> {
    var left = text
    var words = 0
    while (words < count && left.isNotEmpty()) {
        left = left.dropLast(wordTail(left))
        words++
    }
    return words to text.length - left.length
}

/** How many characters one word delete takes: the spaces before the cursor and the word before them, or one line break. */
fun wordTail(before: String): Int {
    val body = before.trimEnd(' ')
    val spaces = before.length - body.length
    if (body.endsWith('\n')) return spaces + 1
    return spaces + body.takeLastWhile { !it.isWhitespace() }.length
}
