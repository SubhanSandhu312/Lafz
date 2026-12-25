package com.lafz.keyboard.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.view.inputmethod.ExtractedTextRequest
import com.lafz.keyboard.MainActivity
import com.lafz.keyboard.graph
import com.lafz.keyboard.service.Speaker
import com.lafz.keyboard.service.Voice
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/** The system keyboard. Android views stop here; everything visible is Compose. */
class LafzIme : InputMethodService(), LifecycleOwner, SavedStateRegistryOwner, Editor {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry

    private lateinit var controller: KeyboardController
    private lateinit var voice: Voice
    private var settle: Job? = null
    /** Haptics and clicks talk to the system, which must not hold up the next letter. */
    private val feedback = Executors.newSingleThreadExecutor()
    private val vibrator by lazy { getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val speaker by lazy { Speaker(this) }
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { readClip() }

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        controller = KeyboardController(graph, this, lifecycleScope)
        voice = Voice(this)
        clipboard.addPrimaryClipChangedListener(clipListener)
    }

    override fun onCreateInputView(): View {
        window.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@LafzIme)
            setViewTreeSavedStateRegistryOwner(this@LafzIme)
            setContent { KeyboardRoot(controller, graph, voice) }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        registry.currentState = Lifecycle.State.RESUMED
        // The same field often restarts after a replace; keep the undo banner in that case.
        if (!restarting) controller.start(info) else controller.refresh()
    }

    override fun onFinishInputView(finishing: Boolean) {
        controller.cancelWipe()
        graph.scope.launch { graph.boards.keepCounts() }
        voice.release()
        speaker.stop()
        registry.currentState = Lifecycle.State.CREATED
        super.onFinishInputView(finishing)
    }

    override fun onUpdateSelection(oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int, from: Int, to: Int) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, from, to)
        if (!isInputViewShown) return
        // Typing already refreshed the suggestions. This one is for a moved cursor, so fast typing may skip it.
        settle?.cancel()
        settle = lifecycleScope.launch { delay(60); controller.refresh() }
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(clipListener)
        voice.release()
        speaker.close()
        feedback.shutdown()
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    private fun readClip() {
        val clip = runCatching { clipboard.primaryClip }.getOrNull() ?: return
        val secret = Build.VERSION.SDK_INT >= 33 && clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
        if (!secret && clip.itemCount > 0) clip.getItemAt(0).text?.let { controller.copied(it.toString()) }
    }

    // region Editor

    private val ic: InputConnection? get() = currentInputConnection

    override fun before(count: Int) = ic?.getTextBeforeCursor(count, 0)?.toString().orEmpty()
    override fun after(count: Int) = ic?.getTextAfterCursor(count, 0)?.toString().orEmpty()
    override fun selected() = ic?.getSelectedText(0)?.toString().orEmpty()
    override fun commit(text: String) { ic?.commitText(text, 1) }
    override fun delete(count: Int) { ic?.deleteSurroundingText(count, 0) }
    override fun deleteKey() = sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    override fun moveCursor(by: Int) = repeat(kotlin.math.abs(by)) {
        sendDownUpKeyEvents(if (by < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    override fun cursor(): Int {
        val text = ic?.getExtractedText(ExtractedTextRequest(), 0) ?: return -1
        return if (text.selectionEnd < 0) -1 else text.startOffset + maxOf(text.selectionStart, text.selectionEnd)
    }
    override fun select(from: Int, to: Int) { ic?.setSelection(from.coerceAtLeast(0), to) }
    override fun wipe(end: Int, count: Int) {
        val c = ic ?: return
        c.beginBatchEdit()
        if (end >= 0) c.setSelection(end, end)
        if (count > 0) c.deleteSurroundingText(count, 0)
        c.endBatchEdit()
    }

    override fun enter() {
        val options = currentInputEditorInfo?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0 || action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic?.commitText("\n", 1)
        } else ic?.performEditorAction(action)
    }

    override fun replace(text: String, reach: Int) {
        val c = ic ?: return
        c.beginBatchEdit()
        if (c.getSelectedText(0).isNullOrEmpty()) {
            c.deleteSurroundingText(before(reach).length, after(reach).length)
        }
        c.commitText(text, 1)
        c.endBatchEdit()
    }

    override fun sendGif(name: String): Boolean {
        val info = currentInputEditorInfo ?: return false
        val connection = ic ?: return false
        if (EditorInfoCompat.getContentMimeTypes(info).none { ClipDescription.compareMimeTypes("image/gif", it) }) return false
        val file = File(cacheDir, "gifs/$name.gif")
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            assets.open("gifs/$name.gif").use { from -> file.outputStream().use(from::copyTo) }
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val content = InputContentInfoCompat(uri, ClipDescription(name, arrayOf("image/gif")), null)
        return InputConnectionCompat.commitContent(connection, info, content, InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
    }

    override fun tap(heavy: Boolean) {
        val prefs = graph.settings.now
        if (!prefs.haptics && !prefs.sound || feedback.isShutdown) return
        feedback.execute {
            if (prefs.haptics) vibrator.vibrate(
                if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(if (heavy) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK)
                else VibrationEffect.createOneShot(if (heavy) 18 else 8, VibrationEffect.DEFAULT_AMPLITUDE),
            )
            if (prefs.sound) audio.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.4f)
        }
    }

    override fun open(route: String) {
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        requestHideSelf(0)
    }

    override fun hide() = requestHideSelf(0)
    override fun speak(text: String) = speaker.say(text)
    override fun hush() = speaker.stop()
    // endregion
}
