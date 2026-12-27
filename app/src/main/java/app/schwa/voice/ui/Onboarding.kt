package app.schwa.voice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.R
import app.schwa.voice.bubble.BubbleService
import app.schwa.voice.dictation.DictationResult
import app.schwa.voice.graph
import app.schwa.voice.models.Languages
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.models.ModelState
import app.schwa.voice.models.SpeechModel

private const val WELCOME = 0
private const val LANGUAGE = 1
private const val MODEL = 2
private const val MICROPHONE = 3
private const val TRY = 4
private const val BUBBLE = 5
private const val READY = 6

/** The step is saved, so leaving halfway brings the user back to the same place. */
@Composable
fun Onboarding() {
    val settings = LocalContext.current.graph.settings
    val current by settings.settings.collectAsStateWithLifecycle()
    val go = { step: Int -> settings.update { it.copy(onboardingStep = step) } }

    BackHandler(enabled = current.onboardingStep > WELCOME) { go(current.onboardingStep - 1) }
    AnimatedContent(
        current.onboardingStep,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (fadeIn() + slideInHorizontally { direction * it / 8 }) togetherWith fadeOut()
        },
        label = "onboarding",
    ) { step ->
        val next = { go(step + 1) }
        when (step) {
            WELCOME -> Welcome(next)
            LANGUAGE -> ChooseLanguage(current.language, next)
            MODEL -> ChooseModel(current.language, next)
            MICROPHONE -> AllowMicrophone(next)
            TRY -> TryIt(next)
            BUBBLE -> TurnOnBubble(next)
            else -> Ready(current.language) { settings.update { it.copy(onboardingDone = true, onboardingStep = 0) } }
        }
    }
}

@Composable
private fun Step(
    title: String,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Edge).padding(top = 56.dp, bottom = 24.dp),
            Arrangement.spacedBy(20.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            content()
        }
        Actions(actions)
    }
}

@Composable
private fun Actions(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Edge).padding(top = 12.dp, bottom = 20.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally, content,
)

@Composable
private fun Body(text: String) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Welcome(onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Edge).padding(top = 96.dp),
            Arrangement.spacedBy(20.dp),
        ) {
            Icon(painterResource(R.drawable.ic_schwa), null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Body(
                stringResource(R.string.welcome_text, stringResource(R.string.app_name)),
            )
        }
        Actions { MainButton(stringResource(R.string.get_started), onNext) }
    }
}

@Composable
private fun ChooseLanguage(language: String, onNext: () -> Unit) {
    val settings = LocalContext.current.graph.settings
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.choose_language_title),
            Modifier.padding(horizontal = Edge).padding(top = 56.dp, bottom = 20.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        LanguageList(language, Modifier.weight(1f)) { code -> settings.update { it.copy(language = code) } }
        Actions { MainButton(stringResource(R.string.continue_with, Languages.name(language, uiLocale())), onNext) }
    }
}

@Composable
private fun ChooseModel(language: String, onNext: () -> Unit) {
    val graph = LocalContext.current.graph
    val states by graph.models.states.collectAsStateWithLifecycle()
    val download = rememberDownloader()
    val best = ModelCatalog.recommended(language, graph.ramGb)
    // A lighter choice for people who can't spare the storage or data.
    val small = ModelCatalog.whisperBase.takeIf { it != best }
    val started = { model: SpeechModel -> states[model.id].let { it is ModelState.Downloading || it == ModelState.Installed } }
    val chosen = listOfNotNull(best, small).firstOrNull(started)

    Step(
        title = stringResource(R.string.choose_model_title),
        actions = {
            if (chosen != null) {
                MainButton(stringResource(R.string.next), onNext)
            } else {
                MainButton(stringResource(R.string.download_named, best.title, megabytes(best.downloadSize)), { download(best) })
                if (small != null) QuietButton(stringResource(R.string.download_smaller, megabytes(small.downloadSize)), { download(small) })
            }
        },
    ) {
        Body(stringResource(R.string.choose_model_text))
        Hairline()
        val shown = chosen ?: best
        Text(shown.title, style = MaterialTheme.typography.titleLarge)
        Body(
            stringResource(shown.tagline) + " " +
                stringResource(R.string.model_understands, shown.languages.size, Languages.name(language, uiLocale())),
        )
        DownloadStatus(shown)
        if (chosen != null) Body(stringResource(R.string.carry_on))
    }
}

