package com.lafz.keyboard

import android.widget.EditText
import com.lafz.keyboard.ai.Versions
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.ui.isArabicScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A new user's first minutes, from the first screen to an AI answer, against a running server with a test database:
 * MONGODB_DB=lafz_test_phone npm start, then gradlew testDebugUnitTest -Plive=1 -Pserver=http://127.0.0.1:8787 --tests "*LiveAccountTest"
 */
@RunWith(RobolectricTestRunner::class)
class LiveAccountTest : Shots() {

    @Test fun aNewUserSignsUpAndGetsAiHelp() {
        assumeTrue(System.getProperty("lafz.live") == "1" && BuildConfig.SERVER_URL.isNotEmpty())
        val email = "new.${System.currentTimeMillis()}@example.com"
        keyboardIsOn(chosen = true)
        val main = open()
        fun click(text: String) {
            waitUntil { find(main, text) != null }
            find(main, text)!!.performClick()
        }
        click("Get started")
        waitUntil { find(main, "Sign up") != null }
        main.findViewById<EditText>(R.id.etName).setText("Test Person")
        main.findViewById<EditText>(R.id.etEmail).setText(email)
        main.findViewById<EditText>(R.id.etPassword).setText("lafz-test-pass")
        click("Sign up")
        waitUntil { find(main, "Turn it on") != null }
        assertEquals(email, graph.account.user?.email)
        click("Continue")
        click("Continue without the rest")
        click("Allow AI help")
        waitUntil { graph.settings.now.onboarded }
        assertTrue(graph.settings.now.aiConsent)

        val made = answerOf<Versions>(60) { onFail, onDone -> graph.ai.compose("tell sir i will be late today", WritingContext(), Lang.Urdu, onFail, onDone) }
        assertTrue(made.short, isArabicScript(made.short))
        assertTrue(graph.client.shared)
        graph.settings.update { it.copy(theme = "ajrak") }
        graph.account.report()
        val from = System.currentTimeMillis()
        waitUntil { System.currentTimeMillis() - from > 2000 } // The new look has to reach the server first.
        finish { _, onDone -> graph.account.logOut(onDone) }
        assertNull(graph.account.user)
        graph.settings.update { it.copy(theme = "midnight") }
        finish { onFail, onDone -> graph.account.logIn(email, "lafz-test-pass", onFail, onDone) }
        assertEquals("ajrak", graph.settings.now.theme)
        finish { onFail, onDone -> graph.account.delete(onFail, onDone) }
    }
}
