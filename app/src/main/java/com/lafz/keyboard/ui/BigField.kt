package com.lafz.keyboard.ui

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.lafz.keyboard.R

/** Works layout/big_field.xml. An empty field offers [example], a filled one can be cleared. */
class BigField(view: View, hint: String, private val example: String, private val onChange: (String) -> Unit) {
    val etText: EditText = view.findViewById(R.id.etText)
    private val btnFieldAction: TextView = view.findViewById(R.id.btnFieldAction)
    private var urdu = false

    val text get() = etText.text.toString()

    init {
        etText.hint = hint
        etText.doAfterTextChanged {
            showText()
            onChange(text)
        }
        btnFieldAction.setOnClickListener { etText.setText(if (text.isEmpty()) example else "") }
        showText()
    }

    private fun showText() {
        if (isArabicScript(text) != urdu) {
            urdu = !urdu
            etText.useSmartFont(text)
        }
        // Setting a text makes the page measure itself again, so it only happens when the word really changes.
        val action = if (text.isEmpty()) "Try an example" else "Clear"
        if (btnFieldAction.text != action) btnFieldAction.text = action
    }
}
