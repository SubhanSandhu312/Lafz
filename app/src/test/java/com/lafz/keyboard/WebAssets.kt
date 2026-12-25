package com.lafz.keyboard

import com.github.takahirom.roborazzi.captureRoboImage
import com.lafz.keyboard.ui.theme.BackdropView
import com.lafz.keyboard.ui.theme.skins
import android.app.Activity
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Hands the looks of the app to the website: their colours and wide pictures of their backgrounds. Run with -Plive=1. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h420dp-land-xhdpi")
class WebAssets : Shots() {
    @Test fun looks() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)
        fun share(c: Int) = Color.alpha(c) / 255.0
        val list = JSONArray()
        skins.forEach { s ->
            list.put(JSONObject().put("id", s.id).put("name", s.name).put("kind", s.kind.label).put("dark", s.dark).put("bg", hex(s.bg)).put("key", hex(ColorUtils.compositeColors(s.key, s.bg))).put("keyA", share(s.key)).put("keyC", hex(s.key))
                .put("side", hex(ColorUtils.compositeColors(s.fnKey, s.bg))).put("sideA", share(s.fnKey)).put("sideC", hex(s.fnKey)).put("text", hex(s.text)).put("soft", hex(s.soft)).put("accent", hex(s.accent)).put("on", hex(s.onAccent)).put("word", hex(s.word)).put("panel", hex(s.panel)))
        }
        File("build/web").mkdirs()
        File("build/web/looks.json").writeText(list.toString(1))
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val backdrop = BackdropView(activity)
        backdrop.moving = false
        activity.setContentView(backdrop)
        for (skin in skins) {
            backdrop.skin = skin
            rest(300)
            backdrop.captureRoboImage("build/web/${skin.id}.png")
        }
    }
}
