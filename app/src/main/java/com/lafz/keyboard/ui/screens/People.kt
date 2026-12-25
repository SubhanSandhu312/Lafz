@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.lafz.keyboard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.SquareSlash
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.UsersRound
import com.lafz.keyboard.Graph
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Pack
import com.lafz.keyboard.data.Relation
import com.lafz.keyboard.data.Shortcut
import com.lafz.keyboard.data.Starter
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.ui.Blank
import com.lafz.keyboard.ui.Field
import com.lafz.keyboard.ui.Group
import com.lafz.keyboard.ui.Heading
import com.lafz.keyboard.ui.IconBtn
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.MainButton
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.Page
import com.lafz.keyboard.ui.Picks
import com.lafz.keyboard.ui.RowItem
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.share
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.ink

@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ink.bg, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp), Arrangement.spacedBy(18.dp), content = content)
    }
}

/** The emoji sits in the hue of the relationship, so a list of people can be scanned by colour. */
@Composable
private fun Face(emoji: String, hue: Int) = Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(ink.wash(ink.hues[hue])), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 22.sp) }

@Composable
fun PeopleScreen(graph: Graph) {
    val people by graph.store.contacts.collectAsState()
    var editing by remember { mutableStateOf<Contact?>(null) }
    val fresh = Contact(name = "", relation = Relation.Friend)
    Column(Modifier.fillMaxSize().background(ink.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(20.dp)) {
        Column(Modifier.padding(top = 22.dp), Arrangement.spacedBy(6.dp)) {
            Text("People", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Lead("Formal with a boss, casual with friends. Lafz remembers how you talk to each person.")
        }
        if (people.isEmpty()) Blank(Lucide.UsersRound, "Add your teacher, your boss or your best friend to see the tone change by itself.")
        else Group {
            people.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 78.dp), color = ink.line)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(start = 14.dp)) { Face(p.relation.emoji, p.relation.ordinal.coerceAtMost(7)) }
                    Box(Modifier.weight(1f)) {
                        RowItem(null, p.name, listOfNotNull(p.relation.label, "${p.tone.label} tone", p.language?.label).joinToString(", ")) { editing = p }
                    }
                }
            }
        }
        MainButton("Add a person", Modifier.fillMaxWidth(), Lucide.UserPlus) { editing = fresh }
        Note("If you allow smart replies, Lafz also matches the sender of a chat to this list on its own.")
        Spacer(Modifier.height(110.dp))
    }
    editing?.let { p -> Sheet({ editing = null }) { PersonForm(p, { graph.store.save(it); editing = null }, { graph.store.delete(p); editing = null }) } }
}

@Composable
private fun PersonForm(start: Contact, onSave: (Contact) -> Unit, onDelete: () -> Unit) {
    var p by remember { mutableStateOf(start) }
    Heading(if (start.id == 0L) "Add a person" else "Edit ${start.name}")
    Field(p.name, { p = p.copy(name = it.take(40)) }, "As saved in WhatsApp", label = "Name", single = true)
    Labelled("Who are they?") { Picks(Relation.entries, p.relation, { "${it.emoji} ${it.label}" }) { p = p.copy(relation = it, tone = it.tone) } }
    Labelled("Tone") { Picks(Tone.entries.drop(1), p.tone, { it.label }) { p = p.copy(tone = it) } }
    Labelled("Always write in") { Picks(listOf<Lang?>(null) + Lang.entries, p.language, { it?.label ?: "Same as I typed" }) { p = p.copy(language = it) } }
    Field(p.notes, { p = p.copy(notes = it.take(200)) }, "Prefers short messages, call him Sir Ahmed", label = "Anything to remember (optional)", minHeight = 80.dp)
    MainButton("Save", Modifier.fillMaxWidth(), enabled = p.name.isNotBlank()) { onSave(p.copy(name = p.name.trim())) }
    if (start.id != 0L) SoftButton("Remove", Modifier.fillMaxWidth(), Lucide.Trash2, ink.danger, onDelete)
}

@Composable
fun Labelled(label: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, color = ink.soft, style = MaterialTheme.typography.labelMedium)
    content()
}

