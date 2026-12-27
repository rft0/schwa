package app.schwa.voice.speech

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/** Tells speech from silence, one [Microphone.CHUNK] at a time. */
class SpeechDetector(assets: AssetManager) {

    private val vad = Vad(
        assets,
        VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = "silero_vad.onnx",
                threshold = 0.45f,
                minSilenceDuration = SpeechSplitter.PAUSE_SECONDS,
                minSpeechDuration = 0.15f,
                windowSize = Microphone.CHUNK,
                maxSpeechDuration = 60f,
            ),
            sampleRate = SAMPLE_RATE,
            numThreads = 1,
        ),
    )

    fun isSpeech(chunk: FloatArray): Boolean {
        vad.acceptWaveform(chunk)
        while (!vad.empty()) vad.pop()
        return vad.isSpeechDetected()
    }

    fun release() = vad.release()
}
