package com.lafz.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.lafz.keyboard.ime.accentText
import com.lafz.keyboard.ui.theme.skins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private fun ratio(a: Color, b: Color): Float { val (x, y) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (x + 0.05f) / (y + 0.05f) }

    @Test fun lettersAreReadableInEveryLook() {
        val weak = skins.flatMap { s ->
            // Scenes shine through glass keys, so the lightest and darkest colour of the picture count too.
            val behind = listOf(s.bg) + s.tints.filter { it.alpha == 1f }
            val checks = behind.flatMap { b ->
                listOf(
                    Triple("text on key", ratio(s.text, s.key.compositeOver(b)), 4.5f),
                    Triple("text on side key", ratio(s.text, s.fnKey.compositeOver(b)), 4.5f),
                    Triple("small text on key", ratio(s.soft, s.key.compositeOver(b)), 3f),
                    Triple("text on the bar", ratio(s.text, s.veil.compositeOver(b)), if (s.veil.alpha > 0f) 4.5f else 1f),
                    Triple("soft on the bar", ratio(s.soft, s.veil.compositeOver(b)), if (s.veil.alpha > 0f) 3f else 1f),
                    Triple("accent word on the bar", ratio(s.accentText(), s.veil.compositeOver(b)), if (s.veil.alpha > 0f) 3f else 1f),
                    Triple("accent word on key", ratio(s.accentText(), s.key.compositeOver(b)), 3f),
                )
            } + listOf(
                Triple("text on background", ratio(s.text, s.bg), 4.5f),
                Triple("soft on background", ratio(s.soft, s.bg), 4.5f),
                Triple("accent word on background", ratio(s.accentText(), s.bg), 4f),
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
