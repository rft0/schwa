package app.schwa.voice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.schwa.voice.R
import app.schwa.voice.graph
import app.schwa.voice.text.Snippet
import kotlinx.coroutines.launch

@Composable
fun SnippetsScreen(onBack: () -> Unit) {
    val store = LocalContext.current.graph.settings
    val settings by store.settings.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var phrase by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }

    val snippet = remember(phrase, text) { Snippet(phrase.trim(), text.trim()) }
    val add = {
        store.update { s -> s.copy(snippets = listOf(snippet) + s.snippets.filterNot { it.phrase.equals(snippet.phrase, true) }) }
        phrase = ""
        text = ""
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackHeader(stringResource(R.string.snippets), onBack)
        LazyColumn(state = list) {
            item {
                Column(Modifier.padding(horizontal = Edge).padding(bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.snippets_intro),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Field(phrase, { phrase = it }, stringResource(R.string.snippets_phrase))
                    Field(text, { text = it }, stringResource(R.string.snippets_text), maxLines = 6)
                    MainButton(stringResource(R.string.add), enabled = snippet.isUsable, onClick = add)
                }
            }
            items(settings.snippets, key = { it.phrase }) { saved ->
                Hairline()
                Row(
                    // Tapping one puts it back in the boxes to change it.
                    Modifier.fillMaxWidth().clickable {
                        phrase = saved.phrase
                        text = saved.text
                        scope.launch { list.animateScrollToItem(0) }
                    }.padding(start = Edge, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(saved.phrase, style = MaterialTheme.typography.titleMedium)
                        Text(
                            saved.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconAction(R.drawable.ic_x, stringResource(R.string.remove_named, saved.phrase), {
                        store.update { it.copy(snippets = it.snippets - saved) }
                    })
                }
            }
        }
    }
}
