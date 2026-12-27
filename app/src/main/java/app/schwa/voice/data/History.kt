package app.schwa.voice.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Transcript(
    val id: Long,
    val text: String,
    /** What the model wrote before any tidying, so nothing is ever lost. */
    val original: String,
    val modelId: String,
    val speechMs: Long,
    val waitMs: Long,
) {
    /** Transcripts are identified by when they were made. */
    val time get() = id
}

/** Past dictations, newest first. Stored in the app's private storage and never uploaded. */
class History(context: Context, private val scope: CoroutineScope) {

    private val file = AtomicFile(File(context.noBackupFilesDir, "history.json"))
    private val writer = Dispatchers.IO.limitedParallelism(1)

    private val _items = MutableStateFlow(read())
    val items: StateFlow<List<Transcript>> = _items.asStateFlow()

    fun add(item: Transcript) = change { (listOf(item) + it).take(LIMIT) }

    fun remove(id: Long) = change { list -> list.filterNot { it.id == id } }

    fun restore(item: Transcript) = change { list -> (list + item).sortedByDescending { it.id } }

    fun useOriginal(id: Long) = change { list ->
        list.map { if (it.id == id) it.copy(text = it.original) else it }
    }

    fun clear() = change { emptyList() }

    @Synchronized
    private fun change(block: (List<Transcript>) -> List<Transcript>) {
        val next = block(_items.value)
        _items.value = next
        scope.launch(writer) { write(next) }
    }

    private fun read(): List<Transcript> = runCatching {
        val array = JSONArray(file.readFully().decodeToString())
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Transcript(
                id = o.getLong("id"),
                text = o.getString("text"),
                original = o.getString("original"),
                modelId = o.getString("model"),
                speechMs = o.getLong("speechMs"),
                waitMs = o.getLong("waitMs"),
            )
        }
    }.getOrDefault(emptyList())

    private fun write(items: List<Transcript>) {
        val array = JSONArray()
        items.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id).put("text", it.text).put("original", it.original)
                    .put("model", it.modelId).put("speechMs", it.speechMs).put("waitMs", it.waitMs),
            )
        }
        val stream = file.startWrite()
        try {
            stream.write(array.toString().toByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
        }
    }

    private companion object {
        const val LIMIT = 1000
    }
}
