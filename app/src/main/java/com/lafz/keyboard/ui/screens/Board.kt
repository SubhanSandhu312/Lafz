package com.lafz.keyboard.ui.screens

import android.text.format.DateUtils
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.ScanText
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ai.AiException
import com.lafz.keyboard.data.Version
import com.lafz.keyboard.engine.SlipLearner
import com.lafz.keyboard.ime.Act
import com.lafz.keyboard.ime.Board
import com.lafz.keyboard.ime.Key
import com.lafz.keyboard.ime.KeyArranger
import com.lafz.keyboard.ime.KeyboardSize
import com.lafz.keyboard.ime.KeyboardSurface
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.OldKeyboard
import com.lafz.keyboard.ime.Preset
import com.lafz.keyboard.ime.place
import com.lafz.keyboard.ime.rowHeight
import com.lafz.keyboard.ui.Group
import com.lafz.keyboard.ui.Heading
import com.lafz.keyboard.ui.IconBtn
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.MainButton
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.ToggleRow
import com.lafz.keyboard.ui.rememberWorking
import com.lafz.keyboard.ui.theme.ink
import com.lafz.keyboard.ui.theme.skin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The user's own keyboard: drag keys to other places, change their width and the whole shape, and go back to any earlier version.
 * The keyboard at the top is the real one and stays in sight while everything below scrolls.
 */
@Composable
fun BoardScreen(graph: Graph, nav: Nav) {
    val prefs by graph.settings.prefs.collectAsState()
    val state by graph.boards.state.collectAsState()
    var draft by remember { mutableStateOf(prefs.board) }
    var saved by remember { mutableStateOf(prefs.board) }
    // A trial that starts or ends below changes the real keyboard, and the drawing follows.
    if (saved != prefs.board) { saved = prefs.board; draft = prefs.board }
    var numbers by remember { mutableStateOf(prefs.numberRow) }
    val steps = remember { mutableStateListOf<Pair<Board, Boolean>>() }
    var chosen by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    val changed = draft != saved || numbers != prefs.numberRow
    fun change(next: Board, row: Boolean = numbers) { if (next != draft || row != numbers) { steps.add(draft to numbers); if (steps.size > 40) steps.removeAt(0); draft = next; numbers = row } }
    fun save() { saved = draft; graph.settings.update { it.copy(numberRow = numbers) }; graph.boards.use(draft); graph.boards.save(if (draft == Board()) "Back to normal" else "Arranged by you"); steps.clear() }
    fun leave() = if (changed) leaving = true else nav.back()
    BackHandler(changed) { leaving = true }

    Column(Modifier.fillMaxSize().background(ink.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Lucide.ArrowLeft, "Back", ::leave)
            Text("My keyboard", Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            if (steps.isNotEmpty()) IconBtn(Lucide.Undo2, "Undo", { steps.removeAt(steps.lastIndex).let { (b, row) -> draft = b; numbers = row } })
            if (changed) TextButton(::save) { Text("Save", color = ink.teal, style = MaterialTheme.typography.labelLarge) }
        }
        val rows = remember(draft, numbers) { draft.arrange(plainSpace(Layout.English.keys(numbers, ""))) }
        KeyboardSurface(skin(prefs.theme), prefs, left = draft.left.dp, right = draft.right.dp) {
            Spacer(Modifier.height(8.dp))
            KeyArranger(rows, true, rowHeight(prefs) * draft.scale, draft, chosen, { chosen = if (chosen == it) null else it }) { a, b -> chosen = a; change(draft.swap(a, b)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp), Arrangement.spacedBy(16.dp)) {
            val key = chosen?.let { id -> rows.flatten().find { it.id == id } }
            if (key == null) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(Lucide.Hand, null, Modifier.size(22.dp), ink.teal)
                Text("Drag a key onto another to swap them. Tap a key to make it wider or narrower.", color = ink.soft, style = MaterialTheme.typography.bodyLarge)
            } else KeyCard(key, draft, ::change)

            Learned(graph)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Quick starts")
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    Preset.entries.forEach { p -> SoftButton(p.label) { change(p.change(draft)) } }
                }
            }
            CopyOld(graph) { old -> chosen = null; change(old.board(), old.numberRow) }
            Group {
                Slide("Key height", draft.scale, KeyboardSize.SCALES, "${(draft.scale * 100).roundToInt()}%") { change(draft.copy(scale = (it * 20).roundToInt() / 20f)) }
                Slide("Letter size", draft.letters, Board.LETTERS, "${(draft.letters * 100).roundToInt()}%") { change(draft.copy(letters = (it * 20).roundToInt() / 20f)) }
                Slide("Space between keys", draft.gap, Board.GAPS, if (draft.gap <= 1f) "Tight" else if (draft.gap < 3.5f) "Normal" else "Wide") { change(draft.copy(gap = (it * 2).roundToInt() / 2f)) }
                Slide("Round corners", draft.round.toFloat(), Board.ROUNDS.first.toFloat()..Board.ROUNDS.last.toFloat(), if (draft.round == 0) "Square" else "${draft.round}") { change(draft.copy(round = it.roundToInt())) }
                Slide("Space on the left", draft.left.toFloat(), 0f..110f, "${draft.left}") { change(draft.copy(left = it.roundToInt() / 2 * 2)) }
                Slide("Space on the right", draft.right.toFloat(), 0f..110f, "${draft.right}") { change(draft.copy(right = it.roundToInt() / 2 * 2)) }
            }
            if (changed) MainButton("Save my keyboard", Modifier.fillMaxWidth(), onClick = ::save)
            if (draft != Board()) SoftButton("Back to normal", Modifier.fillMaxWidth(), Lucide.RotateCcw) { chosen = null; change(Board()) }

            Heading("Versions")
            Lead(if (graph.account.available) "Your keyboard and its versions are saved with your account, so they come back on any phone you log in to." else "Every version you save is kept here.")
            if (state.versions.isEmpty()) Note("Nothing saved yet. Your first change will show up here.")
            else Group {
                state.versions.forEachIndexed { i, v ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = ink.line)
                    VersionRow(v, v.board == prefs.board, { graph.boards.restore(v); steps.clear() }) { graph.boards.remove(v) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
    if (leaving) AlertDialog(
        { leaving = false }, containerColor = ink.surface,
        title = { Text("Save your keyboard?", style = MaterialTheme.typography.titleLarge) },
        text = { Text("You changed something. Save it to type on it from now on.", style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton({ leaving = false; save(); nav.back() }) { Text("Save", color = ink.teal, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton({ leaving = false; draft = saved; numbers = prefs.numberRow; nav.back() }) { Text("Discard", color = ink.text, style = MaterialTheme.typography.labelLarge) } },
    )
}

/** The space bar without the hint about languages. */
fun plainSpace(rows: List<List<Key>>) = rows.map { row -> row.map { if (it.act == Act.Space) it.copy(text = it.text.substringBefore(" ·")) else it } }

private fun keyName(key: Key) = when (key.act) {
    null -> "“${key.text.uppercase()}”"
    Act.Space -> "Space bar"
    Act.Symbols, Act.Letters, Act.MoreSymbols -> "Numbers key"
    Act.Language -> "Language key"
    else -> "${key.act.name} key"
}

@Composable
private fun KeyCard(key: Key, board: Board, change: (Board) -> Unit) = Group {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(keyName(key), style = MaterialTheme.typography.titleMedium)
            Text("Width ${(key.grow * 100).roundToInt()}%", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
        }
        if (board.changed(key.id)) IconBtn(Lucide.RotateCcw, "Put this key back", { change(board.reset(key.id)) }, ink.soft)
        RoundBtn(Lucide.Minus, "Narrower") { change(board.widen(key.id, -0.1f)) }
        RoundBtn(Lucide.Plus, "Wider") { change(board.widen(key.id, 0.1f)) }
    }
}

@Composable
private fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(ink.sunken).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), ink.text) }

@Composable
private fun ColumnScope.Slide(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    // Follows the finger, and becomes one step for undo when it is lifted.
    var held by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 10.dp)) {
        Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text(shown, color = ink.soft, style = MaterialTheme.typography.bodyMedium) }
        Slider(
            held ?: value, { held = it }, Modifier.semantics { contentDescription = label }, valueRange = range,
            onValueChangeFinished = { held?.let(onChange); held = null },
            colors = SliderDefaults.colors(thumbColor = ink.teal, activeTrackColor = ink.teal, inactiveTrackColor = ink.sunken),
        )
    }
}

