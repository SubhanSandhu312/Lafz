package com.lafz.keyboard.ime

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MoveHorizontal
import com.composables.icons.lucide.MoveVertical
import com.lafz.keyboard.ui.theme.LocalBodyFont
import com.lafz.keyboard.ui.theme.LocalSkin
import kotlin.math.roundToInt

/** Key height compared with normal, and free space on each side in dp. */
data class KeyboardSize(val scale: Float = 1f, val left: Int = 0, val right: Int = 0) {
    fun taller(by: Float) = copy(scale = (scale + by).coerceIn(SCALES))
    /** Both sides together may take a third of the screen, which still leaves keys a thumb can hit. */
    fun fromLeft(by: Int, screen: Int) = copy(left = (left + by).coerceIn(0, maxOf(0, screen / 3 - right)))
    fun fromRight(by: Int, screen: Int) = copy(right = (right + by).coerceIn(0, maxOf(0, screen / 3 - left)))

    companion object { val SCALES = 0.75f..1.4f }
}

/** Covers the real keys while they are resized, so every drag shows the result at once. */
@Composable
fun ResizeFrame(size: KeyboardSize, normal: Dp, modifier: Modifier, onChange: (KeyboardSize) -> Unit, onDone: () -> Unit) {
    val skin = LocalSkin.current
    val screen = LocalConfiguration.current.screenWidthDp
    val px = LocalDensity.current.density
    Box(
        modifier.background(skin.bg.copy(alpha = 0.6f)).border(2.dp, skin.accent, RoundedCornerShape(12.dp))
            // Only being here keeps touches off the keys. Consuming them would cancel the knobs mid-drag.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        Text(
            "Drag the arrows", Modifier.align(Alignment.Center).padding(horizontal = 100.dp), color = skin.text,
            fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight(600), fontFamily = LocalBodyFont.current, textAlign = TextAlign.Center,
        )
        Handle("Drag to change the width from the left", size, Alignment.CenterStart, onDone) { from, dx, _ -> onChange(from.fromLeft((dx / px).roundToInt(), screen)) }
        Handle("Drag to change the width from the right", size, Alignment.CenterEnd, onDone) { from, dx, _ -> onChange(from.fromRight((-dx / px).roundToInt(), screen)) }
        Handle("Drag to change the height", size, Alignment.TopCenter, onDone) { from, _, dy -> onChange(from.taller(-dy / px / normal.value)) }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BoxScope.Handle(label: String, size: KeyboardSize, side: Alignment, onDone: () -> Unit, onDrag: (KeyboardSize, Float, Float) -> Unit) {
    val skin = LocalSkin.current
    val now by rememberUpdatedState(size)
    val drag by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    var from by remember { mutableStateOf(size) }
    var x by remember { mutableStateOf(0f) }
    var y by remember { mutableStateOf(0f) }
    val top = side == Alignment.TopCenter
    Box(
        // Phones use the outer edge for the back swipe, so the side knobs stay clear of it.
        Modifier.align(side).padding(horizontal = if (top) 0.dp else 40.dp).size(56.dp)
            .semantics { contentDescription = label }
            // The keyboard moves under the finger while it grows, so only screen coordinates stay steady.
            .pointerInteropFilter { e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { from = now; x = e.rawX; y = e.rawY }
                    MotionEvent.ACTION_MOVE -> drag(from, e.rawX - x, e.rawY - y)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> done()
                }
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(44.dp).background(skin.accent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (top) Lucide.MoveVertical else Lucide.MoveHorizontal, null, Modifier.size(22.dp), skin.onAccent)
        }
    }
}
