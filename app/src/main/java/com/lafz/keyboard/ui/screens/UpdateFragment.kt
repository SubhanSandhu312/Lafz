package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote

/** What is new, the download, and the hand-over to Android. */
class UpdateFragment : PageFragment(R.layout.fragment_update, "Updates") {
    private var unreachable = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val btnCheck: Button = view.findViewById(R.id.btnCheck)
        val btnGet: Button = view.findViewById(R.id.btnGet)
        btnCheck.setOnClickListener { check(false) }
        btnGet.setOnClickListener { fetchAndInstall() }
        watch(graph.updates.listeners) { show(view) }

        // "start" means the user already said yes, in the notification or in the question.
        check(savedInstanceState == null && requireArguments().getBoolean("start"))
    }

    override fun onResume() {
        super.onResume()
        show(requireView()) // The user may come back from Android's switch for installing.
    }

    private fun check(start: Boolean) = graph.updates.check(now = true) { reached ->
        unreachable = !reached && graph.updates.available
        val view = view
        if (view != null) {
            show(view)
            if (start && graph.updates.state.release != null) fetchAndInstall()
        }
    }

    private fun fetchAndInstall() = graph.updates.fetch { if (isAdded) graph.updates.install(requireContext()) }

    private fun show(view: View) {
        val updates = graph.updates
        val state = updates.state
        val release = state.release
        val tvVersion: TextView = view.findViewById(R.id.tvVersion)
        val tvLead: TextView = view.findViewById(R.id.tvLead)
        val btnCheck: Button = view.findViewById(R.id.btnCheck)
        val boxNew: View = view.findViewById(R.id.boxNew)
        btnCheck.showIf(release == null && updates.available)
        boxNew.showIf(release != null)
        if (release == null) {
            tvVersion.text = "Lafz ${BuildConfig.VERSION_NAME}"
            tvLead.text =
                if (!updates.available) "This copy was built by hand and does not look for updates."
                else if (state.checking) "Looking for a newer version…"
                else if (unreachable) "Lafz cannot look for updates right now. Check your internet."
                else "You have the newest version."
            return
        }

        val boxNotes: View = view.findViewById(R.id.boxNotes)
        val tvNotes: TextView = view.findViewById(R.id.tvNotes)
        val boxProgress: View = view.findViewById(R.id.boxProgress)
        val progress: LinearProgressIndicator = view.findViewById(R.id.progress)
        val tvProgress: TextView = view.findViewById(R.id.tvProgress)
        val btnGet: Button = view.findViewById(R.id.btnGet)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val tvAsk: TextView = view.findViewById(R.id.tvAsk)

        tvVersion.text = "Lafz ${release.name}"
        tvLead.text = "You have ${BuildConfig.VERSION_NAME}. Your people, history, looks and keyboard stay as they are."
        boxNotes.showIf(release.notes.isNotEmpty())
        tvNotes.text = release.notes.joinToString("\n") { "•  $it" }

        val percent = ((state.progress ?: 0f) * 100).toInt()
        boxProgress.showIf(state.progress != null)
        progress.progress = percent
        tvProgress.text = "Downloading, $percent%"
        btnGet.showIf(state.progress == null)
        val size = if (release.size > 0) ", %.1f MB".format(release.size / 1_048_576f) else ""
        btnGet.text = if (state.file != null) "Install" else "Download and install$size"

        boxNote.showNote(state.error, good = false)
        tvAsk.text =
            if (state.file != null && !updates.mayInstall) "Android asks once whether Lafz may install its updates. Turn on the switch there, come back and tap Install."
            else "Android shows its own question before it installs anything."
    }

    companion object {
        fun of(start: Boolean): UpdateFragment {
            val fragment = UpdateFragment()
            fragment.arguments = Bundle().apply { putBoolean("start", start) }
            return fragment
        }
    }
}
