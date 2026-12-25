package com.lafz.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.lafz.keyboard.data.Shortcut
import com.lafz.keyboard.engine.WriteRequest
import com.lafz.keyboard.ime.Act
import com.lafz.keyboard.ime.Banner
import com.lafz.keyboard.ime.Belt
import com.lafz.keyboard.ime.Editor
import com.lafz.keyboard.ime.Hint
import com.lafz.keyboard.ime.Key
import com.lafz.keyboard.ime.KeyboardController
import com.lafz.keyboard.ime.KeyboardSize
import com.lafz.keyboard.ime.slideWords
import com.lafz.keyboard.ime.wordsBack
import com.lafz.keyboard.ime.wordTail
import com.lafz.keyboard.ime.Panel
import com.lafz.keyboard.ime.Result
import com.lafz.keyboard.ime.Shift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** A plain text field standing in for another app. */
class FakeEditor : Editor {
    var text = ""
    var opened: String? = null
    override fun before(count: Int) = text.takeLast(count)
    override fun after(count: Int) = ""
    override fun selected() = ""
    override fun commit(text: String) { this.text += text }
    override fun delete(count: Int) { text = text.dropLast(count) }
    override fun deleteKey() { text = text.dropLast(1) }
    override fun enter() { text += "\n" }
    override fun moveCursor(by: Int) = Unit
    var hidden = false
    var marked = ""
    override fun cursor() = if (hidden) -1 else text.length
    override fun select(from: Int, to: Int) { marked = text.substring(from, to) }
    override fun wipe(end: Int, count: Int) { marked = ""; text = text.dropLast(count) }
    override fun replace(text: String, reach: Int) { this.text = text }
    override fun sendGif(name: String) = false
    override fun tap(heavy: Boolean) = Unit
    override fun open(route: String) { opened = route }
    override fun hide() = Unit
    var speaking = false
    override fun speak(text: String) { speaking = true }
    override fun hush() { speaking = false }
}

@RunWith(RobolectricTestRunner::class)
class KeyboardControllerTest {
    private val graph = RuntimeEnvironment.getApplication().graph
    private val field = FakeEditor()
    private val keys = KeyboardController(graph, field, CoroutineScope(Dispatchers.Main))

    @Before fun open() = keys.start(info("com.whatsapp"))

    private fun info(pkg: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditorInfo().apply { packageName = pkg; inputType = type }
    private fun type(s: String) = s.forEach { if (it == ' ') keys.press(Key(act = Act.Space)) else keys.press(Key("$it")) }
    private fun settle(until: () -> Boolean = { true }) {
        repeat(40) {
            ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS)
            if (until()) return
            Thread.sleep(25)
        }
    }

    @Test fun slidingHighlightsWordsAndLiftingDeletesThem() {
        field.text = "Sir I am  late "
        keys.selectWords(1)
        assertEquals("late ", field.marked)
        keys.selectWords(3)
        assertEquals("I am  late ", field.marked)
        assertEquals("nothing goes before the finger lifts", "Sir I am  late ", field.text)
        keys.selectWords(2)
        assertEquals("sliding back lets a word go", "am  late ", field.marked)
        keys.endWipe()
        assertEquals("Sir I ", field.text)
        val undo = keys.banner as Banner.Undo
        assertEquals("2 words deleted", undo.label)
        keys.undo(undo.previous)
        assertEquals("Sir I am  late ", field.text)
    }

    @Test fun slidingAllTheWayBackOrLosingTheKeyboardKeepsEverything() {
        field.text = "one two three"
        keys.selectWords(2); keys.selectWords(0); keys.endWipe()
        assertEquals("one two three", field.text)
        assertNull(keys.banner)
        keys.selectWords(9)
        assertEquals("no more words than there are", 3, keys.marked)
        keys.cancelWipe()
        assertEquals("one two three" to "", field.text to field.marked)
        assertEquals(0, keys.marked)
    }

    @Test fun appsThatHideTheirCursorStillLoseTheRightWords() {
        field.text = "one two three"
        field.hidden = true
        keys.selectWords(2); keys.endWipe()
        assertEquals("one ", field.text)
    }

