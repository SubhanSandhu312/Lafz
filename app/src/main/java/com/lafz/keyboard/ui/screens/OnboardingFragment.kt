package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showIf

/** The first start: welcome, account, keyboard, permissions, and the question about the AI. */
class OnboardingFragment : PageFragment(R.layout.fragment_onboarding) {
    override val navyTop = true
    override val navyBottom = true

    private val parts = intArrayOf(R.id.partWelcome, R.id.accountForm, R.id.partKeyboard, R.id.partPermissions, R.id.partAi)
    private var page = WELCOME
    private var allGranted = false
    private val permissionSteps = PermissionSteps(this, onCover = true) {
        allGranted = it.all
        if (view != null && page == PERMISSIONS) showButtons()
    }
    private lateinit var demo: LiveDemo

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        page = savedInstanceState?.getInt("page") ?: page
        view.padForBars(top = true, bottom = true)
        demo = LiveDemo(view.findViewById(R.id.demo))
        showKeys(view.findViewById(R.id.boxKeys))
        AccountForm(view, graph)
        watch(graph.account.listeners) { showPage() }
        view.viewTreeObserver.addOnWindowFocusChangeListener { focus -> if (focus && isAdded && page == KEYBOARD) showPage() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        demo.start()
        showPage()
    }

    override fun onPause() {
        demo.stop()
        super.onPause()
    }

    private fun openPage(number: Int) {
        page = number
        showPage()
        val part: View = requireView().findViewById(parts[page])
        part.alpha = 0f
        part.translationX = part.width / 5f
        part.animate().alpha(1f).translationX(0f).setDuration(250).start()
    }

    private fun showPage() {
        val view = view ?: return
        // Without a server there is no account page, and a user who is logged in is past it.
        if (page == ACCOUNT && (graph.account.user != null || !graph.account.available)) page = KEYBOARD
        for (i in parts.indices) view.findViewById<View>(parts[i]).showIf(i == page)
        if (page == KEYBOARD) {
            val rvSetup: RecyclerView = view.findViewById(R.id.rvSetup)
            rvSetup.adapter = StepAdapter(setupSteps(requireContext()), onCover = true)
        }
        if (page == PERMISSIONS) {
            permissionSteps.show()
            permissionSteps.askOnce()
        }
        showButtons()
    }

    private fun showButtons() {
        val view = requireView()
        val boxButtons: LinearLayout = view.findViewById(R.id.boxButtons)
        val btnNext: Button = view.findViewById(R.id.btnNext)
        val btnSecond: Button = view.findViewById(R.id.btnSecond)
        boxButtons.showIf(page != ACCOUNT) // The account page has its own buttons.
        btnSecond.showIf(page == AI)
        btnSecond.setOnClickListener { finish(false) }

        val keyboardReady = KeyboardStatus.of(requireContext()).ready
        btnNext.text = when (page) {
            WELCOME -> "Get started"
            KEYBOARD -> if (keyboardReady) "Continue" else "Do this later"
            PERMISSIONS -> if (allGranted) "Continue" else "Continue without the rest"
            else -> "Allow AI help"
        }
        val quiet = page == KEYBOARD && !keyboardReady || page == PERMISSIONS && !allGranted
        btnNext.backgroundTintList = ContextCompat.getColorStateList(requireContext(), if (quiet) R.color.glass else R.color.brand_teal)
        btnNext.setTextColor(ContextCompat.getColor(requireContext(), if (quiet) R.color.white else R.color.ink_on_teal))
        btnNext.setOnClickListener { if (page == AI) finish(true) else openPage(page + 1) }
    }

    private fun finish(aiAllowed: Boolean) = graph.settings.update { it.copy(onboarded = true, aiConsent = aiAllowed) }

    /** The faded key rows at the foot of the cover, with the teal AI key. */
    private fun showKeys(box: LinearLayout) {
        for (letters in listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")) {
            val row = LinearLayout(requireContext())
            if (letters.startsWith("A")) row.setPadding(14.dp, 0, 14.dp, 0)
            if (letters.startsWith("Z")) row.addView(View(requireContext()), LinearLayout.LayoutParams(0, 1, 0.6f))
            for (letter in letters) addKey(row, letter.toString())
            if (letters.startsWith("Z")) {
                val key = addKey(row, "AI")
                key.backgroundTintList = ContextCompat.getColorStateList(requireContext(), R.color.brand_teal)
                key.paint.isFakeBoldText = true
                key.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_on_teal))
                (key.layoutParams as LinearLayout.LayoutParams).weight = 1.7f
            }
            box.addView(row)
        }
    }

    private fun addKey(row: LinearLayout, label: String): TextView {
        val key = LayoutInflater.from(requireContext()).inflate(R.layout.item_ghost_key, row, false) as TextView
        key.text = label
        row.addView(key)
        return key
    }

    companion object {
        const val WELCOME = 0
        const val ACCOUNT = 1
        const val KEYBOARD = 2
        const val PERMISSIONS = 3
        const val AI = 4
    }
}
