package com.lafz.keyboard

import android.widget.EditText
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppShots : Shots() {
    @Test fun welcome() = onboarding("a00_welcome")
    @Test fun signUp() = signIn("a16_sign_up")
    @Test fun signUpWithoutAnEmail() = signIn("a17_sign_up_error") { main ->
        main.findViewById<EditText>(R.id.etName).setText("Hania")
        find(main, "Sign up")!!.performClick()
        assertNotNull(find(main, "Enter a valid email address."))
    }
    @Test fun permissions() = onboarding("a18_permissions", clicks = 2)
    @Test fun board() { arranged(); app("board", "a20_board"); graph.boards.clear() }
    @Test fun boardDark() { arranged(); graph.settings.update { it.copy(theme = "daylight") }; app("board", "a21_board_dark", dark = true); graph.boards.clear() }
    @Test fun update() { newer(); app("update", "a22_update") }
    @Test fun updateQuestion() {
        newer(); fill(); keyboardIsOn(chosen = true); open(); rest(1500)
        captureScreenRoboImage("build/shots/a23_update_question.png")
    }
    @Test fun code() = app("tool/codefix", "a24_code")
    @Test fun typing() = app("typing", "a25_typing")
    private fun arranged() {
        val b = graph.boards
        b.clear()
        b.use(com.lafz.keyboard.ime.Preset.WideSpace.change(com.lafz.keyboard.ime.Board())); b.save("Arranged by you")
        b.use(graph.settings.now.board.swap("q", "@Emoji").copy(round = 16)); b.save("Bigger corners")
        repeat(130) { b.learner.tap(com.lafz.keyboard.engine.Tap("r", mapOf("t" to 9))); b.learner.tap(com.lafz.keyboard.engine.Tap("t")) }
        repeat(6) { b.learner.tap(com.lafz.keyboard.engine.Tap("r", mapOf("t" to 1))); b.learner.back('r'); b.learner.tap(com.lafz.keyboard.engine.Tap("t")) }
    }
    private fun newer() {
        graph.settings.putString("updateFound", """{"code":99,"name":"1.3","notes":["Move keys anywhere","New coding tools","Faster typing"],"apk":"https://github.com/x","sha256":"${"a".repeat(64)}","size":4100000}""")
        graph.updates.reload()
    }
    @Test fun account() = app("account", "a19_account")
    @Test fun noListIsCut() {
        fill(); keyboardIsOn(chosen = true)
        val main = open()
        val cut = ArrayList<String>()
        for (page in listOf("home", "tools", "people", "you", "look", "board", "access", "typing", "templates", "style", "privacy", "history", "engine", "setup", "update", "fonts", "convert", "scam", "scan", "studio", "tool/shayari")) {
            main.open(page); rest(800)
            for (list in cutLists(main.window.decorView)) cut.add("$page: $list")
        }
        assertEquals(emptyList<String>(), cut)
    }
    @Test fun home() = app("home", "a01_home")
    @Test fun homeDark() = app("home", "a02_home_dark", dark = true)
    @Test fun tools() = app("tools", "a03_tools")
    @Test fun studio() = app("studio", "a04_studio")
    @Test fun shayari() = app("tool/shayari", "a05_shayari")
    @Test fun people() = app("people", "a06_people")
    @Test fun you() = app("you", "a07_you")
    @Test fun look() = app("look", "a08_look")
    @Test fun templates() = app("templates", "a09_templates")
    @Test fun privacy() = app("privacy", "a10_privacy", dark = true)
    @Test fun history() = app("history", "a11_history")
    @Test fun convert() = app("convert", "a12_convert")
    @Test fun scam() = app("scam", "a13_scam")
    @Test fun setup() = app("setup", "a14_setup")
    @Test fun scan() = app("scan", "a15_scan", dark = true)
}
