package com.lafz.keyboard.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R

data class Answer(val text: String, val label: String? = null)

/** AI answers with copy, share and read aloud. The buttons "picture" and "Use this" are only there when somebody listens to them. */
class AnswerAdapter(
    private val items: List<Answer>,
    private val onListen: (String) -> Unit,
    private val onPicture: ((String) -> Unit)? = null,
    private val onUse: ((String) -> Unit)? = null,
) : RecyclerView.Adapter<AnswerAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvLabel: TextView = view.findViewById(R.id.tvLabel)
        val tvAnswer: TextView = view.findViewById(R.id.tvAnswer)
        val btnCopy: ImageButton = view.findViewById(R.id.btnCopy)
        val btnShare: ImageButton = view.findViewById(R.id.btnShare)
        val btnListen: ImageButton = view.findViewById(R.id.btnListen)
        val btnPicture: ImageButton = view.findViewById(R.id.btnPicture)
        val btnUse: TextView = view.findViewById(R.id.btnUse)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_answer, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val answer = items[position]
        val context = holder.itemView.context
        holder.tvLabel.showOrHide(answer.label)
        holder.tvAnswer.showSmart(answer.text)
        holder.btnCopy.setOnClickListener { copy(context, answer.text) }
        holder.btnShare.setOnClickListener { share(context, answer.text) }
        holder.btnListen.setOnClickListener { onListen(answer.text) }
        holder.btnPicture.showIf(onPicture != null)
        holder.btnPicture.setOnClickListener { onPicture?.invoke(answer.text) }
        holder.btnUse.showIf(onUse != null)
        holder.btnUse.setOnClickListener { onUse?.invoke(answer.text) }
    }

    override fun getItemCount() = items.size
}

/** Programs. They keep their own lines and can be copied and shared. */
class CodeAdapter(private val items: List<String>) : RecyclerView.Adapter<CodeAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvAnswer: TextView = view.findViewById(R.id.tvAnswer)
        val btnCopy: ImageButton = view.findViewById(R.id.btnCopy)
        val btnShare: ImageButton = view.findViewById(R.id.btnShare)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_code, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val code = items[position]
        val context = holder.itemView.context
        holder.tvAnswer.text = code
        holder.btnCopy.setOnClickListener { copy(context, code) }
        holder.btnShare.setOnClickListener { share(context, code) }
    }

    override fun getItemCount() = items.size
}
