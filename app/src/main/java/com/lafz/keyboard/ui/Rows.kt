package com.lafz.keyboard.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch
import com.lafz.keyboard.R

/** One line of a list. [route] is the page it opens, see MainActivity.open. */
data class Row(val icon: Int, val title: String, val about: String, val hue: Int, val route: String)

class RowAdapter(private val items: List<Row>, private val onItemClick: (Row) -> Unit) : RecyclerView.Adapter<RowAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imgIcon: ImageView = view.findViewById(R.id.imgIcon)
        val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        val tvAbout: TextView = view.findViewById(R.id.tvAbout)
        val vLine: View = view.findViewById(R.id.vLine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_row, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = items[position]
        holder.imgIcon.showTile(row.icon, row.hue)
        holder.tvTitle.text = row.title
        holder.tvAbout.showOrHide(row.about)
        holder.vLine.showIf(position < items.size - 1)
        holder.itemView.setOnClickListener { onItemClick(row) }
    }

    override fun getItemCount() = items.size
}

/** A setting that is on or off. */
data class Toggle(val title: String, val about: String, val on: Boolean, val onChange: (Boolean) -> Unit)

class ToggleAdapter(private var items: List<Toggle>) : RecyclerView.Adapter<ToggleAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        val tvAbout: TextView = view.findViewById(R.id.tvAbout)
        val swOn: MaterialSwitch = view.findViewById(R.id.swOn)
        val vLine: View = view.findViewById(R.id.vLine)
    }

    /** Shows the same switches in a new state. With "on" as a note the rows stay in place, so the switches move smoothly. */
    fun show(newItems: List<Toggle>) {
        val sameRows = newItems.size == items.size
        items = newItems
        if (sameRows) notifyItemRangeChanged(0, items.size, "on") else notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_toggle, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvTitle.text = item.title
        holder.tvAbout.showOrHide(item.about)
        holder.swOn.isChecked = item.on
        holder.vLine.showIf(position < items.size - 1)
        // The whole row is the button, so it is easy to hit.
        holder.itemView.setOnClickListener { item.onChange(!holder.swOn.isChecked) }
    }

    override fun getItemCount() = items.size
}
