package com.lafz.keyboard

import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import com.lafz.keyboard.ime.KeyArrangerView
import com.lafz.keyboard.ime.KeyLook
import com.lafz.keyboard.ime.Layout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ArrangeTest {
    @Test fun aQuickDragMovesTheKeyItBeganOn() {
        val swaps = ArrayList<Pair<String, String>>()
        val view = KeyArrangerView(ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Lafz))
        view.onSwap = { from, to -> swaps += from to to }
        view.show(Layout.English.keys(false, ""), 100, KeyLook())
        view.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        // From Q to P in one jump, so the first movement seen is already over another key.
        fun touch(action: Int, x: Float) = view.dispatchTouchEvent(MotionEvent.obtain(0, 0, action, x, 50f, 0))
        touch(MotionEvent.ACTION_DOWN, 50f)
        touch(MotionEvent.ACTION_MOVE, 500f)
        touch(MotionEvent.ACTION_MOVE, 950f)
        touch(MotionEvent.ACTION_UP, 950f)
        assertEquals(listOf("q" to "p"), swaps)
    }
}
