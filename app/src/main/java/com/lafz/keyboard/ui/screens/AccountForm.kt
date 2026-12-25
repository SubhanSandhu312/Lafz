package com.lafz.keyboard.ui.screens

import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.lafz.keyboard.Graph
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showOrHide

/** Works layout/account_form.xml: sign up or log in. The app moves on by itself once the account is there. */
class AccountForm(private val view: View, private val graph: Graph) {
    private val boxName: LinearLayout = view.findViewById(R.id.boxName)
    private val etName: EditText = view.findViewById(R.id.etName)
    private val etEmail: EditText = view.findViewById(R.id.etEmail)
    private val etPassword: EditText = view.findViewById(R.id.etPassword)
    private val btnEye: ImageButton = view.findViewById(R.id.btnEye)
    private val tvFormError: TextView = view.findViewById(R.id.tvFormError)
    private val btnEnter: Button = view.findViewById(R.id.btnEnter)
    private val btnSwitch: Button = view.findViewById(R.id.btnSwitch)

    /** True for somebody who signs up, false for somebody who logs in. */
    private var newcomer = true
    private var busy = false

    init {
        etName.setText(graph.settings.now.name)
        btnEnter.setOnClickListener { enter() }
        btnSwitch.setOnClickListener {
            newcomer = !newcomer
            show(null)
        }
        etPassword.setOnEditorActionListener { _, _, _ -> enter(); true }
        btnEye.setOnClickListener {
            val hidden = etPassword.transformationMethod != null
            etPassword.transformationMethod = if (hidden) null else PasswordTransformationMethod.getInstance()
            etPassword.setSelection(etPassword.text.length)
            btnEye.setImageResource(if (hidden) R.drawable.ic_eye_off else R.drawable.ic_eye)
            btnEye.contentDescription = if (hidden) "Hide password" else "Show password"
        }
        show(null)
    }

    private fun show(error: String?) {
        val tvFormTitle: TextView = view.findViewById(R.id.tvFormTitle)
        val tvFormAbout: TextView = view.findViewById(R.id.tvFormAbout)
        val tvPasswordNote: TextView = view.findViewById(R.id.tvPasswordNote)
        val tvFormNote: TextView = view.findViewById(R.id.tvFormNote)
        tvFormTitle.text = if (newcomer) "Make your account" else "Welcome back"
        tvFormAbout.text = if (newcomer) "Your keyboard look and name come with you to any phone." else "Log in with your email and password."
        boxName.showIf(newcomer)
        tvPasswordNote.showIf(newcomer)
        tvFormError.showOrHide(error)
        btnEnter.text = if (busy) "One moment…" else if (newcomer) "Sign up" else "Log in"
        btnSwitch.text = if (newcomer) "I already have an account" else "I am new here"
        tvFormNote.text =
            if (newcomer) "The Lafz team can see your name, email, phone model, chosen look and how often you use the app. Your messages, history and people are never saved there."
            else "Forgot your password? Ask the Lafz team for a new one."
    }

    private fun enter() {
        if (busy) return
        val name = etName.text.toString()
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString()
        val error = when {
            newcomer && name.isBlank() -> "Enter your name."
            !Regex("""[^\s@]+@[^\s@]+\.[^\s@]{2,}""").matches(email) -> "Enter a valid email address."
            password.length < 8 && newcomer -> "Use at least 8 characters for the password."
            password.isEmpty() -> "Enter your password."
            else -> null
        }
        if (error != null) { show(error); return }

        busy = true
        show(null)
        view.context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
        val onFail = { message: String -> busy = false; show(message) }
        val onDone = { busy = false; show(null) }
        if (newcomer) graph.account.signUp(name, email, password, onFail, onDone)
        else graph.account.logIn(email, password, onFail, onDone)
    }
}
