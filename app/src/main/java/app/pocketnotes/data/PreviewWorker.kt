package app.pocketnotes.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.pocketnotes.PocketNotesApp
import java.io.IOException
import java.util.concurrent.TimeUnit

class PreviewWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PocketNotesApp
        val id = inputData.getLong(KEY_ID, 0)
        val link = app.linkDao.find(id) ?: return Result.success()
        return try {
            val preview = app.previewFetcher.fetch(link.url)
            app.linkDao.edit(id) { it.withPreview(preview) }
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else giveUp(app, id)
        } catch (_: NoPreviewException) {
            giveUp(app, id)
        }
    }

    private suspend fun giveUp(app: PocketNotesApp, id: Long): Result {
        app.linkDao.edit(id) { it.copy(previewState = PreviewState.FAILED) }
        return Result.failure()
    }

    companion object {
        private const val KEY_ID = "id"
        private const val MAX_RETRIES = 3

        fun enqueue(context: Context, id: Long) {
            val request = OneTimeWorkRequestBuilder<PreviewWorker>()
                .setInputData(workDataOf(KEY_ID to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("preview-$id", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
