package com.lafz.keyboard

import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.engine.SensitiveGuard
import com.lafz.keyboard.service.BubbleService
import com.lafz.keyboard.service.PendingReply
import com.lafz.keyboard.service.ReplyListener
import com.lafz.keyboard.service.Speaker
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.AnswerAdapter
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.copy
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.screens.Studio
import com.lafz.keyboard.ui.screens.loadImage
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showSmart

/**
 * The assistant as a sheet over any app. Other apps open it with an Intent: selected text, shared text or a shared picture.
 * The bubble opens it for the clipboard, and a notification opens it to answer a chat.
 */
class AssistActivity : AppCompatActivity() {
    private val speaker by lazy { Speaker(this) }
    private val voice by lazy { Voice(this) }
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private lateinit var studio: Studio
    private lateinit var boxStudio: View
    private lateinit var boxNote: View
    private lateinit var tvBusy: TextView

    /** The selected text can be replaced in the app it came from. */
    private var canReplace = false
    private var readsClipboard = false

    private val reading by lazy { Working<String>(graph) { showReading() } }
    private val replying by lazy { Working<List<String>>(graph) { showReplies() } }
    private var pending: PendingReply? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        if (graph.settings.now.dyslexiaFont) setTheme(R.style.Theme_Lafz_Sheet_Easy)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_assist)

        val root: View = findViewById(R.id.root)
        val vDim: View = findViewById(R.id.vDim)
        val sheet: View = findViewById(R.id.sheet)
        val btnClose: ImageButton = findViewById(R.id.btnClose)
        boxStudio = findViewById(R.id.studio)
        boxNote = findViewById(R.id.boxNote)
        tvBusy = findViewById(R.id.tvBusy)
        root.padForBars(top = true, bottom = false)
        sheet.padForBars(top = false, bottom = true)
        vDim.setOnClickListener { finish() }
        btnClose.setOnClickListener { finish() }
        vDim.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_in))
        sheet.startAnimation(AnimationUtils.loadAnimation(this, R.anim.sheet_in))

        studio = Studio(boxStudio, graph, speaker::say, voice, { askMic.launch(Manifest.permission.RECORD_AUDIO) }, ::use)
        open(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
        if (readsClipboard && hasWindowFocus()) showClipboard()
    }

    /** Android only lets a window with the focus read the clipboard. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && readsClipboard) showClipboard()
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

    override fun onDestroy() {
        reading.cancel()
        replying.cancel()
        studio.close()
        speaker.close()
        super.onDestroy()
    }

    /** Finds out what the sheet was opened with. */
    private fun open(intent: Intent) {
        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
        @Suppress("DEPRECATION")
        val picture = if (intent.type?.startsWith("image/") == true) intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) else null
        pending = if (intent.action == ReplyListener.ACTION_REPLY) ReplyListener.pending else null
        canReplace = false
        readsClipboard = false

        val tvSheetTitle: TextView = findViewById(R.id.tvSheetTitle)
        val tvMessage: TextView = findViewById(R.id.tvMessage)
        val tvHint: TextView = findViewById(R.id.tvHint)
        val rvReplies: RecyclerView = findViewById(R.id.rvReplies)
        val reply = pending
        tvSheetTitle.text = if (reply == null) "Lafz" else "Reply to ${reply.sender}"
        tvMessage.showIf(reply != null)
        tvHint.showIf(false)
        rvReplies.showIf(false)
        tvBusy.showIf(false)
        boxNote.showNote(null)
        boxStudio.showIf(false)

        if (reply != null) {
            tvMessage.showSmart(reply.text)
            val chat = WritingContext(AppMode.Chat, graph.contactFor(reply.pkg))
            replying.start(reply.text) { onFail, onDone -> graph.ai.replies(reply.text, chat, onFail, onDone) }
        } else if (picture != null && picture.scheme == "content") {
            // Only content links: a file path could point back into this app's own storage.
            reading.start("") { onFail, onDone ->
                loadImage(this, picture) { _, image ->
                    if (image == null) onFail("That picture could not be opened.") else graph.ai.readImage(image, onFail, onDone)
                }
            }
        } else if (selected != null) {
            canReplace = !intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
            showStudio(selected)
        } else if (shared != null) {
            showStudio(shared)
        } else {
            readsClipboard = true
            showStudio("")
        }
    }

    private fun showStudio(text: String) {
        boxStudio.showIf(true)
        studio.setText(text)
    }

    private fun showClipboard() {
        readsClipboard = false // Once is enough, or it would replace what the user types.
        val copied = readClipboard()
        val scam = ScamGuard.check(copied)
        if (scam.level != ScamGuard.Level.Safe) boxNote.showNote("What you copied looks risky: ${scam.reasons.first().lowercase()}.", good = false)
        studio.setText(copied)
    }

    private fun readClipboard(): String {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        // Password managers mark what they copy. That is never read.
        if (Build.VERSION.SDK_INT >= 33 && clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true) return ""
        val text = clip.getItemAt(0).text?.toString() ?: ""
        return if (SensitiveGuard.isSecret(text)) "" else text
    }

    private fun showReading() {
        tvBusy.showIf(reading.busy)
        tvBusy.text = "Reading the picture…"
        val text = reading.value
        if (text != null && text.isBlank()) boxNote.showNote("No readable text in this picture.")
        else boxNote.showNote(reading.error, good = false)
        if (!text.isNullOrBlank()) showStudio(text)
    }

    private fun showReplies() {
        val tvHint: TextView = findViewById(R.id.tvHint)
        val rvReplies: RecyclerView = findViewById(R.id.rvReplies)
        tvBusy.showIf(replying.busy)
        tvBusy.text = "Thinking of replies…"
        boxNote.showNote(replying.error, good = false)
        val replies = replying.value ?: emptyList()
        tvHint.showIf(replies.isNotEmpty())
        rvReplies.showIf(replies.isNotEmpty())
        rvReplies.adapter = AnswerAdapter(replies.map { Answer(it) }, speaker::say, onUse = ::send)
    }

    /** Sends the reply through the notification of the chat app. If that is gone, the reply is copied. */
    private fun send(reply: String) {
        if (pending?.send(this, reply) == true) {
            graph.store.record("Reply", "", reply, "Notification")
            ReplyListener.clear(this)
        } else copy(this, reply)
        finish()
    }

    /** "Use this" in the studio: gives the text back to the app it was selected in, or copies it. */
    private fun use(text: String) {
        if (canReplace) setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, text))
        else copy(this, text)
        finish()
    }
}
