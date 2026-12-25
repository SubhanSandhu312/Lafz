package com.lafz.keyboard.ui

import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.lafz.keyboard.Graph
import com.lafz.keyboard.MainActivity
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Listeners
import com.lafz.keyboard.graph

/** What all screens of the app have in common. A screen passes its layout and does its own work in onViewCreated. */
abstract class PageFragment(layout: Int, private val title: String = "") : Fragment(layout) {
    val graph: Graph get() = requireContext().graph
    val main: MainActivity get() = requireActivity() as MainActivity

    /** Set by screens with the navy cover, so the clock and the battery turn white. */
    open val navyTop = false
    open val navyBottom = false

    private val watched = ArrayList<Pair<Listeners, () -> Unit>>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        main.colorBars(navyTop, navyBottom)
        // Screens with a page_header have a title and a back button.
        val tvPageTitle: TextView? = view.findViewById(R.id.tvPageTitle)
        tvPageTitle?.text = title
        val btnBack: ImageButton? = view.findViewById(R.id.btnBack)
        btnBack?.setOnClickListener { main.onBackPressedDispatcher.onBackPressed() }
        if (tvPageTitle != null) view.padForBars(top = true, bottom = true)
    }

    /** Runs [show] now and after every change, for as long as the screen is there. */
    fun watch(listeners: Listeners, show: () -> Unit) {
        listeners.add(show)
        watched.add(Pair(listeners, show))
        show()
    }

    override fun onDestroyView() {
        for ((listeners, show) in watched) listeners.remove(show)
        watched.clear()
        main.speaker.stop()
        super.onDestroyView()
    }
}
