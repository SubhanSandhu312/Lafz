package com.lafz.keyboard.ui

import com.lafz.keyboard.Graph
import com.lafz.keyboard.engine.SensitiveGuard

/** One AI request on a screen: running, failed or finished. [show] draws the screen again after each change. */
class Working<T>(private val graph: Graph, private val show: () -> Unit) {
    var busy = false
        private set
    var error: String? = null
    var value: T? = null

    /** Counts the requests, so the late answer of an older one is thrown away. */
    private var number = 0

    /** [ask] gets two functions: call the first one with a message when it failed, or the second one with the answer. */
    fun start(input: String, ask: (onFail: (String) -> Unit, onDone: (T) -> Unit) -> Unit) {
        number++
        val mine = number
        value = null
        error = when {
            !graph.settings.now.aiConsent -> "AI is off. Turn it on under You, Privacy."
            SensitiveGuard.hasCardNumber(input) -> "That looks like a card number, so it was not sent."
            else -> null
        }
        busy = error == null
        show()
        if (busy) ask({ message ->
            if (mine == number) { error = message; busy = false; show() }
        }, { answer ->
            if (mine == number) { value = answer; busy = false; show() }
        })
    }

    /** Forgets the running request, for example when the screen closes. */
    fun cancel() {
        number++
        busy = false
    }
}
