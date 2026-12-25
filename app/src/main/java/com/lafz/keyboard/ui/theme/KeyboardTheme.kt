package com.lafz.keyboard.ui.theme

import android.graphics.Color
import androidx.core.graphics.ColorUtils


const val Navy = 0xFF0B2545.toInt()
const val Teal = 0xFF14A89D.toInt()

/** The same colour, but see-through: 0 is invisible and 1 is solid. */
fun Int.alpha(share: Float): Int = ColorUtils.setAlphaComponent(this, (share * 255).toInt())

/** What is drawn behind the keys. */
enum class Scene(val moves: Boolean = false) {
    Orbs, Plain,
    Beach, Mountains, Dunes, City, Crescent, Ajrak, Truck,
    Stars(true), Rain(true), Snow(true), Fireflies(true), Aurora(true), Sea(true), Petals(true),
}

enum class LookKind(val label: String) { Classic("Classic"), Plain("Plain colours"), Picture("Pictures"), Moving("Moving") }

/** A keyboard look. [tints] are the colours its [scene] is painted with, back to front. */
data class Skin(
    val id: String,
    val name: String,
    val bg: Int,
    val key: Int,
    val fnKey: Int,
    val text: Int,
    val soft: Int,
    val accent: Int,
    val onAccent: Int,
    val panel: Int,
    val tints: List<Int>,
    val dark: Boolean,
    val scene: Scene = Scene.Orbs,
    /** The accent when it is used for words instead of buttons, light enough to read on the background. */
    val word: Int = accent,
) {
    /** Laid over a picture wherever words sit straight on it: the suggestions, titles and tool pages. */
    val veil get() = if (scene == Scene.Orbs || scene == Scene.Plain) Color.TRANSPARENT else bg.alpha(0.80f)

    val kind get() = when (scene) {
        Scene.Orbs -> LookKind.Classic
        Scene.Plain -> LookKind.Plain
        else -> if (scene.moves) LookKind.Moving else LookKind.Picture
    }
}

private fun c(hex: Long) = (0xFF000000 or hex).toInt()

/** A single calm colour. */
private fun plain(id: String, name: String, bg: Long, key: Long, fn: Long, text: Long, soft: Long, accent: Long, onAccent: Long, dark: Boolean, word: Long = accent) =
    Skin(id, name, c(bg), c(key), c(fn), c(text), c(soft), c(accent), c(onAccent), c(key), emptyList(), dark, Scene.Plain, c(word))

/** A night scene: the keys are dark glass, so the picture shows through and letters stay easy to read. */
private fun night(id: String, name: String, scene: Scene, bg: Long, glass: Long, soft: Long, accent: Long, onAccent: Long, vararg tints: Long) =
    Skin(id, name, c(bg), c(glass).alpha(0.78f), c(glass).alpha(0.92f), c(0xF7F8FC), c(soft), c(accent), c(onAccent), c(glass), tints.map(::c), true, scene)

/** A day scene with milky keys. */
private fun day(id: String, name: String, scene: Scene, bg: Long, fn: Long, text: Long, soft: Long, accent: Long, vararg tints: Long) =
    Skin(id, name, c(bg), Color.WHITE.alpha(0.90f), c(fn).alpha(0.92f), c(text), c(soft), c(accent), Color.WHITE, Color.WHITE, tints.map(::c), false, scene)

