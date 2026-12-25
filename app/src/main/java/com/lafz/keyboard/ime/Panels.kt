package com.lafz.keyboard.ime

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.X
import com.lafz.keyboard.ai.Area
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.heading
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ClipboardList
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareSlash
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.WandSparkles
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ui.theme.skins
import com.lafz.keyboard.ui.theme.Skin
import com.lafz.keyboard.ui.theme.Backdrop
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Check
import androidx.compose.foundation.border
import com.lafz.keyboard.engine.WriteRequest
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.engine.Fancy
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.theme.Coral
import com.lafz.keyboard.ui.theme.LocalBodyFont
import com.lafz.keyboard.ui.theme.LocalSkin
import com.lafz.keyboard.ui.theme.SmartText

@Composable
private fun style(size: Int, weight: Int = 500, line: Int = (size * 1.35f).toInt()) =
    TextStyle(fontFamily = LocalBodyFont.current, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    Box(
        Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(if (on) skin.accent else skin.key)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { SmartText(label, style = style(14), color = if (on) skin.onAccent else skin.text, maxLines = 1) }
}

@Composable
private fun ChipRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Text(label, Modifier.width(36.dp), color = LocalSkin.current.soft, style = style(13))
        content()
    }
}

// region AI

@Composable
fun AiPanel(c: KeyboardController, graph: Graph) {
    val request = remember { WriteRequest.matches(c.fieldText()) }
    val people by graph.store.contacts.collectAsState()
    val prefs by graph.settings.prefs.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(if (c.peopleFirst) Int.MAX_VALUE else 0)).padding(top = 2.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
        val picked = prefs.favourites.mapNotNull(Belt::find).ifEmpty { Belt.starters.mapNotNull(Belt::find) }
        // Whichever fits the typed text best is highlighted.
        val best = if (request) "write" else "rewrite"
        Column(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp)) { ToolRows(picked, best) { c.pick(it) } }
        ChipRow("For") {
            Chip("Anyone", c.contact == null) { c.choose(person = null) }
            people.forEach { p -> Chip("${p.relation.emoji} ${p.name}", c.contact?.id == p.id) { c.choose(p) } }
            SmallIcon(Lucide.Plus, "Add a person") { c.open("people") }
        }
        ChipRow("Tone") {
            Tone.entries.forEach { t ->
                val label = if (t == Tone.Auto) c.contact?.let { "Auto: ${it.tone.label}" } ?: "Auto" else t.label
                Chip(label, c.tone == t) { c.tone = t }
            }
        }
    }
}

