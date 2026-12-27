package app.schwa.voice.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.StringRes
import app.schwa.voice.R

class MicrophoneException(@param:StringRes val reason: Int) : Exception()

/** Something that delivers 16 kHz mono audio in chunks of [Microphone.CHUNK] samples. */
interface AudioInput {
    fun open()
    /** The next chunk, or null when no more is coming. */
    fun read(): FloatArray?
    fun close()
}

/** Reads the phone's microphone. Use it from one background thread. */
class Microphone : AudioInput {

    private val pcm = ShortArray(CHUNK)
    private var record: AudioRecord? = null

    @SuppressLint("MissingPermission") // Callers check the permission; a refusal is handled below.
    override fun open() {
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, SAMPLE_RATE * 2),
            )
        } catch (e: SecurityException) {
            throw MicrophoneException(R.string.error_mic_permission)
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw MicrophoneException(R.string.error_mic_unavailable)
        }
        recorder.startRecording()
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            throw MicrophoneException(R.string.error_mic_busy)
        }
        record = recorder
    }

    override fun read(): FloatArray? {
        val recorder = record ?: return null
        var filled = 0
        while (filled < CHUNK) {
            val read = recorder.read(pcm, filled, CHUNK - filled)
            if (read <= 0) return null
            filled += read
        }
        return FloatArray(CHUNK) { pcm[it] / 32768f }
    }

    override fun close() {
        record?.run {
            runCatching { stop() }
            release()
        }
        record = null
    }

    companion object {
        /** The pause detector works on exactly this many samples at a time. */
        const val CHUNK = 512
    }
}
