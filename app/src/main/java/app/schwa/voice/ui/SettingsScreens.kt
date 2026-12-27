package app.schwa.voice.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.AppLanguage
import app.schwa.voice.R
import app.schwa.voice.bubble.BubbleService
import app.schwa.voice.data.ThemeChoice
import app.schwa.voice.graph
import app.schwa.voice.models.Languages
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.text.DictionaryEntry

@Composable
fun SettingsScreen(open: (Screen) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val bubbleRunning by BubbleService.isRunning.collectAsStateWithLifecycle()
    var clearing by remember { mutableStateOf(false) }

    if (clearing) {
        AskDialog(
            title = stringResource(R.string.clear_title),
            text = stringResource(R.string.clear_text),
            confirm = stringResource(R.string.clear_confirm),
            onConfirm = { graph.history.clear() },
            onClose = { clearing = false },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackHeader(stringResource(R.string.settings), onBack)

        LinkRow(stringResource(R.string.dictation_language), Languages.title(settings.language, uiLocale())) { open(Screen.LANGUAGE) }
        LinkRow(stringResource(R.string.speech_model), ModelCatalog.byId(settings.modelId)?.title ?: stringResource(R.string.none_yet)) { open(Screen.MODELS) }
        LinkRow(
            stringResource(R.string.voice_bubble),
            when {
                !bubbleRunning -> stringResource(R.string.bubble_off)
                settings.bubbleEnabled -> stringResource(R.string.bubble_on)
                else -> stringResource(R.string.bubble_hidden)
            },
        ) { open(Screen.BUBBLE) }

        SectionTitle(stringResource(R.string.appearance), Modifier.padding(top = 28.dp, bottom = 14.dp))
        Choices(
            listOf(
                ThemeChoice.SYSTEM to stringResource(R.string.follow_system),
                ThemeChoice.LIGHT to stringResource(R.string.theme_light),
                ThemeChoice.DARK to stringResource(R.string.theme_dark),
            ),
            selected = settings.theme,
            onPick = { graph.setTheme(context, it) },
            modifier = Modifier.padding(horizontal = Edge),
        )

        LinkRow(
            stringResource(R.string.app_language),
            AppLanguage.current(context)?.let(AppLanguage.names::get) ?: stringResource(R.string.follow_system),
        ) { open(Screen.APP_LANGUAGE) }

        SectionTitle(stringResource(R.string.writing), Modifier.padding(top = 28.dp, bottom = 6.dp))
        LinkRow(stringResource(R.string.dictionary), stringResource(R.string.dictionary_detail)) { open(Screen.DICTIONARY) }
        LinkRow(stringResource(R.string.snippets), stringResource(R.string.snippets_detail)) { open(Screen.SNIPPETS) }
        SwitchRow(stringResource(R.string.fillers), stringResource(R.string.fillers_detail), settings.removeFillers) { on ->
            graph.settings.update { it.copy(removeFillers = on) }
        }
        SwitchRow(
            stringResource(R.string.commands), stringResource(R.string.commands_detail),
            settings.voiceCommands,
        ) { on -> graph.settings.update { it.copy(voiceCommands = on) } }
        SwitchRow(stringResource(R.string.no_period), stringResource(R.string.no_period_detail), settings.dropFinalPeriod) { on ->
            graph.settings.update { it.copy(dropFinalPeriod = on) }
        }

        SectionTitle(stringResource(R.string.privacy), Modifier.padding(top = 28.dp, bottom = 6.dp))
        SwitchRow(stringResource(R.string.keep_history), stringResource(R.string.keep_history_detail), settings.keepHistory) { on ->
            graph.settings.update { it.copy(keepHistory = on) }
        }
        LinkRow(stringResource(R.string.delete_history), null) { clearing = true }
        AboutFooter(onCredits = { open(Screen.CREDITS) })
    }
}

@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(stringResource(R.string.dictation_language), onBack)
        LanguageList(settings.language, Modifier.weight(1f)) { code ->
            graph.settings.update { it.copy(language = code) }
            onBack()
        }
    }
}

