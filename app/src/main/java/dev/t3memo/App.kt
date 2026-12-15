package dev.t3memo

import android.app.Application
import dev.t3memo.audio.Recorder
import dev.t3memo.audio.readWav
import dev.t3memo.data.Db
import dev.t3memo.data.Memo
import dev.t3memo.data.MemoStatus
import dev.t3memo.data.Prefs
import dev.t3memo.data.Vault
import dev.t3memo.stt.CATALOG
import dev.t3memo.stt.DEFAULT_MODEL
import dev.t3memo.stt.ModelState
import dev.t3memo.stt.ModelStore
import dev.t3memo.stt.SttModel
import dev.t3memo.stt.Transcriber
import dev.t3memo.t3.T3Client
import dev.t3memo.work.SendWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    lateinit var db: Db
    lateinit var prefs: Prefs
    lateinit var vault: Vault
    lateinit var models: ModelStore
    lateinit var transcriber: Transcriber
    lateinit var t3: T3Client
    val recorder = Recorder(scope)

    override fun onCreate() {
        super.onCreate()
        db = Db.create(this)
        prefs = Prefs(this)
        vault = Vault(this)
        models = ModelStore(this, scope, http)
        transcriber = Transcriber(models)
        t3 = T3Client(http, prefs, vault)

        scope.launch {
            // A transcription cut short by process death starts over.
            db.memos().byStatus(MemoStatus.TRANSCRIBING).forEach { db.memos().upsert(it.copy(status = MemoStatus.RECORDED)) }
            // Memos recorded before any model was ready are transcribed as soon as one is.
            models.states.map { states -> states.count { it.value is ModelState.Ready } }.distinctUntilChanged().collect {
                if (activeModel() != null) db.memos().byStatus(MemoStatus.RECORDED).forEach { transcribe(it.id) }
            }
        }
    }

    /** The chosen model if it is downloaded, else Parakeet v3, else any downloaded model. */
    suspend fun activeModel(): SttModel? {
        val chosen = prefs.get().activeModel
        val ready = CATALOG.filter { models.isReady(it) }
        return ready.firstOrNull { it.id == chosen } ?: ready.firstOrNull { it.id == DEFAULT_MODEL } ?: ready.firstOrNull()
    }

    fun audioFile(id: String) = File(File(filesDir, "audio").apply { mkdirs() }, "$id.wav")

    fun transcribe(id: String) = scope.launch {
        val memo = db.memos().get(id) ?: return@launch
        val model = activeModel() ?: return@launch
        if (memo.status == MemoStatus.TRANSCRIBING) return@launch
        db.memos().upsert(memo.copy(status = MemoStatus.TRANSCRIBING, error = null))
        val result = runCatching {
            transcriber.transcribe(model, withContext(Dispatchers.IO) { readWav(File(memo.audioPath)) })
        }
        val current = db.memos().get(id) ?: return@launch
        val text = result.getOrNull()
        if (text == null) {
            db.memos().upsert(current.copy(status = memo.status, error = result.exceptionOrNull()?.message))
            return@launch
        }
        val settings = prefs.get()
        // Only a first transcription takes the default project; a later one keeps the memo's own.
        val first = memo.status == MemoStatus.RECORDED
        val draft = current.copy(
            text = text, status = MemoStatus.DRAFT,
            projectId = if (first) settings.project?.id else current.projectId,
            projectName = if (first) settings.project?.name else current.projectName,
        )
        db.memos().upsert(draft)
        if (!settings.reviewBeforeSend && text.isNotBlank()) queue(draft)
    }

    suspend fun queue(memo: Memo) {
        db.memos().upsert(memo.copy(status = MemoStatus.QUEUED, error = null))
        SendWorker.enqueue(this, prefs.get().wifiOnly)
    }

    /** Memos queued for one server go back to drafts rather than to a different server. */
    suspend fun unqueue() {
        db.memos().byStatus(MemoStatus.QUEUED).forEach { db.memos().upsert(it.copy(status = MemoStatus.DRAFT, error = null)) }
    }

    suspend fun delete(memo: Memo) {
        File(memo.audioPath).delete()
        db.memos().delete(memo.id)
    }
}
