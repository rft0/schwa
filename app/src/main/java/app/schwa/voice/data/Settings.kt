package app.schwa.voice.data

import android.content.Context
import app.schwa.voice.models.Languages
import app.schwa.voice.text.DictionaryEntry
import app.schwa.voice.text.Snippet
import app.schwa.voice.text.TextOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeChoice { SYSTEM, LIGHT, DARK }

data class Settings(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val onboardingStep: Int = 0,
    val onboardingDone: Boolean = false,
    val language: String = "en",
    val modelId: String? = null,
    val removeFillers: Boolean = true,
    val voiceCommands: Boolean = true,
    val dropFinalPeriod: Boolean = false,
    val keepHistory: Boolean = true,
    val bubbleEnabled: Boolean = true,
    val bubbleOnLeft: Boolean = false,
    val dictionary: List<DictionaryEntry> = emptyList(),
    val snippets: List<Snippet> = emptyList(),
    /** Measured on this phone: milliseconds of work per second of speech, by model. */
    val modelSpeed: Map<String, Float> = emptyMap(),
) {
    val textOptions
        get() = TextOptions(language, removeFillers, voiceCommands, dropFinalPeriod, dictionary, snippets)
}

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    val value get() = _settings.value

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        write(next)
    }

    private fun read(): Settings {
        val defaults = Settings(language = Languages.deviceDefault())
        return Settings(
            theme = ThemeChoice.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: defaults.theme,
            onboardingStep = prefs.getInt("onboardingStep", 0),
            onboardingDone = prefs.getBoolean("onboardingDone", false),
            language = prefs.getString("language", null) ?: defaults.language,
            modelId = prefs.getString("modelId", null),
            removeFillers = prefs.getBoolean("removeFillers", defaults.removeFillers),
            voiceCommands = prefs.getBoolean("voiceCommands", defaults.voiceCommands),
            dropFinalPeriod = prefs.getBoolean("dropFinalPeriod", defaults.dropFinalPeriod),
            keepHistory = prefs.getBoolean("keepHistory", defaults.keepHistory),
            bubbleEnabled = prefs.getBoolean("bubbleEnabled", defaults.bubbleEnabled),
            bubbleOnLeft = prefs.getBoolean("bubbleOnLeft", defaults.bubbleOnLeft),
            dictionary = JSONArray(prefs.getString("dictionary", "[]")).let { array ->
                List(array.length()) { i ->
                    array.getJSONObject(i).let { DictionaryEntry(it.getString("heard"), it.getString("written")) }
                }
            },
            snippets = JSONArray(prefs.getString("snippets", "[]")).let { array ->
                List(array.length()) { i ->
                    array.getJSONObject(i).let { Snippet(it.getString("phrase"), it.getString("text")) }
                }
            },
            modelSpeed = JSONObject(prefs.getString("modelSpeed", "{}")!!).let { json ->
                json.keys().asSequence().associateWith { json.getDouble(it).toFloat() }
            },
        )
    }

    private fun write(s: Settings) {
        val dictionary = JSONArray().apply {
            s.dictionary.forEach { put(JSONObject().put("heard", it.heard).put("written", it.written)) }
        }
        val snippets = JSONArray().apply {
            s.snippets.forEach { put(JSONObject().put("phrase", it.phrase).put("text", it.text)) }
        }
        val speed = JSONObject().apply { s.modelSpeed.forEach { (id, value) -> put(id, value.toDouble()) } }
        prefs.edit()
            .putString("theme", s.theme.name)
            .putInt("onboardingStep", s.onboardingStep)
            .putBoolean("onboardingDone", s.onboardingDone)
            .putString("language", s.language)
            .putString("modelId", s.modelId)
            .putBoolean("removeFillers", s.removeFillers)
            .putBoolean("voiceCommands", s.voiceCommands)
            .putBoolean("dropFinalPeriod", s.dropFinalPeriod)
            .putBoolean("keepHistory", s.keepHistory)
            .putBoolean("bubbleEnabled", s.bubbleEnabled)
            .putBoolean("bubbleOnLeft", s.bubbleOnLeft)
            .putString("dictionary", dictionary.toString())
            .putString("snippets", snippets.toString())
            .putString("modelSpeed", speed.toString())
            .apply()
    }
}
