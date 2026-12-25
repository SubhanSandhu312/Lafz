package com.lafz.keyboard.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Back stack of simple string routes, such as "tool/shayari". */
class Nav(start: String = HOME) {
    private val stack = mutableStateListOf(start)
    val current: String get() = stack.last()
    val canGoBack get() = stack.size > 1
    var forward by mutableStateOf(true)
        private set

    fun open(route: String) {
        if (route == current) return
        forward = true
        if (route in tabs) stack.clear()
        stack.add(route)
    }

    fun back() {
        if (!canGoBack) { if (current != HOME) { stack.clear(); stack.add(HOME) } ; return }
        forward = false
        stack.removeAt(stack.lastIndex)
    }

    companion object {
        const val HOME = "home"
        val tabs = listOf(HOME, "tools", "people", "you")
    }
}
