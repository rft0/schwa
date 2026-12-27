package app.schwa.voice.text

data class DictionaryEntry(val heard: String, val written: String)

/** Saying [phrase] on its own types [text] instead. */
data class Snippet(val phrase: String, val text: String) {
    /** The words of the phrase, without any punctuation around them. */
    val words get() = phrase.trim { !it.isLetterOrDigit() }

    val isUsable get() = words.isNotEmpty() && text.isNotBlank()
}

data class TextOptions(
    val language: String,
    val removeFillers: Boolean = true,
    val voiceCommands: Boolean = true,
    val dropFinalPeriod: Boolean = false,
    val dictionary: List<DictionaryEntry> = emptyList(),
    val snippets: List<Snippet> = emptyList(),
)

/**
 * Tidies a transcript without ever guessing what the speaker meant. Every change is either
 * harmless (removing "um") or something the speaker asked for by name ("new line").
 */
object TextRules {

    // Only sounds that are never real words in that language. "um" is a word in German and
    // Portuguese, for example, so languages that are not listed here are left alone.
    private val fillers = mapOf(
        "en" to "u+h*m+|u+h+|e+r+m+",
        "de" to "ä+h+m*|ö+h+m*",
        "fr" to "e+u+h+",
    )

    // A command counts only when said on its own, with a pause (so punctuation) on both sides.
    // That keeps "a new line of shoes" and "scratch that itch" as ordinary text.
    private const val BEFORE = """(^|[.,!?;:\n])[ \t]*"""
    private const val AFTER = """[ \t]*(?:[.,!?;:]+|$)[ \t]*"""

    private val newParagraph = command("new paragraph")
    private val newLine = command("new line|newline")
    private val bullet = command("bullet point|new bullet")
    private val scratch = command("scratch that")

    fun apply(raw: String, options: TextOptions): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""
        if (options.removeFillers) text = removeFillers(text, options.language)
        if (options.voiceCommands && options.language == "en") text = applyCommands(text)
        text = applyDictionary(text, options.dictionary)
        text = tidy(text)
        if (options.dropFinalPeriod) text = dropFinalPeriod(text)
        // Last, so nothing above touches the text that people saved.
        return applySnippets(text, options.snippets)
    }

    private fun command(words: String) =
        Regex("$BEFORE(?:$words)$AFTER", setOf(RegexOption.IGNORE_CASE))

    private fun removeFillers(text: String, language: String): String {
        val sounds = fillers[language] ?: return text
        val word = """(?<![\p{L}\p{N}'’-])(?:$sounds)(?![\p{L}\p{N}'’-])"""
        val ignoreCase = setOf(RegexOption.IGNORE_CASE)
        // A filler that is a whole sentence ("Um.") goes together with its full stop.
        val alone = Regex("""(^|[.!?]\s+)$word[.,!?…]+\s*""", ignoreCase)
        val inside = Regex(""",?\s*$word,?""", ignoreCase)

        var result = text
        // Repeats, because removing one filler can bring the next to the start.
        while (true) {
            val next = alone.replace(result) { it.groupValues[1] }
            if (next == result) break
            result = next
        }
        result = inside.replace(result, " ")
        return capitaliseLike(text, result.trim())
    }

    /** If the text began with a capital, it still should after its first word was removed. */
    private fun capitaliseLike(original: String, result: String): String {
        val startedWithCapital = original.firstOrNull { it.isLetter() }?.isUpperCase() == true
        val sentenceStarts = Regex("""([.!?]\s+)(\p{Ll})""")
        val capitalised = if (startedWithCapital) result.replaceFirstChar { it.titlecase() } else result
        return if (original == result) capitalised
        else sentenceStarts.replace(capitalised) { it.groupValues[1] + it.groupValues[2].uppercase() }
    }

    private fun applyCommands(text: String): String {
        var result = applyScratch(text)
        result = insert(result, newParagraph, "\n\n")
        result = insert(result, newLine, "\n")
        result = insert(result, bullet, "\n• ")
        return result.trim('\n', ' ')
    }

    private fun insert(text: String, command: Regex, replacement: String): String {
        var result = text
        while (true) {
            val match = command.find(result) ?: return result
            // A comma was only there because of the pause before the command.
            val before = match.groupValues[1].takeUnless { it == "," || it == ";" || it == ":" || it == "\n" }.orEmpty()
            val head = result.substring(0, match.range.first) + before
            val tail = result.substring(match.range.last + 1).replaceFirstChar { it.titlecase() }
            result = head.trimEnd(' ') + replacement + tail
        }
    }

    /** "Scratch that" removes the sentence just before it. */
    private fun applyScratch(text: String): String {
        var result = text
        while (true) {
            val match = scratch.find(result) ?: return result
            val before = result.substring(0, match.range.first).trimEnd()
            val after = result.substring(match.range.last + 1).trimStart()
            val previousEnd = before.trimEnd('.', '!', '?', ',', ' ').indexOfLast { it in ".!?\n" }
            val kept = if (previousEnd < 0) "" else before.substring(0, previousEnd + 1)
            result = listOf(kept, after.replaceFirstChar { it.titlecase() })
                .filter { it.isNotEmpty() }
                .joinToString(if (kept.endsWith("\n")) "" else " ")
        }
    }

    private fun applyDictionary(text: String, entries: List<DictionaryEntry>): String =
        entries.filter { it.heard.isNotBlank() }
            // Longer phrases first, so "new york" wins over "york".
            .sortedByDescending { it.heard.length }
            .fold(text) { current, entry ->
                val heard = entry.heard.trim().split(Regex("""\s+""")).joinToString("""\s+""") { Regex.escape(it) }
                Regex("""(?<![\p{L}\p{N}])$heard(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
                    .replace(current, Regex.escapeReplacement(entry.written))
            }

    /** Like a command, a phrase counts only with a pause on both sides, so "I moved my address" stays as it is. */
    private fun applySnippets(text: String, snippets: List<Snippet>): String {
        val usable = snippets.filter { it.isUsable }.sortedByDescending { it.words.length }
        if (usable.isEmpty()) return text
        val phrases = usable.joinToString("|") { snippet ->
            "(" + snippet.words.split(Regex("""[\s-]+""")).joinToString("""[\s-]+""") { Regex.escape(it) } + ")"
        }
        val marks = ".,!?;:…。，、！？"
        val pattern = Regex("""(?<=^|[$marks\n•])([ \t]*)(?:$phrases)(?=[ \t]*(?:[$marks\n]|$))([$marks]*)""", RegexOption.IGNORE_CASE)
        return pattern.replace(text) { match ->
            val groups = match.groupValues
            val saved = usable[(2..usable.size + 1).first { match.groups[it] != null } - 2].text
            // The full stop belonged to the phrase. Between other sentences it still has to be there.
            val isLast = match.range.last == text.lastIndex
            val mark = if (isLast || saved.last() in marks) "" else groups.last()
            groups[1] + saved + mark
        }
    }

    private fun tidy(text: String) = text
        .replace(Regex("""[ \t]{2,}"""), " ")
        // French puts a space before ! ? ; and : so only these two are safe to close up.
        .replace(Regex("""[ \t]+([.,])(?=\s|$)"""), "$1")
        .replace(Regex("""[ \t]*\n[ \t]*"""), "\n")
        .trim()

    /** Only for short messages; removing it from the end of several sentences looks odd. */
    private fun dropFinalPeriod(text: String): String {
        val body = text.dropLast(1)
        val single = text.endsWith('.') && !body.endsWith('.') && body.none { it in ".!?\n" }
        return if (single) body else text
    }
}