    @Test fun oneDeletedWordNeedsNoBannerAndTypingDropsTheOffer() {
        field.text = "one two three four"
        keys.selectWords(1); keys.endWipe()
        assertNull(keys.banner)
        keys.selectWords(2); keys.endWipe()
        assertNotNull(keys.banner)
        type("a")
        assertNull(keys.banner)
    }

    @Test fun theBarStaysOnSuggestionsForEveryLetter() {
        for (letter in "please send the notes today xqz") {
            type("$letter")
            settle { keys.hints.isNotEmpty() }
            assertTrue("nothing offered after: ${field.text}", keys.hints.any { it is Hint.Word })
        }
    }

    @Test fun wordsFollowTheFinger() {
        assertEquals(4, wordTail("one four"))
        assertEquals(1, wordTail("one\n"))
        assertEquals(0, wordTail(""))
        assertEquals(2 to 9, wordsBack("one two three", 2))
        assertEquals(3 to 13, wordsBack("one two three", 8))
        assertEquals(listOf(1, 2, 5), listOf(slideWords(1f, 0), slideWords(25f, 1), slideWords(100f, 1)))
        assertEquals("a trembling finger changes nothing", 2, slideWords(20f, 2))
        assertEquals(listOf(1, 0), listOf(slideWords(8f, 2), slideWords(-13f, 1)))
    }

    private fun pick(id: String) = keys.pick(Belt.find(id)!!)

    @Test fun aPickedToolWaitsForGo() {
        graph.settings.update { it.copy(aiConsent = true) }
        keys.show(Panel.Tools)
        pick("rewrite")
        assertEquals(Panel.Keys, keys.panel)
        type("sir i am late")
        settle()
        assertNull(keys.busy)
        assertNull(keys.result)
        keys.go()
        assertEquals(Panel.Result, keys.panel)
        keys.back()
        assertNotNull("going back to edit keeps the tool", keys.armed)
        keys.go()
        keys.result = Result.Options(field.text, "Rewrite", listOf("Sir, I am late."))
        assertTrue(keys.canRepeat)
        keys.accept("Sir, I am late.")
        assertEquals("Sir, I am late.", field.text)
        assertNull(keys.armed)
    }

    @Test fun spokenWordsKeepTheWaitingTool() {
        pick("write")
        keys.result = Result.Options("x", "You said", listOf("tell sir I am late"), insert = true)
        keys.accept("tell sir I am late")
        assertEquals("tell sir I am late", field.text)
        assertEquals("write", keys.armed?.tool?.id)
    }

    @Test fun goNeedsTextUnlessTheToolCanDoWithout() {
        graph.settings.update { it.copy(aiConsent = true) }
        pick("math")
        keys.go()
        assertTrue(keys.banner is Banner.Info)
        assertEquals(Panel.Keys, keys.panel)
        pick("shayari")
        keys.go()
        assertEquals(Panel.Result, keys.panel)
    }

    @Test fun enterRunsTheToolInsteadOfSendingTheIdea() {
        graph.settings.update { it.copy(aiConsent = true) }
        keys.start(info("com.example.chat").apply { imeOptions = EditorInfo.IME_ACTION_SEND })
        assertEquals("Send", keys.enterLabel)
        pick("write")
        assertEquals("Go", keys.enterLabel)
        type("tell sir i am late")
        keys.press(Key(act = Act.Enter))
        assertEquals(Panel.Result, keys.panel)
        assertEquals(false, "\n" in field.text)
    }

    @Test fun choicesAreRememberedAndOtherAppsStartWithoutATool() {
        pick("occasion")
        keys.set(0, "Wedding")
        keys.disarm()
        pick("occasion")
        assertEquals("Wedding", keys.armed!!.picks[0])
        keys.start(info("com.whatsapp"))
        assertNotNull(keys.armed)
        keys.start(info("com.instagram.android"))
        assertNull(keys.armed)
    }

    @Test fun favouritesCanBeChosen() {
        assertEquals(Belt.starters, keys.favourites.map { it.id })
        keys.toggleFavourite(Belt.find("fix")!!)
        keys.toggleFavourite(Belt.find("shayari")!!)
        assertEquals(listOf("write", "rewrite", "soften", "translate", "roman", "shayari"), com.lafz.keyboard.data.Settings(RuntimeEnvironment.getApplication()).now.favourites)
        keys.favourites.forEach(keys::toggleFavourite)
        assertEquals("one always stays", 1, keys.favourites.size)
        keys.resetFavourites()
        assertEquals(Belt.starters, keys.favourites.map { it.id })
    }

