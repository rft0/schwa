package app.schwa.voice.speech

import android.util.Log
import app.schwa.voice.models.EngineType
import app.schwa.voice.models.ModelStore
import app.schwa.voice.models.SpeechModel
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

const val SAMPLE_RATE = 16_000

/**
 * Runs the active speech model. All native calls happen on one thread, so a model is never
 * swapped or freed while it is working.
 */
class SpeechEngine(private val models: ModelStore, private val scope: CoroutineScope) {

    private data class Key(val modelId: String, val language: String)

    private val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "speech-engine") }
        .asCoroutineDispatcher()

    private var recognizer: OfflineRecognizer? = null
    private var loaded: Key? = null
    private var idleJob: Job? = null

    /** Loads the model if needed. Takes a few seconds the first time, so call it early. */
    suspend fun prepare(model: SpeechModel, language: String) = withContext(dispatcher) {
        load(model, language)
        unloadWhenIdle()
    }

    suspend fun transcribe(model: SpeechModel, language: String, samples: FloatArray): String =
        withContext(dispatcher) {
            idleJob?.cancel()
            val recognizer = load(model, language)
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(samples, SAMPLE_RATE)
                recognizer.decode(stream)
                recognizer.getResult(stream).text.trim()
            } finally {
                stream.release()
                unloadWhenIdle()
            }
        }

    suspend fun unload() = withContext(dispatcher) { release() }

    private fun load(model: SpeechModel, language: String): OfflineRecognizer {
        // Parakeet works out the language itself, so changing it needs no reload.
        val key = Key(model.id, if (model.engine == EngineType.WHISPER) language else "")
        recognizer?.let { if (loaded == key) return it }
        release()

        // The native library ends the whole process if a file is missing, so check first.
        val names = listOf(model.encoder, model.decoder, model.joiner, model.tokens).filter { it.isNotEmpty() }
        names.forEach { check(File(models.path(model, it)).exists()) { "Missing model file $it" } }

        val started = System.currentTimeMillis()
        val config = when (model.engine) {
            EngineType.PARAKEET -> OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = models.path(model, model.encoder),
                    decoder = models.path(model, model.decoder),
                    joiner = models.path(model, model.joiner),
                ),
                modelType = "nemo_transducer",
            )
            EngineType.WHISPER -> OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = models.path(model, model.encoder),
                    decoder = models.path(model, model.decoder),
                    language = language,
                    task = "transcribe",
                ),
                modelType = "whisper",
            )
        }.apply {
            tokens = models.path(model, model.tokens)
            numThreads = threads
        }
        return OfflineRecognizer(config = OfflineRecognizerConfig(modelConfig = config)).also {
            recognizer = it
            loaded = key
            Log.i(TAG, "Loaded ${model.id} in ${System.currentTimeMillis() - started} ms")
        }
    }

    private fun release() {
        recognizer?.release()
        recognizer = null
        loaded = null
    }

    /** A loaded model can use around 1 GB of memory, so give it back after a quiet spell. */
    private fun unloadWhenIdle() {
        idleJob?.cancel()
        idleJob = scope.launch(dispatcher) {
            delay(IDLE_UNLOAD_MS)
            release()
        }
    }

    private companion object {
        const val TAG = "SchwaSpeech"
        const val IDLE_UNLOAD_MS = 5 * 60_000L

        // Most phones have four fast cores. Using the slow ones as well makes it slower.
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    }
}
