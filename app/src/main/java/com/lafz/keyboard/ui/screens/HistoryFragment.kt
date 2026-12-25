package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.data.HistoryItem
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.showBlank
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showSmart

/** The last results, newest first. */
class HistoryFragment : PageFragment(R.layout.fragment_history, "History") {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rvHistory: RecyclerView = view.findViewById(R.id.rvHistory)
        val boxBlank: View = view.findViewById(R.id.boxBlank)
        val adapter = HistoryAdapter { graph.store.delete(it) }
        rvHistory.adapter = adapter
        watch(graph.store.listeners) {
            adapter.show(graph.store.history)
            boxBlank.showBlank(graph.store.history.isEmpty(), R.drawable.ic_history, "Messages you polish show up here. They stay on this phone.")
        }
    }
}

class HistoryAdapter(private val onDelete: (HistoryItem) -> Unit) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {
    private var items: List<HistoryItem> = emptyList()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvWhen: TextView = view.findViewById(R.id.tvWhen)
        val tvBefore: TextView = view.findViewById(R.id.tvBefore)
        val tvAfter: TextView = view.findViewById(R.id.tvAfter)
        val btnDelete: ImageButton = view.findViewById(R.id.btnDelete)
    }

    fun show(newItems: List<HistoryItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_history, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvWhen.text = "${item.action}, ${DateUtils.getRelativeTimeSpanString(item.time)}"
        holder.tvBefore.showIf(item.before.isNotBlank())
        holder.tvBefore.showSmart(item.before)
        holder.tvAfter.showSmart(item.after)
        holder.btnDelete.setOnClickListener { onDelete(item) }
    }

    override fun getItemCount() = items.size
}
