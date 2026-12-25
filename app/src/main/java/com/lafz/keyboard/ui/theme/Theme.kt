@file:OptIn(ExperimentalTextApi::class)

package com.lafz.keyboard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lafz.keyboard.R

private fun family(res: Int, vararg weights: Int) = FontFamily(
    weights.map { Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) },
)

object Fonts {
    val display = family(R.font.bricolage, 500, 600, 700, 800)
    val body = family(R.font.figtree, 400, 500, 600, 700)
    val easy = family(R.font.lexend, 400, 500, 600, 700)
    val nastaliq = family(R.font.nastaliq, 400, 600, 700)
}

/** Colours taken from the project report: navy cover, teal key, and one hue per feature area. */
@Immutable
data class Ink(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val sunken: Color,
    val text: Color,
    val soft: Color,
    val line: Color,
    val teal: Color,
    val tealSoft: Color,
    val danger: Color,
    val hues: List<Color>,
) {
    /** A quiet fill in the same family as a hue, for icon tiles and tinted panels. */
    fun wash(hue: Color) = hue.copy(alpha = if (dark) 0.20f else 0.12f)
}

val Navy = Color(0xFF0B2545)
val Teal = Color(0xFF14A89D)
val Blue = Color(0xFF3A86FF)
val Violet = Color(0xFF6C5CE7)
val Coral = Color(0xFFFF6B6B)
val Amber = Color(0xFFF4B942)

private val light = Ink(
    dark = false, bg = Color(0xFFF3F6FA), surface = Color.White, sunken = Color(0xFFE8EEF5), text = Navy, soft = Color(0xFF52637A), line = Color(0xFFD9E2EC),
    teal = Color(0xFF0B7F77), tealSoft = Color(0xFFDDF3F1), danger = Color(0xFFC73E3E),
    hues = listOf(Color(0xFF0B8A81), Color(0xFF2368D8), Color(0xFF5A49DB), Color(0xFFD64545), Color(0xFFA86E00), Color(0xFF3E536E), Color(0xFF0C8A4F), Color(0xFFC2620A)),
)
private val night = Ink(
    dark = true, bg = Color(0xFF071A33), surface = Color(0xFF0E2747), sunken = Color(0xFF15325A), text = Color(0xFFF1F5FA), soft = Color(0xFFA3B4CA), line = Color(0xFF1E3B60),
    teal = Color(0xFF3CCFC3), tealSoft = Color(0xFF0F3F4B), danger = Color(0xFFFF8A8A),
    hues = listOf(Color(0xFF3CCFC3), Color(0xFF7DB0FF), Color(0xFFA79CFF), Color(0xFFFF9090), Color(0xFFF6C763), Color(0xFFA9BCD4), Color(0xFF5DD39A), Color(0xFFFFB066)),
)

val LocalInk = staticCompositionLocalOf { light }
val LocalBodyFont = staticCompositionLocalOf<FontFamily> { Fonts.body }
val ink: Ink
    @Composable get() = LocalInk.current

@Composable
fun LafzTheme(dark: Boolean = isSystemInDarkTheme(), easyFont: Boolean = false, content: @Composable () -> Unit) {
    val colors = if (dark) night else light
    val body = if (easyFont) Fonts.easy else Fonts.body
    val display = if (easyFont) Fonts.easy else Fonts.display
    val scheme = if (dark) darkColorScheme(
        primary = colors.teal, onPrimary = Navy, background = colors.bg, onBackground = colors.text, surface = colors.surface, onSurface = colors.text,
        surfaceVariant = colors.sunken, onSurfaceVariant = colors.soft, outline = colors.line, error = colors.danger, surfaceContainerHigh = colors.surface, surfaceContainerLow = colors.surface,
    ) else lightColorScheme(
        primary = colors.teal, onPrimary = Color.White, background = colors.bg, onBackground = colors.text, surface = colors.surface, onSurface = colors.text,
        surfaceVariant = colors.sunken, onSurfaceVariant = colors.soft, outline = colors.line, error = colors.danger, surfaceContainerHigh = colors.surface, surfaceContainerLow = colors.surface,
    )
    val type = Typography(
        displaySmall = TextStyle(fontFamily = display, fontWeight = FontWeight(700), fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.02).em),
        headlineMedium = TextStyle(fontFamily = display, fontWeight = FontWeight(700), fontSize = 27.sp, lineHeight = 32.sp, letterSpacing = (-0.015).em),
        titleLarge = TextStyle(fontFamily = display, fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.01).em),
        titleMedium = TextStyle(fontFamily = body, fontWeight = FontWeight(600), fontSize = 16.sp, lineHeight = 22.sp),
        bodyLarge = TextStyle(fontFamily = body, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = body, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp),
        labelLarge = TextStyle(fontFamily = body, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontFamily = body, fontWeight = FontWeight(500), fontSize = 13.sp, lineHeight = 18.sp),
        labelSmall = TextStyle(fontFamily = body, fontWeight = FontWeight(500), fontSize = 12.sp, lineHeight = 16.sp),
    )
    MaterialTheme(scheme, typography = type) {
        CompositionLocalProvider(LocalInk provides colors, LocalContentColor provides colors.text, LocalBodyFont provides body, LocalTextStyle provides type.bodyLarge.copy(color = colors.text), content = content)
    }
}

fun isArabicScript(text: String): Boolean {
    val letters = text.count { it.isLetter() }
    return letters > 0 && text.count { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' } * 2 > letters
}

/** Text that switches to Nastaliq, right to left, whenever the content is in Urdu script. */
@Composable
fun SmartText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = LocalInk.current.text,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(text, modifier, color = color, style = smartStyle(text, style), textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

fun smartStyle(text: String, style: TextStyle): TextStyle = if (isArabicScript(text)) style.copy(
    fontFamily = Fonts.nastaliq, letterSpacing = TextUnit.Unspecified, lineHeight = style.fontSize * 2.1f, textDirection = TextDirection.Rtl,
) else style.copy(textDirection = TextDirection.ContentOrLtr)
