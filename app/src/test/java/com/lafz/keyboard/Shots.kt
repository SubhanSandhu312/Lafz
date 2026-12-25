package com.lafz.keyboard

import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.lafz.keyboard.ai.Correction
import com.lafz.keyboard.ai.Mistake
import com.lafz.keyboard.ai.Versions
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Relation
import com.lafz.keyboard.ime.KeyboardController
import com.lafz.keyboard.ime.KeyboardRoot
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.Panel
import com.lafz.keyboard.ime.Result
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.screens.KeyboardStatus
import com.lafz.keyboard.ui.screens.Onboarding
import com.lafz.keyboard.ui.theme.LafzTheme
import com.lafz.keyboard.ui.theme.Navy
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.ink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Shared set-up for the pictures in app/build/shots. */
abstract class Shots {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    protected val graph = RuntimeEnvironment.getApplication().graph

    protected fun snap(name: String) {
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(3500)
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        rule.mainClock.advanceTimeBy(600)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    protected fun snapQuick(name: String) {
        // Moving looks never come to rest, so time is stepped by hand until the new look and its suggestions are drawn.
        repeat(6) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(50); Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Composable
    protected fun LookSample(s: com.lafz.keyboard.ui.theme.Skin) = Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        val prefs = com.lafz.keyboard.data.Prefs(theme = s.id)
        com.lafz.keyboard.ime.KeyboardSurface(s, prefs) {
            val field = androidx.compose.runtime.remember { FakeEditor().apply { text = "Thank you for the univ" } }
            val keys = androidx.compose.runtime.remember { KeyboardController(graph, field, CoroutineScope(Dispatchers.Main)).also { it.start(EditorInfo().apply { packageName = "com.whatsapp"; inputType = InputType.TYPE_CLASS_TEXT }) } }
            com.lafz.keyboard.ime.Strip(keys)
            com.lafz.keyboard.ime.KeyGrid(Layout.English.keys(false, ""), com.lafz.keyboard.ime.Shift.Off, true, com.lafz.keyboard.ime.rowHeight(prefs), {}, {}, {}, {})
        }
    }

    protected fun fill() {
        listOf(Contact(name = "Sir Ahmed", relation = Relation.Teacher), Contact(name = "Ammi", relation = Relation.Elder), Contact(name = "Bilal", relation = Relation.Friend)).forEach(graph.store::save)
        graph.store.record("Rewrite", "sir i am not come tomorrow", "Dear Sir, I will not be able to attend class tomorrow because I am unwell. Kindly grant me leave for one day.", "Chat")
        graph.store.record("Convert", "kal milte hain", "کل ملتے ہیں، ان شاء اللہ", "Chat")
        repeat(80) { if (graph.store.history.value.size < 2) Thread.sleep(25) }
        graph.settings.update { it.copy(onboarded = true, aiConsent = true, name = "Hania") }
    }

    protected fun app(route: String, name: String, dark: Boolean = false) {
        fill()
        val nav = Nav(route)
        rule.setContent { LafzTheme(dark) { AppShell(graph, nav, KeyboardStatus(true, true), {}, null) {} } }
        snap(name)
    }

    protected fun signIn(name: String, then: () -> Unit = {}) {
        rule.setContent { LafzTheme(false) { com.lafz.keyboard.ui.screens.SignInScreen(graph) } }
        then()
        snap(name)
    }

    protected fun onboarding(name: String, start: Int = 0) {
        rule.setContent { LafzTheme(false) { Onboarding(graph, KeyboardStatus(true, false), start) } }
        snap(name)
    }

    protected fun keyboard(name: String, theme: String = "midnight", typed: String = "", password: Boolean = false, change: (KeyboardController) -> Unit = {}) {
        fill()
        graph.settings.update { it.copy(theme = theme) }
        val field = FakeEditor().apply { text = typed }
        val keys = KeyboardController(graph, field, CoroutineScope(Dispatchers.Main))
        keys.start(EditorInfo().apply { packageName = "com.whatsapp"; inputType = InputType.TYPE_CLASS_TEXT or (if (password) InputType.TYPE_TEXT_VARIATION_PASSWORD else 0) })
        graph.predictor
        change(keys)
        val voice = Voice(RuntimeEnvironment.getApplication())
        rule.setContent { LafzTheme(false) { Chat(field.text) { KeyboardRoot(keys, graph, voice) } } }
        snap(name)
    }

    @Composable
    private fun Chat(text: String, keys: @Composable () -> Unit) = Column(Modifier.fillMaxSize().background(ink.bg)) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.padding(14.dp).widthIn(max = 290.dp).background(Color.White, RoundedCornerShape(18.dp)).padding(14.dp)) { SmartText("Beta, assignment kab submit karo ge?") }
        Box(Modifier.fillMaxWidth().padding(14.dp).background(Color.White, RoundedCornerShape(24.dp)).padding(16.dp), Alignment.CenterStart) { SmartText(text.ifEmpty { "Message" }, color = if (text.isEmpty()) Color.Gray else Navy) }
        keys()
    }

    protected val rewrites = Result.Rewrites("x", Versions("Sir, I am unwell and cannot attend class tomorrow.", "Dear Sir, I will not be able to attend class tomorrow because I am unwell. Kindly grant me leave.", "Respected Sir, I hope you are well. I am writing to let you know that I am not feeling well and will be unable to attend tomorrow's class."))
    protected val fixes = Result.Fixes("x", Correction("I didn't go to school because I was ill.", listOf(Mistake("didn't went", "didn't go", "After “did”, use the basic form of the verb."), Mistake("becuase", "because", "This is a spelling slip."))))
    protected val poem = Result.Options("x", "Urdu", listOf("میں کل کلاس میں نہیں آ سکوں گا کیونکہ میری طبیعت ٹھیک نہیں ہے۔"))
    protected fun result(r: Result): (KeyboardController) -> Unit = { it.result = r; it.panel = Panel.Result }
    protected fun layout(l: Layout): (KeyboardController) -> Unit = { it.layout = l }
}
