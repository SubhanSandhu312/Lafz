package com.lafz.keyboard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.HeartHandshake
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.SpellCheck
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.WandSparkles
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ime.Belt
import com.lafz.keyboard.ai.Mistake
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.engine.ToneGuard
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.Field
import com.lafz.keyboard.ui.Group
import com.lafz.keyboard.ui.IconBtn
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.MainButton
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.Picks
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.rememberWorking
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.ink

private class Outcome(val action: String, val note: String?, val options: List<Pair<String?, String>>, val mistakes: List<Mistake> = emptyList())

/** The writing tools on one page. Shared by the studio screen and the sheet that opens over other apps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioContent(graph: Graph, first: String, speak: (String) -> Unit, voice: Voice?, askMic: () -> Unit, onUse: ((String) -> Unit)? = null, app: AppMode = AppMode.General) {
    val people by graph.store.contacts.collectAsState()
    var text by rememberSaveable(first) { mutableStateOf(first) }
    var person by remember { mutableStateOf<Contact?>(null) }
    var tone by rememberSaveable { mutableStateOf(Tone.Auto) }
    var languages by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val work = rememberWorking<Outcome>(graph)
    val warning = remember(text) { ToneGuard.check(text) }
    val ctx = WritingContext(app, person, tone)

    fun go(action: String, block: suspend () -> Outcome) {
        languages = false
        writing = false
        work.start(text) { block().also { graph.store.record(action, text, it.options.first().second, "Lafz") } }
    }
    fun soften() = go("Soften") {
        val r = graph.ai.soften(text, ctx)
        Outcome("Soften", if (r.rude) r.reason else "This already sounds fine. ${r.reason}", listOf("Kinder version" to r.softer))
    }

    if (voice != null) DisposableEffect(Unit) { onDispose { voice.release() } }

    Field(text, { text = it }, "Write or paste anything. Roman Urdu, اردو or English.", minHeight = 130.dp) {
        voice?.let { v ->
            IconBtn(if (v.listening) Lucide.Square else Lucide.Mic, if (v.listening) "Stop" else "Speak", {
                if (!v.allowed) askMic() else if (v.listening) v.stop() else v.start("en-US") { said ->
                    text = (text.trim() + " " + said).trim()
                }
            }, if (v.listening) ink.danger else ink.teal)
        }
        if (text.isNotBlank()) {
            IconBtn(Lucide.Volume2, "Read aloud", { speak(text) }, ink.soft)
            TextAction("Clear") { text = ""; work.value = null }
        } else TextAction("Try an example") { text = "sir i am not come tomorrow in class becuase my tabiyat is not good, kindly give me leave" }
    }
    voice?.let { v -> (v.error ?: v.heard.takeIf { v.listening })?.let { Lead(it) } }
    warning?.let { Note(it.reason + ".", ink.danger, "Soften", ::soften) }

    if (people.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Writing to", color = ink.soft, style = MaterialTheme.typography.labelMedium)
        Picks(listOf<Contact?>(null) + people, person, { it?.let { p -> "${p.relation.emoji} ${p.name}" } ?: "Anyone" }) { person = it; tone = Tone.Auto }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tone", color = ink.soft, style = MaterialTheme.typography.labelMedium)
        Picks(Tone.entries, tone, { if (it == Tone.Auto) person?.let { p -> "Auto: ${p.tone.label}" } ?: "Auto" else it.label }) { tone = it }
    }

    MainButton(if (work.busy) "Writing…" else "Rewrite in three versions", Modifier.fillMaxWidth(), Lucide.WandSparkles, enabled = text.isNotBlank() && !work.busy) {
        go("Rewrite") { Outcome("Rewrite", null, graph.ai.versions(text, ctx).all) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftButton("Write it from my idea", icon = Lucide.Sparkles) { writing = !writing; languages = false }
        SoftButton("Fix and explain", icon = Lucide.SpellCheck) {
            if (text.isNotBlank()) go("Fix") {
                val r = graph.ai.correct(text)
                Outcome("Fix", if (r.mistakes.isEmpty()) "No mistakes found." else null, listOf("Corrected" to r.text), r.mistakes)
            }
        }
        SoftButton("Soften", icon = Lucide.HeartHandshake) { if (text.isNotBlank()) soften() }
        SoftButton("Convert", icon = Lucide.ArrowLeftRight) { languages = !languages; writing = false }
        SoftButton("Tidy Roman Urdu", icon = Lucide.PenLine) { if (text.isNotBlank()) go("Roman Urdu") { Outcome("Roman Urdu", null, listOf("Cleaned up" to graph.ai.fixMixed(text))) } }
        SoftButton("Explain", icon = Lucide.BookOpen) { if (text.isNotBlank()) go("Explain") { Outcome("Explain", null, listOf("In simple words" to graph.ai.explain(text))) } }
    }
    if (writing) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Write it in", color = ink.soft, style = MaterialTheme.typography.labelMedium)
        Picks(Belt.writeLanguages, null, { it.native }) { l -> if (text.isNotBlank()) go("Write for me") { Outcome("Write for me", null, graph.ai.compose(text, ctx, l).all) } }
    }
    if (languages) Picks(Lang.entries, null, { it.native }) { l -> if (text.isNotBlank()) go("Convert") { Outcome("Convert", null, listOf(l.label to graph.ai.convert(text, l))) } }

    work.error?.let { Note(it, ink.danger) }
    work.value?.let { r ->
        r.note?.let { Note(it) }
        r.options.forEach { (label, option) -> Answer(option, label, speak, onUse?.let { { it(option) } }) }
        if (r.mistakes.isNotEmpty()) {
            Text("What changed, and why", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
            Group {
                r.mistakes.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = ink.line)
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), Arrangement.spacedBy(2.dp)) {
                        SmartText(m.wrong, style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough), color = ink.soft)
                        SmartText(m.right, style = MaterialTheme.typography.titleMedium, color = ink.teal)
                        Text(m.why, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
