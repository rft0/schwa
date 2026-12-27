package app.schwa.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TranslationsTest {

    private val folders = File("src/main/res").listFiles()!!
        .filter { File(it, "strings.xml").exists() }.associate { it.name to texts(File(it, "strings.xml")) }
    private val english = folders.getValue("values")

    private fun texts(file: File): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).associate {
            val node = nodes.item(it)
            node.attributes.getNamedItem("name").nodeValue to node.textContent
        }
    }

    private fun placeholders(text: String) = Regex("""%\d\$[.\d]*[a-z]""").findAll(text).map { it.value }.toSet()

    @Test fun everyLanguageInThePickerHasTexts() {
        assertEquals(AppLanguage.names.keys, (folders.keys - "values").map { it.removePrefix("values-") }.toSet() + "en")
    }

    @Test fun everyLanguageHasEveryText() {
        folders.forEach { (folder, texts) ->
            assertEquals(folder, english.keys, texts.keys)
            assertTrue(folder, texts.values.none { it.isBlank() })
        }
    }

    @Test fun placeholdersMatch() {
        folders.forEach { (folder, texts) ->
            english.forEach { (key, text) -> assertEquals("$folder $key", placeholders(text), placeholders(texts.getValue(key))) }
        }
    }
}