/** Tools in rows of three. */
@Composable
private fun ToolRows(tools: List<KeyTool>, best: String?, onPick: (KeyTool) -> Unit) {
    tools.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            row.forEach { t -> Action(t.icon, t.name, t.about, Modifier.weight(1f), t.id == best) { onPick(t) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Every tool by subject. While editing, a tap adds a favourite or takes it away, and the number shows its place. */
@Composable
fun ToolsPanel(c: KeyboardController, graph: Graph) {
    val skin = LocalSkin.current
    val prefs by graph.settings.prefs.collectAsState()
    val chosen = remember(prefs.favourites) { c.favourites.map { it.id } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp)) {
        Area.entries.forEach { area ->
            Text(area.label, Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() }, color = skin.soft, style = style(13))
            Belt.all.filter { it.area == area }.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    row.forEach { t ->
                        val place = if (c.editing) chosen.indexOf(t.id) else -1
                        Box(Modifier.weight(1f).semantics { if (c.editing) selected = place >= 0 }) {
                            Action(t.icon, t.name, t.about, Modifier.fillMaxWidth(), place >= 0) { if (c.editing) c.toggleFavourite(t) else c.pick(t) }
                            if (place >= 0) Text("${place + 1}", Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 11.dp), color = skin.onAccent, style = style(14, 700, 18))
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** The waiting tool: its options, and the only button that runs it. */
@Composable
fun ToolBar(c: KeyboardController, graph: Graph, armed: Armed) {
    val skin = LocalSkin.current
    val people by graph.store.contacts.collectAsState()
    // Writing a message always asks for its language first.
    var open by remember(armed.tool.id) { mutableStateOf(if (armed.tool.id == "write") "Language" else null) }
    val slots = buildList {
        armed.tool.choices.forEachIndexed { n, choice -> add(Slot(choice.label, armed.picks[n], choice.options) { i -> c.set(n, choice.options[i]) }) }
        if (armed.tool.personal) {
            add(Slot("For", c.contact?.name ?: "Anyone", listOf("Anyone") + people.map { it.name }) { i -> c.choose(people.getOrNull(i - 1)) })
            add(Slot("Tone", if (c.tone == Tone.Auto) "Auto tone" else c.tone.label, Tone.entries.map { if (it == Tone.Auto) "Auto tone" else it.label }) { i -> c.tone = Tone.entries[i] })
        }
    }
    val slot = slots.find { it.label == open }
    Row(Modifier.fillMaxWidth().background(skin.veil).height(48.dp).padding(start = 6.dp, end = 6.dp, top = 5.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        // Without the key the options of one choice would open where the last one was scrolled to.
        key(slot?.label) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                if (slot != null) {
                    SmallIcon(Lucide.ChevronLeft, "Back") { open = null }
                    slot.options.forEachIndexed { i, option -> Chip(option, option == slot.now) { slot.onPick(i); open = null } }
                } else {
                    Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                        Icon(armed.tool.icon, null, Modifier.size(18.dp), skin.accentText())
                        Text(armed.tool.name, color = skin.text, style = style(15, 700), maxLines = 1)
                    }
                    slots.forEach { s ->
                        Row(
                            Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(skin.fnKey).clickable(role = Role.DropdownList, onClickLabel = "Change ${s.label}") { open = s.label }.padding(start = 12.dp, end = 8.dp),
                            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                        ) {
                            SmartText(s.now, style = style(14), color = skin.text, maxLines = 1)
                            Icon(Lucide.ChevronDown, null, Modifier.size(15.dp), skin.soft)
                        }
                    }
                }
            }
        }
        Box(
            Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(skin.accent).clickable(role = Role.Button, onClickLabel = "Run ${armed.tool.name}", onClick = c::go).padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Go", color = skin.onAccent, style = style(16, 700)) }
        SmallIcon(Lucide.X, "Close ${armed.tool.name}", c::disarm)
    }
}

private class Slot(val label: String, val now: String, val options: List<String>, val onPick: (Int) -> Unit)

@Composable
private fun Action(icon: ImageVector, title: String, about: String, modifier: Modifier, main: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val tint = if (main) skin.onAccent else skin.text
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (main) skin.accent else skin.key).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), if (main) skin.onAccent else skin.accentText())
        Spacer(Modifier.height(5.dp))
        Text(title, color = tint, style = style(14, 600, 18), maxLines = 1)
        Text(about, color = if (main) skin.onAccent else skin.soft, style = style(12, 500, 15), maxLines = 1)
    }
}

@Composable
private fun Tiny(icon: ImageVector, label: String, onClick: () -> Unit) {
    val skin = LocalSkin.current
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(skin.fnKey).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), skin.soft)
        Text(label, color = skin.text, style = style(13), maxLines = 1)
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    val skin = LocalSkin.current
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(skin.fnKey).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(17.dp), skin.text) }
}
// endregion

// region results

@Composable
fun ResultPanel(c: KeyboardController) {
    val skin = LocalSkin.current
    val r = c.result
    if (r == null) return Thinking(c.busy ?: "Working")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 2.dp), Arrangement.spacedBy(7.dp)) {
        when (r) {
            is Result.Rewrites -> r.versions.all.forEach { (name, text) -> Offer(name, text, c) }
            is Result.Options -> r.options.forEachIndexed { i, text -> Offer(r.labels.getOrNull(i) ?: if (r.options.size > 1) "${r.title} ${i + 1}" else r.title, text, c) }
            is Result.Softer -> {
                Text(if (r.check.rude) r.check.reason else "This already sounds fine. " + r.check.reason, Modifier.padding(horizontal = 4.dp), color = if (r.check.rude) (if (skin.dark) Color(0xFFFFA3A3) else Color(0xFFB32D2D)) else skin.text, style = style(14))
                Offer("Kinder version", r.check.softer, c)
            }
            is Result.Fixes -> {
                Offer(if (r.correction.mistakes.isEmpty()) "No mistakes found" else "Corrected", r.correction.text, c)
                r.correction.mistakes.forEach { m ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp)) {
                        SmartText(m.wrong, style = style(14).copy(textDecoration = TextDecoration.LineThrough), color = skin.soft)
                        SmartText(m.right, style = style(15, 700), color = skin.accentText())
                        Text(m.why, color = skin.text, style = style(13, 400))
                    }
                }
            }
            is Result.Reading -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.title, Modifier.weight(1f).padding(start = 4.dp), color = skin.soft, style = style(13))
                    SmallIcon(Lucide.Volume2, "Read aloud") { c.speak(r.body) }
                }
                SmartText(r.body, Modifier.fillMaxWidth().padding(horizontal = 4.dp), style(16, 400), skin.text)
                if (r.insert) Tiny(Lucide.PenLine, "Put it in the message") { c.accept(r.body) }
            }
            is Result.Code -> {
                val context = LocalContext.current
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Tiny(Lucide.Check, "Use it") { c.accept(r.code) }
                    Tiny(Lucide.Copy, "Copy") { c.tap(); com.lafz.keyboard.ui.copy(context, r.code) }
                    Text(r.title, Modifier.weight(1f), color = skin.soft, style = style(12, 500, 15))
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(skin.key).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(r.code, color = skin.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp, softWrap = false)
                }
                if (r.notes.isNotBlank()) Text(r.notes, Modifier.padding(horizontal = 4.dp), color = skin.text, style = style(14, 400))
            }
            is Result.Failed -> {
                Text(r.message, Modifier.padding(4.dp), color = skin.text, style = style(16))
                Tiny(Lucide.WandSparkles, "Back to AI tools") { c.show(Panel.Ai) }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun Offer(label: String, text: String, c: KeyboardController) {
    val skin = LocalSkin.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(skin.key).clickable(role = Role.Button, onClickLabel = "Use this", onClick = { c.accept(text) })
            .padding(start = 14.dp, top = 9.dp, bottom = 11.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = skin.accentText(), style = style(12, 600, 16))
            SmartText(text, Modifier.fillMaxWidth(), style(16, 400, 22), skin.text)
        }
        Box(Modifier.size(42.dp).clickable(role = Role.Button) { c.speak(text) }.semantics { contentDescription = "Read aloud" }, contentAlignment = Alignment.Center) {
            Icon(Lucide.Volume2, null, Modifier.size(17.dp), skin.soft)
        }
    }
}

