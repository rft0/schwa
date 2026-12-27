package app.schwa.voice.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.R
import app.schwa.voice.graph
import app.schwa.voice.models.DownloadService
import app.schwa.voice.models.Languages
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.models.ModelState
import app.schwa.voice.models.SpeechModel

@Composable
fun megabytes(bytes: Long) = stringResource(R.string.megabytes, (bytes + 500_000) / 1_000_000)

/** Starts a download, after checking first if it would use mobile data. */
@Composable
fun rememberDownloader(): (SpeechModel) -> Unit {
    val context = LocalContext.current
    var asking by remember { mutableStateOf<SpeechModel?>(null) }
    asking?.let { model ->
        AskDialog(
            title = stringResource(R.string.mobile_data_title),
            text = stringResource(R.string.mobile_data_text, model.title, megabytes(model.downloadSize)),
            confirm = stringResource(R.string.mobile_data_confirm),
            onConfirm = { DownloadService.start(context, model) },
            onClose = { asking = null },
        )
    }
    return { model ->
        if (context.graph.models.isOnMeteredNetwork()) asking = model else DownloadService.start(context, model)
    }
}

@Composable
fun AskDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { QuietButton(confirm, { onConfirm(); onClose() }, color = colors.onBackground) },
        dismissButton = { QuietButton(stringResource(R.string.cancel), onClose) },
        containerColor = colors.surfaceContainerHigh,
    )
}

@Composable
fun ModelsScreen(onBack: () -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val states by graph.models.states.collectAsStateWithLifecycle()
    val download = rememberDownloader()
    var deleting by remember { mutableStateOf<SpeechModel?>(null) }
    var languagesOf by remember { mutableStateOf<SpeechModel?>(null) }
    val recommended = ModelCatalog.recommended(settings.language, graph.ramGb)

    deleting?.let { model ->
        AskDialog(
            title = stringResource(R.string.delete_model_title, model.title),
            text = stringResource(R.string.delete_model_text, megabytes(model.downloadSize)),
            confirm = stringResource(R.string.delete),
            onConfirm = { graph.delete(model) },
            onClose = { deleting = null },
        )
    }
    languagesOf?.let { model -> LanguagesDialog(model, settings.language) { languagesOf = null } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackHeader(stringResource(R.string.models_title), onBack)
        Text(
            stringResource(R.string.models_intro),
            Modifier.padding(horizontal = Edge).padding(bottom = 24.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ModelCatalog.all.forEach { model ->
            Hairline()
            ModelItem(
                model = model,
                state = states[model.id] ?: ModelState.NotInstalled,
                active = settings.modelId == model.id,
                recommended = model == recommended,
                language = settings.language,
                measured = settings.modelSpeed[model.id],
                tooHeavy = graph.ramGb < model.minRamGb,
                onDownload = { download(model) },
                onUse = { graph.use(model) },
                onDelete = { deleting = model },
                onLanguages = { languagesOf = model },
            )
        }
        Hairline(Modifier.padding(bottom = 40.dp))
    }
}

@Composable
private fun ModelItem(
    model: SpeechModel,
    state: ModelState,
    active: Boolean,
    recommended: Boolean,
    language: String,
    measured: Float?,
    tooHeavy: Boolean,
    onDownload: () -> Unit,
    onUse: () -> Unit,
    onDelete: () -> Unit,
    onLanguages: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val installed = state == ModelState.Installed

    Column(Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 22.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(model.title, style = type.titleLarge)
            when {
                active && installed -> Tag(stringResource(R.string.model_in_use))
                recommended -> Tag(stringResource(R.string.model_recommended))
            }
        }
        Text(stringResource(model.tagline), style = type.bodyLarge)

        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp)) {
            Rating(stringResource(R.string.accuracy), model.accuracy)
            Rating(stringResource(R.string.speed), model.speed)
        }
        val facts = buildList {
            add(megabytes(model.downloadSize))
            measured?.let { add(stringResource(R.string.model_measured, seconds(it * 10))) }
        }
        Text(facts.joinToString("  ·  "), style = type.bodyMedium, color = colors.onSurfaceVariant)

        if (!model.supports(language)) Warning(stringResource(R.string.model_wrong_language, Languages.name(language, uiLocale())))
        if (tooHeavy) Warning(stringResource(R.string.model_too_heavy))

        when (state) {
            is ModelState.Downloading -> {
                ProgressLine(state.fraction, Modifier.padding(top = 4.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.megabytes_of, state.bytes / 1_000_000, megabytes(state.total)),
                        style = type.bodyMedium, color = colors.onSurfaceVariant,
                    )
                    SmallButton(stringResource(R.string.pause), { DownloadService.cancel(context, model) })
                }
            }
            is ModelState.Failed -> {
                Warning(stringResource(state.message))
                ModelActions(onLanguages, model) { SmallButton(stringResource(R.string.try_again), onDownload, filled = true) }
            }
            ModelState.NotInstalled -> ModelActions(onLanguages, model) { SmallButton(stringResource(R.string.download), onDownload, filled = true) }
            ModelState.Installed -> ModelActions(onLanguages, model) {
                if (!active) SmallButton(stringResource(R.string.use_this), onUse, filled = true)
                SmallButton(stringResource(R.string.delete), onDelete)
            }
        }
    }
}

