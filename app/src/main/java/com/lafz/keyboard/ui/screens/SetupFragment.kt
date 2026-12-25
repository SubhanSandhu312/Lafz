package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.PageFragment

/** "Keyboard setup" in the settings: the two steps, the permissions and a place to practise. */
class SetupFragment : PageFragment(R.layout.fragment_setup, "Keyboard setup") {
    private val permissionSteps = PermissionSteps(this, onCover = false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Android's keyboard list is a dialog over this screen, so the focus is the only sign that a choice was made.
        view.viewTreeObserver.addOnWindowFocusChangeListener { focus -> if (focus && isAdded) showSteps() }
    }

    override fun onResume() {
        super.onResume()
        showSteps()
        permissionSteps.show()
    }

    private fun showSteps() {
        val view = view ?: return
        val tvLead: TextView = view.findViewById(R.id.tvLead)
        val rvSetup: RecyclerView = view.findViewById(R.id.rvSetup)
        tvLead.text = if (KeyboardStatus.of(requireContext()).ready) "Lafz is your keyboard. Try it here." else "Two quick steps, then Lafz works in every app."
        rvSetup.adapter = StepAdapter(setupSteps(requireContext()), onCover = false)
    }
}
