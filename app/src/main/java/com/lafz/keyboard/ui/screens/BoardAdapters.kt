package com.lafz.keyboard.ui.screens

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.slider.Slider
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Version
import com.lafz.keyboard.ime.Board
import com.lafz.keyboard.ime.MiniBoardView
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showOrHide

// The three lists of the page "My keyboard".

/** Buttons side by side. */
class ButtonAdapter(private val items: List<String>, private val onItemClick: (Int) -> Unit) : RecyclerView.Adapter<ButtonAdapter.ViewHolder>() {

    class ViewHolder(val button: Button) : RecyclerView.ViewHolder(button)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_button, parent, false)
        return ViewHolder(view as Button)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.button.text = items[position]
        holder.button.setOnClickListener { onItemClick(position) }
    }

    override fun getItemCount() = items.size
}

/** One number of the keyboard: its range, how it is read from a [Board], how it is shown and how it is written back. */
class Slide(
    val label: String,
    val from: Float,
    val to: Float,
    val read: (Board) -> Float,
    val text: (Board) -> String,
    val write: (Board, Float) -> Board,
)

class SlideAdapter(private val items: List<Slide>, private val onChange: (Slide, Float) -> Unit) : RecyclerView.Adapter<SlideAdapter.ViewHolder>() {
    private var board = Board()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvSlide: TextView = view.findViewById(R.id.tvSlide)
        val tvValue: TextView = view.findViewById(R.id.tvValue)
        val slider: Slider = view.findViewById(R.id.slider)
    }

    fun show(newBoard: Board) {
        board = newBoard
        notifyItemRangeChanged(0, items.size, "value")
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_slide, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val slide = items[position]
        val slider = holder.slider
        holder.tvSlide.text = slide.label
        holder.tvValue.text = slide.text(board)
        slider.contentDescription = slide.label
        slider.clearOnSliderTouchListeners()
        slider.clearOnChangeListeners()
        slider.valueFrom = slide.from
        slider.valueTo = slide.to
        slider.value = slide.read(board).coerceIn(slide.from, slide.to)

        // It follows the finger, and becomes one step for undo when the finger is lifted.
        var held = false
        slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) { held = true }
            override fun onStopTrackingTouch(slider: Slider) {
                held = false
                onChange(slide, slider.value)
            }
        })
        // Without a finger it is moved by a screen reader or by arrow keys.
        slider.addOnChangeListener { _, value, fromUser -> if (fromUser && !held) slider.post { onChange(slide, value) } }
    }

    override fun getItemCount() = items.size
}

/** Earlier keyboards. A tap takes one back into use. */
class VersionAdapter(
    private val items: List<Version>,
    private val inUse: Board,
    private val onItemClick: (Version) -> Unit,
    private val onDelete: (Version) -> Unit,
) : RecyclerView.Adapter<VersionAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val miniBoard: MiniBoardView = view.findViewById(R.id.miniBoard)
        val tvNote: TextView = view.findViewById(R.id.tvNote)
        val tvWhen: TextView = view.findViewById(R.id.tvWhen)
        val tvSlips: TextView = view.findViewById(R.id.tvSlips)
        val tvInUse: TextView = view.findViewById(R.id.tvInUse)
        val btnDelete: ImageButton = view.findViewById(R.id.btnDelete)
        val vLine: View = view.findViewById(R.id.vLine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_version, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val version = items[position]
        val used = version.board == inUse
        holder.miniBoard.board = version.board
        holder.tvNote.text = version.note
        holder.tvWhen.text = DateUtils.getRelativeTimeSpanString(version.at)
        val slips = if (version.before != null && version.after != null) "${tenth(version.before)} slips in 100 letters, then ${tenth(version.after)}" else null
        holder.tvSlips.showOrHide(slips)
        holder.tvInUse.showIf(used)
        holder.btnDelete.showIf(!used)
        holder.btnDelete.setOnClickListener { onDelete(version) }
        holder.itemView.setOnClickListener { onItemClick(version) }
        holder.itemView.isClickable = !used
        holder.vLine.showIf(position < items.size - 1)
    }

    override fun getItemCount() = items.size
}

/** A share as "slips in 100 letters", with one digit after the point. */
fun tenth(rate: Float) = "%.1f".format(rate * 100)
