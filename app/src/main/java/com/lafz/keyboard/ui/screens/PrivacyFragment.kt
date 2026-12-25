package com.lafz.keyboard.ui.screens

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Worker
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Toggle
import com.lafz.keyboard.ui.ToggleAdapter
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote

/** What is sent, what stays on the phone, and in which apps the AI may help. */
class PrivacyFragment : PageFragment(R.layout.fragment_privacy, "Privacy") {
    private class App(val name: String, val pkg: String)

    private var apps: List<App> = emptyList()
    private val aiToggle = ToggleAdapter(emptyList())
    private val keepToggle = ToggleAdapter(emptyList())
    private val appToggles = ToggleAdapter(emptyList())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rvAi: RecyclerView = view.findViewById(R.id.rvAi)
        val rvKeep: RecyclerView = view.findViewById(R.id.rvKeep)
        val rvApps: RecyclerView = view.findViewById(R.id.rvApps)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val btnDeleteAll: Button = view.findViewById(R.id.btnDeleteAll)
        rvAi.adapter = aiToggle
        rvKeep.adapter = keepToggle
        rvApps.adapter = appToggles
        boxNote.showNote(null)
        btnDeleteAll.setOnClickListener { askToDelete(boxNote) }
        watch(graph.settings.listeners) { show() }

        // Asking Android for the names of all apps takes a moment.
        val manager = requireContext().packageManager
        val own = requireContext().packageName
        Worker.run {
            val found = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { App(it.loadLabel(manager).toString(), it.activityInfo.packageName) }
                .distinctBy { it.pkg }
                .filter { it.pkg != own }
                .sortedBy { it.name.lowercase() }
            Worker.onMain {
                apps = found
                show()
            }
        }
    }

    private fun show() {
        val view = view ?: return
        val now = graph.settings.now
        val way = if (graph.client.shared) "When you tap an AI button, that text goes through the Lafz server to Google Gemini, or OpenRouter if Gemini is busy. The server does not keep it"
        else "When you tap an AI button, that text goes to Google Gemini, or OpenRouter if Gemini is busy"
        aiToggle.show(listOf(Toggle("AI help", way, now.aiConsent) { on -> graph.settings.update { it.copy(aiConsent = on) } }))
        keepToggle.show(listOf(Toggle("Keep history", "The last 200 results, encrypted", now.saveHistory) { on -> graph.settings.update { it.copy(saveHistory = on) } }))
        val boxApps: View = view.findViewById(R.id.boxApps)
        boxApps.showIf(apps.isNotEmpty())
        appToggles.show(apps.map { app ->
            Toggle(app.name, "", app.pkg !in now.blockedApps) { on ->
                graph.settings.update { it.copy(blockedApps = if (on) it.blockedApps - app.pkg else it.blockedApps + app.pkg) }
            }
        })
    }

    private fun askToDelete(boxNote: View) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete everything?")
            .setMessage("This removes your history, people, templates, learned words, writing style and what Lafz learned about your typing. Your account and the places of your keys stay. It cannot be undone.")
            .setPositiveButton("Delete everything") { _, _ ->
                graph.store.deleteEverything()
                graph.boards.forgetLearned()
                boxNote.showNote("Everything is gone: history, people, templates, learned words and style.")
            }
            .setNegativeButton("Keep it", null)
            .show()
    }
}
