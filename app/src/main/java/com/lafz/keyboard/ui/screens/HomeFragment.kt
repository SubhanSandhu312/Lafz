package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.data.DayStat
import com.lafz.keyboard.data.Stats
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Row
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showTile
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** The first tab: the cover with a live example, the week in numbers and four quick ways in. */
class HomeFragment : PageFragment(R.layout.fragment_home) {
    override val navyTop = true
    private lateinit var demo: LiveDemo

    private val shortcuts = listOf(
        Row(R.drawable.ic_quote, "Shayari", "Couplets for your mood", 3, "tool/shayari"),
        Row(R.drawable.ic_scan_text, "Scan a photo", "Turn it into text", 1, "scan"),
        Row(R.drawable.ic_shield_alert, "Is it a scam?", "Check before you tap", 7, "scam"),
        Row(R.drawable.ic_pen_line, "Studio", "Rewrite, fix, convert", 0, "studio"),
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val cover: View = view.findViewById(R.id.cover)
        cover.padForBars(top = true, bottom = false)
        demo = LiveDemo(view.findViewById(R.id.demo))

        val tvHello: TextView = view.findViewById(R.id.tvHello)
        watch(graph.settings.listeners) {
            val name = graph.settings.now.name
            tvHello.text = if (name.isBlank()) "Assalam-o-Alaikum" else "Salam, $name"
        }

        val rvShortcuts: RecyclerView = view.findViewById(R.id.rvShortcuts)
        rvShortcuts.layoutManager = GridLayoutManager(requireContext(), 2)
        rvShortcuts.adapter = ShortcutAdapter(shortcuts) { main.open(it.route) }

        watch(graph.store.listeners) { showWeek(view, graph.store.stats) }
        watch(graph.updates.listeners) { showUpdate(view) }
    }

    override fun onResume() {
        super.onResume()
        demo.start()
        showStartButton()
    }

    override fun onPause() {
        demo.stop()
        super.onPause()
    }

    private fun showStartButton() {
        val view = requireView()
        val ready = KeyboardStatus.of(requireContext()).ready
        val btnStart: LinearLayout = view.findViewById(R.id.btnStart)
        val imgStart: ImageView = view.findViewById(R.id.imgStart)
        val tvStart: TextView = view.findViewById(R.id.tvStart)
        imgStart.setImageResource(if (ready) R.drawable.ic_pen_line else R.drawable.ic_keyboard)
        tvStart.text = if (ready) "Open writing studio" else "Turn on the keyboard"
        btnStart.setOnClickListener { main.open(if (ready) "studio" else "setup") }
    }

    private fun showUpdate(view: View) {
        val release = graph.updates.state.release
        val boxUpdate: View = view.findViewById(R.id.boxUpdate)
        if (release == null) boxUpdate.showNote(null)
        else boxUpdate.showNote("Lafz ${release.name} is ready. ${release.notes.firstOrNull() ?: ""}", action = "Update") { main.open("update") }
    }

    private fun showWeek(view: View, stats: Stats) {
        val tvWords: TextView = view.findViewById(R.id.tvWords)
        val tvWordsAbout: TextView = view.findViewById(R.id.tvWordsAbout)
        val imgStreak: ImageView = view.findViewById(R.id.imgStreak)
        val tvStreak: TextView = view.findViewById(R.id.tvStreak)
        tvWords.text = "${stats.wordsThisWeek}"
        tvWordsAbout.text = if (stats.wordsThisWeek == 1) "word polished this week" else "words polished this week"
        tvStreak.text = if (stats.streak == 0) "Start a streak" else "${stats.streak} day streak"
        imgStreak.setColorFilter(ContextCompat.getColor(requireContext(), if (stats.streak > 0) R.color.hue7 else R.color.soft))

        val rvWeek: RecyclerView = view.findViewById(R.id.rvWeek)
        rvWeek.layoutManager = GridLayoutManager(requireContext(), 7)
        rvWeek.adapter = DayAdapter(stats.week)
    }
}

/** The four big buttons. */
class ShortcutAdapter(private val items: List<Row>, private val onItemClick: (Row) -> Unit) : RecyclerView.Adapter<ShortcutAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imgIcon: ImageView = view.findViewById(R.id.imgIcon)
        val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        val tvAbout: TextView = view.findViewById(R.id.tvAbout)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_shortcut, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.imgIcon.showTile(item.icon, item.hue)
        holder.tvTitle.text = item.title
        holder.tvAbout.text = item.about
        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount() = items.size
}

/** The bar chart of the week. The best day carries its number, and tapping a bar shows that day instead. */
class DayAdapter(private val days: List<DayStat>) : RecyclerView.Adapter<DayAdapter.ViewHolder>() {
    private val best = days.maxOf { it.words }
    private var picked = -1
    private var grown = false

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvCount: TextView = view.findViewById(R.id.tvCount)
        val vBar: View = view.findViewById(R.id.vBar)
        val tvDay: TextView = view.findViewById(R.id.tvDay)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_day, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val context = holder.itemView.context
        val day = days[position]
        val date = LocalDate.ofEpochDay(day.day)
        val shown = if (picked >= 0) picked else days.indexOfLast { it.words == best }

        holder.tvCount.text = "${day.words}"
        holder.tvCount.showIf(position == shown && best > 0)
        holder.tvDay.text = if (position == 6) "Today" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        holder.tvDay.setTextColor(ContextCompat.getColor(context, if (position == 6) R.color.text else R.color.soft))
        holder.itemView.contentDescription = "${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}: ${day.words} words"

        val height = if (best == 0) 3 else 3 + 78 * day.words / best
        holder.vBar.layoutParams.height = height.dp
        holder.vBar.backgroundTintList = ContextCompat.getColorStateList(context, if (day.words == 0) R.color.line else R.color.teal)
        holder.vBar.alpha = if (picked < 0 || picked == position) 1f else 0.45f
        if (!grown && day.words > 0) {
            holder.vBar.pivotY = height.dp.toFloat()
            holder.vBar.scaleY = 0f
            holder.vBar.animate().scaleY(1f).setDuration(700).start()
        }
        holder.itemView.setOnClickListener {
            grown = true
            picked = if (picked == position) -1 else position
            notifyDataSetChanged()
        }
    }

    override fun getItemCount() = days.size
}
