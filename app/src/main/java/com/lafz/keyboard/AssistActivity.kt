package com.lafz.keyboard

import com.lafz.keyboard.service.BubbleService
import com.lafz.keyboard.engine.SensitiveGuard
import android.os.Build
import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.service.PendingReply
import com.lafz.keyboard.service.ReplyListener
import com.lafz.keyboard.service.Speaker
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.Heading
import com.lafz.keyboard.ui.IconBtn
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.copy
import com.lafz.keyboard.ui.rememberWorking
import com.lafz.keyboard.ui.screens.StudioContent
import com.lafz.keyboard.ui.screens.loadImage
import com.lafz.keyboard.ui.theme.LafzTheme
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.ink

/** What the sheet was opened with. */
private sealed interface Job {
    data class Text(val text: String, val canReplace: Boolean) : Job
    data class Picture(val uri: Uri) : Job
    data class Reply(val pending: PendingReply) : Job
    data object Clipboard : Job
}

/** The assistant as a sheet over any app: selected text, shared text or pictures, the bubble, and chat replies. */
class AssistActivity : ComponentActivity() {
    private var job by mutableStateOf<Job>(Job.Clipboard)
    private var focused by mutableStateOf(false)
    private val speaker by lazy { Speaker(this) }
    private val voice by lazy { Voice(this) }
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        job = read(intent)
        setContent {
            val prefs by graph.settings.prefs.collectAsState()
            LafzTheme(easyFont = prefs.dyslexiaFont) {
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { shown = true }
                Box(Modifier.fillMaxSize()) {
                    AnimatedVisibility(shown, enter = fadeIn(tween(200))) {
                        Box(Modifier.fillMaxSize().background(Color(0x8A04101F)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { finish() })
                    }
                    AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }) {
                        Column(Modifier.statusBarsPadding().padding(top = 40.dp).fillMaxWidth().heightIn(max = 720.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(ink.bg).imePadding().navigationBarsPadding()) {
                            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Heading(if (job is Job.Reply) "Reply to ${(job as Job.Reply).pending.sender}" else "Lafz", Modifier.weight(1f))
                                IconBtn(Lucide.X, "Close", ::finish)
                            }
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp), Arrangement.spacedBy(14.dp)) {
                                key(job) { Body(job) }
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Body(job: Job) {
        when (job) {
            is Job.Text -> Studio(job.text, if (job.canReplace) ::giveBack else null)
            is Job.Clipboard -> {
                // Android only lets a focused window read the clipboard.
                val copied = remember(focused) { if (focused) readClipboard() else "" }
                val scam = remember(copied) { ScamGuard.check(copied) }
                if (scam.level != ScamGuard.Level.Safe) Note("What you copied looks risky: ${scam.reasons.first().lowercase()}.", ink.danger)
                key(copied) { Studio(copied, null) }
            }
            is Job.Picture -> {
                val work = rememberWorking<String>(graph)
                LaunchedEffect(job.uri) {
                    val image = loadImage(this@AssistActivity, job.uri)
                    if (image == null) work.error = "That picture could not be opened." else work.start("") { graph.ai.readImage(image.second) }
                }
                if (work.busy) Lead("Reading the picture…")
                work.error?.let { Note(it, ink.danger) }
                work.value?.let { if (it.isBlank()) Note("No readable text in this picture.") else Studio(it, null) }
            }
            is Job.Reply -> {
                val work = rememberWorking<List<String>>(graph)
                val person = remember { graph.contactFor(job.pending.pkg) }
                LaunchedEffect(Unit) { work.start(job.pending.text) { graph.ai.replies(job.pending.text, WritingContext(AppMode.Chat, person)) } }
                SmartText(job.pending.text, color = ink.soft)
                if (work.busy) Lead("Thinking of replies…")
                work.error?.let { Note(it, ink.danger) }
                work.value?.forEach { reply ->
                    Answer(reply, null, speaker::say, use = {
                        if (job.pending.send(this, reply)) {
                            graph.store.record("Reply", "", reply, "Notification")
                            ReplyListener.clear(this)
                        } else copy(this, reply)
                        finish()
                    })
                }
                if (work.value != null) Text("“Use this” sends the reply straight away.", color = ink.soft)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Studio(text: String, use: ((String) -> Unit)?) = StudioContent(graph, text, speaker::say, voice, { askMic.launch(Manifest.permission.RECORD_AUDIO) }, use ?: { copy(this, it); finish() })

    private fun readClipboard(): String {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 } ?: return ""
        val marked = Build.VERSION.SDK_INT >= 33 && clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
        return clip.getItemAt(0).text?.toString()?.takeUnless { marked || SensitiveGuard.isSecret(it) }.orEmpty()
    }

    override fun onResume() {
        super.onResume()
        BubbleService.cover(true)
    }

    override fun onPause() {
        BubbleService.cover(false)
        speaker.stop()
        super.onPause()
    }

    private fun giveBack(text: String) {
        setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, text))
        finish()
    }

    private fun read(intent: Intent): Job {
        val pending = ReplyListener.pending
        val picture = if (intent.type?.startsWith("image/") == true) @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) else null
        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
        return when {
            intent.action == ReplyListener.ACTION_REPLY && pending != null -> Job.Reply(pending)
            // Only content links: a file path could point back into this app's own storage.
            picture != null && picture.scheme == "content" -> Job.Picture(picture)
            selected != null -> Job.Text(selected, !intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false))
            shared != null -> Job.Text(shared, false)
            else -> Job.Clipboard
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        job = read(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) focused = true
    }

    override fun onDestroy() {
        voice.release()
        speaker.close()
        super.onDestroy()
    }
}
