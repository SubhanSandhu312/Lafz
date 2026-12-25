package com.lafz.keyboard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ui.Group
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.MainButton
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.Page
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.theme.ink
import kotlinx.coroutines.launch

/** What is new, the download, and the hand-over to Android. [start] is set when the user already said yes. */
@Composable
fun UpdateScreen(graph: Graph, nav: Nav, start: Boolean) {
    val updates = graph.updates
    val s by updates.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var started by rememberSaveable { mutableStateOf(false) }
    var unreachable by remember { mutableStateOf(false) }
    fun get() = scope.launch { updates.fetch(); updates.install(context) }
    LaunchedEffect(Unit) {
        unreachable = !updates.check(now = true) && updates.available
        if (start && !started && updates.state.value.release != null) { started = true; updates.fetch(); updates.install(context) }
    }
    Page("Updates", nav::back) {
        val release = s.release
        if (release == null) {
            Text("Lafz ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.displaySmall)
            Lead(if (!updates.available) "This copy was built by hand and does not look for updates." else if (s.checking) "Looking for a newer version…" else if (unreachable) "Lafz cannot look for updates right now. Check your internet." else "You have the newest version.")
            if (updates.available) SoftButton("Check again", Modifier.fillMaxWidth(), Lucide.RefreshCw) { scope.launch { unreachable = !updates.check(now = true) } }
            return@Page
        }
        Text("Lafz ${release.name}", style = MaterialTheme.typography.displaySmall)
        Lead("You have ${BuildConfig.VERSION_NAME}. Your people, history, looks and keyboard stay as they are.")
        if (release.notes.isNotEmpty()) Group {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp)) {
                Text("What is new", style = MaterialTheme.typography.titleLarge)
                release.notes.forEach { Text("•  $it", style = MaterialTheme.typography.bodyLarge) }
            }
        }
        val part = s.progress
        if (part != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator({ part }, Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)), ink.teal, ink.sunken, drawStopIndicator = {})
            Lead("Downloading, ${(part * 100).toInt()}%")
        } else {
            val size = if (release.size > 0) ", %.1f MB".format(release.size / 1_048_576f) else ""
            MainButton(if (s.file != null) "Install" else "Download and install$size", Modifier.fillMaxWidth(), Lucide.Download) { get() }
        }
        s.error?.let { Note(it, ink.danger) }
        if (s.file != null && !updates.mayInstall) Note("Android asks once whether Lafz may install its updates. Turn on “Allow from this source”, come back and tap Install.")
        else Lead("Android shows its own question before it installs anything.")
    }
}

/** Asked when the app opens, as long as the user has said no fewer than three times. */
@Composable
fun UpdateQuestion(graph: Graph, nav: Nav) {
    val s by graph.updates.state.collectAsState()
    var closed by rememberSaveable { mutableStateOf(false) }
    val release = s.release
    if (closed || release == null || nav.current.startsWith("update") || !graph.updates.asks) return
    AlertDialog(
        { closed = true; graph.updates.later() }, containerColor = ink.surface,
        title = { Text("Lafz ${release.name} is ready", style = MaterialTheme.typography.titleLarge) },
        text = { Text(release.notes.take(4).joinToString("\n") { "•  $it" }.ifEmpty { "A newer version can be installed now." }, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton({ closed = true; nav.open("update/now") }) { Text("Update now", color = ink.teal, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton({ closed = true; graph.updates.later() }) { Text("Not now", color = ink.text, style = MaterialTheme.typography.labelLarge) } },
    )
}
