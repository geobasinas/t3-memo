package dev.t3memo.stt

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile

sealed interface ModelState {
    data object Absent : ModelState
    data class Downloading(val progress: Float) : ModelState
    data object Ready : ModelState
    data class Failed(val message: String) : ModelState
}

class ModelStore(context: Context, private val scope: CoroutineScope, private val http: OkHttpClient) {
    private val root = File(context.filesDir, "models")
    private val jobs = mutableMapOf<String, Job>()

    private val _states = MutableStateFlow(CATALOG.associate { it.id to initial(it) })
    val states: StateFlow<Map<String, ModelState>> = _states

    fun dir(model: SttModel) = File(root, model.id)

    fun isReady(model: SttModel) = model.files.all { File(dir(model), it.name).length() == it.bytes }

    private fun initial(model: SttModel) = if (isReady(model)) ModelState.Ready else ModelState.Absent

    private fun set(id: String, state: ModelState) = _states.update { it + (id to state) }

    fun download(model: SttModel) {
        if (jobs[model.id]?.isActive == true) return
        set(model.id, ModelState.Downloading(0f))
        jobs[model.id] = scope.launch(Dispatchers.IO) {
            try {
                val dir = dir(model).apply { mkdirs() }
                var done = model.files.sumOf { minOf(File(dir, it.name).length(), it.bytes) }
                for (file in model.files) {
                    val target = File(dir, file.name)
                    val have = target.length()
                    if (have == file.bytes) continue
                    // Resume a partial file instead of starting the download over.
                    val resume = have in 1 until file.bytes
                    if (!resume && have > 0) {
                        done -= minOf(have, file.bytes)
                        target.delete()
                    }
                    val request = Request.Builder().url(model.url(file))
                        .apply { if (resume) header("Range", "bytes=$have-") }.build()
                    http.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val append = resume && response.code == 206
                        if (resume && !append) done -= have
                        RandomAccessFile(target, "rw").use { out ->
                            if (append) out.seek(have) else out.setLength(0)
                            val source = response.body!!.byteStream()
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                ensureActive()
                                val n = source.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                set(model.id, ModelState.Downloading(done.toFloat() / model.bytes))
                            }
                        }
                    }
                    if (target.length() != file.bytes) error("Incomplete download")
                }
                set(model.id, ModelState.Ready)
            } catch (e: kotlinx.coroutines.CancellationException) {
                set(model.id, initial(model))
                throw e
            } catch (e: Exception) {
                set(model.id, ModelState.Failed(e.message ?: "Download failed"))
            }
        }
    }

    fun cancel(model: SttModel) {
        jobs.remove(model.id)?.cancel()
    }

    fun delete(model: SttModel) {
        cancel(model)
        dir(model).deleteRecursively()
        set(model.id, ModelState.Absent)
    }
}
