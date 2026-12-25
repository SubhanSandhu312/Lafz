package com.lafz.keyboard

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.lafz.keyboard.ui.theme.skins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LookTest {
    private fun ratio(a: Int, b: Int) = ColorUtils.calculateContrast(a, b).toFloat()
    private fun Int.over(below: Int) = ColorUtils.compositeColors(this, below)

    @Test fun lettersAreReadableInEveryLook() {
        val weak = skins.flatMap { s ->
            // Scenes shine through glass keys, so the lightest and darkest colour of the picture count too.
            val behind = listOf(s.bg) + s.tints.filter { Color.alpha(it) == 255 }
            val checks = behind.flatMap { b ->
                listOf(
                    Triple("text on key", ratio(s.text, s.key.over(b)), 4.5f),
                    Triple("text on side key", ratio(s.text, s.fnKey.over(b)), 4.5f),
                    Triple("small text on key", ratio(s.soft, s.key.over(b)), 3f),
                    Triple("text on the bar", ratio(s.text, s.veil.over(b)), if (Color.alpha(s.veil) > 0) 4.5f else 1f),
                    Triple("soft on the bar", ratio(s.soft, s.veil.over(b)), if (Color.alpha(s.veil) > 0) 3f else 1f),
                    Triple("accent word on the bar", ratio(s.word, s.veil.over(b)), if (Color.alpha(s.veil) > 0) 3f else 1f),
                    Triple("accent word on key", ratio(s.word, s.key.over(b)), 3f),
                )
            } + listOf(
                Triple("text on background", ratio(s.text, s.bg), 4.5f),
                Triple("soft on background", ratio(s.soft, s.bg), 4.5f),
                Triple("accent word on background", ratio(s.word, s.bg), 4f),
                Triple("text on accent", ratio(s.onAccent, s.accent), 4.5f),
                Triple("text on panel", ratio(s.text, s.panel), 4.5f),
            )
            checks.filter { it.second < it.third }.map { "${s.name}: ${it.first} ${"%.1f".format(it.second)}" }
        }.distinct()
        assertEquals("", weak.joinToString("\n"))
    }

    @Test fun thereAreEnoughLooksAndNoneShareAName() {
        assertTrue(skins.size >= 25)
        assertEquals(skins.size, skins.map { it.id }.toSet().size)
        assertEquals(skins.size, skins.map { it.name }.toSet().size)
    }
}
