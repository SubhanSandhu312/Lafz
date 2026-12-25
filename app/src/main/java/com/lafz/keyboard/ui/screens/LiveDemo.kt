package com.lafz.keyboard.ui.screens

import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showSmart

/** Plays three small conversations in layout/live_demo.xml: a draft, what Lafz notices, and the better message. */
class LiveDemo(private val view: View) {
    private val tvDraft: TextView = view.findViewById(R.id.tvDraft)
    private val tvWarning: TextView = view.findViewById(R.id.tvWarning)
    private val tvBetter: TextView = view.findViewById(R.id.tvBetter)
    private val handler = Handler(Looper.getMainLooper())
    private var number = 0

    private val examples = listOf(
        listOf("Salam sir, kindly review my draft.", "Might sound abrupt. Try a softer version?", "Dear Sir, I would be grateful if you could review my draft."),
        listOf("kal meeting hai time pe ana", "Roman Urdu found. Send it in Urdu?", "کل میٹنگ ہے، براہِ کرم وقت پر آ جائیے گا۔"),
        listOf("why havent you replied yet", "This can sound pushy. Try a softer version?", "Hi! Just checking in. Did you get a chance to see my message?"),
    )

    fun start() {
        val (draft, warning, better) = examples[number]
        tvDraft.showSmart(draft)
        tvWarning.showSmart(warning)
        tvBetter.showSmart(better)
        view.contentDescription = "Example. Draft: $draft Lafz suggests: $better"
        for (bubble in listOf(tvDraft, tvWarning, tvBetter)) bubble.visibility = View.INVISIBLE
        handler.postDelayed({ rise(tvDraft) }, 350)
        handler.postDelayed({ rise(tvWarning) }, 1650)
        handler.postDelayed({ rise(tvBetter) }, 3150)
        handler.postDelayed({
            number = (number + 1) % examples.size
            start()
        }, 7600)
    }

    fun stop() = handler.removeCallbacksAndMessages(null)

    private fun rise(bubble: TextView) {
        bubble.visibility = View.VISIBLE
        bubble.alpha = 0f
        bubble.translationY = 18.dp.toFloat()
        bubble.animate().alpha(1f).translationY(0f).setDuration(300).start()
    }
}
