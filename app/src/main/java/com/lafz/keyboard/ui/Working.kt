package com.lafz.keyboard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ai.AiException
import com.lafz.keyboard.engine.SensitiveGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One AI request on a screen: running, failed or finished. */
class Working<T>(private val graph: Graph, private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var value by mutableStateOf<T?>(null)
    private var job: Job? = null

    fun start(input: String, block: suspend () -> T) {
        job?.cancel()
        value = null
        error = when {
            !graph.settings.now.aiConsent -> "AI is off. Turn it on under You, Privacy."
            SensitiveGuard.hasCardNumber(input) -> "That looks like a card number, so it was not sent."
            else -> null
        }
        busy = error == null
        if (!busy) return
        job = scope.launch {
            try {
                value = block()
            } catch (e: AiException) {
                error = e.message
            }
            busy = false
        }
    }
}

@Composable
fun <T> rememberWorking(graph: Graph): Working<T> {
    val scope = rememberCoroutineScope()
    return remember { Working(graph, scope) }
}