/** Takes over the shape of the keyboard used before: a well-known one, or any other from a screenshot. */
@Composable
private fun CopyOld(graph: Graph, use: (OldKeyboard) -> Unit) {
    val context = LocalContext.current
    val screen = LocalConfiguration.current.screenWidthDp
    val work = rememberWorking<OldKeyboard>(graph)
    val here = remember {
        val on = runCatching { context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName } }.getOrDefault(emptyList())
        OldKeyboard.Known.entries.filter { k -> k.packages.any { it in on } }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) work.start("") {
            // Only the lower half is read: the messages above the keyboard are nobody's business.
            val (bitmap, image) = loadImage(context, uri, 0.5f) ?: throw AiException("This picture could not be opened.")
            val (spots, round) = graph.ai.findKeys(image, bitmap.height / bitmap.width.toFloat())
            val old = OldKeyboard.measure(spots, screen, round) ?: throw AiException("I could not find a whole keyboard. Use a full screenshot with all letters showing.")
            old.also { withContext(Dispatchers.Main) { use(it) } }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Copy my old keyboard")
        Lead(if (here.isEmpty()) "Start with the shape your fingers already know." else "You also have ${here.joinToString(" and ") { it.label }} on this phone. Start with the shape your fingers already know.")
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            (here + OldKeyboard.Known.entries).distinct().forEach { k -> SoftButton("Like ${k.label}") { use(k.shape) } }
        }
        SoftButton(if (work.busy) "Measuring the keys…" else "Copy it from a screenshot", Modifier.fillMaxWidth(), Lucide.ScanText) {
            if (!work.busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        work.error?.let { Note(it, ink.danger) }
        if (work.value != null) Note("Copied. Look at the keys above, then save.")
        else Text("Open your old keyboard with nothing typed, take a screenshot and choose it here. The AI sees only its lower half, once.", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
    }
}

/** What Lafz noticed about the user's aim: collecting, offering a change, or trying one. */
@Composable
private fun Learned(graph: Graph) {
    val prefs by graph.settings.prefs.collectAsState()
    val state by graph.boards.state.collectAsState()
    val learner = graph.boards.learner
    // The counters live outside Compose, so the page looks at them when it opens.
    remember(prefs.learnTyping, state.trial) { graph.boards.look(); 0 }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Learns from your slips")
        Group {
            ToggleRow("Notice my typing slips", "When you go back and fix a letter, Lafz counts which key you hit instead. Only counts are kept, never words", prefs.learnTyping) { v -> graph.settings.update { it.copy(learnTyping = v) } }
            val trial = state.trial
            val offer = state.offer
            if (prefs.learnTyping || trial != null) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp)) {
                when {
                    trial != null -> {
                        val (letters, rate) = graph.boards.trialSoFar()
                        Text("On trial since ${DateUtils.getRelativeTimeSpanString(trial.since)}", style = MaterialTheme.typography.titleMedium)
                        Reasons(trial.reasons)
                        Text(
                            if (letters < 100) "Type a bit more to compare. $letters letters so far."
                            else "Slips in 100 letters: ${tenth(trial.rate)} before, ${tenth(rate)} now, after $letters letters.",
                            color = ink.soft, style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                            SoftButton("Go back", Modifier.weight(1f)) { graph.boards.endTrial() }
                            MainButton("Keep it", Modifier.weight(1f)) { graph.boards.keepTrial() }
                        }
                    }
                    offer != null -> {
                        Text("I found a small change that should help", style = MaterialTheme.typography.titleMedium)
                        Reasons(offer.reasons)
                        Text("The keys look the same. Only the invisible border between them moves a little.", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                            SoftButton("No thanks", Modifier.weight(1f)) { graph.boards.declineOffer() }
                            MainButton("Try it", Modifier.weight(1f)) { graph.boards.tryOffer() }
                        }
                    }
                    else -> {
                        val share = (learner.letters / SlipLearner.ENOUGH_LETTERS.toFloat()).coerceAtMost(1f)
                        LinearProgressIndicator({ share }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), ink.teal, ink.sunken, drawStopIndicator = {})
                        Text(
                            if (share < 1f) "Getting to know your fingers: ${learner.letters} of ${SlipLearner.ENOUGH_LETTERS} letters."
                            else "${learner.slips} slip${if (learner.slips == 1) "" else "s"} in ${learner.letters} letters. No change needed right now.",
                            color = ink.soft, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Reasons(list: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    list.take(4).forEach { Text("• " + it.replaceFirstChar(Char::uppercase) + ".", style = MaterialTheme.typography.bodyMedium) }
    if (list.size > 4) Text("and ${list.size - 4} more", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
}

private fun tenth(rate: Float) = "%.1f".format(rate * 100)

@Composable
private fun VersionRow(v: Version, inUse: Boolean, use: () -> Unit, remove: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(!inUse, role = Role.Button, onClickLabel = "Use this version", onClick = use).heightIn(min = 76.dp).padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        MiniBoard(v.board)
        Column(Modifier.weight(1f)) {
            Text(v.note, style = MaterialTheme.typography.titleMedium)
            Text(DateUtils.getRelativeTimeSpanString(v.at).toString(), color = ink.soft, style = MaterialTheme.typography.bodyMedium)
            if (v.before != null && v.after != null) Text("${tenth(v.before)} slips in 100 letters, then ${tenth(v.after)}", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
        }
        if (inUse) Text("In use", Modifier.padding(end = 14.dp), color = ink.teal, style = MaterialTheme.typography.labelLarge)
        else IconBtn(Lucide.Trash2, "Delete this version", remove, ink.soft)
    }
}

/** A version as a small drawing, made from the same places the real keys use. */
@Composable
fun MiniBoard(board: Board, modifier: Modifier = Modifier) {
    val rows = remember(board) { board.arrange(Layout.English.keys(false, "")) }
    val plain = ink.soft.copy(alpha = 0.45f)
    val moved = ink.teal
    Box(modifier.size(76.dp, 48.dp).clip(RoundedCornerShape(9.dp)).background(ink.sunken).padding(5.dp), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxWidth().height((38 * board.scale / KeyboardSize.SCALES.endInclusive).dp)) {
            val left = size.width * board.left / 400f
            val gap = board.gap * density * 0.22f
            place(rows, size.width - left - size.width * board.right / 400f, size.height / rows.size).forEach { s ->
                drawRoundRect(
                    if (board.changed(s.key.id)) moved else plain, Offset(left + s.rect.left + gap, s.rect.top + gap),
                    Size(s.rect.width - 2 * gap, s.rect.height - 2 * gap), CornerRadius(board.round * density * 0.16f),
                )
            }
        }
    }
}
