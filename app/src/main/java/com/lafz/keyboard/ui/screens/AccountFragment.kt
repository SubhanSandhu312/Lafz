package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.showNote

/** The whole screen when Lafz is set up but nobody is logged in. */
class SignInFragment : PageFragment(R.layout.fragment_sign_in) {
    override val navyTop = true
    override val navyBottom = true

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.padForBars(top = true, bottom = true)
        AccountForm(view, graph)
    }
}

/** The account of the user: change the password, log out or delete it. */
class AccountFragment : PageFragment(R.layout.fragment_account, "Account") {
    private lateinit var etCurrent: EditText
    private lateinit var etNext: EditText
    private lateinit var btnChange: Button
    private var busy = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        etCurrent = view.findViewById(R.id.etCurrent)
        etNext = view.findViewById(R.id.etNext)
        btnChange = view.findViewById(R.id.btnChange)
        val btnLogOut: Button = view.findViewById(R.id.btnLogOut)
        val btnDelete: Button = view.findViewById(R.id.btnDelete)
        val tvName: TextView = view.findViewById(R.id.tvName)
        val tvEmail: TextView = view.findViewById(R.id.tvEmail)
        val boxUser: View = view.findViewById(R.id.boxUser)
        boxUser.showIf(graph.account.user != null)
        tvName.text = graph.account.user?.name
        tvEmail.text = graph.account.user?.email

        say(null, true)
        showButton()
        etCurrent.doAfterTextChanged { showButton() }
        etNext.doAfterTextChanged { showButton() }

        btnChange.setOnClickListener {
            begin()
            graph.account.changePassword(etCurrent.text.toString(), etNext.text.toString(), { failed(it) }) {
                etCurrent.setText("")
                etNext.setText("")
                busy = false
                showButton()
                say("Your password is changed. Other phones have to log in again.", true)
            }
        }
        // After both of these MainActivity shows the login screen by itself.
        btnLogOut.setOnClickListener {
            if (!busy) { begin(); graph.account.logOut { } }
        }
        btnDelete.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete your account?")
                .setMessage("Your name, email and look are removed from the Lafz server. It cannot be undone. History and people on this phone stay until you delete them in Privacy.")
                .setPositiveButton("Delete account") { _, _ ->
                    if (!busy) { begin(); graph.account.delete({ failed(it) }) { } }
                }
                .setNegativeButton("Keep it", null)
                .show()
        }
    }

    private fun begin() {
        busy = true
        showButton()
    }

    private fun failed(message: String) {
        if (view == null) return // The page was closed in the meantime.
        busy = false
        showButton()
        say(message, false)
    }

    private fun showButton() {
        btnChange.text = if (busy) "One moment…" else "Change password"
        btnChange.isEnabled = !busy && etCurrent.text.isNotEmpty() && etNext.text.length >= 8
    }

    private fun say(text: String?, good: Boolean) {
        val view = view ?: return
        val boxNote: View = view.findViewById(R.id.boxNote)
        boxNote.showNote(text, good)
    }
}
