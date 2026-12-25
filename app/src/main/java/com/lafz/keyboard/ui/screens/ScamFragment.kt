package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.ScamCheck
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.AnswerAdapter
import com.lafz.keyboard.ui.BigField
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.hues
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showTile

/** Checks a message for fraud: first with rules on the phone, then with the AI if the user wants a second opinion. */
class ScamFragment : PageFragment(R.layout.fragment_scam, "Scam check") {
    private val work by lazy { Working<ScamCheck>(graph) { show() } }
    private lateinit var field: BigField

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val example = "Congratulations! You won Rs 25000 from BISP. Send your OTP code now or visit http://bisp-gift.xyz to claim."
        field = BigField(view, "Paste the suspicious message", example) {
            work.value = null
            show()
        }
        val btnAskAi: Button = view.findViewById(R.id.btnAskAi)
        btnAskAi.setOnClickListener {
            val text = field.text
            work.start(text) { onFail, onDone -> graph.ai.scam(text, onFail, onDone) }
        }
        show()
    }

    private fun show() {
        val view = view ?: return
        val boxReport: View = view.findViewById(R.id.boxReport)
        val imgReport: ImageView = view.findViewById(R.id.imgReport)
        val tvReport: TextView = view.findViewById(R.id.tvReport)
        val tvReasons: TextView = view.findViewById(R.id.tvReasons)
        val btnAskAi: Button = view.findViewById(R.id.btnAskAi)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val rvAnswers: RecyclerView = view.findViewById(R.id.rvAnswers)

        val filled = field.text.isNotBlank()
        val report = ScamGuard.check(field.text)
        val hue = when (report.level) { ScamGuard.Level.Danger -> 3; ScamGuard.Level.Careful -> 7; ScamGuard.Level.Safe -> 6 }
        boxReport.showIf(filled)
        imgReport.showTile(if (report.level == ScamGuard.Level.Safe) R.drawable.ic_shield_check else R.drawable.ic_shield_alert, hue)
        tvReport.setTextColor(ContextCompat.getColor(requireContext(), hues[hue]))
        tvReport.text = when (report.level) {
            ScamGuard.Level.Danger -> "Very likely a scam"
            ScamGuard.Level.Careful -> "Be careful with this"
            ScamGuard.Level.Safe -> "No warning signs found"
        }
        tvReasons.text =
            if (report.reasons.isEmpty()) "That does not prove it is safe. Never share a code or PIN with anyone."
            else report.reasons.joinToString("\n") { "• $it" }

        btnAskAi.showIf(filled)
        btnAskAi.text = if (work.busy) "Looking closer…" else "Ask AI for a second opinion"
        boxNote.showNote(work.error, good = false)

        val result = work.value
        rvAnswers.showIf(result != null)
        if (result != null) {
            val label = when (result.verdict) { "scam" -> "AI says: scam"; "safe" -> "AI says: looks safe"; else -> "AI says: suspicious" }
            rvAnswers.adapter = AnswerAdapter(listOf(Answer("${result.reason}\n${result.advice}".trim(), label)), main.speaker::say)
        }
    }

    override fun onDestroyView() {
        work.cancel()
        super.onDestroyView()
    }
}
