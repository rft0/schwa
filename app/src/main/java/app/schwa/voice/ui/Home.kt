package app.schwa.voice.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.R
import app.schwa.voice.bubble.BubbleService
import app.schwa.voice.data.Transcript
import app.schwa.voice.graph
import app.schwa.voice.models.Languages
import app.schwa.voice.models.ModelCatalog
import app.schwa.voice.models.ModelState

fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
    // Android 13 and later show their own confirmation.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
}

@Composable
fun Home(open: (Screen) -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val states by graph.models.states.collectAsStateWithLifecycle()
    val items by graph.history.items.collectAsStateWithLifecycle()
    val dictation by graph.dictation.state.collectAsStateWithLifecycle()
    val bubbleRunning by BubbleService.isRunning.collectAsStateWithLifecycle()
    val list = rememberLazyListState()

    val model = ModelCatalog.byId(settings.modelId)?.takeIf { states[it.id] == ModelState.Installed }
    LaunchedEffect(model?.id, settings.language) {
        // Load it now, so the first dictation doesn't have to wait.
        if (model != null) runCatching { graph.engine.prepare(model, settings.language) }
    }
    LaunchedEffect(items.firstOrNull()?.id) { list.animateScrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = Edge, end = 12.dp, top = 12.dp, bottom = 12.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_schwa), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconAction(R.drawable.ic_settings, stringResource(R.string.settings), { open(Screen.SETTINGS) })
        }

        val partial = dictation.partialText()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                partial != null -> LiveText(partial)
                items.isEmpty() -> EmptyHome()
                else -> LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(items, key = { it.id }) { item ->
                        TranscriptItem(item)
                    }
                }
            }
        }

        AnimatedVisibility(partial == null) {
            Column {
                Hairline()
                ModelNotice(open)
                if (model != null) MicrophoneNotice()
                if (model != null && !bubbleRunning) {
                    LinkRow(stringResource(R.string.home_bubble_title), stringResource(R.string.home_bubble_detail)) { open(Screen.BUBBLE) }
                    Hairline()
                }
            }
        }
        Recorder(
            ready = model != null,
            idleHint = if (model != null) stringResource(R.string.home_hint) else "",
            onResult = {},
            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun EmptyHome() {
    Column(Modifier.fillMaxSize().padding(horizontal = Edge, vertical = 32.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.home_empty),
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LiveText(text: String) {
    LazyColumn(Modifier.fillMaxSize(), reverseLayout = true, contentPadding = PaddingValues(Edge)) {
        item {
            Text(
                text.ifEmpty { stringResource(R.string.listening) },
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineMedium,
                color = if (text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

/** Tells the user when the model is missing, still downloading, or wrong for their language. */
@Composable
private fun ModelNotice(open: (Screen) -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val states by graph.models.states.collectAsStateWithLifecycle()
    val active = ModelCatalog.byId(settings.modelId)?.takeIf { states[it.id] == ModelState.Installed }
    val downloading = ModelCatalog.all.firstOrNull { states[it.id] is ModelState.Downloading }
    val language = Languages.name(settings.language, uiLocale())

    when {
        downloading != null -> {
            val state = states[downloading.id] as ModelState.Downloading
            Column(Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 16.dp), Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.downloading_percent, downloading.title, (state.fraction * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ProgressLine(state.fraction)
            }
            Hairline()
        }
        active == null -> {
            LinkRow(stringResource(R.string.home_no_model_title), stringResource(R.string.home_no_model_detail)) { open(Screen.MODELS) }
            Hairline()
        }
        !active.supports(settings.language) -> {
            LinkRow(
                stringResource(R.string.home_wrong_model_title, active.title, language),
                stringResource(R.string.home_wrong_model_detail),
            ) { open(Screen.MODELS) }
            Hairline()
        }
    }
}

private const val OPEN_MS = 280
private const val CLOSE_MS = 220

@Composable
private fun TranscriptItem(item: Transcript) {
    val history = LocalContext.current.graph.history
    val shown = remember { MutableTransitionState(true) }

    // Fold the item away first and remove it after that, also if the user leaves halfway.
    if (!shown.targetState) DisposableEffect(Unit) { onDispose { history.remove(item.id) } }
    LaunchedEffect(shown.isIdle, shown.currentState) {
        if (shown.isIdle && !shown.currentState) history.remove(item.id)
    }
    AnimatedVisibility(
        shown,
        enter = EnterTransition.None,
        exit = shrinkVertically(tween(CLOSE_MS)) + fadeOut(tween(CLOSE_MS / 2)),
    ) {
        Column {
            TranscriptContent(item, onDelete = { shown.targetState = false })
            Hairline(Modifier.padding(horizontal = Edge))
        }
    }
}

@Composable
private fun TranscriptContent(item: Transcript, onDelete: () -> Unit) {
    val context = LocalContext.current
    val history = context.graph.history
    var expanded by rememberSaveable { mutableStateOf(false) }
    val type = MaterialTheme.typography
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = stringResource(if (expanded) R.string.hide_options else R.string.show_options)) { expanded = !expanded }
            .padding(horizontal = Edge, vertical = 16.dp),
    ) {
        Text(
            item.text,
            Modifier.animateContentSize(tween(if (expanded) OPEN_MS else CLOSE_MS)),
            style = type.bodyLarge, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 6.dp)) {
            val day = if (DateUtils.isToday(item.time)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
            Text(
                DateUtils.formatDateTime(context, item.time, DateUtils.FORMAT_SHOW_TIME or day),
                style = type.bodySmall, color = quiet,
            )
            val details = listOfNotNull(
                "", ModelCatalog.byId(item.modelId)?.title,
                stringResource(R.string.ready_in, seconds(item.waitMs.toFloat())),
            ).joinToString("  ·  ")
            val alpha by animateFloatAsState(if (expanded) 1f else 0f, tween(CLOSE_MS), label = "details")
            if (alpha > 0f) {
                Text(
                    details, Modifier.graphicsLayer { this.alpha = alpha },
                    style = type.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The space opens smoothly from the top while the buttons fade in, and nothing else moves.
        AnimatedVisibility(
            expanded,
            enter = expandVertically(tween(OPEN_MS), expandFrom = Alignment.Top) + fadeIn(tween(OPEN_MS - 80, delayMillis = 80)),
            exit = shrinkVertically(tween(CLOSE_MS), shrinkTowards = Alignment.Top) + fadeOut(tween(CLOSE_MS / 2)),
        ) {
            FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                SmallButton(stringResource(R.string.copy), { context.copyText(item.text) }, filled = true)
                if (item.text != item.original) SmallButton(stringResource(R.string.use_original), { history.useOriginal(item.id) })
                SmallButton(stringResource(R.string.share), {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.text)
                    context.startActivity(Intent.createChooser(send, null))
                })
                SmallButton(stringResource(R.string.delete), onDelete)
            }
        }
    }
}
