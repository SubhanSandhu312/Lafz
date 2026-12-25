package com.lafz.keyboard.ui

import android.view.View
import android.view.WindowManager
import androidx.fragment.app.Fragment
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.lafz.keyboard.R

/** Opens [layout] as a sheet that comes up from the lower edge. [fill] gets its view and the dialog, to close it again. */
fun Fragment.openSheet(layout: Int, fill: (View, BottomSheetDialog) -> Unit) {
    val dialog = BottomSheetDialog(requireContext())
    val view = layoutInflater.inflate(layout, null)
    dialog.setContentView(view)
    // The sheet moves up when the keyboard opens.
    @Suppress("DEPRECATION")
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    (view.parent as View).setBackgroundResource(R.drawable.bg_sheet)
    view.padForBars(top = false, bottom = true)
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    dialog.behavior.skipCollapsed = true
    fill(view, dialog)
    dialog.show()
}
