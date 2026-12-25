package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.AnswerAdapter
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showOrHide

/** Which AI answered last and how fast, with a button to try it. */
class EngineFragment : PageFragment(R.layout.fragment_engine, "AI engine") {
    private val work by lazy { Working<String>(graph) { show() } }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val tvEngine: TextView = view.findViewById(R.id.tvEngine)
        val btnTest: Button = view.findViewById(R.id.btnTest)
        tvEngine.text = if (graph.client.shared) "Requests go through the Lafz server, which passes them to Google Gemini, or to OpenRouter when Gemini is busy. The server does not keep your text."
        else "Requests rotate through ${graph.client.keyCount} Gemini keys. If one reaches its limit the next takes over, and if Gemini is down OpenRouter answers."
        btnTest.setOnClickListener {
            work.start("") { onFail, onDone -> graph.ai.convert("Everything is working well", Lang.Urdu, onFail, onDone) }
        }
        watch(graph.client.listeners) { show() }
    }

    private fun show() {
        val view = view ?: return
        val tvProvider: TextView = view.findViewById(R.id.tvProvider)
        val tvCalls: TextView = view.findViewById(R.id.tvCalls)
        val btnTest: Button = view.findViewById(R.id.btnTest)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val rvAnswers: RecyclerView = view.findViewById(R.id.rvAnswers)
        val state = graph.client.state

        tvProvider.text = if (state.calls == 0) "No requests yet" else state.provider
        val requests = if (state.calls == 1) "1 request" else "${state.calls} requests"
        tvCalls.showOrHide(if (state.calls == 0) null else "Last answer took ${"%.1f".format(state.millis / 1000f)} s. $requests since the app started, ${state.backupCalls} by the backup.")
        btnTest.isEnabled = !work.busy
        btnTest.text = if (work.busy) "Testing…" else "Run a test"
        boxNote.showNote(work.error, good = false)
        val answer = work.value
        rvAnswers.showIf(answer != null)
        if (answer != null) rvAnswers.adapter = AnswerAdapter(listOf(Answer(answer, "It works")), main.speaker::say)
    }

    override fun onDestroyView() {
        work.cancel()
        super.onDestroyView()
    }
}
