package app.schwa.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.speech.AudioInput
import app.schwa.voice.speech.Microphone
import app.schwa.voice.speech.SAMPLE_RATE
import app.schwa.voice.speech.SpeechDetector
import app.schwa.voice.speech.SpeechSplitter
import app.schwa.voice.text.TextRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs a 16 kHz mono WAV from the app's files folder through a model, to measure speed:
 * adb shell am broadcast -n app.schwa.voice/.DebugReceiver --es model parakeet-v3 --es file en.wav --es lang en
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = context.graph
        // --ez fake true: the next dictations "hear" the file instead of the microphone, in real time.
        if (intent.hasExtra("fake")) {
            val file = File(context.filesDir, intent.getStringExtra("file") ?: "en.wav")
            graph.dictation.audioInput = if (intent.getBooleanExtra("fake", false)) ({ FileInput(file) }) else ::Microphone
            return
        }
        val model = ModelCatalog.byId(intent.getStringExtra("model")) ?: return
        val language = intent.getStringExtra("lang") ?: "en"
        val name = intent.getStringExtra("file") ?: "en.wav"
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val samples = readWav(File(context.filesDir, name))
                val gain = intent.getFloatExtra("gain", 1f)
                for (i in samples.indices) samples[i] *= gain
                val detector = SpeechDetector(context.assets)
                val splitter = SpeechSplitter(detector::isSpeech)
                val parts = samples.toList().chunked(Microphone.CHUNK).filter { it.size == Microphone.CHUNK }
                    .mapNotNull { splitter.add(it.toFloatArray()) } + listOfNotNull(splitter.finish())
                detector.release()
                Log.i("SchwaBench", "gain=$gain parts=${parts.map { it.size * 1000L / SAMPLE_RATE }}ms")
                graph.engine.unload()
                val t0 = System.currentTimeMillis()
                graph.engine.prepare(model, language)
                val t1 = System.currentTimeMillis()
                var text = ""
                val runs = List(3) {
                    val start = System.currentTimeMillis()
                    text = parts.map { graph.engine.transcribe(model, language, it) }.joinToString(" ")
                    System.currentTimeMillis() - start
                }
                val tidy = TextRules.apply(text, graph.settings.value.textOptions.copy(language = language))
                Log.i("SchwaBench", "${model.id} audio=${samples.size * 1000L / SAMPLE_RATE}ms load=${t1 - t0}ms runs=$runs raw=[$text] tidy=[$tidy]")
            } catch (e: Exception) {
                Log.e("SchwaBench", "failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}

private fun readWav(file: File): FloatArray {
    val bytes = file.readBytes()
    val pcm = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    return FloatArray(pcm.remaining()) { pcm[it] / 32768f }
}

private class FileInput(private val file: File) : AudioInput {
    private var samples = FloatArray(0)
    private var position = 0
    override fun open() { samples = readWav(file) }
    override fun read(): FloatArray {
        Thread.sleep(Microphone.CHUNK * 1000L / SAMPLE_RATE)
        return FloatArray(Microphone.CHUNK) { samples.getOrElse(position++) { 0f } }
    }
    override fun close() = Unit
}
