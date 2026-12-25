package com.lafz.keyboard.ime

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.theme.Skin
import com.lafz.keyboard.ui.theme.alpha
import kotlin.math.roundToInt

/** Key height compared with normal, and free space on each side in dp. */
data class KeyboardSize(val scale: Float = 1f, val left: Int = 0, val right: Int = 0) {
    fun taller(by: Float) = copy(scale = (scale + by).coerceIn(SCALES))
    /** Both sides together may take a third of the screen, which still leaves keys a thumb can hit. */
    fun fromLeft(by: Int, screen: Int) = copy(left = (left + by).coerceIn(0, maxOf(0, screen / 3 - right)))
    fun fromRight(by: Int, screen: Int) = copy(right = (right + by).coerceIn(0, maxOf(0, screen / 3 - left)))

    companion object { val SCALES = 0.75f..1.4f }
}

/** Works layout/resize_frame.xml. It covers the real keys while they are resized, so every drag shows the result at once. */
class ResizeFrame(private val view: View, private val onChange: (KeyboardSize) -> Unit, private val onDone: () -> Unit) {
    private val knobLeft: ImageView = view.findViewById(R.id.knobLeft)
    private val knobRight: ImageView = view.findViewById(R.id.knobRight)
    private val knobTop: ImageView = view.findViewById(R.id.knobTop)

    private var size = KeyboardSize()
    /** Height of all key rows at normal size, in dp. */
    private var normal = 1f

    init {
        val screen = view.resources.configuration.screenWidthDp
        val density = view.resources.displayMetrics.density
        onDrag(knobLeft) { from, x, _ -> from.fromLeft((x / density).roundToInt(), screen) }
        onDrag(knobRight) { from, x, _ -> from.fromRight((-x / density).roundToInt(), screen) }
        onDrag(knobTop) { from, _, y -> from.taller(-y / density / normal) }
    }

    fun show(skin: Skin, size: KeyboardSize, normal: Float) {
        this.size = size
        this.normal = normal
        val frame = GradientDrawable()
        frame.setColor(skin.bg.alpha(0.6f))
        frame.setStroke(2.dp, skin.accent)
        frame.cornerRadius = 12.dp.toFloat()
        view.background = frame
        val tvResize: TextView = view.findViewById(R.id.tvResize)
        tvResize.setTextColor(skin.text)
        for (knob in listOf(knobLeft, knobRight, knobTop)) {
            knob.backgroundTintList = ColorStateList.valueOf(skin.accent)
            knob.setColorFilter(skin.onAccent)
        }
    }

    /** [change] turns the way of the finger into a new size. */
    @SuppressLint("ClickableViewAccessibility")
    private fun onDrag(knob: View, change: (KeyboardSize, Float, Float) -> KeyboardSize) {
        var from = size
        var startX = 0f
        var startY = 0f
        knob.setOnTouchListener { _, event ->
            // The keyboard moves under the finger while it grows, so only places on the screen (rawX, rawY) stay steady.
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { from = size; startX = event.rawX; startY = event.rawY }
                MotionEvent.ACTION_MOVE -> onChange(change(from, event.rawX - startX, event.rawY - startY))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onDone()
            }
            true
        }
    }
}