@Composable
private fun DownloadStatus(model: SpeechModel) {
    val states by LocalContext.current.graph.models.states.collectAsStateWithLifecycle()
    when (val state = states[model.id]) {
        is ModelState.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ProgressLine(state.fraction)
            Text(
                stringResource(R.string.megabytes_of, state.bytes / 1_000_000, megabytes(state.total)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        is ModelState.Failed -> Text(
            stringResource(state.message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
        )
        else -> Unit
    }
}

@Composable
private fun AllowMicrophone(onNext: () -> Unit) {
    val context = LocalContext.current
    val ask = rememberMicrophoneRequest { granted -> if (granted) onNext() }
    Step(
        title = stringResource(R.string.mic_title),
        actions = {
            MainButton(stringResource(if (context.canRecord()) R.string.next else R.string.mic_allow), {
                if (context.canRecord()) onNext() else ask()
            })
        },
    ) {
        Body(stringResource(R.string.mic_text))
    }
}

@Composable
private fun TryIt(onNext: () -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val states by graph.models.states.collectAsStateWithLifecycle()
    val dictation by graph.dictation.state.collectAsStateWithLifecycle()
    val model = ModelCatalog.byId(settings.modelId)?.takeIf { states[it.id] == ModelState.Installed }
    val pending = ModelCatalog.all.firstOrNull { states[it.id] is ModelState.Downloading || states[it.id] is ModelState.Failed }
    val download = rememberDownloader()
    var result by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(model?.id) { if (model != null) runCatching { graph.engine.prepare(model, settings.language) } }

    Step(
        title = stringResource(if (result == null) R.string.try_title else R.string.try_done_title),
        actions = {
            Recorder(
                ready = model != null,
                idleHint = stringResource(if (model != null) R.string.try_hint else R.string.try_waiting),
                onResult = { if (it is DictationResult.Done) result = it.transcript.text },
                modifier = Modifier.padding(bottom = 12.dp),
            )
            if (result != null) MainButton(stringResource(R.string.next), onNext) else QuietButton(stringResource(R.string.skip), onNext)
        },
    ) {
        val text = dictation.partialText()?.takeIf { it.isNotEmpty() } ?: result
        if (text != null) {
            Text(text, style = MaterialTheme.typography.titleLarge)
        } else {
            Body(stringResource(R.string.try_text))
        }
        if (model == null && pending != null) {
            DownloadStatus(pending)
            if (states[pending.id] is ModelState.Failed) Box { SmallButton(stringResource(R.string.try_again), { download(pending) }) }
        }
    }
}

@Composable
private fun TurnOnBubble(onNext: () -> Unit) {
    val running by BubbleService.isRunning.collectAsStateWithLifecycle()
    val wasRunning = remember { running }
    LaunchedEffect(running) { if (running && !wasRunning) onNext() }
    Step(
        title = stringResource(R.string.bubble_title),
        actions = {
            MainButton(stringResource(R.string.bubble_agree), rememberAccessibilitySettings())
            QuietButton(stringResource(R.string.not_now), onNext)
        },
    ) { BubbleDisclosure() }
}

@Composable
private fun Ready(language: String, onDone: () -> Unit) {
    val running by BubbleService.isRunning.collectAsStateWithLifecycle()
    Step(
        title = stringResource(R.string.ready_title),
        actions = { MainButton(stringResource(R.string.ready_start, stringResource(R.string.app_name)), onDone) },
    ) {
        if (running) {
            Body(stringResource(R.string.ready_bubble))
            // Voice commands only exist in English so far.
            if (language == "en") Body(stringResource(R.string.ready_scratch))
        } else {
            Body(stringResource(R.string.ready_no_bubble))
        }
    }
}
