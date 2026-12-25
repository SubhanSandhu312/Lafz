package com.lafz.keyboard.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.lafz.keyboard.ui.isArabicScript
import java.util.Locale

/** Speech recognition with a live transcript and a loudness value for the animated bars. */
class Voice(private val context: Context) {
    var listening = false
        private set
    var heard = ""
        private set
    var level = 0f
        private set
    var error: String? = null
        private set

    /** Runs whenever one of the four values above changes. */
    var onChange: () -> Unit = {}

    private var recognizer: SpeechRecognizer? = null
    private var onDone: (String) -> Unit = {}

    val allowed get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private var language = ""
    private var retries = 0
    private val main = Handler(Looper.getMainLooper())
    private val again = Runnable { begin(language, onDone) }

    fun start(language: String, done: (String) -> Unit) {
        retries = 2
        begin(language, done)
    }

    private fun begin(language: String, done: (String) -> Unit) {
        release()
        this.language = language
        heard = ""; error = null; onDone = done
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            error = "This phone has no speech service. Install or enable the Google app."
            onChange()
            return
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(listener)
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            })
        }
        listening = true
        onChange()
    }

    fun stop() {
        if (recognizer == null) release() else recognizer?.stopListening()
    }

    fun release() {
        main.removeCallbacks(again)
        recognizer?.destroy()
        recognizer = null
        listening = false
        level = 0f
        onChange()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rms: Float) { level = ((rms + 2f) / 12f).coerceIn(0f, 1f); onChange() }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() { level = 0f; onChange() }
        override fun onEvent(type: Int, params: Bundle?) = Unit
        override fun onPartialResults(results: Bundle?) { heard = text(results) ?: heard; onChange() }
        override fun onResults(results: Bundle?) {
            val said = text(results) ?: heard
            release()
            heard = said
            if (said.isBlank()) error = "I did not catch that. Tap the mic to try again." else onDone(said)
            onChange()
        }

        override fun onError(code: Int) {
            val said = heard
            release()
            if (said.isNotBlank()) return onDone(said)
            // The phone gives up after a few quiet seconds. People need longer to start, so keep listening.
            // The old session needs a moment to close, otherwise the new one is refused.
            if (code in QUIET && retries-- > 0) {
                listening = true
                onChange()
                main.postDelayed(again, 350)
                return
            }
            error = when (code) {
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice typing needs internet. Check your connection."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow the microphone for Lafz, then try again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The microphone is busy. Try again in a moment."
                12, 13 -> "Your phone cannot listen in this language yet. Try the other one."
                else -> "I did not catch that. Tap the mic to try again."
            }
            onChange()
        }
    }

    private fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private companion object {
        /** Silence, nothing recognised, or the speech service still closing (11, named only from Android 12). */
        val QUIET = setOf(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH, 11)
    }
}

/** Read aloud. Picks an Urdu voice for Urdu script. The engine starts with the first request. */
class Speaker(private val context: Context) {
    private var ready = false
    private var waiting: String? = null
    private var current: String? = null
    private var tts: TextToSpeech? = null

    /** Reads the text. Asking for the same text again while it is being read stops it. */
    fun say(text: String) {
        val engine = tts
        if (engine == null) {
            waiting = text
            tts = TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                waiting?.takeIf { ready }?.let(::say)
                waiting = null
            }
            return
        }
        if (!ready) { waiting = text; return }
        if (engine.isSpeaking && current == text) return stop()
        val urdu = Locale.forLanguageTag("ur-PK")
        engine.language = if (isArabicScript(text) && engine.isLanguageAvailable(urdu) >= TextToSpeech.LANG_AVAILABLE) urdu else Locale.ENGLISH
        current = text
        engine.speak(text.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "lafz")
    }

    fun stop() {
        waiting = null
        current = null
        tts?.stop()
    }

    fun close() {
        waiting = null
        tts?.shutdown()
        tts = null
        ready = false
    }
}
