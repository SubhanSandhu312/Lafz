package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.engine.Fancy
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.copy
import com.lafz.keyboard.ui.showIf

/** A name or bio in fifteen kinds of letters. A tap copies one. */
class FontsFragment : PageFragment(R.layout.fragment_fonts, "Fancy fonts") {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val etText: EditText = view.findViewById(R.id.etText)
        val rvFonts: RecyclerView = view.findViewById(R.id.rvFonts)
        val adapter = FontAdapter(etText.text.toString()) { styled -> copy(requireContext(), styled) }
        rvFonts.adapter = adapter
        etText.doAfterTextChanged { adapter.show(etText.text.toString()) }
    }
}

class FontAdapter(private var text: String, private val onItemClick: (String) -> Unit) : RecyclerView.Adapter<FontAdapter.ViewHolder>() {
    private var copied = -1

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvFontName: TextView = view.findViewById(R.id.tvFontName)
        val tvStyled: TextView = view.findViewById(R.id.tvStyled)
        val tvCopy: TextView = view.findViewById(R.id.tvCopy)
        val vLine: View = view.findViewById(R.id.vLine)
    }

    fun show(newText: String) {
        text = newText
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_font, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val style = Fancy.styles[position]
        val styled = style.apply(text.ifBlank { "Lafz" })
        holder.tvFontName.text = style.name
        holder.tvStyled.text = styled
        holder.tvCopy.text = if (position == copied) "Copied" else "Copy"
        holder.vLine.showIf(position < itemCount - 1)
        holder.itemView.setOnClickListener {
            onItemClick(styled)
            copied = position
            notifyDataSetChanged()
        }
    }

    override fun getItemCount() = Fancy.styles.size
}
