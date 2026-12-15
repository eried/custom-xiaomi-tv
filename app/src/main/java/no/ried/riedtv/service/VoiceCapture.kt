package no.ried.riedtv.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Live text = confirmed words + the recognizer's still-guessing tail (Google sends them separately). */
fun liveText(confirmed: String, unstable: String): String = (confirmed + unstable).replace(Regex("\\s+"), " ").trim()

/**
 * The final answer sometimes loses the start of what was said ("15" after "Tesla V15" was shown live):
 * when it is just the end of the live text, keep the live text. Otherwise (normal case, corrections) the final wins.
 */
fun finalText(lastLive: String, final: String): String {
    val f = final.trim(); val l = lastLive.trim()
    return when {
        f.isEmpty() -> l
        l.length > f.length && l.lowercase().endsWith(f.lowercase()) -> l
        else -> f
    }
}

data class VoiceState(
    val listening: Boolean = false,
    /** Mic is actually open (after onReadyForSpeech); before that the UI shows "One moment…". */
    val ready: Boolean = false,
    val startedAt: Long = 0L,
    val text: String = "",
    val final: Boolean = false,
    val error: Boolean = false,
    /** The user stopped listening (mic pressed again): focus goes to the text box, not the results. */
    val stopped: Boolean = false,
    val session: Int = 0,
)

/**
 * One speech recognizer for the whole app, created once and reused. The remote-button service calls
 * [start] the moment the mic button is pressed — before the search screen exists — so the first word
 * is not lost while the UI opens. The search screen only observes [state].
 */
class VoiceCapture(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private val _state = MutableStateFlow(VoiceState())
    val state: StateFlow<VoiceState> = _state

    /** Create the recognizer ahead of time (binding to the speech service is the slow part). Main thread. */
    fun warmUp() {
        if (recognizer != null || !SpeechRecognizer.isRecognitionAvailable(context)) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply { setRecognitionListener(listener) }
    }

    /** Start listening now (English). Main thread. */
    fun start() {
        warmUp()
        val r = recognizer ?: run { _state.value = VoiceState(error = true, session = _state.value.session + 1); return }
        r.cancel()
        _state.value = VoiceState(listening = true, session = _state.value.session + 1, startedAt = android.os.SystemClock.elapsedRealtime())
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Give the user a moment after pressing before deciding there was no speech.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        })
    }

    /** True if listening was started within [ms] (e.g. by the remote button just before the screen opened). */
    fun startedRecently(ms: Long = 2500): Boolean = _state.value.listening && android.os.SystemClock.elapsedRealtime() - _state.value.startedAt < ms

    /** Stop listening now but keep what was said (the recognizer delivers its final result). */
    fun stop() {
        recognizer?.stopListening()
        _state.value = _state.value.copy(listening = false, stopped = true)
    }

    /** True while a search screen is showing (the remote's mic button then toggles listening). */
    @Volatile var searchOpen = false

    /** Remote mic button: stop if search is open and listening, otherwise start. Returns true if it stopped. */
    fun toggle(): Boolean = if (searchOpen && _state.value.listening) { stop(); true } else { start(); false }

    fun cancel() {
        recognizer?.cancel()
        _state.value = _state.value.copy(listening = false)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(p: Bundle?) { _state.value = _state.value.copy(listening = true, ready = true) }
        override fun onPartialResults(b: Bundle?) {
            val confirmed = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            val unstable = b?.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")?.firstOrNull().orEmpty()
            liveText(confirmed, unstable).takeIf { it.isNotEmpty() }?.let { _state.value = _state.value.copy(text = it) }
        }
        override fun onResults(b: Bundle?) {
            val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            _state.value = _state.value.copy(listening = false, final = true, text = finalText(_state.value.text, t))
        }
        override fun onError(error: Int) { _state.value = _state.value.copy(listening = false, error = _state.value.text.isBlank()) }
        override fun onEndOfSpeech() { _state.value = _state.value.copy(listening = false) }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(v: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEvent(t: Int, b: Bundle?) {}
    }
}
