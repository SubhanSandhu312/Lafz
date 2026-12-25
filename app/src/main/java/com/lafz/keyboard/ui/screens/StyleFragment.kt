package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Toggle
import com.lafz.keyboard.ui.ToggleAdapter
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote

/** Learns a short description of how the user writes, so that rewrites sound like them. */
class StyleFragment : PageFragment(R.layout.fragment_style, "My writing style") {
    private val work by lazy { Working<String>(graph) { show() } }
    private lateinit var etStyle: EditText
    private lateinit var etSamples: EditText
    private val toggles = ToggleAdapter(emptyList())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        etStyle = view.findViewById(R.id.etStyle)
        etSamples = view.findViewById(R.id.etSamples)
        val rvUseStyle: RecyclerView = view.findViewById(R.id.rvUseStyle)
        val btnForget: Button = view.findViewById(R.id.btnForget)
        val btnLearn: Button = view.findViewById(R.id.btnLearn)
        val btnDrafts: Button = view.findViewById(R.id.btnDrafts)

        rvUseStyle.adapter = toggles
        etStyle.doAfterTextChanged { text ->
            if (text.toString() != graph.settings.now.styleNote) graph.settings.update { it.copy(styleNote = text.toString()) }
        }
        etSamples.doAfterTextChanged { show() }
        btnForget.setOnClickListener { graph.settings.update { it.copy(styleNote = "") } }
        btnLearn.setOnClickListener {
            val text = etSamples.text.toString()
            learn(text, text.lines().filter { it.isNotBlank() })
        }
        btnDrafts.setOnClickListener { learn("", drafts()) }
        watch(graph.settings.listeners) { show() }
        watch(graph.store.listeners) { show() }
    }

    private fun learn(input: String, samples: List<String>) = work.start(input) { onFail, onDone ->
        graph.ai.learnStyle(samples, onFail) { note ->
            graph.settings.update { it.copy(styleNote = note, learnStyle = true) }
            onDone(note)
        }
    }

    /** What the user wrote before Lafz polished it. */
    private fun drafts() = graph.store.history.map { it.before }.filter { it.length > 15 }.distinct().take(20)

    private fun show() {
        val view = view ?: return
        val boxStyle: View = view.findViewById(R.id.boxStyle)
        val btnLearn: Button = view.findViewById(R.id.btnLearn)
        val btnDrafts: Button = view.findViewById(R.id.btnDrafts)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val now = graph.settings.now

        boxStyle.showIf(now.styleNote.isNotBlank())
        if (etStyle.text.toString() != now.styleNote) etStyle.setText(now.styleNote)
        toggles.show(listOf(Toggle("Use my style", "", now.learnStyle) { on -> graph.settings.update { it.copy(learnStyle = on) } }))
        btnLearn.text = if (work.busy) "Reading your style…" else "Learn my style"
        btnLearn.isEnabled = etSamples.text.length > 40 && !work.busy
        val count = drafts().size
        btnDrafts.showIf(count >= 3)
        btnDrafts.text = "Learn from my last $count drafts"
        if (work.value != null) boxNote.showNote("Done. Lafz will match this from now on.") else boxNote.showNote(work.error, good = false)
    }

    override fun onDestroyView() {
        work.cancel()
        super.onDestroyView()
    }
}
