package com.lafz.keyboard.ui

import android.view.View
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Prefs
import com.lafz.keyboard.ime.Act
import com.lafz.keyboard.ime.Key
import com.lafz.keyboard.ime.KeyGridView
import com.lafz.keyboard.ime.KeyLook
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.rowHeight
import com.lafz.keyboard.ui.theme.BackdropView
import com.lafz.keyboard.ui.theme.skin
import kotlin.math.roundToInt

/** Works layout/keyboard_preview.xml. The keys can be pressed, but nobody listens to them. */
class KeyboardPreview(view: View) {
    private val boxPreview: View = view.findViewById(R.id.boxPreview)
    private val backdrop: BackdropView = boxPreview.findViewById(R.id.backdrop)
    private val keyGrid: KeyGridView = boxPreview.findViewById(R.id.keyGrid)

    init {
        boxPreview.clipToOutline = true
    }

    fun show(prefs: Prefs) {
        val skin = skin(prefs.theme)
        backdrop.skin = skin
        keyGrid.popups = prefs.keyPopup
        val rows = prefs.board.arrange(plainSpace(Layout.English.keys(prefs.numberRow, "")))
        keyGrid.show(rows, (rowHeight(prefs) * 0.86f).roundToInt().dp, KeyLook(skin, prefs.board, upper = true))
    }
}

/** The space bar without the hint about languages. */
fun plainSpace(rows: List<List<Key>>) = rows.map { row -> row.map { if (it.act == Act.Space) it.copy(text = it.text.substringBefore(" ·")) else it } }
