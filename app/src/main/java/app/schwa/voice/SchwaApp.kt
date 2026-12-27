package app.schwa.voice

import android.app.ActivityManager
import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import app.schwa.voice.data.History
import app.schwa.voice.data.SettingsStore
import app.schwa.voice.data.ThemeChoice
import app.schwa.voice.dictation.Dictation
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.models.ModelStore
import app.schwa.voice.models.SpeechModel
import app.schwa.voice.speech.SpeechEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SchwaApp : Application() {
    val graph by lazy { AppGraph(this) }
}

val Context.graph: AppGraph get() = (applicationContext as SchwaApp).graph

/** The app's long-lived objects, created once and shared by every screen and service. */
class AppGraph(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsStore(context)
    val models = ModelStore(context)
    val history = History(context, scope)
    val engine = SpeechEngine(models, scope)
    val dictation = Dictation(context, scope, settings, models, engine, history)

    val ramGb: Int = ActivityManager.MemoryInfo().let {
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(it)
        (it.totalMem / 1_000_000_000f).roundToInt()
    }

    /** Switches to a new model by itself only when there is no working one yet. */
    fun onModelInstalled(model: SpeechModel) {
        val current = dictation.activeModel
        if (current == null || !current.supports(settings.value.language)) use(model)
    }

    fun setTheme(context: Context, theme: ThemeChoice) {
        settings.update { it.copy(theme = theme) }
        // Tells Android too, so the screen shown while the app opens has the right colour.
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
                when (theme) {
                    ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
                    ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
                },
            )
        }
    }

    fun use(model: SpeechModel) = settings.update { it.copy(modelId = model.id) }

    fun delete(model: SpeechModel) {
        scope.launch {
            if (settings.value.modelId == model.id) engine.unload()
            models.delete(model)
            if (settings.value.modelId == model.id) {
                val other = ModelCatalog.all.firstOrNull {
                    models.isInstalled(it) && it.supports(settings.value.language)
                }
                settings.update { it.copy(modelId = other?.id) }
            }
        }
    }
}