val skins = listOf(
    Skin("midnight", "Midnight", Navy, 0xFF223B5C.toInt(), 0xFF17304F.toInt(), 0xFFF4F7FB.toInt(), 0xFFA9BAD0.toInt(), Teal, 0xFF04211F.toInt(), 0xFF122E50.toInt(),
        listOf(0x3314A89D.toInt(), 0x4D6C5CE7.toInt(), 0x2EFF6B6B.toInt()), true, word = 0xFF4FD8CC.toInt()),
    Skin("daylight", "Daylight", 0xFFE6ECF3.toInt(), Color.WHITE, 0xFFD0DBE7.toInt(), Navy, 0xFF4E6078.toInt(), 0xFF0B7F77.toInt(), Color.WHITE, 0xFFF6F9FC.toInt(),
        listOf(0x1F14A89D.toInt(), 0x1F3A86FF.toInt(), 0x14FF6B6B.toInt()), false, word = 0xFF086C65.toInt()),
    Skin("chai", "Doodh Patti", 0xFFEBD9C3.toInt(), 0xFFFBF3E8.toInt(), 0xFFDCC4A6.toInt(), 0xFF3D2413.toInt(), 0xFF6A4A31.toInt(), 0xFF9A4A1C.toInt(), Color.WHITE, 0xFFF7EBDC.toInt(),
        listOf(0x33B9682F.toInt(), 0x26E3A458.toInt(), 0x1F7A3B16.toInt()), false, word = 0xFF7F3A12.toInt()),
    Skin("truck", "Anar", 0xFF7A1230.toInt(), 0xFF9C2446.toInt(), 0xFF620C25.toInt(), 0xFFFFF4DF.toInt(), 0xFFF2C3C0.toInt(), 0xFFF4B942.toInt(), 0xFF3A1200.toInt(), 0xFF8A1A3A.toInt(),
        listOf(0x4DF4B942.toInt(), 0x4014A89D.toInt(), 0x40FF7A3D.toInt()), true),
    Skin("jasmine", "Chambeli", 0xFFDDEBDF.toInt(), 0xFFFBFEFA.toInt(), 0xFFC3DAC8.toInt(), 0xFF12352A.toInt(), 0xFF3B6050.toInt(), 0xFF176B47.toInt(), Color.WHITE, 0xFFEFF7EF.toInt(),
        listOf(0x26F4B942.toInt(), 0x2B2E9B6A.toInt(), 0x1F2E9B6A.toInt()), false),
    Skin("ink", "Kohl", 0xFF0C0D10.toInt(), 0xFF212329.toInt(), 0xFF16181C.toInt(), 0xFFF3F4F6.toInt(), 0xFFA2A7B1.toInt(), 0xFFE9ECF1.toInt(), 0xFF101216.toInt(), 0xFF15171B.toInt(),
        listOf(0x14FFFFFF.toInt(), 0x0FFFFFFF.toInt(), 0x0AFFFFFF.toInt()), true),

    plain("black", "Pure black", 0x000000, 0x1C1C1E, 0x101012, 0xFFFFFF, 0xA5A5AC, 0x3FB8FF, 0x00131F, true),
    plain("paper", "Kaghaz", 0xF3F1EC, 0xFFFFFF, 0xE0DCD3, 0x1E1D1A, 0x5F5B52, 0x2B2A27, 0xFFFFFF, false),
    plain("sky", "Aasman", 0xCFE6FA, 0xFFFFFF, 0xAED3F2, 0x0B2A45, 0x365674, 0x0F62AC, 0xFFFFFF, false, 0x0B5291),
    plain("mint", "Pudina", 0xC6EBDD, 0xFFFFFF, 0xA3D9C5, 0x08362A, 0x2F5E50, 0x0C7257, 0xFFFFFF, false, 0x095E47),
    plain("rose", "Gulab", 0xFBD5DF, 0xFFFFFF, 0xF3B5C6, 0x4A0F25, 0x7A3A51, 0xB8174F, 0xFFFFFF, false, 0x9C0F41),
    plain("lavender", "Banafsha", 0xDDD6F7, 0xFFFFFF, 0xC4B9EF, 0x23174D, 0x524680, 0x5B3FC0, 0xFFFFFF, false, 0x4C32A8),
    plain("mustard", "Sarson", 0xF6D25E, 0xFFF6D8, 0xE8BC39, 0x3A2A00, 0x5E4808, 0x5C3D00, 0xFFFFFF, false),
    plain("forest", "Deodar", 0x12382C, 0x215343, 0x0C2A20, 0xF0F8F3, 0xA5C7B8, 0xF2C35B, 0x2B1D00, true),

    night("beach", "Sahil", Scene.Beach, 0x3A1B4E, 0x2A1740, 0xE3CBE0, 0xFFB45E, 0x3A1600, 0x2C1B52, 0x7A2F5E, 0xC85A4F, 0xFFC46B, 0x1D2148),
    day("hunza", "Hunza", Scene.Mountains, 0xD5E7F4, 0xB9D2E4, 0x10293D, 0x36536B, 0x1E5F8C, 0xBCD9EE, 0xF3F8FB, 0x9DBAD0, 0x7398B3, 0x4F7A6A),
    day("thar", "Thar", Scene.Dunes, 0xFBE3C0, 0xF0CD9B, 0x43240B, 0x704720, 0x8A3F0C, 0xFDEBCB, 0xF9CF8E, 0xEFB56C, 0xDE9A50, 0xFFF7E3),
    night("karachi", "Karachi Raat", Scene.City, 0x111B3A, 0x26376E, 0xB4C2E6, 0xFFD166, 0x2E1F00, 0x0D1531, 0x26356B, 0x1A2650, 0x0B1229, 0xFFD98A),
    night("crescent", "Chand Raat", Scene.Crescent, 0x0E2A3F, 0x1C4B67, 0xACCBDB, 0xF3D28B, 0x2C1F00, 0x0A1F33, 0x17506A, 0xF7E3B0, 0x071826, 0xF3D28B),
    night("ajrak", "Ajrak", Scene.Ajrak, 0x5B1220, 0x3A0C1A, 0xF0C5C0, 0xF6EBDD, 0x3A0C1A, 0x5B1220, 0x16254F, 0xF6EBDD, 0x8E2233)
        .let { it.copy(key = it.key.alpha(0.90f)) },
    night("truckart", "Truck Art", Scene.Truck, 0x0D4F52, 0x0A3639, 0xB7DDD6, 0xFFC93C, 0x332200, 0x0D4F52, 0xE8443A, 0xFFC93C, 0x2FA56F, 0xFFF3DC),

    night("stars", "Taray", Scene.Stars, 0x0B1030, 0x232A5E, 0xB3BBE6, 0xB9A5FF, 0x1A0E45, 0x070B22, 0x241C58, 0xFFFFFF, 0xCFC2FF),
    night("rain", "Barish", Scene.Rain, 0x1D2F3D, 0x2E4759, 0xB3C9D6, 0x7FD1F0, 0x05202C, 0x15232E, 0x365469, 0xA9D3E8),
    night("snow", "Baraf", Scene.Snow, 0x24476B, 0x1B3A5A, 0xC3D7EA, 0xD9F0FF, 0x0D2A45, 0x1A3553, 0x4478A3, 0xFFFFFF),
    night("fireflies", "Jugnu", Scene.Fireflies, 0x0E2419, 0x274F40, 0xAECBB8, 0xE6F27A, 0x202700, 0x081710, 0x1C4632, 0xEAF77D),
    night("aurora", "Aurora", Scene.Aurora, 0x0A1A2E, 0x1A3552, 0xAFCBD8, 0x6FF0C2, 0x00281C, 0x07121F, 0x25D39A, 0x3E8BE8, 0x9A5CE6),
    night("sea", "Samandar", Scene.Sea, 0x063A57, 0x0B4A6B, 0xABD3E4, 0x7DE8E0, 0x00302E, 0x04263D, 0x0C5C7E, 0x11789A, 0x1E97AF),
    day("petals", "Bahaar", Scene.Petals, 0xFCE4EC, 0xF6C6D6, 0x4A1230, 0x7B3A58, 0xB01E5E, 0xFFF3F6, 0xF9CBDA, 0xEF8FB0, 0xF7B4CA),
)

fun skin(id: String) = skins.find { it.id == id } ?: skins.first()
