package com.lafz.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.lafz.keyboard.R

// Small helpers that many screens share.

/** The eight colours of the app, and the same colours as a quiet fill. A row or tool only says its number. */
val hues = intArrayOf(R.color.hue0, R.color.hue1, R.color.hue2, R.color.hue3, R.color.hue4, R.color.hue5, R.color.hue6, R.color.hue7)
val washes = intArrayOf(R.color.wash0, R.color.wash1, R.color.wash2, R.color.wash3, R.color.wash4, R.color.wash5, R.color.wash6, R.color.wash7)

/** Shows an icon in its colour on a soft square of the same colour. */
fun ImageView.showTile(icon: Int, hue: Int) {
    setImageResource(icon)
    imageTintList = ContextCompat.getColorStateList(context, hues[hue])
    backgroundTintList = ContextCompat.getColorStateList(context, washes[hue])
}

fun View.showIf(show: Boolean) {
    visibility = if (show) View.VISIBLE else View.GONE
}

/** Shows the text, or hides the view when there is none. */
fun TextView.showOrHide(text: String?) {
    this.text = text
    showIf(!text.isNullOrEmpty())
}

/** Fills layout/view_note.xml: a coloured line of text with at most one action. Without a text it is hidden. */
fun View.showNote(text: String?, good: Boolean = true, action: String? = null, onAction: () -> Unit = {}) {
    val tvNote: TextView = findViewById(R.id.tvNote)
    val btnNote: TextView = findViewById(R.id.btnNote)
    showIf(text != null)
    if (text == null) return
    backgroundTintList = ContextCompat.getColorStateList(context, if (good) R.color.wash_teal else R.color.wash_danger)
    tvNote.text = text
    btnNote.setTextColor(ContextCompat.getColor(context, if (good) R.color.teal else R.color.danger))
    btnNote.showOrHide(action)
    btnNote.setOnClickListener { onAction() }
}

/** Fills layout/view_blank.xml, which a page shows while it has nothing else to show. */
fun View.showBlank(show: Boolean, icon: Int, text: String) {
    val imgBlank: ImageView = findViewById(R.id.imgBlank)
    val tvBlank: TextView = findViewById(R.id.tvBlank)
    showIf(show)
    imgBlank.showTile(icon, 0)
    tvBlank.text = text
}

/** True when most letters are Arabic ones, as in Urdu, Pashto and Sindhi. */
fun isArabicScript(text: String): Boolean {
    val letters = text.count { it.isLetter() }
    return letters > 0 && text.count { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' } * 2 > letters
}

/** Urdu gets the Nastaliq letters and starts at the right edge. Everything else keeps the font of the layout. */
fun TextView.showSmart(text: String) {
    this.text = text
    useSmartFont(text)
}

fun TextView.useSmartFont(text: String) {
    // The font from the layout is remembered on the view, because rows of a list are used again for other texts.
    val normal = getTag(R.id.normalFont) as Typeface? ?: typeface
    setTag(R.id.normalFont, normal)
    val urdu = isArabicScript(text)
    typeface = if (urdu) ResourcesCompat.getFont(context, R.font.urdu_regular) else normal
    textDirection = if (urdu) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_FIRST_STRONG_LTR
    TextViewCompat.setLineHeight(this, (textSize * if (urdu) 2.1f else 1.45f).toInt())
}

/** Fills a group of chips. Exactly one is chosen, and [onPick] gets the number of the one that is tapped. */
fun ChipGroup.showChoices(labels: List<String>, chosen: Int, hue: Int = R.color.teal, onPick: (Int) -> Unit) {
    removeAllViews()
    for ((i, label) in labels.withIndex()) {
        val chip = LayoutInflater.from(context).inflate(R.layout.item_chip, this, false) as Chip
        chip.id = View.generateViewId()
        chip.text = label
        val on = i == chosen
        val fill = ContextCompat.getColor(context, if (on) hue else R.color.surface)
        chip.chipBackgroundColor = ColorStateList.valueOf(fill)
        chip.chipStrokeColor = ContextCompat.getColorStateList(context, if (on) hue else R.color.line)
        chip.setTextColor(ContextCompat.getColor(context, if (on) R.color.on_teal else R.color.text))
        chip.isSelected = on
        chip.setOnClickListener {
            showChoices(labels, i, hue, onPick)
            onPick(i)
        }
        addView(chip)
    }
}

/** Adds the height of the status bar, the navigation bar and the open keyboard to the padding, so nothing is hidden behind them. */
fun View.padForBars(top: Boolean, bottom: Boolean) {
    val firstTop = paddingTop
    val firstBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
        view.setPadding(
            view.paddingLeft, firstTop + if (top) bars.top else 0,
            view.paddingRight, firstBottom + if (bottom) maxOf(bars.bottom, keyboard.bottom) else 0,
        )
        insets
    }
    if (isAttachedToWindow) ViewCompat.requestApplyInsets(this)
    else addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = ViewCompat.requestApplyInsets(v)
        override fun onViewDetachedFromWindow(v: View) {}
    })
}

val Int.dp: Int get() = (this * android.content.res.Resources.getSystem().displayMetrics.density + 0.5f).toInt()

fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Lafz", text))
}

fun share(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND)
    intent.type = "text/plain"
    intent.putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
