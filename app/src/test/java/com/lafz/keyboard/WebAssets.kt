package com.lafz.keyboard

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.lafz.keyboard.ime.accentText
import com.lafz.keyboard.ui.theme.Backdrop
import com.lafz.keyboard.ui.theme.skins
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Hands the looks of the app to the website: their colours and wide pictures of their backgrounds. Run with -Plive=1. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h420dp-land-xhdpi")
class WebAssets : Shots() {
    @Test fun looks() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
        val list = JSONArray()
        skins.forEach { s ->
            list.put(JSONObject().put("id", s.id).put("name", s.name).put("kind", s.kind.label).put("dark", s.dark).put("bg", hex(s.bg)).put("key", hex(s.key.compositeOver(s.bg))).put("keyA", s.key.alpha.toDouble()).put("keyC", hex(s.key.copy(alpha = 1f)))
                .put("side", hex(s.fnKey.compositeOver(s.bg))).put("sideA", s.fnKey.alpha.toDouble()).put("sideC", hex(s.fnKey.copy(alpha = 1f))).put("text", hex(s.text)).put("soft", hex(s.soft)).put("accent", hex(s.accent)).put("on", hex(s.onAccent)).put("word", hex(s.accentText())).put("panel", hex(s.panel)))
        }
        File("build/web").mkdirs()
        File("build/web/looks.json").writeText(list.toString(1))
        val shown = mutableStateOf(skins.first())
        rule.mainClock.autoAdvance = false
        rule.setContent { Backdrop(shown.value, Modifier.fillMaxSize(), moving = false) }
        // Taken twice: the first picture after a change can still show the look before it.
        skins.forEach { skin ->
            rule.runOnUiThread { shown.value = skin }
            repeat(2) { rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); rule.onRoot().captureRoboImage("build/web/${skin.id}.png") }
        }
    }
}
