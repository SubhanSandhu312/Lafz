package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Pack
import com.lafz.keyboard.data.Shortcut
import com.lafz.keyboard.data.Starter
import com.lafz.keyboard.ui.Face
import com.lafz.keyboard.ui.FaceAdapter
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.openSheet
import com.lafz.keyboard.ui.share
import com.lafz.keyboard.ui.showBlank
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showSmart

/** Shortcuts such as /email, and packs of them that can be added or shared. */
class TemplatesFragment : PageFragment(R.layout.fragment_templates, "Templates") {
    private lateinit var boxNote: View

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val btnPageAction: ImageButton = view.findViewById(R.id.btnPageAction)
        val rvTemplates: RecyclerView = view.findViewById(R.id.rvTemplates)
        val rvPacks: RecyclerView = view.findViewById(R.id.rvPacks)
        val btnImport: Button = view.findViewById(R.id.btnImport)
        val btnShareMine: Button = view.findViewById(R.id.btnShareMine)
        val boxBlank: View = view.findViewById(R.id.boxBlank)
        boxNote = view.findViewById(R.id.boxNote)

        btnPageAction.showIf(true)
        btnPageAction.setImageResource(R.drawable.ic_plus)
        btnPageAction.contentDescription = "New template"
        btnPageAction.setOnClickListener { edit(Shortcut(trigger = "/", body = "")) }
        boxNote.showNote(null)

        watch(graph.store.listeners) {
            val items = graph.store.shortcuts
            boxBlank.showBlank(items.isEmpty(), R.drawable.ic_square_slash, "No templates yet. Make one, or download a pack below.")
            rvTemplates.showIf(items.isNotEmpty())
            rvTemplates.adapter = FaceAdapter(items.map { Face("", 0, it.trigger, inShort(it.body)) }) { edit(items[it]) }
            rvPacks.adapter = FaceAdapter(Starter.packs.map { pack ->
                val have = isInstalled(pack)
                Face(pack.emoji, pack.hue, pack.name, pack.about, if (have) "Added" else "View", if (have) R.color.soft else R.color.teal)
            }) { look(Starter.packs[it]) }
        }
        btnImport.setOnClickListener { addFromCode() }
        btnShareMine.setOnClickListener {
            val mine = graph.store.shortcuts.filter { it.pack == "Mine" }
            if (mine.isEmpty()) boxNote.showNote("Make a template of your own first.")
            else share(requireContext(), "My Lafz templates. Copy this whole message, then open Lafz, Templates, Add from code.\n\n" + Starter.export("Shared pack", mine))
        }
    }

    private fun isInstalled(pack: Pack) = graph.store.shortcuts.any { it.pack == pack.name }

    private fun inShort(body: String): String {
        val line = body.replace("\n", " ")
        return if (line.length > 70) line.take(70) + "…" else line
    }

    private fun edit(start: Shortcut) = openSheet(R.layout.sheet_template) { sheet, dialog ->
        val tvSheetTitle: TextView = sheet.findViewById(R.id.tvSheetTitle)
        val etTrigger: EditText = sheet.findViewById(R.id.etTrigger)
        val etBody: EditText = sheet.findViewById(R.id.etBody)
        val btnSave: Button = sheet.findViewById(R.id.btnSave)
        val btnRemove: Button = sheet.findViewById(R.id.btnRemove)
        val isNew = start.id == 0L

        fun check() { btnSave.isEnabled = etTrigger.text.length > 1 && etBody.text.isNotBlank() }
        tvSheetTitle.text = if (isNew) "New template" else "Edit template"
        etTrigger.setText(start.trigger)
        etBody.setText(start.body)
        check()
        etBody.doAfterTextChanged { check() }
        etTrigger.doAfterTextChanged {
            // A shortcut is one word that starts with a slash.
            val typed = etTrigger.text.toString()
            val clean = Starter.cleanTrigger(typed)
            if (clean != typed) {
                etTrigger.setText(clean)
                etTrigger.setSelection(clean.length)
            }
            check()
        }
        btnSave.setOnClickListener {
            graph.store.save(start.copy(trigger = etTrigger.text.toString(), body = etBody.text.toString()))
            dialog.dismiss()
        }
        btnRemove.showIf(!isNew)
        btnRemove.setOnClickListener {
            graph.store.delete(start)
            dialog.dismiss()
        }
    }

    private fun look(pack: Pack) = openSheet(R.layout.sheet_pack) { sheet, dialog ->
        val tvSheetTitle: TextView = sheet.findViewById(R.id.tvSheetTitle)
        val rvTemplates: RecyclerView = sheet.findViewById(R.id.rvTemplates)
        val btnInstall: Button = sheet.findViewById(R.id.btnInstall)
        val btnRemove: Button = sheet.findViewById(R.id.btnRemove)
        val have = isInstalled(pack)
        tvSheetTitle.text = "${pack.emoji} ${pack.name}"
        rvTemplates.adapter = TemplateAdapter(pack.items)
        btnInstall.showIf(!have)
        btnRemove.showIf(have)
        btnInstall.setOnClickListener {
            graph.store.install(pack.items.map { it.copy(pack = pack.name) })
            dialog.dismiss()
        }
        btnRemove.setOnClickListener {
            graph.store.uninstall(pack.name)
            dialog.dismiss()
        }
    }

    private fun addFromCode() = openSheet(R.layout.sheet_code) { sheet, dialog ->
        val etCode: EditText = sheet.findViewById(R.id.etCode)
        val rvTemplates: RecyclerView = sheet.findViewById(R.id.rvTemplates)
        val noteCode: View = sheet.findViewById(R.id.boxNote)
        val btnInstall: Button = sheet.findViewById(R.id.btnInstall)

        fun read() {
            val code = etCode.text.toString()
            val found = Starter.import(code)
            rvTemplates.showIf(found != null)
            rvTemplates.adapter = TemplateAdapter(found ?: emptyList())
            noteCode.showNote(if (code.isNotBlank() && found == null) "No template code found in that text. It starts with LAFZ1." else null, good = false)
            btnInstall.isEnabled = found != null
            btnInstall.text = if (found == null) "Add" else if (found.size == 1) "Add 1 template" else "Add ${found.size} templates"
            btnInstall.setOnClickListener {
                graph.store.install(found ?: emptyList())
                boxNote.showNote("Templates added.")
                dialog.dismiss()
            }
        }
        etCode.doAfterTextChanged { read() }
        read()
    }
}

/** Shows templates without a way to change them. */
class TemplateAdapter(private val items: List<Shortcut>) : RecyclerView.Adapter<TemplateAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTrigger: TextView = view.findViewById(R.id.tvTrigger)
        val tvBody: TextView = view.findViewById(R.id.tvBody)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_template, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.tvTrigger.text = items[position].trigger
        holder.tvBody.showSmart(items[position].body)
    }

    override fun getItemCount() = items.size
}
