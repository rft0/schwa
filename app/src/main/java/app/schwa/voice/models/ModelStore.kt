package app.schwa.voice.models

import android.content.Context
import android.net.ConnectivityManager
import android.os.StatFs
import androidx.annotation.StringRes
import app.schwa.voice.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

sealed interface ModelState {
    data object NotInstalled : ModelState
    data class Downloading(val bytes: Long, val total: Long) : ModelState {
        val fraction get() = if (total == 0L) 0f else (bytes.toFloat() / total).coerceIn(0f, 1f)
    }
    data class Failed(@param:StringRes val message: Int) : ModelState
    data object Installed : ModelState
}

/** Keeps track of which models are on the phone, and fetches, checks and deletes them. */
class ModelStore(private val context: Context) {

    // Models can be downloaded again, so they stay out of the user's backups.
    private val root = File(context.noBackupFilesDir, "models")

    private val _states = MutableStateFlow(ModelCatalog.all.associate { it.id to initialState(it) })
    val states: StateFlow<Map<String, ModelState>> = _states.asStateFlow()

    fun dir(model: SpeechModel) = File(root, model.id)

    fun path(model: SpeechModel, name: String): String = File(dir(model), name).absolutePath

    fun isInstalled(model: SpeechModel) = _states.value[model.id] == ModelState.Installed

    fun isOnMeteredNetwork(): Boolean =
        context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    private fun marker(model: SpeechModel) = File(dir(model), ".complete")

    private fun initialState(model: SpeechModel): ModelState {
        val complete = marker(model).exists() &&
            model.files.all { File(dir(model), it.name).length() == it.size }
        return if (complete) ModelState.Installed else ModelState.NotInstalled
    }

    fun refresh(model: SpeechModel) = set(model, initialState(model))

    fun delete(model: SpeechModel) {
        dir(model).deleteRecursively()
        set(model, ModelState.NotInstalled)
    }

    /** Marks a model as starting right away, so a tap never looks ignored. */
    fun markQueued(model: SpeechModel) = set(model, ModelState.Downloading(existingBytes(model), model.downloadSize))

    suspend fun download(model: SpeechModel) = withContext(Dispatchers.IO) {
        try {
            val dir = dir(model).apply { mkdirs() }
            markQueued(model)

            val missing = model.downloadSize - existingBytes(model)
            if (StatFs(dir.path).availableBytes < missing + SPARE_BYTES) {
                throw StorageException()
            }

            model.files.forEach { file -> fetch(model, file, dir) }
            marker(model).createNewFile()
            set(model, ModelState.Installed)
        } catch (e: CancellationException) {
            set(model, ModelState.NotInstalled)
            throw e
        } catch (e: StorageException) {
            set(model, ModelState.Failed(R.string.error_storage))
        } catch (e: ChecksumException) {
            set(model, ModelState.Failed(R.string.error_damaged))
        } catch (e: IOException) {
            set(model, ModelState.Failed(R.string.error_download))
        }
    }

    private suspend fun fetch(model: SpeechModel, file: ModelFile, dir: File) {
        val target = File(dir, file.name)
        if (target.length() == file.size) return
        val part = partFile(dir, file)
        if (part.length() > file.size) part.delete()

        if (part.length() < file.size) {
            val connection = (URL(model.url(file)).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                if (part.length() > 0) setRequestProperty("Range", "bytes=${part.length()}-")
            }
            try {
                val resuming = connection.responseCode == HttpURLConnection.HTTP_PARTIAL
                if (!resuming && connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("HTTP ${connection.responseCode}")
                }
                connection.inputStream.use { input ->
                    FileOutputStream(part, resuming).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var lastReport = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastReport > 200) {
                                lastReport = now
                                markQueued(model)
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }

        if (part.length() != file.size) throw IOException("Incomplete file")
        if (sha256(part) != file.sha256) {
            part.delete()
            throw ChecksumException()
        }
        if (!part.renameTo(target)) throw IOException("Could not save the file")
        markQueued(model)
    }

    private fun existingBytes(model: SpeechModel): Long = model.files.sumOf { file ->
        val done = File(dir(model), file.name).length()
        if (done > 0) done else partFile(dir(model), file).length()
    }

    private fun partFile(dir: File, file: ModelFile) = File(dir, "${file.name}.part")

    private fun set(model: SpeechModel, state: ModelState) = _states.update { it + (model.id to state) }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private class ChecksumException : IOException()
    private class StorageException : IOException()

    private companion object {
        const val SPARE_BYTES = 200L * 1024 * 1024
    }
}
