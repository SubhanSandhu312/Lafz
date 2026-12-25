package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.Area
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Row
import com.lafz.keyboard.ui.RowAdapter
import com.lafz.keyboard.ui.hues
import com.lafz.keyboard.ui.padForBars

fun toolIcon(id: String): Int = when (id) {
    "explain" -> R.drawable.ic_book_open
    "simplify" -> R.drawable.ic_feather
    "assignment" -> R.drawable.ic_list_tree
    "math" -> R.drawable.ic_calculator
    "cv" -> R.drawable.ic_briefcase_business
    "linkedin" -> R.drawable.ic_linkedin
    "subject" -> R.drawable.ic_mail
    "meeting" -> R.drawable.ic_list_checks
    "shayari" -> R.drawable.ic_quote
    "occasion" -> R.drawable.ic_gift
    "translate" -> R.drawable.ic_languages
    "caption" -> R.drawable.ic_hash
    "bio" -> R.drawable.ic_at_sign
    "emoji" -> R.drawable.ic_laugh
    "codefix" -> R.drawable.ic_bug
    "codewrite" -> R.drawable.ic_code_xml
    "codeexplain" -> R.drawable.ic_braces
    else -> R.drawable.ic_pen_line
}

/** The second tab: every tool, sorted into groups. */
class ToolsFragment : PageFragment(R.layout.fragment_tools) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.padForBars(top = true, bottom = false)
        val boxAreas: LinearLayout = view.findViewById(R.id.boxAreas)
        for (area in Area.entries) {
            val box = layoutInflater.inflate(R.layout.item_area, boxAreas, false)
            val tvArea: TextView = box.findViewById(R.id.tvArea)
            val rvRows: RecyclerView = box.findViewById(R.id.rvRows)
            tvArea.text = area.label
            tvArea.setTextColor(ContextCompat.getColor(requireContext(), hues[area.hue]))
            rvRows.adapter = RowAdapter(rowsOf(area)) { main.open(it.route) }
            boxAreas.addView(box)
        }
    }

    private fun rowsOf(area: Area): List<Row> {
        val rows = ArrayList<Row>()
        if (area == Area.Writing) {
            rows.add(Row(R.drawable.ic_pen_line, "Writing studio", "Rewrite, fix, soften and convert", area.hue, "studio"))
            rows.add(Row(R.drawable.ic_scan_text, "Screenshot to text", "Read a photo, then reply to it", area.hue, "scan"))
            rows.add(Row(R.drawable.ic_shield_alert, "Scam check", "Inspect a link or message", area.hue, "scam"))
        }
        for (tool in Tools.all) if (tool.area == area) rows.add(Row(toolIcon(tool.id), tool.title, tool.about, area.hue, "tool/${tool.id}"))
        if (area == Area.Students) rows.add(Row(R.drawable.ic_coins, "Unit and currency converter", "Works without internet", area.hue, "convert"))
        if (area == Area.Social) rows.add(Row(R.drawable.ic_type, "Fancy fonts", "Fifteen styles for your bio", area.hue, "fonts"))
        return rows
    }
}
