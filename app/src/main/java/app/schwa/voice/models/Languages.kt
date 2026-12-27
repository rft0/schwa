package app.schwa.voice.models

import java.text.Collator
import java.util.Locale

/** A language people can dictate in. [name] is written in the language of the app. */
data class Language(val code: String, val name: String, val nativeName: String)

object Languages {

    private val codes = ModelCatalog.all.flatMap { it.languages }.distinct()
    private val lists = mutableMapOf<Locale, List<Language>>()

    // Whisper's own code for Javanese is out of date, so Android does not recognise it.
    private fun locale(code: String) = Locale.forLanguageTag(if (code == "jw") "jv" else code)

    private fun String.capitalised(locale: Locale) = replaceFirstChar { it.titlecase(locale) }

    /** Every language, sorted the way readers of [ui] expect. */
    fun all(ui: Locale): List<Language> = lists.getOrPut(ui) {
        codes.map { code ->
            val locale = locale(code)
            Language(code, name(code, ui).capitalised(ui), locale.getDisplayLanguage(locale).capitalised(locale))
        }.sortedWith(compareBy(Collator.getInstance(ui)) { it.name })
    }

    /** The name as it is written inside a sentence, so without a capital in French or Spanish. */
    fun name(code: String, ui: Locale): String = locale(code).getDisplayLanguage(ui)

    fun title(code: String, ui: Locale): String = name(code, ui).capitalised(ui)

    /** The phone's language if a model supports it, otherwise English. */
    fun deviceDefault(): String {
        val code = when (val language = Locale.getDefault().toLanguageTag().substringBefore('-')) {
            "nb" -> "no"
            "fil" -> "tl"
            else -> language
        }
        return code.takeIf { it in codes } ?: "en"
    }

    fun search(query: String, ui: Locale): List<Language> {
        val q = query.trim()
        if (q.isEmpty()) return all(ui)
        return all(ui).filter {
            it.name.contains(q, true) || it.nativeName.contains(q, true) || name(it.code, Locale.ENGLISH).contains(q, true)
        }
    }
}
