package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Relation
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.ui.Face
import com.lafz.keyboard.ui.FaceAdapter
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.openSheet
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.showBlank
import com.lafz.keyboard.ui.showChoices
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote

/** The third tab: the people the user writes to, each with a tone. */
class PeopleFragment : PageFragment(R.layout.fragment_people) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.padForBars(top = true, bottom = false)
        val rvPeople: RecyclerView = view.findViewById(R.id.rvPeople)
        val btnAddPerson: Button = view.findViewById(R.id.btnAddPerson)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val boxBlank: View = view.findViewById(R.id.boxBlank)

        watch(graph.store.listeners) {
            val people = graph.store.contacts
            boxBlank.showBlank(people.isEmpty(), R.drawable.ic_users_round, "Add your teacher, your boss or your best friend to see the tone change by itself.")
            rvPeople.showIf(people.isNotEmpty())
            rvPeople.adapter = FaceAdapter(people.map(::faceOf)) { edit(people[it]) }
        }
        btnAddPerson.setOnClickListener { edit(Contact(name = "", relation = Relation.Friend)) }
        boxNote.showNote("If you allow smart replies, Lafz also matches the sender of a chat to this list on its own.")
    }

    /** The emoji sits in the colour of the relationship, so a list of people can be read by colour. */
    private fun faceOf(person: Contact): Face {
        var about = "${person.relation.label}, ${person.tone.label} tone"
        if (person.language != null) about += ", ${person.language.label}"
        return Face(person.relation.emoji, person.relation.ordinal.coerceAtMost(7), person.name, about)
    }

    private fun edit(start: Contact) = openSheet(R.layout.sheet_person) { sheet, dialog ->
        val tvSheetTitle: TextView = sheet.findViewById(R.id.tvSheetTitle)
        val etName: EditText = sheet.findViewById(R.id.etName)
        val cgRelation: ChipGroup = sheet.findViewById(R.id.cgRelation)
        val cgTone: ChipGroup = sheet.findViewById(R.id.cgTone)
        val cgLanguage: ChipGroup = sheet.findViewById(R.id.cgLanguage)
        val etNotes: EditText = sheet.findViewById(R.id.etNotes)
        val btnSave: Button = sheet.findViewById(R.id.btnSave)
        val btnRemove: Button = sheet.findViewById(R.id.btnRemove)
        val isNew = start.id == 0L
        var person = start

        tvSheetTitle.text = if (isNew) "Add a person" else "Edit ${start.name}"
        etName.setText(start.name)
        etNotes.setText(start.notes)
        btnSave.isEnabled = start.name.isNotBlank()
        etName.doAfterTextChanged { btnSave.isEnabled = etName.text.isNotBlank() }

        val tones = Tone.entries.drop(1) // Without "Auto".
        fun showTones() = cgTone.showChoices(tones.map { it.label }, tones.indexOf(person.tone)) { person = person.copy(tone = tones[it]) }
        showTones()
        cgRelation.showChoices(Relation.entries.map { "${it.emoji} ${it.label}" }, start.relation.ordinal) {
            // Every relationship brings the tone that usually fits.
            person = person.copy(relation = Relation.entries[it], tone = Relation.entries[it].tone)
            showTones()
        }
        val languages = listOf<Lang?>(null) + Lang.entries
        cgLanguage.showChoices(languages.map { it?.label ?: "Same as I typed" }, languages.indexOf(start.language)) { person = person.copy(language = languages[it]) }

        btnSave.setOnClickListener {
            graph.store.save(person.copy(name = etName.text.toString().trim(), notes = etNotes.text.toString()))
            dialog.dismiss()
        }
        btnRemove.showIf(!isNew)
        btnRemove.setOnClickListener {
            graph.store.delete(start)
            dialog.dismiss()
        }
    }
}
