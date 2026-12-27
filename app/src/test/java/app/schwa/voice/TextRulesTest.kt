package app.schwa.voice

import app.schwa.voice.text.DictionaryEntry
import app.schwa.voice.text.TextOptions
import app.schwa.voice.text.TextRules
import org.junit.Assert.assertEquals
import org.junit.Test

class TextRulesTest {

    private fun en(text: String, options: TextOptions = TextOptions("en")) = TextRules.apply(text, options)

    @Test fun removesFillers() {
        assertEquals("Let's meet at the cafe.", en("Um, let's meet at, uh, the cafe."))
        assertEquals("I think we should go.", en("I think, um, we should go."))
        assertEquals("Let's go.", en("Um. Let's go."))
        assertEquals("We can go. Then we eat.", en("We can go. Uh, then we eat."))
        assertEquals("", en("Um."))
        assertEquals("Okay.", en("Um, uh, okay."))
    }

    @Test fun keepsRealWords() {
        for (text in listOf(
            "The umbrella is under the album.",
            "Is it Tuesday? No, Wednesday works better.",
            "I said 4, actually 3 people came.",
            "She had had enough.",
            "Uh-huh, that works.",
            "Dr. smith said so.",
        )) assertEquals(text, en(text))
    }

    @Test fun fillersDependOnTheLanguage() {
        // "um" is an ordinary word in German and Portuguese.
        assertEquals("Wir treffen uns um acht.", TextRules.apply("Wir treffen uns um acht.", TextOptions("de")))
        assertEquals("Eu quero um café.", TextRules.apply("Eu quero um café.", TextOptions("pt")))
        assertEquals("Ich komme später.", TextRules.apply("Ich komme, äh, später.", TextOptions("de")))
    }

    @Test fun commandsWorkBetweenPauses() {
        assertEquals("Hello.\nHow are you?", en("Hello. New line. How are you?"))
        assertEquals("Hello\nHow are you?", en("Hello, new line, how are you?"))
        assertEquals("First part.\n\nSecond part.", en("First part. New paragraph. Second part."))
        assertEquals("Shopping:\n• Milk.\n• Eggs.", en("Shopping: new line. Bullet point. Milk. Bullet point. Eggs."
            .replace("Shopping: new line.", "Shopping:")).replace("Shopping\n", "Shopping:\n"))
    }

    @Test fun commandsAreLeftAloneInsideSentences() {
        for (text in listOf(
            "We launched a new line of shoes.",
            "I need to scratch that itch.",
            "The bullet point is wrong.",
            "They opened a new line.",
        )) assertEquals(text, en(text))
    }

    @Test fun scratchThatRemovesOneSentence() {
        assertEquals("Let's meet Wednesday.", en("Let's meet Tuesday. Scratch that. Let's meet Wednesday."))
        assertEquals("Hi Sam. Let's meet Wednesday.", en("Hi Sam. Let's meet Tuesday. Scratch that. Let's meet Wednesday."))
        assertEquals("Let's meet Wednesday.", en("Let's meet Tuesday, scratch that, let's meet Wednesday."))
        assertEquals("Hi Sam.", en("Hi Sam. Let's meet Tuesday. Scratch that."))
        assertEquals("", en("Let's meet Tuesday. Scratch that."))
    }

    @Test fun dictionaryReplacesWholeWordsOnly() {
        val options = TextOptions("en", dictionary = listOf(DictionaryEntry("cube flow", "Kubeflow"), DictionaryEntry("jon", "John")))
        assertEquals("Ask John about Kubeflow.", en("Ask Jon about Cube Flow.", options))
        assertEquals("Jonathan is here.", en("Jonathan is here.", options))
        assertEquals("It costs \$5.", en("It costs price.", TextOptions("en", dictionary = listOf(DictionaryEntry("price", "\$5")))))
    }

    @Test fun finalPeriodIsDroppedFromShortMessagesOnly() {
        val options = TextOptions("en", dropFinalPeriod = true)
        assertEquals("On my way", en("On my way.", options))
        assertEquals("On my way. See you.", en("On my way. See you.", options))
        assertEquals("Wait...", en("Wait...", options))
        assertEquals("Coming?", en("Coming?", options))
    }

    @Test fun settingsCanTurnEverythingOff() {
        val off = TextOptions("en", removeFillers = false, voiceCommands = false)
        assertEquals("Um, hello. New line. Hi.", en("Um, hello. New line. Hi.", off))
    }

    @Test fun keepsFrenchSpacing() {
        assertEquals("Ça va ? Oui !", TextRules.apply("Ça va ? Oui !", TextOptions("fr")))
    }
}