@Composable
fun TemplatesScreen(graph: Graph, nav: Nav) {
    val context = LocalContext.current
    val items by graph.store.shortcuts.collectAsState()
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    var pack by remember { mutableStateOf<Pack?>(null) }
    var importing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Page("Templates", nav::back, { IconBtn(Lucide.Plus, "New template", { editing = Shortcut(trigger = "/", body = "") }) }) {
        Lead("Type a shortcut such as /email in any app and press space.")
        if (items.isEmpty()) Blank(Lucide.SquareSlash, "No templates yet. Make one, or download a pack below.")
        else Group {
            items.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = ink.line)
                RowItem(null, s.trigger, s.body.replace("\n", " ").let { if (it.length > 70) it.take(70) + "…" else it }) { editing = s }
            }
        }
        Heading("Marketplace", Modifier.padding(top = 8.dp))
        Lead("Ready-made packs. Friends can send you theirs as a code.")
        Group {
            Starter.packs.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 78.dp), color = ink.line)
                val have = items.any { it.pack == p.name }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(start = 14.dp)) { Face(p.emoji, p.hue) }
                    Box(Modifier.weight(1f)) {
                        RowItem(null, p.name, p.about, end = { Text(if (have) "Added" else "View", color = if (have) ink.soft else ink.teal, style = MaterialTheme.typography.labelLarge) }) { pack = p }
                    }
                }
            }
        }
        message?.let { Note(it) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            SoftButton("Add from code", Modifier.weight(1f), Lucide.Download) { importing = true }
            SoftButton("Share mine", Modifier.weight(1f), Lucide.Share2) {
                val mine = items.filter { it.pack == "Mine" }
                if (mine.isEmpty()) message = "Make a template of your own first." else share(context, "My Lafz templates. Copy this whole message, then open Lafz, Templates, Add from code.\n\n" + Starter.export("Shared pack", mine))
            }
        }
    }

    editing?.let { s -> Sheet({ editing = null }) {
        var trigger by remember { mutableStateOf(s.trigger) }
        var body by remember { mutableStateOf(s.body) }
        Heading(if (s.id == 0L) "New template" else "Edit template")
        Field(trigger, { trigger = Starter.cleanTrigger(it) }, "/thanks", label = "Shortcut", single = true)
        Field(body, { body = it }, "The text it turns into", label = "Message", minHeight = 140.dp)
        MainButton("Save", Modifier.fillMaxWidth(), enabled = trigger.length > 1 && body.isNotBlank()) { graph.store.save(s.copy(trigger = trigger, body = body)); editing = null }
        if (s.id != 0L) SoftButton("Delete", Modifier.fillMaxWidth(), Lucide.Trash2, ink.danger) { graph.store.delete(s); editing = null }
    } }
    pack?.let { p -> Sheet({ pack = null }) {
        val have = items.any { it.pack == p.name }
        Heading("${p.emoji} ${p.name}")
        p.items.forEach { Column { Text(it.trigger, color = ink.teal, style = MaterialTheme.typography.titleMedium); SmartText(it.body, style = MaterialTheme.typography.bodyMedium) } }
        if (have) SoftButton("Remove pack", Modifier.fillMaxWidth(), Lucide.Trash2, ink.danger) { graph.store.uninstall(p.name); pack = null }
        else MainButton("Add to my keyboard", Modifier.fillMaxWidth(), Lucide.Download) { graph.store.install(p.items.map { it.copy(pack = p.name) }); pack = null }
    } }
    if (importing) Sheet({ importing = false }) {
        var code by remember { mutableStateOf("") }
        val found = remember(code) { Starter.import(code) }
        Heading("Add from code")
        Field(code, { code = it }, "Paste the message your friend sent", minHeight = 110.dp)
        found?.forEach { Column { Text(it.trigger, color = ink.teal, style = MaterialTheme.typography.titleMedium); SmartText(it.body, style = MaterialTheme.typography.bodyMedium, maxLines = 3) } }
        if (code.isNotBlank() && found == null) Note("No template code found in that text. It starts with LAFZ1.", ink.danger)
        MainButton(found?.let { "Add ${it.size} template${if (it.size == 1) "" else "s"}" } ?: "Add", Modifier.fillMaxWidth(), enabled = found != null) { graph.store.install(found!!); message = "Templates added."; importing = false }
    }
}
