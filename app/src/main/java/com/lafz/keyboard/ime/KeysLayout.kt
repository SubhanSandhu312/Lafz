package com.lafz.keyboard.ime

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showOrHide
import com.lafz.keyboard.ui.theme.Skin
import com.lafz.keyboard.ui.theme.alpha
import com.lafz.keyboard.ui.theme.skins
import kotlin.math.roundToInt

/** What all keys have in common: the colours, the shape, and whether letters are capital now. */
data class KeyLook(val skin: Skin = skins[0], val board: Board = Board(), val shift: Shift = Shift.Off, val upper: Boolean = false) {
    fun face(text: String) = if (upper && shift != Shift.Off) text.uppercase() else text
}

/** One key on the screen, made from layout/item_key.xml. */
class KeyCap(parent: ViewGroup) {
    val view: View = LayoutInflater.from(parent.context).inflate(R.layout.item_key, parent, false)
    private val tvKey: TextView = view.findViewById(R.id.tvKey)
    private val tvAlt: TextView = view.findViewById(R.id.tvAlt)
    private val imgKey: ImageView = view.findViewById(R.id.imgKey)
    private val shape = GradientDrawable()
    private var fill = 0
    private var tint = 0
    private var special = false

    init {
        view.background = shape
    }

    fun show(key: Key, look: KeyLook) {
        val skin = look.skin
        val board = look.board
        val strong = key.act == Act.Enter || key.act == Act.Shift && look.shift != Shift.Off
        fill = if (strong) skin.accent else if (key.act == null || key.act == Act.Space) skin.key else skin.fnKey
        tint = if (strong) skin.onAccent else skin.text
        special = key.act != null
        shape.setColor(fill)
        shape.cornerRadius = board.round.dp.toFloat()
        view.elevation = if (skin.dark) 0f else 1.dp.toFloat()
        view.contentDescription = describe(key)

        val icon = icon(key, look.shift)
        imgKey.showIf(icon != 0)
        tvKey.showIf(icon == 0)
        if (icon != 0) {
            imgKey.setImageResource(icon)
            imgKey.setColorFilter(tint)
            imgKey.scaleX = board.letters
            imgKey.scaleY = board.letters
        } else {
            tvKey.text = when (key.act) {
                null -> look.face(key.text)
                Act.Symbols -> "?123"
                Act.MoreSymbols -> "=\\<"
                Act.Letters -> "ABC"
                else -> key.text
            }
            val size = if (key.act == Act.Space) 13f else if (key.act != null) 14f else if (look.upper) 22f else 21f
            tvKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, size * board.letters)
            tvKey.setTextColor(if (key.act == Act.Space) skin.soft else tint)
        }
        val alt = key.alt.firstOrNull()
        tvAlt.showOrHide(if (key.act == null && alt != null && (!look.upper || alt.isDigit())) "$alt" else null)
        tvAlt.setTextColor(skin.soft)
    }

    fun press(down: Boolean) {
        val scale = if (down) 0.93f else 1f
        view.animate().scaleX(scale).scaleY(scale).setDuration(70).start()
        if (special) shape.setColor(if (down) ColorUtils.compositeColors(tint.alpha(0.12f), fill) else fill)
    }

    /** A line around the key, for the page where keys are moved. */
    fun frame(on: Boolean, look: KeyLook) {
        if (!on) { view.foreground = null; return }
        val line = GradientDrawable()
        line.setStroke((2.5f * view.resources.displayMetrics.density).roundToInt(), look.skin.word)
        line.cornerRadius = look.board.round.dp.toFloat()
        view.foreground = line
    }

    private fun icon(key: Key, shift: Shift): Int = when (key.act) {
        Act.Shift -> if (shift == Shift.Lock) R.drawable.ic_arrow_big_up_dash else R.drawable.ic_arrow_big_up
        Act.Delete -> R.drawable.ic_delete
        Act.Emoji -> R.drawable.ic_smile
        Act.Language -> R.drawable.ic_globe
        Act.Enter -> when (key.text) { "Send" -> R.drawable.ic_send; "Search" -> R.drawable.ic_search; "" -> R.drawable.ic_corner_down_left; else -> 0 }
        else -> 0
    }

    private fun describe(key: Key) = when (key.act) {
        null -> key.text
        Act.Shift -> "Shift"
        Act.Delete -> "Delete"
        Act.Enter -> key.text.ifEmpty { "New line" }
        Act.Space -> "Space"
        Act.Symbols -> "Symbols"
        Act.MoreSymbols -> "More symbols"
        Act.Letters -> "Letters"
        Act.Emoji -> "Emoji"
        Act.Language -> "Change language"
        Act.Ai -> "AI"
    }
}

/**
 * Shows rows of keys. A LinearLayout cannot do this, because every user may have keys of other widths,
 * so this ViewGroup measures each key and puts it where place() says.
 */
abstract class KeysLayout(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {
    private var rows: List<List<Key>> = emptyList()
    private var placedFor = 0
    protected val caps = ArrayList<KeyCap>()
    protected var spots: List<Placed> = emptyList()
        private set
    protected var look = KeyLook()
        private set
    /** Height of one row in pixels. */
    protected var rowHeight = 0
        private set

    init {
        clipChildren = false
        clipToPadding = false
    }

    /** What happens when TalkBack, Android's screen reader, presses a key. */
    protected abstract fun click(key: Key)

    fun show(rows: List<List<Key>>, rowHeight: Int, look: KeyLook) {
        val moved = rows != this.rows || rowHeight != this.rowHeight || look.board != this.look.board
        if (!moved && look == this.look) return
        this.rows = rows
        this.rowHeight = rowHeight
        this.look = look
        val keys = rows.flatten()
        while (caps.size > keys.size) removeView(caps.removeAt(caps.size - 1).view)
        while (caps.size < keys.size) {
            val cap = KeyCap(this)
            caps.add(cap)
            addView(cap.view, caps.size - 1)
        }
        for ((i, key) in keys.withIndex()) {
            caps[i].show(key, look)
            caps[i].view.setOnClickListener { click(key) }
        }
        if (moved) {
            placedFor = 0
            requestLayout()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        if (width != placedFor) {
            spots = place(rows, (width - paddingLeft - paddingRight).toFloat(), rowHeight.toFloat())
            placedFor = width
        }
        val density = resources.displayMetrics.density
        val gapX = look.board.gap * density
        val gapY = look.board.gap * 1.6f * density
        for (spot in spots) {
            val w = (spot.rect.width() - 2 * gapX).roundToInt().coerceAtLeast(0)
            val h = (spot.rect.height() - 2 * gapY).roundToInt().coerceAtLeast(0)
            caps[spot.id].view.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(width, rowHeight * rows.size)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val density = resources.displayMetrics.density
        for (spot in spots) {
            val view = caps[spot.id].view
            val left = (paddingLeft + spot.rect.left + look.board.gap * density).roundToInt()
            val top = (spot.rect.top + look.board.gap * 1.6f * density).roundToInt()
            view.layout(left, top, left + view.measuredWidth, top + view.measuredHeight)
        }
    }

    /** All fingers belong to this view, not to the single keys. So a touch between two keys is never lost. */
    override fun onInterceptTouchEvent(event: android.view.MotionEvent) = true
}
