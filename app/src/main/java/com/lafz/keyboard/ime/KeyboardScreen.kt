package com.lafz.keyboard.ime

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.lafz.keyboard.Graph
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Prefs
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.theme.BackdropView
import com.lafz.keyboard.ui.theme.skin

/** Height of a row of keys in dp before the user changes it. */
fun rowHeight(prefs: Prefs) = if (prefs.largeKeys) 66 else 54

/**
 * Works layout/keyboard.xml. The controller knows what the keyboard should show, and this class puts it into the views.
 * Every change ends in [draw], so there is one place that decides how the keyboard looks.
 */
class KeyboardScreen(context: Context, private val graph: Graph, private val c: KeyboardController, private val voice: Voice) {
    /** The views were made with this font. */
    val easyFont = graph.settings.now.dyslexiaFont

    private val themed = ContextThemeWrapper(context, if (easyFont) R.style.Theme_Lafz_Easy else R.style.Theme_Lafz)
    val view: View = LayoutInflater.from(themed).inflate(R.layout.keyboard, null)

    private val backdrop: BackdropView = view.findViewById(R.id.backdrop)
    private val boxKeyboard: LinearLayout = view.findViewById(R.id.boxKeyboard)
    private val boxBody: RelativeLayout = view.findViewById(R.id.boxBody)
    private val boxPanel: RelativeLayout = view.findViewById(R.id.boxPanel)
    private val boxResize: View = view.findViewById(R.id.boxResize)
    private val keyGrid: KeyGridView = view.findViewById(R.id.keyGrid)
    private val toolBar = KeyboardToolBar(view.findViewById(R.id.boxTool), graph, c)
    private val strip = KeyboardStrip(view.findViewById(R.id.strip), c)

    /** The size while a finger is still pulling at the frame. */
    private var draft: KeyboardSize? = null
    private val frame = ResizeFrame(boxResize, onChange = { draft = it; drawSoon() }, onDone = {
        draft?.let(c::resize)
        draft = null
        drawSoon()
    })

    private var openPanel = Panel.Keys
    private var page: PanelPage? = null
    private var barBelow = 0

    init {
        keyGrid.listener = c
        // With gesture navigation the system draws its own hide and switch buttons under a keyboard, taller than the space it reports.
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bar = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            barBelow = if (bar > 0) maxOf(bar, 46.dp) else 0
            drawSoon()
            insets
        }
        c.onChange = ::drawSoon
        graph.settings.listeners.add(::drawSoon)
        graph.store.listeners.add(::drawSoon)
        draw()
    }

    fun close() {
        c.onChange = {}
        graph.settings.listeners.remove(::drawSoon)
        graph.store.listeners.remove(::drawSoon)
        page?.close()
    }

    private var waiting = false

    /** One key press changes many values. They are drawn together, a moment later. */
    private fun drawSoon() {
        if (waiting) return
        waiting = true
        view.post {
            waiting = false
            draw()
        }
    }

    private fun draw() {
        val prefs = graph.settings.now
        val skin = skin(prefs.theme)
        val size = draft ?: prefs.board.size
        val density = view.resources.displayMetrics.density
        val rowCount = if (prefs.numberRow) 5 else 4

        // Always leave the app above at least two fifths of the screen, also when the phone lies on its side.
        val room = view.resources.configuration.screenHeightDp * 0.6f - 50
        val row = minOf(rowHeight(prefs) * size.scale, room / rowCount)
        val body = row * rowCount

        backdrop.skin = skin
        boxKeyboard.setPadding(size.left.dp, 0, size.right.dp, barBelow + 4.dp)
        toolBar.show(skin)
        strip.show(skin, narrow = size.left + size.right > 30)

        val keysOpen = c.panel == Panel.Keys || c.panel == Panel.Resize
        val height = ((if (keysOpen) body else maxOf(body, minOf(200f, room))) * density).toInt()
        if (boxBody.layoutParams.height != height) {
            boxBody.layoutParams.height = height
            boxBody.requestLayout()
        }
        keyGrid.showIf(keysOpen)
        boxResize.showIf(c.panel == Panel.Resize)
        boxPanel.showIf(!keysOpen)
        if (keysOpen) {
            val keys = if (c.symbols > 0) Layout.symbolKeys(c.layout, c.symbols == 2, c.enterLabel) else c.layout.keys(prefs.numberRow, c.enterLabel)
            val rows = prefs.board.arrange(keys)
            keyGrid.popups = prefs.keyPopup
            keyGrid.show(rows, height / rows.size, KeyLook(skin, prefs.board, c.shift, c.layout.upper && c.symbols == 0))
        }
        if (c.panel == Panel.Resize) frame.show(skin, size, normal = rowHeight(prefs) * rowCount.toFloat())

        if (c.panel != openPanel) openPage(c.panel)
        boxPanel.setBackgroundColor(skin.veil)
        page?.show(skin)
    }

    private fun openPage(panel: Panel) {
        openPanel = panel
        page?.close()
        boxPanel.removeAllViews()
        val next = pageFor(panel)
        page = next
        if (next == null) return
        boxPanel.addView(next.view)
        next.view.alpha = 0f
        next.view.animate().alpha(1f).setDuration(140).start()
    }

    private fun pageFor(panel: Panel): PanelPage? = when (panel) {
        Panel.Ai -> AiPage(boxPanel, graph, c)
        Panel.Tools -> ToolsPage(boxPanel, c)
        Panel.Emoji -> EmojiPage(boxPanel, c)
        Panel.Clipboard -> ClipboardPage(boxPanel, c)
        Panel.Voice -> VoicePage(boxPanel, c, voice)
        Panel.Languages -> LanguagesPage(boxPanel, c)
        Panel.Fonts -> FontsPage(boxPanel, c)
        Panel.Templates -> TemplatesPage(boxPanel, graph, c)
        Panel.Looks -> LooksPage(boxPanel, graph)
        Panel.Result -> ResultPage(boxPanel, c)
        Panel.Keys, Panel.Resize -> null
    }
}
