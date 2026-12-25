package com.lafz.keyboard.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R

/** A row for a person, a pack or a template. Without an [emoji] the text starts further left. [end] is a word instead of the arrow. */
data class Face(val emoji: String, val hue: Int, val title: String, val about: String, val end: String = "", val endColor: Int = R.color.teal)

class FaceAdapter(private val items: List<Face>, private val onItemClick: (Int) -> Unit) : RecyclerView.Adapter<FaceAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvFace: TextView = view.findViewById(R.id.tvFace)
        val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        val tvAbout: TextView = view.findViewById(R.id.tvAbout)
        val tvEnd: TextView = view.findViewById(R.id.tvEnd)
        val imgEnd: ImageView = view.findViewById(R.id.imgEnd)
        val vLine: View = view.findViewById(R.id.vLine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_face, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val face = items[position]
        val context = holder.itemView.context
        holder.tvFace.showOrHide(face.emoji)
        holder.tvFace.backgroundTintList = ContextCompat.getColorStateList(context, washes[face.hue])
        holder.tvTitle.text = face.title
        holder.tvAbout.showOrHide(face.about)
        holder.tvEnd.showOrHide(face.end)
        holder.tvEnd.setTextColor(ContextCompat.getColor(context, face.endColor))
        holder.imgEnd.showIf(face.end.isEmpty())
        holder.vLine.showIf(position < items.size - 1)
        (holder.vLine.layoutParams as LinearLayout.LayoutParams).marginStart = if (face.emoji.isEmpty()) 16.dp else 78.dp
        holder.itemView.setOnClickListener { onItemClick(position) }
    }

    override fun getItemCount() = items.size
}
