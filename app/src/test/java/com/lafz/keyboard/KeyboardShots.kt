package com.lafz.keyboard

import com.lafz.keyboard.ime.Belt
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.Panel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardShots : Shots() {
    @Test fun idle() = keyboard("k01_idle")
    @Test fun typing() = keyboard("k02_typing", typed = "Thank you for the univ")
    @Test fun rude() = keyboard("k03_rude", typed = "why are you so stupid")
    @Test fun ai() = keyboard("k04_ai", typed = "sir i am not come tomorrow") { it.panel = Panel.Ai }
    @Test fun versions() = keyboard("k05_versions", typed = "sir i am not come", change = result(rewrites))
    @Test fun mistakes() = keyboard("k06_mistakes", theme = "daylight", typed = "I didn't went", change = result(fixes))
    @Test fun urdu() = keyboard("k07_urdu", typed = "آپ کیسے", change = layout(Layout.Urdu))
    @Test fun converted() = keyboard("k08_converted", theme = "truck", typed = "kal class", change = result(poem))
    @Test fun daylight() = keyboard("k09_daylight", theme = "daylight", typed = "25*4=")
    @Test fun chai() = keyboard("k10_chai", theme = "chai")
    @Test fun voice() = keyboard("k11_voice") { it.panel = Panel.Voice }
    @Test fun languages() = keyboard("k12_languages", theme = "jasmine") { it.panel = Panel.Languages }
    @Test fun emoji() = keyboard("k13_emoji") { it.panel = Panel.Emoji }
    @Test fun password() = keyboard("k14_password", theme = "ink", password = true)
    @Test fun scam() = keyboard("k15_scam") { it.copied("You won a prize! Send your OTP") }
    @Test fun writeForMe() = keyboard("k19_write", typed = "tell sir that i am late today") { it.panel = Panel.Ai }
    @Test fun request() = keyboard("k20_request", typed = "tell sir that i am late today")
    @Test fun toolsWhileTyping() = keyboard("k21_tools", typed = "Thank you for the univ") { it.toggleTools() }
    @Test fun armed() = keyboard("k22_armed", typed = "tell sir that i am late today") { it.pick(Belt.find("write")!!) }
    @Test fun armedEmpty() = keyboard("k23_armed_empty", theme = "daylight") { it.pick(Belt.find("occasion")!!) }
    @Test fun allTools() = keyboard("k24_all_tools") { it.show(Panel.Tools) }
    @Test fun favourites() = keyboard("k25_favourites") { it.editFavourites() }
    @Test fun people() = keyboard("k26_people") { it.showPeople() }
    @Test fun sliding() = keyboard("k27_sliding", typed = "Sir I am late today") { it.selectWords(3) }
    /** Every look with suggestions on, to judge how the letters read. */
    @Test fun allLooks() {
        val chosen = androidx.compose.runtime.mutableStateOf(com.lafz.keyboard.ui.theme.skins.first())
        rule.mainClock.autoAdvance = false
        rule.setContent { com.lafz.keyboard.ui.theme.LafzTheme(false) { LookSample(chosen.value) } }
        com.lafz.keyboard.ui.theme.skins.forEach { rule.runOnUiThread { chosen.value = it }; snapQuick("look_${it.id}") }
    }
    @Test fun looksPanel() = keyboard("k28_looks", theme = "stars") { it.show(Panel.Looks) }
    @Test fun resize() = keyboard("k17_resize") { it.panel = Panel.Resize }
    @Test fun oneHanded() {
        graph.settings.update { it.copy(board = com.lafz.keyboard.ime.Board(1.3f, 90)) }
        keyboard("k18_one_handed", typed = "Hello")
        graph.settings.update { it.copy(board = com.lafz.keyboard.ime.Board()) }
    }
    @Test fun offer() = keyboard("k29_offer") { it.banner = com.lafz.keyboard.ime.Banner.Offer }
    @Test fun judge() = keyboard("k30_judge", theme = "daylight") { it.banner = com.lafz.keyboard.ime.Banner.Judge }
    @Test fun newVersion() = keyboard("k31_update", theme = "chai") { it.banner = com.lafz.keyboard.ime.Banner.Update("1.3") }
    @Test fun code() = keyboard("k32_code", typed = "def average(numbers)", change = result(com.lafz.keyboard.ime.Result.Code("x", "Corrected code", "def average(numbers):\n    total = 0\n    for n in numbers:\n        total += n\n    return total / len(numbers)", "• Added the missing colon after the function name.\n• total = n replaced the sum, so it is now total += n.")))
    @Test fun arranged() {
        graph.settings.update { it.copy(board = com.lafz.keyboard.ime.Preset.WideSpace.change(com.lafz.keyboard.ime.Board()).swap("q", "@Emoji").copy(round = 18, gap = 4f, letters = 1.2f)) }
        keyboard("k33_arranged", theme = "stars", typed = "Hello")
        graph.settings.update { it.copy(board = com.lafz.keyboard.ime.Board()) }
    }
    @Test fun hindi() = keyboard("k16_hindi", change = layout(Layout.Hindi))
}