    @Test fun everyToolIsReachableFromTheKeyboard() {
        assertEquals(Belt.all.size, Belt.all.map { it.id }.toSet().size)
        assertTrue(Belt.all.map { it.id }.containsAll(com.lafz.keyboard.ai.Tools.all.map { it.id } + Belt.starters))
        assertTrue(Belt.all.filter { !it.instant }.all { it.hint.isNotBlank() })
    }

    @Test fun leavingAPageStopsReadingAloud() {
        keys.show(Panel.Ai)
        field.text = "Hello there"
        keys.speakField()
        assertTrue(field.speaking)
        keys.show(Panel.Clipboard)
        assertEquals(false, field.speaking)
        keys.speak("again")
        keys.back()
        assertEquals(false, field.speaking)
    }

    @Test fun toolsShowOnRequestAndTypingBringsSuggestionsBack() {
        type("hello")
        assertEquals(false, keys.tools)
        keys.toggleTools()
        assertTrue(keys.tools)
        keys.toggleTools()
        assertEquals(false, keys.tools)
        keys.toggleTools()
        type("s")
        assertEquals(false, keys.tools)
    }

    @Test fun describedMessagesAreOfferedToBeWritten() {
        listOf(
            "i want to send this person a message about the trip", "write an email to sir about leave", "tell him that i am late",
            "ammi ko bolo main late aaunga", "Please draft a reply saying no",
        ).forEach { assertTrue(it, WriteRequest.matches(it)) }
        listOf("I want to go home", "i will write to you later", "the message was nice", "write me", "kal aa jana").forEach { assertEquals(it, false, WriteRequest.matches(it)) }
        field.text = "tell him that i am late"
        keys.refresh()
        settle { Hint.Write in keys.hints }
        assertTrue(Hint.Write in keys.hints)
    }

    @Test fun writingForMeNeedsAnIdeaFirst() {
        graph.settings.update { it.copy(aiConsent = true) }
        keys.compose()
        assertTrue((keys.banner as Banner.Info).text.startsWith("Type your idea first"))
    }

    @Test fun writeForMeAsksForALanguageAndRemembersIt() {
        val write = Belt.find("write")!!
        assertEquals(listOf("English", "Roman Urdu", "Urdu"), write.choices[0].options)
        keys.pick(write)
        keys.set(0, "Urdu")
        keys.disarm()
        keys.pick(write)
        assertEquals("Urdu", keys.armed!!.picks[0])
        keys.set(0, "English")
    }

    @Test fun sizeStaysUsable() {
        assertEquals(1.4f, KeyboardSize().taller(9f).scale)
        assertEquals(0.75f, KeyboardSize().taller(-9f).scale)
        val narrow = KeyboardSize().fromLeft(900, 408).fromRight(900, 408)
        assertEquals(136, narrow.left + narrow.right)
        assertEquals(0, KeyboardSize().fromLeft(-50, 408).left)
    }

    @Test fun sentencesStartWithACapital() {
        type("hello there")
        assertEquals("Hello there", field.text)
        assertEquals(Shift.Off, keys.shift)
    }

    @Test fun correctionAndBackspaceBringsTheTypedWordBack() {
        type("i dont ")
        assertEquals("I don't ", field.text)
        keys.press(Key(act = Act.Delete))
        assertEquals("I dont", field.text)
    }

    @Test fun romanUrduIsLeftAlone() {
        type("aap kaise ho yaar ")
        assertEquals("Aap kaise ho yaar ", field.text)
    }

    @Test fun shortcutsExpandOnSpace() {
        settle { graph.store.shortcuts.value.isNotEmpty() }
        type("/salam ")
        assertTrue(field.text, field.text.startsWith("Assalam-o-Alaikum"))
    }

    @Test fun sumsAreOfferedAndInserted() {
        type("25*4=")
        settle { keys.hints.firstOrNull() is Hint.Answer }
        keys.use(keys.hints.first())
        assertEquals("100 ", field.text)
    }

