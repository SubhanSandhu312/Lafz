package com.lafz.keyboard.ime

import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.Graph
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.theme.Skin

/** Works layout/keyboard_tool.xml: the waiting tool, its options, and the only button that runs it. */
class KeyboardToolBar(private val view: View, private val graph: Graph, private val c: KeyboardController) {
    private val rvTool: RecyclerView = view.findViewById(R.id.rvTool)
    private val btnGo: TextView = view.findViewById(R.id.btnGo)
    private val btnDisarm: ImageButton = view.findViewById(R.id.btnDisarm)
    private val chips = KeyChipAdapter()

    /** The question whose answers are shown now, for example "Tone". */
    private var open: String? = null
    private var tool = ""

    /** One question of the tool: its name, the chosen answer and all answers. */
    private class Slot(val label: String, val now: String, val options: List<String>, val onPick: (Int) -> Unit)

    init {
        rvTool.adapter = chips
        btnGo.setOnClickListener { c.go() }
        btnDisarm.setOnClickListener { c.disarm() }
    }

    fun show(skin: Skin) {
        val armed = c.armed
        view.showIf(armed != null && c.panel == Panel.Keys)
        if (armed == null) { tool = ""; return }
        if (armed.tool.id != tool) {
            tool = armed.tool.id
            // Writing a message always asks for its language first.
            open = if (tool == "write") "Language" else null
        }
        view.setBackgroundColor(skin.veil)
        btnGo.fill(skin.accent)
        btnGo.setTextColor(skin.onAccent)
        btnGo.contentDescription = "Run ${armed.tool.name}"
        btnDisarm.fill(skin.fnKey)
        btnDisarm.setColorFilter(skin.text)

        val slots = slotsOf(armed)
        val slot = slots.find { it.label == open }
        if (slot == null) {
            val name = KeyChip(armed.tool.name, icon = armed.tool.icon, title = true) {}
            chips.show(listOf(name) + slots.map { KeyChip(it.now, quiet = true, more = true) { turnTo(it.label, skin) } }, skin)
        } else {
            val back = KeyChip("", icon = R.drawable.ic_chevron_left, quiet = true, say = "Back") { turnTo(null, skin) }
            chips.show(listOf(back) + slot.options.mapIndexed { i, option ->
                KeyChip(option, on = option == slot.now) {
                    open = null
                    slot.onPick(i)
                    turnTo(null, skin)
                }
            }, skin)
        }
    }

    private fun turnTo(question: String?, skin: Skin) {
        open = question
        show(skin)
        rvTool.scrollToPosition(0)
    }

    private fun slotsOf(armed: Armed): List<Slot> {
        val slots = ArrayList<Slot>()
        for ((n, choice) in armed.tool.choices.withIndex()) slots.add(Slot(choice.label, armed.picks[n], choice.options) { i -> c.set(n, choice.options[i]) })
        if (armed.tool.personal) {
            val people = graph.store.contacts
            val tones = Tone.entries.map { if (it == Tone.Auto) "Auto tone" else it.label }
            slots.add(Slot("For", c.contact?.name ?: "Anyone", listOf("Anyone") + people.map { it.name }) { i -> c.choose(people.getOrNull(i - 1)) })
            slots.add(Slot("Tone", tones[c.tone.ordinal], tones) { i -> c.tone = Tone.entries[i] })
        }
        return slots
    }
}
