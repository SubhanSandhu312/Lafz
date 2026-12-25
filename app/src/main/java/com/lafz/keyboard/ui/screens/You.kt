package com.lafz.keyboard.ui.screens

import com.composables.icons.lucide.Check
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
import android.provider.Settings.canDrawOverlays
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.composables.icons.lucide.Accessibility
import com.composables.icons.lucide.BellRing
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Feather
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.PictureInPicture2
import com.composables.icons.lucide.Scaling
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SquareSlash
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserRound
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.Graph
import com.lafz.keyboard.data.Prefs
import com.lafz.keyboard.ime.KeyGrid
import com.lafz.keyboard.ime.KeyboardSurface
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.LookTile
import com.lafz.keyboard.ui.theme.LookKind
import com.lafz.keyboard.ime.Shift
import com.lafz.keyboard.ime.rowHeight
import com.lafz.keyboard.service.BubbleService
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
import com.lafz.keyboard.ui.RowItem
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.ToggleRow
import com.lafz.keyboard.ui.rememberWorking
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.ink
import com.lafz.keyboard.ui.theme.skin
import com.lafz.keyboard.ui.theme.skins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun Line() = HorizontalDivider(Modifier.padding(start = 16.dp), color = ink.line)

@Composable
fun YouScreen(graph: Graph, nav: Nav) {
    val context = LocalContext.current
    val prefs by graph.settings.prefs.collectAsState()
    val account by graph.account.user.collectAsState()
    val update by graph.updates.state.collectAsState()
    val set = graph.settings::update
    var bubble by remember { mutableStateOf(BubbleService.running) }
    // Replies need two switches: reading chat notifications, and showing the offer.
    fun reads() = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    fun shows() = NotificationManagerCompat.from(context).areNotificationsEnabled()
    var listens by remember { mutableStateOf(reads()) }
    var notes by remember { mutableStateOf(shows()) }
    LifecycleResumeEffect(Unit) {
        listens = reads(); notes = shows(); bubble = BubbleService.running
        onPauseOrDispose { }
    }
    fun openListener() = context.startActivity(Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS))
    fun openNotes() = context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName))
    val askNotes = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        notes = shows()
        when {
            ok -> if (!listens) openListener()
            // Android no longer shows the question, so only its settings page can turn this on.
            Build.VERSION.SDK_INT >= 33 && (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false -> openNotes()
        }
    }
    Column(Modifier.fillMaxSize().background(ink.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(20.dp)) {
        Text("You", Modifier.padding(top = 22.dp).semantics { heading() }, style = MaterialTheme.typography.displaySmall)
        Field(prefs.name, { n -> set { it.copy(name = n.take(30)) } }, "Your name", label = "Name for greetings and sign-offs", single = true)

        Group {
            RowItem(Lucide.Palette, "Keyboard look", skin(prefs.theme).name, ink.hues[2]) { nav.open("look") }; Line()
            RowItem(Lucide.Scaling, "My keyboard", "Move keys, change sizes, earlier versions", ink.hues[6]) { nav.open("board") }; Line()
            RowItem(Lucide.Accessibility, "Accessibility", "Bigger keys, easier font, voice first", ink.hues[1]) { nav.open("access") }; Line()
            RowItem(Lucide.Keyboard, "Typing", "Autocorrect, key pop-up, vibration, warnings", ink.hues[0]) { nav.open("typing") }; Line()
            RowItem(Lucide.SquareSlash, "Templates and marketplace", "Shortcuts like /email", ink.hues[4]) { nav.open("templates") }; Line()
            RowItem(Lucide.Feather, "My writing style", if (prefs.styleNote.isBlank()) "Teach Lafz to sound like you" else "Learned from your messages", ink.hues[3]) { nav.open("style") }
        }
        Group {
            RowItem(Lucide.PictureInPicture2, "Floating bubble", if (bubble) "On. Tap it over any app" else "Help over any app, with any keyboard", ink.hues[7]) {
                when {
                    bubble -> { BubbleService.stop(context); bubble = false }
                    !canDrawOverlays(context) -> context.startActivity(Intent(ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    else -> { BubbleService.start(context); bubble = true }
                }
            }
            Line()
            RowItem(Lucide.BellRing, "Replies from notifications", if (!listens) "Needs notification access" else if (!notes) "Tap to let Lafz show its offers" else "On", ink.hues[6]) {
                when {
                    notes -> openListener()
                    Build.VERSION.SDK_INT >= 33 -> askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> openNotes()
                }
            }
        }
        Group {
            account?.let { RowItem(Lucide.UserRound, "Account", it.email, ink.hues[5]) { nav.open("account") }; Line() }
            RowItem(Lucide.ShieldCheck, "Privacy", "What is sent, what stays, delete everything", ink.hues[5]) { nav.open("privacy") }; Line()
            RowItem(Lucide.History, "History", "Only on this phone, encrypted", ink.hues[5]) { nav.open("history") }; Line()
            RowItem(Lucide.Cpu, "AI engine", "Gemini, with OpenRouter as backup", ink.hues[5]) { nav.open("engine") }; Line()
            RowItem(Lucide.Keyboard, "Keyboard setup", "Turn on Lafz and its permissions", ink.hues[5]) { nav.open("setup") }; Line()
            RowItem(Lucide.Download, "Updates", update.release?.let { "Lafz ${it.name} is ready to install" } ?: "You have version ${BuildConfig.VERSION_NAME}", if (update.release != null) ink.teal else ink.hues[5]) { nav.open("update") }
        }
        Text("Lafz means “word” in Urdu. Made by Khadija, Hania and Subhan.", Modifier.padding(horizontal = 4.dp), color = ink.soft, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(110.dp))
    }
}

/** A working picture of the keyboard, drawn by the same code as the real one. */
@Composable
fun KeyboardPreview(prefs: Prefs, layout: Layout = Layout.English) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        KeyboardSurface(skin(prefs.theme), prefs) {
            Spacer(Modifier.height(10.dp))
            KeyGrid(remember(prefs.board, prefs.numberRow, layout) { prefs.board.arrange(plainSpace(layout.keys(prefs.numberRow, ""))) }, Shift.Off, layout.upper, rowHeight(prefs) * 0.86f, {}, {}, {}, {}, board = prefs.board, popups = prefs.keyPopup)
        }
    }
}