/** Three keys pressing themselves, instead of a spinner. */
@Composable
fun Thinking(label: String) {
    val skin = LocalSkin.current
    val time = rememberInfiniteTransition(label = "keys")
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            "لفظ".forEachIndexed { i, letter ->
                val lift by time.animateFloat(0f, 1f, infiniteRepeatable(tween(520, i * 130, LinearEasing), RepeatMode.Reverse), label = "k$i")
                Box(
                    Modifier.size(46.dp).graphicsLayer { translationY = -10.dp.toPx() * lift }.clip(RoundedCornerShape(11.dp)).background(if (i == 1) skin.accent else skin.key),
                    contentAlignment = Alignment.Center,
                ) { Text("$letter", color = if (i == 1) skin.onAccent else skin.text, fontSize = 20.sp, fontWeight = FontWeight(600)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("$label…", color = skin.soft, style = style(14))
    }
}
// endregion

@Composable
fun LanguagePanel(c: KeyboardController) {
    val skin = LocalSkin.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp)) {
        Text("Keyboard", Modifier.padding(start = 4.dp, top = 2.dp), color = skin.soft, style = style(13))
        Layout.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                row.forEach { l ->
                    val on = c.layout == l
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (on) skin.accent else skin.key).clickable(role = Role.RadioButton) { c.choose(l) }.semantics { selected = on },
                        contentAlignment = Alignment.Center,
                    ) { Text(if (l == Layout.English) "English" else l.label, color = if (on) skin.onAccent else skin.text, style = style(16, 600)) }
                }
            }
        }
        if (c.sensitive == null) {
            Text("Convert what I wrote into", Modifier.padding(start = 4.dp, top = 6.dp), color = skin.soft, style = style(13))
            Lang.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    row.forEach { l ->
                        Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(skin.fnKey).clickable(role = Role.Button, onClickLabel = "Convert to ${l.label}") { c.convert(l) }, contentAlignment = Alignment.Center) {
                            Text(l.native, color = skin.text, style = style(14), maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun FontsPanel(c: KeyboardController) {
    val skin = LocalSkin.current
    val typed = remember { c.fieldText() }
    val sample = typed.ifBlank { "Lafz keyboard" }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(Fancy.styles) { s ->
            val text = remember(sample) { s.apply(sample) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(skin.key)
                    .clickable(role = Role.Button, onClickLabel = "Use ${s.name}") { if (typed.isNotBlank()) c.replaceField(text) else c.banner = Banner.Info("Type your bio first, then pick a style.").also { c.panel = Panel.Keys } }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(s.name, color = skin.soft, style = style(12, 500, 15))
                Text(text, color = skin.text, fontSize = 17.sp, lineHeight = 23.sp, maxLines = 2)
            }
        }
    }
}

@Composable
fun TemplatesPanel(c: KeyboardController, graph: Graph) {
    val skin = LocalSkin.current
    val items by graph.store.shortcuts.collectAsState()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(items, key = { it.id }) { s ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(skin.key).clickable(role = Role.Button) { c.expand(s) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(s.trigger, color = skin.accentText(), style = style(14, 700))
                SmartText(s.body.replace("\n", " "), style = style(14, 400), color = skin.text, maxLines = 2)
            }
        }
        item { Tiny(Lucide.Plus, "Add or download templates") { c.open("templates") } }
    }
}

/** Every look as a small working picture. A tap changes the whole keyboard at once. */
@Composable
fun LooksPanel(graph: Graph) {
    val prefs by graph.settings.prefs.collectAsState()
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(skins, key = { it.id }) { s -> LookTile(s, s.id == prefs.theme, Modifier.height(84.dp)) { graph.settings.update { it.copy(theme = s.id) } } }
    }
}