    @Test fun harshWordsRaiseTheWarning() {
        type("you are stupid")
        settle { keys.banner is Banner.Rude }
        assertTrue(keys.banner is Banner.Rude)
        keys.dismissBanner()
        keys.refresh()
        settle()
        assertNull(keys.banner)
    }

    @Test fun passwordFieldsTurnEverythingOff() {
        keys.start(info("com.any.app", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertNotNull(keys.sensitive)
        type("secret")
        settle()
        assertTrue(keys.hints.isEmpty())
        keys.show(Panel.Ai)
        assertEquals(Panel.Keys, keys.panel)
        keys.copied("something private")
        assertTrue(keys.clips.isEmpty())
    }

    @Test fun bankingAppsTurnAiOff() {
        keys.start(info("com.hbl.android.hblmobilebanking"))
        assertNotNull(keys.sensitive)
    }

    @Test fun aiNeedsConsentAndNeverSeesCards() {
        type("hello")
        keys.rewrite()
        assertEquals("privacy", (keys.banner as Banner.Info).route)
        graph.settings.update { it.copy(aiConsent = true) }
        field.text = "pay 4242 4242 4242 4242"
        keys.rewrite()
        assertTrue("card" in (keys.banner as Banner.Info).text)
    }

    @Test fun acceptedResultCanBeUndone() {
        field.text = "send file"
        keys.result = Result.Options("send file", "Better", listOf("Could you send the file?"))
        keys.accept("Could you send the file?")
        assertEquals("Could you send the file?", field.text)
        keys.undo((keys.banner as Banner.Undo).previous)
        assertEquals("send file", field.text)
    }

    @Test fun riskyCopiesAreFlagged() {
        keys.copied("You won a prize! Send your OTP to claim")
        assertTrue(keys.banner is Banner.Scam)
    }

    @Test fun dataSurvivesAndIsEncrypted() {
        graph.store.save(Shortcut(trigger = "/secretword", body = "plain body text"))
        settle { graph.store.shortcuts.value.any { it.trigger == "/secretword" } }
        assertEquals("plain body text", graph.store.shortcuts.value.first { it.trigger == "/secretword" }.body)
        val raw = RuntimeEnvironment.getApplication().getDatabasePath("lafz.db").let { f -> listOf(f, java.io.File(f.path + "-wal")).filter { it.exists() }.joinToString { it.readText(Charsets.ISO_8859_1) } }
        assertTrue("/secretword" in raw)
        assertTrue("plain body text" !in raw)
        graph.store.deleteEverything()
        settle { graph.store.shortcuts.value.isEmpty() }
        assertTrue(graph.store.shortcuts.value.isEmpty())
    }

    @Test fun codeGoesInWithItsLinesAndComesBackWithUndo() {
        val long = "x = 1\n".repeat(1000) + "  print(x)"
        field.text = long
        keys.result = Result.Code(long, "Corrected code", "if x:\n    print(x)", "• Added the colon.")
        keys.accept("if x:\n    print(x)")
        assertEquals("if x:\n    print(x)", field.text)
        assertNull(keys.result)
    }

    @Test fun onlyTheCodeIsTakenOutOfAnAnswer() {
        val code = com.lafz.keyboard.ai.LafzAi.Companion::code
        assertEquals("  a = 1\n  b = 2", code("Sure!\n```python\n  a = 1\n  b = 2\n```\n• Fixed it"))
        assertEquals("print(1)", code("print(1)\n"))
        assertEquals("print(1)", code("```\nprint(1)"))
        assertEquals("a\n\n  b", code("```js\na\n\n  b\n```"))
    }

    @Test fun slipsAreLearnedFromTypingButNotInPasswords() {
        val learner = graph.boards.learner
        learner.restart()
        fun hit(key: String, near: String) { keys.touched(com.lafz.keyboard.engine.Tap(key, mapOf(near to 1))); keys.press(Key(key)) }
        hit("r", "t"); keys.press(Key(act = Act.Delete)); hit("t", "r")
        assertEquals("t", field.text.lowercase())
        assertEquals(1, learner.slips)
        keys.start(info("com.whatsapp", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        hit("r", "t"); keys.press(Key(act = Act.Delete)); hit("t", "r")
        assertEquals(1, learner.slips); assertEquals(2, learner.letters)
    }
}