@Composable
fun LookScreen(graph: Graph, nav: Nav) {
    val prefs by graph.settings.prefs.collectAsState()
    Page("Keyboard look", nav::back) {
        KeyboardPreview(prefs)
        LookKind.entries.forEach { kind ->
            Heading(kind.label)
            skins.filter { it.kind == kind }.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    row.forEach { s -> LookTile(s, s.id == prefs.theme, Modifier.weight(1f).height(104.dp)) { graph.settings.update { it.copy(theme = s.id) } } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AccessScreen(graph: Graph, nav: Nav) {
    val prefs by graph.settings.prefs.collectAsState()
    val set = graph.settings::update
    Page("Accessibility", nav::back) {
        KeyboardPreview(prefs)
        Group {
            ToggleRow("Larger keys", "Taller rows that are easier to hit", prefs.largeKeys) { v -> set { it.copy(largeKeys = v) } }; Line()
            ToggleRow("Easy-reading font", "Lexend, designed to make reading smoother, for people with dyslexia too", prefs.dyslexiaFont) { v -> set { it.copy(dyslexiaFont = v) } }; Line()
            ToggleRow("Voice first", "Open with the microphone instead of keys", prefs.voiceFirst) { v -> set { it.copy(voiceFirst = v) } }; Line()
            ToggleRow("Number row", "Always show 1 to 0", prefs.numberRow) { v -> set { it.copy(numberRow = v) } }
        }
    }
}

@Composable
fun TypingScreen(graph: Graph, nav: Nav) {
    val p by graph.settings.prefs.collectAsState()
    val set = graph.settings::update
    Page("Typing", nav::back) {
        Group {
            ToggleRow("Autocorrect", "Never touches Roman Urdu sentences", p.autocorrect) { v -> set { it.copy(autocorrect = v) } }; Line()
            ToggleRow("Pop-up on key press", "Shows the letter above your finger", p.keyPopup) { v -> set { it.copy(keyPopup = v) } }; Line()
            ToggleRow("Learn from my slips", "Notices keys you often miss and offers a tiny fix. Nothing changes without your yes", p.learnTyping) { v -> set { it.copy(learnTyping = v) } }; Line()
            ToggleRow("Capital letters", "At the start of a sentence", p.autoCapital) { v -> set { it.copy(autoCapital = v) } }; Line()
            ToggleRow("Vibrate on key press", null, p.haptics) { v -> set { it.copy(haptics = v) } }; Line()
            ToggleRow("Key sound", null, p.sound) { v -> set { it.copy(sound = v) } }
        }
        Group {
            RowItem(Lucide.Scaling, "My keyboard", "Move keys, change sizes, learn from my slips", ink.hues[6]) { nav.open("board") }
        }
        Heading("Helpful warnings")
        Group {
            ToggleRow("Might sound rude", "Checked on your phone as you type", p.rudeWarning) { v -> set { it.copy(rudeWarning = v) } }; Line()
            ToggleRow("Scam alerts", "Checked on your phone when you copy", p.scamAlert) { v -> set { it.copy(scamAlert = v) } }; Line()
            ToggleRow("Clipboard help", "Offer reply, summary and translation", p.clipboardAi) { v -> set { it.copy(clipboardAi = v) } }; Line()
            ToggleRow("Smart replies", "A quiet notification for new chats", p.smartReplies) { v -> set { it.copy(smartReplies = v) } }
        }
    }
}

@Composable
fun StyleScreen(graph: Graph, nav: Nav) {
    val prefs by graph.settings.prefs.collectAsState()
    val history by graph.store.history.collectAsState()
    var samples by remember { mutableStateOf("") }
    val work = rememberWorking<String>(graph)
    Page("My writing style", nav::back) {
        Lead("Paste a few messages you wrote. Lafz keeps a short description of your style on this phone and uses it so rewrites sound like you.")
        if (prefs.styleNote.isNotBlank()) {
            Field(prefs.styleNote, { v -> graph.settings.update { it.copy(styleNote = v.take(500)) } }, "", label = "How you write (edit it if it is wrong)")
            Group { ToggleRow("Use my style", null, prefs.learnStyle) { v -> graph.settings.update { it.copy(learnStyle = v) } } }
            SoftButton("Forget my style", Modifier.fillMaxWidth(), Lucide.Trash2, ink.danger) { graph.settings.update { it.copy(styleNote = "") } }
        }
        Field(samples, { samples = it }, "Paste three or more of your messages, one per line", minHeight = 140.dp)
        MainButton(if (work.busy) "Reading your style…" else "Learn my style", Modifier.fillMaxWidth(), Lucide.Feather, samples.length > 40 && !work.busy) {
            val list = samples.lines().filter { it.isNotBlank() }
            work.start(samples) { graph.ai.learnStyle(list).also { note -> graph.settings.update { it.copy(styleNote = note, learnStyle = true) } } }
        }
        val mine = history.map { it.before }.filter { it.length > 15 }.distinct().take(20)
        if (mine.size >= 3) SoftButton("Learn from my last ${mine.size} drafts", Modifier.fillMaxWidth()) {
            work.start("") { graph.ai.learnStyle(mine).also { note -> graph.settings.update { it.copy(styleNote = note, learnStyle = true) } } }
        }
        work.error?.let { Note(it, ink.danger) }
        if (work.value != null) Note("Done. Lafz will match this from now on.")
    }
}

private class AppRow(val label: String, val pkg: String)

@Composable
fun PrivacyScreen(graph: Graph, nav: Nav) {
    val context = LocalContext.current
    val p by graph.settings.prefs.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    val apps by produceState(emptyList<AppRow>()) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { AppRow(it.loadLabel(pm).toString(), it.activityInfo.packageName) }.distinctBy { it.pkg }.filter { it.pkg != context.packageName }.sortedBy { it.label.lowercase() }
        }
    }
    Page("Privacy", nav::back) {
        Group { ToggleRow("AI help", if (graph.client.shared) "When you tap an AI button, that text goes through the Lafz server to Google Gemini, or OpenRouter if Gemini is busy. The server does not keep it" else "When you tap an AI button, that text goes to Google Gemini, or OpenRouter if Gemini is busy", p.aiConsent) { v -> graph.settings.update { it.copy(aiConsent = v) } } }
        Heading("Always on your phone")
        Lead("Suggestions, the rude-message check, scam alerts, maths and the clipboard never leave this device. In password, card and banking fields the AI switches itself off.")
        Group { ToggleRow("Keep history", "The last 200 results, encrypted", p.saveHistory) { v -> graph.settings.update { it.copy(saveHistory = v) } } }
        MainButton("Delete everything", Modifier.fillMaxWidth(), Lucide.Trash2, danger = true) { confirm = true }
        if (gone) Note("Everything is gone: history, people, templates, learned words and style.")
        if (apps.isNotEmpty()) {
            Heading("Apps where AI is allowed")
            Group {
                apps.forEachIndexed { i, a ->
                    if (i > 0) Line()
                    ToggleRow(a.label, null, a.pkg !in p.blockedApps) { on -> graph.settings.update { it.copy(blockedApps = if (on) it.blockedApps - a.pkg else it.blockedApps + a.pkg) } }
                }
            }
        }
    }
    if (confirm) AlertDialog(
        { confirm = false }, containerColor = ink.surface,
        title = { Text("Delete everything?", style = MaterialTheme.typography.titleLarge) },
        text = { Text("This removes your history, people, templates, learned words, writing style and what Lafz learned about your typing. Your account and the places of your keys stay. It cannot be undone.", style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton({ graph.store.deleteEverything(); graph.boards.forgetLearned(); confirm = false; gone = true }) { Text("Delete everything", color = ink.danger, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Keep it", color = ink.text, style = MaterialTheme.typography.labelLarge) } },
    )
}

@Composable
fun HistoryScreen(graph: Graph, nav: Nav) {
    val items by graph.store.history.collectAsState()
    Page("History", nav::back) {
        if (items.isEmpty()) Blank(Lucide.History, "Messages you polish show up here. They stay on this phone.")
        items.forEach { h ->
            Group {
                Row(Modifier.padding(start = 18.dp, top = 12.dp, bottom = 16.dp, end = 4.dp)) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text("${h.action}, ${DateUtils.getRelativeTimeSpanString(h.time)}", color = ink.soft, style = MaterialTheme.typography.labelMedium)
                        if (h.before.isNotBlank()) SmartText(h.before, color = ink.soft, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                        SmartText(h.after, maxLines = 8)
                    }
                    IconBtn(Lucide.Trash2, "Delete", { graph.store.delete(h) }, ink.soft)
                }
            }
        }
    }
}

@Composable
fun EngineScreen(graph: Graph, nav: Nav) {
    val state by graph.client.state.collectAsState()
    val work = rememberWorking<String>(graph)
    Page("AI engine", nav::back) {
        Lead(if (graph.client.shared) "Requests go through the Lafz server, which passes them to Google Gemini, or to OpenRouter when Gemini is busy. The server does not keep your text." else "Requests rotate through ${graph.client.keyCount} Gemini keys. If one reaches its limit the next takes over, and if Gemini is down OpenRouter answers.")
        Group {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(4.dp)) {
                Text(if (state.calls == 0) "No requests yet" else state.provider, style = MaterialTheme.typography.titleLarge)
                if (state.calls > 0) Lead("Last answer took ${"%.1f".format(state.millis / 1000f)} s. ${state.calls} request${if (state.calls == 1) "" else "s"} since the app started, ${state.backupCalls} by the backup.")
            }
        }
        MainButton(if (work.busy) "Testing…" else "Run a test", Modifier.fillMaxWidth(), enabled = !work.busy) { work.start("") { graph.ai.convert("Everything is working well", com.lafz.keyboard.data.Lang.Urdu) } }
        work.error?.let { Note(it, ink.danger) }
        work.value?.let { com.lafz.keyboard.ui.Answer(it, "It works") }
    }
}
