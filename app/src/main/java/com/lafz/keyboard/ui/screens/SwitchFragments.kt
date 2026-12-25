package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.KeyboardPreview
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Row
import com.lafz.keyboard.ui.RowAdapter
import com.lafz.keyboard.ui.Toggle
import com.lafz.keyboard.ui.ToggleAdapter

// Two pages that are only lists of switches. Each switch writes its new state into the settings.

class AccessFragment : PageFragment(R.layout.fragment_access, "Accessibility") {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rvToggles: RecyclerView = view.findViewById(R.id.rvToggles)
        val preview = KeyboardPreview(view)
        val toggles = ToggleAdapter(toggles())
        rvToggles.adapter = toggles
        watch(graph.settings.listeners) {
            preview.show(graph.settings.now)
            toggles.show(toggles())
        }
    }

    private fun toggles(): List<Toggle> {
        val now = graph.settings.now
        return listOf(
            Toggle("Larger keys", "Taller rows that are easier to hit", now.largeKeys) { on -> graph.settings.update { it.copy(largeKeys = on) } },
            Toggle("Easy-reading font", "Lexend, designed to make reading smoother, for people with dyslexia too", now.dyslexiaFont) { on -> graph.settings.update { it.copy(dyslexiaFont = on) } },
            Toggle("Voice first", "Open with the microphone instead of keys", now.voiceFirst) { on -> graph.settings.update { it.copy(voiceFirst = on) } },
            Toggle("Number row", "Always show 1 to 0", now.numberRow) { on -> graph.settings.update { it.copy(numberRow = on) } },
        )
    }
}

class TypingFragment : PageFragment(R.layout.fragment_typing, "Typing") {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rvToggles: RecyclerView = view.findViewById(R.id.rvToggles)
        val rvBoard: RecyclerView = view.findViewById(R.id.rvBoard)
        val rvWarnings: RecyclerView = view.findViewById(R.id.rvWarnings)
        val toggles = ToggleAdapter(toggles())
        val warnings = ToggleAdapter(warnings())
        rvToggles.adapter = toggles
        rvWarnings.adapter = warnings
        rvBoard.adapter = RowAdapter(listOf(Row(R.drawable.ic_scaling, "My keyboard", "Move keys, change sizes, learn from my slips", 6, "board"))) { main.open(it.route) }
        watch(graph.settings.listeners) {
            toggles.show(toggles())
            warnings.show(warnings())
        }
    }

    private fun toggles(): List<Toggle> {
        val now = graph.settings.now
        return listOf(
            Toggle("Autocorrect", "Never touches Roman Urdu sentences", now.autocorrect) { on -> graph.settings.update { it.copy(autocorrect = on) } },
            Toggle("Pop-up on key press", "Shows the letter above your finger", now.keyPopup) { on -> graph.settings.update { it.copy(keyPopup = on) } },
            Toggle("Learn from my slips", "Notices keys you often miss and offers a tiny fix. Nothing changes without your yes", now.learnTyping) { on -> graph.settings.update { it.copy(learnTyping = on) } },
            Toggle("Capital letters", "At the start of a sentence", now.autoCapital) { on -> graph.settings.update { it.copy(autoCapital = on) } },
            Toggle("Vibrate on key press", "", now.haptics) { on -> graph.settings.update { it.copy(haptics = on) } },
            Toggle("Key sound", "", now.sound) { on -> graph.settings.update { it.copy(sound = on) } },
        )
    }

    private fun warnings(): List<Toggle> {
        val now = graph.settings.now
        return listOf(
            Toggle("Might sound rude", "Checked on your phone as you type", now.rudeWarning) { on -> graph.settings.update { it.copy(rudeWarning = on) } },
            Toggle("Scam alerts", "Checked on your phone when you copy", now.scamAlert) { on -> graph.settings.update { it.copy(scamAlert = on) } },
            Toggle("Clipboard help", "Offer reply, summary and translation", now.clipboardAi) { on -> graph.settings.update { it.copy(clipboardAi = on) } },
            Toggle("Smart replies", "A quiet notification for new chats", now.smartReplies) { on -> graph.settings.update { it.copy(smartReplies = on) } },
        )
    }
}
