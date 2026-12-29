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

/** Saves one article for reading offline. */
class ArticleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PocketNotesApp
        val link = app.linkDao.find(inputData.getLong(KEY_ID, 0)) ?: return Result.success()
        return try {
            app.offlineArticles.save(link)
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < MAX_RETRIES) return Result.retry()
            app.offlineArticles.giveUp(link.id)
            Result.failure()
        }
    }

    companion object {
        private const val KEY_ID = "id"
        private const val MAX_RETRIES = 4

        fun enqueue(context: Context, id: Long) {
            val request = OneTimeWorkRequestBuilder<ArticleWorker>()
                .setInputData(workDataOf(KEY_ID to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("article-$id", ExistingWorkPolicy.KEEP, request)
        }
    }
}
