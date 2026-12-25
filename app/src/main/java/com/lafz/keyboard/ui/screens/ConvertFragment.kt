package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.ChipGroup
import com.lafz.keyboard.R
import com.lafz.keyboard.engine.Quick
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.showChoices
import com.lafz.keyboard.ui.showIf

/** Money and units. All numbers are worked out on the phone by engine/Quick.kt. */
class ConvertFragment : PageFragment(R.layout.fragment_convert, "Converter") {
    private val kinds = listOf("currency") + Quick.unitKinds.keys
    private val money = listOf("PKR", "USD", "EUR", "GBP", "SAR", "AED", "INR", "CAD", "AUD", "TRY", "CNY")

    private var kind = "currency"
    /** The short name that Quick knows, and the name that people read. */
    private var units: List<Pair<String, String>> = emptyList()
    private var from = 0
    private var to = 0

    private lateinit var etAmount: EditText
    private lateinit var cgFrom: ChipGroup
    private lateinit var cgTo: ChipGroup

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        etAmount = view.findViewById(R.id.etAmount)
        cgFrom = view.findViewById(R.id.cgFrom)
        cgTo = view.findViewById(R.id.cgTo)
        val cgKind: ChipGroup = view.findViewById(R.id.cgKind)
        val btnSwap: Button = view.findViewById(R.id.btnSwap)

        cgKind.showChoices(kinds.map { name -> name.replaceFirstChar { it.uppercase() } }, kinds.indexOf(kind)) { choose(kinds[it]) }
        etAmount.doAfterTextChanged { showResult() }
        btnSwap.setOnClickListener {
            val old = from
            from = to
            to = old
            showUnits()
        }
        choose(kind)
    }

    private fun choose(newKind: String) {
        kind = newKind
        units = if (kind == "currency") money.map { Pair(it.lowercase(), it) } else Quick.unitKinds.getValue(kind)
        from = if (kind == "currency") 1 else 0
        to = 1 - from
        showUnits()
    }

    private fun showUnits() {
        val names = units.map { it.second }
        cgFrom.showChoices(names, from) { from = it; showResult() }
        cgTo.showChoices(names, to) { to = it; showResult() }
        showResult()
    }

    private fun showResult() {
        val view = view ?: return
        val tvQuestion: TextView = view.findViewById(R.id.tvQuestion)
        val tvResult: TextView = view.findViewById(R.id.tvResult)
        val tvRate: TextView = view.findViewById(R.id.tvRate)
        val amount = etAmount.text.toString()
        val value = Quick.evaluate(amount)
        val result = if (value == null) null else Quick.convert(value, units[from].first, units[to].first)
        tvQuestion.text = "$amount ${units[from].second} is"
        tvResult.text = if (result == null) "Enter a number" else "${Quick.format(result.first)} ${result.second}"
        tvRate.showIf(kind == "currency")
        tvRate.text = "Rate: ${Quick.ratesDate}"
    }
}
