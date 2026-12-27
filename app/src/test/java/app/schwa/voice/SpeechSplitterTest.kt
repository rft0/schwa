package app.schwa.voice

import app.schwa.voice.speech.SpeechSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechSplitterTest {

    private val chunk = 100

    /** Runs one chunk per entry; true means the detector hears speech. */
    private fun split(speech: List<Boolean>, max: Int = 100_000): Pair<List<FloatArray>, FloatArray?> {
        val iterator = speech.iterator()
        val splitter = SpeechSplitter({ iterator.next() }, pauseSamples = 400, maxSamples = max, leadSamples = 200)
        var position = 0
        val parts = speech.mapNotNull {
            splitter.add(FloatArray(chunk) { (position++).toFloat() })
        }
        return parts to splitter.finish()
    }

    @Test fun silenceProducesNothing() {
        val (parts, rest) = split(List(200) { false })
        assertTrue(parts.isEmpty())
        assertNull(rest)
    }

    @Test fun keepsAudioFromJustBeforeSpeech() {
        val (parts, rest) = split(List(5) { false } + List(5) { true })
        assertTrue(parts.isEmpty())
        assertEquals(300f, rest!!.first())
        assertEquals(999f, rest.last())
    }

    @Test fun cutsInTheMiddleOfAPause() {
        val (parts, rest) = split(List(10) { true } + List(3) { false } + List(4) { true })
        assertEquals(1, parts.size)
        assertEquals(0f, parts[0].first())
        assertEquals(1100 - 200, parts[0].size)
        assertEquals(1699f, rest!!.last())
    }

    @Test fun longSpeechIsCutWithoutLosingAudio() {
        val (parts, rest) = split(List(25) { true }, max = 1000)
        val joined = parts.flatMap { it.toList() } + rest!!.toList()
        assertEquals(List(2500) { it.toFloat() }, joined)
    }
}
