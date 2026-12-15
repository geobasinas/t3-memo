package dev.t3memo.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.t3memo.App
import dev.t3memo.data.MemoStatus
import dev.t3memo.t3.AuthRequired
import dev.t3memo.t3.ToolError
import java.util.concurrent.TimeUnit

/** Launches every queued memo, oldest first, once the network constraint is met. */
class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as App
        for (queued in app.db.memos().byStatus(MemoStatus.QUEUED)) {
            // Edited or deleted while an earlier memo was sending.
            val memo = app.db.memos().get(queued.id)?.takeIf { it.status == MemoStatus.QUEUED } ?: continue
            try {
                val launched = app.t3.launch(memo)
                if (app.db.memos().get(memo.id) == null) continue
                app.db.memos().upsert(
                    memo.copy(status = MemoStatus.SENT, threadId = launched.threadId, threadLink = launched.link, error = null),
                )
            } catch (e: AuthRequired) {
                app.db.memos().upsert(memo.copy(error = e.message))
                return Result.failure()
            } catch (e: ToolError) {
                app.db.memos().upsert(memo.copy(status = MemoStatus.FAILED, error = e.message))
            } catch (e: Exception) {
                // Host asleep or connection dropped: keep the memo queued and back off.
                app.db.memos().upsert(memo.copy(error = "Host unreachable"))
                return Result.retry()
            }
        }
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context, wifiOnly: Boolean) {
            val request = OneTimeWorkRequestBuilder<SendWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("send", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