@Composable
fun LanguageList(selected: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val locale = uiLocale()
    // What was picked before goes first, so nobody has to scroll to find it.
    val first = remember { selected }
    val shown = remember(query, locale) { Languages.search(query, locale).sortedByDescending { it.code == first } }
    Column(modifier) {
        Field(
            query, { query = it }, stringResource(R.string.search_languages),
            Modifier.padding(horizontal = Edge).padding(bottom = 8.dp), icon = R.drawable.ic_search,
        )
        LazyColumn {
            if (shown.isEmpty()) item {
                Text(
                    stringResource(R.string.no_language_found), Modifier.padding(Edge),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(shown, key = { it.code }) { language ->
                PickRow(
                    language.name,
                    language.nativeName.takeUnless { it.equals(language.name, true) },
                    picked = language.code == selected,
                ) { onPick(language.code) }
            }
        }
    }
}

@Composable
fun AppLanguageScreen(onBack: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val current = AppLanguage.current(activity)
    val pick = { tag: String? ->
        if (tag != current) AppLanguage.set(activity, tag)
        onBack()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackHeader(stringResource(R.string.app_language), onBack)
        PickRow(stringResource(R.string.follow_system), null, current == null) { pick(null) }
        AppLanguage.names.forEach { (tag, name) -> PickRow(name, null, current == tag) { pick(tag) } }
    }
}

@Composable
fun DictionaryScreen(onBack: () -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    var heard by remember { mutableStateOf("") }
    var written by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(stringResource(R.string.dictionary), onBack)
        Column(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.dictionary_intro),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Field(heard, { heard = it }, stringResource(R.string.dictionary_heard))
            Field(written, { written = it }, stringResource(R.string.dictionary_written))
            MainButton(stringResource(R.string.add), enabled = heard.isNotBlank() && written.isNotBlank(), onClick = {
                val entry = DictionaryEntry(heard.trim(), written.trim())
                graph.settings.update { s ->
                    s.copy(dictionary = listOf(entry) + s.dictionary.filterNot { it.heard.equals(entry.heard, true) })
                }
                heard = ""
                written = ""
            })
        }
        LazyColumn(Modifier.padding(top = 20.dp)) {
            items(settings.dictionary, key = { it.heard }) { entry ->
                Hairline()
                Row(
                    Modifier.fillMaxWidth().padding(start = Edge, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.written, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.dictionary_instead, entry.heard), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconAction(R.drawable.ic_x, stringResource(R.string.remove_named, entry.written), {
                        graph.settings.update { it.copy(dictionary = it.dictionary - entry) }
                    })
                }
            }
        }
    }
}

@Composable
fun BubbleScreen(onBack: () -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val running by BubbleService.isRunning.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackHeader(stringResource(R.string.voice_bubble), onBack)
        if (running) {
            MicrophoneNotice()
            SwitchRow(stringResource(R.string.bubble_show), stringResource(R.string.bubble_show_detail), settings.bubbleEnabled) { on ->
                graph.settings.update { it.copy(bubbleEnabled = on) }
            }
            Text(
                "${stringResource(R.string.bubble_hold)}\n\n${stringResource(R.string.bubble_help)}",
                Modifier.padding(horizontal = Edge, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SmallButton(stringResource(R.string.open_accessibility), rememberAccessibilitySettings(), Modifier.padding(horizontal = Edge))
        } else {
            Column(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(24.dp)) {
                BubbleDisclosure()
                MainButton(stringResource(R.string.bubble_agree), rememberAccessibilitySettings())
            }
        }
    }
}

@Composable
fun rememberAccessibilitySettings(): () -> Unit {
    val context = LocalContext.current
    return { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
}

/** Google Play asks for this explanation to be shown before the permission, in full. */
@Composable
fun BubbleDisclosure() {
    val name = stringResource(R.string.app_name)
    val type = MaterialTheme.typography
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(stringResource(R.string.disclosure_what, name), style = type.bodyLarge)
        Text(stringResource(R.string.disclosure_permission, name), style = type.bodyLarge)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.disclosure_see), style = type.titleMedium)
            Text(stringResource(R.string.disclosure_read), style = type.titleMedium)
            Text(stringResource(R.string.disclosure_type), style = type.titleMedium)
        }
        Text(stringResource(R.string.disclosure_private), style = type.bodyLarge, color = quiet)
        Text(stringResource(R.string.disclosure_steps, name), style = type.bodyLarge, color = quiet)
    }
}
