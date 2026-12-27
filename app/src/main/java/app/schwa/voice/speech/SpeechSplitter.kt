package app.schwa.voice.speech

/**
 * Decides where to cut a recording, so earlier sentences can be transcribed while the user is
 * still talking. It cuts the original audio in the middle of a pause, which keeps quiet word
 * endings that a pause detector alone would clip. Parts without speech are dropped, because
 * speech models tend to invent words for silence.
 */
class SpeechSplitter(
    private val isSpeech: (FloatArray) -> Boolean,
    private val pauseSamples: Int = (PAUSE_SECONDS * SAMPLE_RATE).toInt(),
    private val maxSamples: Int = MAX_SECONDS * SAMPLE_RATE,
    private val leadSamples: Int = SAMPLE_RATE / 2,
) {
    private var buffer = FloatArray(SAMPLE_RATE * 30)
    private var size = 0

    /** Where the current part starts, or -1 while waiting for speech. */
    private var speechStart = -1

    val isHearingSpeech get() = speechStart >= 0

    /** Adds audio and returns a finished part when there is one. */
    fun add(chunk: FloatArray): FloatArray? {
        append(chunk)
        val speaking = isSpeech(chunk)

        if (speaking) {
            if (speechStart < 0) speechStart = (size - chunk.size - leadSamples).coerceAtLeast(0)
            return if (size - speechStart >= maxSamples) cut(size) else null
        }
        if (speechStart >= 0) {
            // The detector reports silence only after a full pause, so its middle is behind us.
            return cut((size - pauseSamples / 2).coerceAtLeast(speechStart + 1))
        }
        // Nothing said yet: keep only enough audio to catch the start of the first word.
        if (size > leadSamples * 4) drop(size - leadSamples * 2)
        return null
    }

    /** Call when recording stops. Returns whatever has not been handed out yet. */
    fun finish(): FloatArray? = if (speechStart >= 0) cut(size) else null

    private fun cut(end: Int): FloatArray {
        val part = buffer.copyOfRange(speechStart, end)
        speechStart = -1
        drop(end)
        return part
    }

    private fun append(chunk: FloatArray) {
        if (size + chunk.size > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + chunk.size))
        chunk.copyInto(buffer, size)
        size += chunk.size
    }

    private fun drop(count: Int) {
        buffer.copyInto(buffer, 0, count, size)
        size -= count
    }

    companion object {
        /** Long enough that stopping to think rarely splits a sentence in two. */
        const val PAUSE_SECONDS = 0.9f
        const val MAX_SECONDS = 24
    }
}