/** A look in small: its scene, a few keys and its name. Tiles stand still so a page of them stays quick. */
@Composable
fun LookTile(s: Skin, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.fillMaxWidth().clip(shape).border(if (on) 3.dp else 1.dp, if (on) LocalSkin.current.accent else Color(0x33808080), shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on; contentDescription = s.name },
    ) {
        Backdrop(s, Modifier.matchParentSize(), moving = false)
        Column(Modifier.fillMaxSize().padding(9.dp), Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(s.key, s.key, s.fnKey, s.accent).forEach { Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(5.dp)).background(it)) }
            }
            // The name sits on a key of the same look, so it reads on any picture.
            Row(Modifier.clip(RoundedCornerShape(7.dp)).background(s.key).padding(horizontal = 7.dp, vertical = 3.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                Text(s.name, color = s.text, style = style(12, 600, 16), maxLines = 1)
                if (s.scene.moves) Icon(Lucide.Sparkles, "Moving", Modifier.size(11.dp), s.text)
                if (on) Icon(Lucide.Check, null, Modifier.size(13.dp), s.text)
            }
        }
    }
}

@Composable
fun ClipboardPanel(c: KeyboardController) {
    val skin = LocalSkin.current
    if (c.clips.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(Lucide.ClipboardList, null, Modifier.size(28.dp), skin.soft)
            Spacer(Modifier.height(10.dp))
            Text("Copy a message in any app and it shows up here, ready to reply, summarise or translate.", color = skin.text, style = style(15, 400, 21), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(c.clips) { clip ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(skin.key)) {
                SmartText(clip, Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Paste") { c.panel = Panel.Keys; c.type(clip) }.padding(horizontal = 14.dp, vertical = 9.dp), style(15, 400, 20), skin.text, maxLines = 3)
                Row(Modifier.padding(start = 4.dp, bottom = 2.dp)) {
                    listOf<Pair<String, () -> Unit>>("Reply" to { c.replyTo(clip) }, "Summarise" to { c.summarise(clip) }, "Translate" to { c.translateCopied(clip) }).forEach { (label, act) ->
                        Box(Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = act).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = skin.accentText(), style = style(14, 600))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoicePanel(c: KeyboardController, voice: Voice) {
    val skin = LocalSkin.current
    var urdu by remember { mutableStateOf(c.layout == Layout.Urdu) }
    fun listen() {
        if (!voice.allowed) c.open("mic") else voice.start(if (urdu) "ur-PK" else "en-US") { c.spoken(it) }
    }
    LaunchedEffect(Unit) { if (voice.allowed && !voice.listening) listen() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { voice.release() } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("English", !urdu) { urdu = false; listen() }
            Chip("اردو", urdu) { urdu = true; listen() }
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            val message = voice.error ?: voice.heard.ifBlank { if (voice.listening) "Listening. Ramble as much as you like." else if (!voice.allowed) "Lafz needs the microphone once. Tap the button to allow it." else "Tap the mic and start talking." }
            SmartText(message, style = style(17, 400, 24), color = if (voice.heard.isBlank() || voice.error != null) skin.soft else skin.text, align = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 4)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Bars(voice, reverse = true)
            Box(
                Modifier.padding(horizontal = 8.dp).size(68.dp).clip(CircleShape).background(if (voice.listening) Coral else skin.accent)
                    .clickable(role = Role.Button) { if (voice.listening) voice.stop() else listen() }.semantics { contentDescription = if (voice.listening) "Stop listening" else "Start listening" },
                contentAlignment = Alignment.Center,
            ) { Icon(if (voice.listening) Lucide.Square else Lucide.Mic, null, Modifier.size(26.dp), if (voice.listening) Color(0xFF3B0A0A) else skin.onAccent) }
            Bars(voice, reverse = false)
        }
    }
}

@Composable
private fun Bars(voice: Voice, reverse: Boolean) {
    val skin = LocalSkin.current
    val shape = listOf(0.9f, 0.65f, 1f, 0.5f, 0.75f, 0.35f, 0.2f).let { if (reverse) it.reversed() else it }
    shape.forEach { s ->
        val h by animateFloatAsState(6f + 38f * s * voice.level, tween(90), label = "bar")
        Box(Modifier.width(4.dp).height(h.dp).clip(CircleShape).background(skin.accentText().copy(alpha = 0.4f + 0.6f * s)))
    }
}

@Composable
fun EmojiPanel(c: KeyboardController) {
    val skin = LocalSkin.current
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp), Arrangement.spacedBy(4.dp)) {
            (Emojis.groups.map { it.first } + "GIF").forEachIndexed { i, face -> Chip(face, tab == i) { tab = i } }
        }
        if (tab < Emojis.groups.size) {
            LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.fillMaxSize().padding(horizontal = 6.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(Emojis.shown[tab]) { e ->
                    Box(Modifier.height(46.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { c.tap(); c.type(e) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 26.sp) }
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Emojis.gifs) { (name, label) ->
                    val assets = LocalContext.current.assets
                    val still = remember(name) { assets.open("gifs/$name.gif").use(BitmapFactory::decodeStream).asImageBitmap() }
                    Image(
                        still, "Send $label",
                        Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(14.dp)).background(skin.key).clickable(role = Role.Button) { c.sendGif(name) },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}

object Emojis {
    private fun list(s: String) = s.trim().split(" ")
    val groups = listOf(
        "😊" to list("😀 😃 😄 😁 😆 😅 😂 🤣 🥲 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😋 😛 😜 🤪 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😲 🥱 😴 🤤 😵 🤐 🤢 🤧 😷 🤒 🤕 🤑 🤠 😈 👻 💀 🤖"),
        "🤲" to list("👋 🤚 ✋ 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍️ 💅 💪 🫶 🫂 👀 🙋 🙆 🙅 🤷 🤦 🙇 💁 🧕 👳 👨‍🎓 👩‍🎓 👨‍💻 👩‍💻 👨‍🏫 👩‍🏫 👶 👵 👴 👪"),
        "❤️" to list("❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 ✨ ⭐ 🌟 💫 🔥 💥 💯 ✅ ❌ ❓ ❗ ⚠️ 🔔 🎵 🎶 💤 💬 💭"),
        "🌙" to list("🌙 🕌 🕋 📿 🤲 🇵🇰 ☪️ 🐐 🐄 🐑 🌹 🌸 🌼 🌻 🌷 💐 🥀 🍀 🌿 🌳 🌴 ☀️ 🌤️ ⛅ 🌧️ ⛈️ ❄️ 🌈 🌊 🌅 🌃 🏔️ 🐱 🐶 🦁 🐯 🐦 🕊️ 🦋 🐝"),
        "🍛" to list("🍛 🍚 🍗 🍖 🥘 🍲 🥙 🌯 🍔 🍟 🍕 🥪 🌮 🍳 🍞 🧀 🥗 🍿 🍦 🍩 🍪 🎂 🍰 🍫 🍬 🍯 ☕ 🫖 🍵 🥛 🥤 🧃 🧊 🥭 🍎 🍌 🍇 🍉 🍓 🍊 🌶️ 🧅 🥔"),
        "🏏" to list("🏏 ⚽ 🏀 🏐 🎾 🏓 🥊 🏆 🥇 🎮 🎯 🎲 🎨 🎤 🎧 🎸 🎬 📚 📖 📝 ✏️ 🎓 💼 📅 📌 📎 💻 📱 📷 💡 🔋 🔑 🔒 💰 💳 🎁 🎉 🎊 🎈 🪔 🚗 🛵 🛺 🚌 🚆 ✈️ 🚀 🏠 🏫 🏥 🏦"),
    )
    private val pen = Paint()
    /** Older phones miss newer emoji, so anything this one cannot draw is left out instead of showing an empty box. */
    val shown by lazy { groups.map { (_, all) -> all.filter(pen::hasGlyph) } }
    /** Names match the files in assets/gifs. */
    val gifs = listOf(
        "shukriya" to "Shukriya", "eid" to "Eid Mubarak", "haha" to "Haha", "chai" to "Chai", "sorry" to "Maaf kar do", "love" to "Bohat pyar",
        "party" to "Mubarak ho", "luck" to "Best of luck", "ok" to "Theek hai", "night" to "Shab bakhair", "hug" to "Jhappi",
    )
}
