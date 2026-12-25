package com.lafz.keyboard

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.ui.screens.KeyboardStatus
import com.lafz.keyboard.ui.screens.Onboarding
import com.lafz.keyboard.ui.theme.LafzTheme
import com.lafz.keyboard.ui.theme.isArabicScript
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A new user's first minutes, from the first screen to an AI answer, against a running server with a test database:
 * MONGODB_DB=lafz_test_phone npm start, then gradlew testDebugUnitTest -Plive=1 -Pserver=http://127.0.0.1:8787 --tests "*LiveAccountTest"
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, qualifiers = "w411dp-h914dp-xhdpi")
class LiveAccountTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aNewUserSignsUpAndGetsAiHelp() {
        assumeTrue(System.getProperty("lafz.live") == "1" && BuildConfig.SERVER_URL.isNotEmpty())
        val graph = RuntimeEnvironment.getApplication().graph
        val email = "new.${System.currentTimeMillis()}@example.com"
        rule.setContent { LafzTheme(false) { val p by graph.settings.prefs.collectAsState(); if (!p.onboarded) Onboarding(graph, KeyboardStatus(true, true)) } }
        rule.onNodeWithText("Get started").performClick()
        rule.waitUntilExactlyOneExists(hasText("Sign up"), 5_000)
        rule.onNodeWithContentDescription("Name").performTextReplacement("Test Person")
        rule.onNodeWithContentDescription("Email").performTextReplacement(email)
        rule.onNodeWithContentDescription("Password").performTextReplacement("lafz-test-pass")
        rule.onNodeWithText("Sign up").performScrollTo().performClick()
        rule.waitUntilExactlyOneExists(hasText("Turn it on"), 15_000)
        assertEquals(email, graph.account.user.value?.email)
        rule.onNodeWithText("Continue").performClick()
        rule.waitUntilExactlyOneExists(hasText("Let Lafz help you"), 5_000)
        rule.onNodeWithText("Continue without the rest").performClick()
        rule.waitUntilExactlyOneExists(hasText("Allow AI help"), 5_000)
        rule.onNodeWithText("Allow AI help").performClick()
        rule.waitForIdle()
        assertTrue(graph.settings.now.onboarded && graph.settings.now.aiConsent)

        runBlocking {
            val made = graph.ai.compose("tell sir i will be late today", WritingContext(), Lang.Urdu)
            assertTrue(made.short, isArabicScript(made.short))
            assertTrue(graph.client.shared)
            graph.settings.update { it.copy(theme = "ajrak") }
            graph.account.report()
            graph.account.logOut()
            assertNull(graph.account.user.value)
            graph.settings.update { it.copy(theme = "midnight") }
            graph.account.logIn(email, "lafz-test-pass")
            assertEquals("ajrak", graph.settings.now.theme)
            graph.account.delete()
        }
    }
}
