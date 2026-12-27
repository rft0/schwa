package app.schwa.voice.dictation

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import app.schwa.voice.R
import app.schwa.voice.data.History
import app.schwa.voice.data.SettingsStore
import app.schwa.voice.data.Transcript
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.models.ModelStore
import app.schwa.voice.models.SpeechModel
import app.schwa.voice.speech.AudioInput
import app.schwa.voice.speech.Microphone
import app.schwa.voice.speech.MicrophoneException
import app.schwa.voice.speech.SAMPLE_RATE
import app.schwa.voice.speech.SpeechDetector
import app.schwa.voice.speech.SpeechEngine
import app.schwa.voice.speech.SpeechSplitter
import app.schwa.voice.text.TextRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.log10
import kotlin.math.sqrt

sealed interface DictationState {
    data object Idle : DictationState
    /** [text] is what has been transcribed so far; it grows at each pause. */
    data class Listening(val text: String = "") : DictationState
    data class Finishing(val text: String = "") : DictationState
}

sealed interface DictationResult {
    data class Done(val transcript: Transcript) : DictationResult
    data object NothingHeard : DictationResult
    data class Failed(@param:StringRes val message: Int) : DictationResult
}

/** One dictation from microphone to finished text. Shared by the app and the bubble. */
class Dictation(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsStore,
    private val models: ModelStore,
    private val engine: SpeechEngine,
    private val history: History,
) {
    private val _state = MutableStateFlow<DictationState>(DictationState.Idle)
    val state: StateFlow<DictationState> = _state.asStateFlow()

    /** Loudness from 0 to 1, for the sound waves. */
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    /** Replaced in debug builds to test with recorded audio. */
    var audioInput: () -> AudioInput = ::Microphone

    private var job: Job? = null
    @Volatile private var stopRequested = false

    val activeModel: SpeechModel?
        get() = ModelCatalog.byId(settings.value.modelId)?.takeIf(models::isInstalled)

    val isBusy get() = _state.value != DictationState.Idle

    fun start(onResult: (DictationResult) -> Unit) {
        if (isBusy) return
        val model = activeModel ?: return onResult(DictationResult.Failed(R.string.error_no_model))
        stopRequested = false
        _state.value = DictationState.Listening()
        job = scope.launch {
            val result = try {
                run(model)
            } catch (e: CancellationException) {
                throw e
            } catch (e: MicrophoneException) {
                DictationResult.Failed(e.reason)
            } catch (e: Exception) {
                Log.e(TAG, "Dictation failed", e)
                DictationResult.Failed(R.string.error_unknown)
            } finally {
                _level.value = 0f
                _state.value = DictationState.Idle
            }
            onResult(result)
        }
    }

    fun stop() {
        val current = _state.value
        if (current is DictationState.Listening) {
            stopRequested = true
            _state.value = DictationState.Finishing(current.text)
        }
    }

    /** Throws the recording away. */
    fun cancel() {
        job?.cancel()
    }

    private suspend fun run(model: SpeechModel): DictationResult = coroutineScope {
        val options = settings.value.textOptions
        // Loading happens while the user is already talking, so it rarely costs any waiting.
        launch { engine.prepare(model, options.language) }

        val parts = Channel<FloatArray>(Channel.UNLIMITED)
        var speechSamples = 0L
        var stoppedAt = 0L

        val recording = launch(Dispatchers.IO) {
            try {
                record { part ->
                    speechSamples += part.size
                    parts.trySend(part)
                }
                stoppedAt = System.currentTimeMillis()
            } finally {
                parts.close()
            }
        }

        val pieces = mutableListOf<String>()
        var workMs = 0L
        for (part in parts) {
            val began = System.currentTimeMillis()
            val piece = engine.transcribe(model, options.language, part)
            workMs += System.currentTimeMillis() - began
            if (piece.isNotEmpty()) pieces += piece
            showProgress(TextRules.apply(pieces.joinToString(" "), options))
        }
        recording.join()

        val original = pieces.joinToString(" ")
        val text = TextRules.apply(original, options)
        if (text.isEmpty()) return@coroutineScope DictationResult.NothingHeard

        val speechMs = speechSamples * 1000 / SAMPLE_RATE
        val now = System.currentTimeMillis()
        val transcript = Transcript(now, text, original, model.id, speechMs, now - stoppedAt)
        Log.i(TAG, "${model.id}: ${speechMs}ms speech, ${workMs}ms work, ${transcript.waitMs}ms wait")
        rememberSpeed(model, speechMs, workMs)
        if (settings.value.keepHistory) history.add(transcript)
        DictationResult.Done(transcript)
    }

    private suspend fun record(onPart: (FloatArray) -> Unit) {
        val microphone = audioInput()
        val detector = SpeechDetector(context.assets)
        val splitter = SpeechSplitter(detector::isSpeech)
        var chunks = 0
        var peak = 0f
        try {
            microphone.open()
            while (!stopRequested) {
                coroutineContext.ensureActive()
                val chunk = microphone.read() ?: break
                _level.value = loudness(chunk)
                chunks++
                peak = maxOf(peak, _level.value)
                splitter.add(chunk)?.let(onPart)
            }
            splitter.finish()?.let(onPart)
        } finally {
            microphone.close()
            detector.release()
            _level.value = 0f
            Log.i(TAG, "Recorded ${chunks * Microphone.CHUNK * 1000L / SAMPLE_RATE}ms, peak level $peak")
        }
    }

    private fun showProgress(text: String) {
        when (_state.value) {
            is DictationState.Listening -> _state.value = DictationState.Listening(text)
            is DictationState.Finishing -> _state.value = DictationState.Finishing(text)
            DictationState.Idle -> Unit
        }
    }

    /** Very short clips say little about speed, so they are not counted. */
    private fun rememberSpeed(model: SpeechModel, speechMs: Long, workMs: Long) {
        if (speechMs < 2000) return
        val measured = workMs * 1000f / speechMs
        settings.update { s ->
            val previous = s.modelSpeed[model.id]
            val next = if (previous == null) measured else previous * 0.7f + measured * 0.3f
            s.copy(modelSpeed = s.modelSpeed + (model.id to next))
        }
    }

    /** Maps the usual range of speech, about -50 dB to -14 dB, to 0..1. */
    private fun loudness(chunk: FloatArray): Float {
        var sum = 0f
        for (sample in chunk) sum += sample * sample
        val db = 20 * log10(sqrt(sum / chunk.size) + 1e-6f)
        return ((db + 50f) / 36f).coerceIn(0f, 1f)
    }

    private companion object {
        const val TAG = "SchwaDictation"
    }
}