@Composable
private fun ModelActions(onLanguages: () -> Unit, model: SpeechModel, main: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        main()
        SmallButton(stringResource(R.string.languages_count, model.languages.size), onLanguages)
    }
}

@Composable
fun seconds(ms: Float) = stringResource(R.string.seconds, ms / 1000)

@Composable
private fun Warning(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

@Composable
private fun Tag(text: String) = Text(
    text,
    Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(6.dp))
        .padding(horizontal = 8.dp, vertical = 2.dp),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Rating(label: String, value: Int) {
    val colors = MaterialTheme.colorScheme
    val spoken = stringResource(R.string.rating, label, value)
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { i ->
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (i < value) colors.onBackground else colors.outlineVariant))
            }
        }
    }
}

@Composable
private fun LanguagesDialog(model: SpeechModel, selected: String, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val locale = uiLocale()
    val shown = remember(query, locale) { Languages.search(query, locale).filter { model.supports(it.code) } }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val shape = RoundedCornerShape(24.dp)

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth(0.9f).heightIn(max = 620.dp)
                .clip(shape).background(colors.background).border(1.dp, colors.outlineVariant, shape),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = Edge, end = 10.dp, top = 14.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 10.dp), Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.supported_languages), Modifier.semantics { heading() }, style = type.titleLarge)
                    Text(
                        "${model.title}  ·  " + stringResource(R.string.languages_count, model.languages.size),
                        style = type.bodyMedium, color = colors.onSurfaceVariant,
                    )
                }
                IconAction(R.drawable.ic_x, stringResource(R.string.close), onClose)
            }
            Field(
                query, { query = it }, stringResource(R.string.search),
                Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 14.dp), icon = R.drawable.ic_search,
            )
            Hairline()
            // Fills the whole width and height, so it scrolls wherever the finger lands.
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (shown.isEmpty()) item {
                    Text(
                        stringResource(R.string.language_unsupported), Modifier.padding(horizontal = Edge, vertical = 16.dp),
                        style = type.bodyLarge, color = colors.onSurfaceVariant,
                    )
                }
                items(shown, key = { it.code }) { language ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 13.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        Text(language.name, Modifier.weight(1f), style = type.titleMedium)
                        if (!language.nativeName.equals(language.name, true)) {
                            Text(language.nativeName, style = type.bodyMedium, color = colors.onSurfaceVariant)
                        }
                        if (language.code == selected) {
                            Icon(
                                painterResource(R.drawable.ic_check), stringResource(R.string.your_language),
                                Modifier.size(20.dp), tint = colors.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
