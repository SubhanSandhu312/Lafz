package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ime.LookAdapter
import com.lafz.keyboard.ui.KeyboardPreview
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.theme.LookKind
import com.lafz.keyboard.ui.theme.skins

/** All looks of the keyboard in groups. A tap changes the keyboard at once. */
class LookFragment : PageFragment(R.layout.fragment_look, "Keyboard look") {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val boxLooks: LinearLayout = view.findViewById(R.id.boxLooks)
        val preview = KeyboardPreview(view)
        val teal = ContextCompat.getColor(requireContext(), R.color.brand_teal)
        val adapters = ArrayList<LookAdapter>()
        for (kind in LookKind.entries) {
            val box = layoutInflater.inflate(R.layout.item_look_kind, boxLooks, false)
            val tvKind: TextView = box.findViewById(R.id.tvKind)
            val rvLooks: RecyclerView = box.findViewById(R.id.rvLooks)
            val adapter = LookAdapter(skins.filter { it.kind == kind }, big = true) { look -> graph.settings.update { it.copy(theme = look.id) } }
            tvKind.text = kind.label
            rvLooks.adapter = adapter
            adapters.add(adapter)
            boxLooks.addView(box)
        }
        watch(graph.settings.listeners) {
            preview.show(graph.settings.now)
            for (adapter in adapters) adapter.show(graph.settings.now.theme, teal)
        }
    }
}
