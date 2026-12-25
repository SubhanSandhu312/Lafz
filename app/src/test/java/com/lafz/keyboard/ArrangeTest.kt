package com.lafz.keyboard

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lafz.keyboard.ime.Board
import com.lafz.keyboard.ime.KeyArranger
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ui.theme.LafzTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class ArrangeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aQuickDragMovesTheKeyItBeganOn() {
        val swaps = ArrayList<Pair<String, String>>()
        rule.setContent {
            LafzTheme {
                Box(Modifier.testTag("keys")) { KeyArranger(Layout.English.keys(false, ""), false, 48.dp, Board(), null, {}, { a, b -> swaps += a to b }) }
            }
        }
        // From Q to P in one jump, so the first movement seen is already over another key.
        rule.onNodeWithTag("keys").performTouchInput {
            val y = height / 8f
            down(Offset(width * 0.05f, y)); moveTo(Offset(width * 0.5f, y)); moveTo(Offset(width * 0.95f, y)); up()
        }
        rule.runOnIdle { assertEquals(listOf("q" to "p"), swaps) }
    }
}
