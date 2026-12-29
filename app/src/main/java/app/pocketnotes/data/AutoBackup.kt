package app.pocketnotes.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pocketnotes.PocketNotesApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.TimeUnit

/** [failed] is set when the app could not write to [place] any more, for example because the file was deleted. */
data class AutoBackupState(val place: Uri? = null, val lastBackupAt: Long? = null, val failed: Boolean = false) {
    val isOn get() = place != null
}

/** Replaces one backup file, at a place the person picked, every day. */
class AutoBackup(
    private val context: Context,
    private val files: BackupFiles,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver
    private val oneAtATime = Mutex()
    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()

    /**
     * Backs up at once, so a place that does not work is found out now. Returns how many links were backed up.
     * With nothing saved yet, a backup that is already in the file is kept, because the person may still want to restore it.
     * Throws [IOException], and keeps the earlier place, when this one does not work.
     */
    suspend fun turnOn(place: Uri): Int = oneAtATime.withLock {
        val before = _state.value.place
        try {
            resolver.takePersistableUriPermission(place, ACCESS)
        } catch (e: SecurityException) {
            throw IOException(e)
        }
        val count = try {
            files.backUp(place, keepIfEmpty = true)
        } catch (e: IOException) {
            if (place != before) release(place)
            throw e
        }
        if (before != null && before != place) release(before)
        store(AutoBackupState(place, lastBackupAt = now().takeIf { count > 0 }))
        AutoBackupWorker.schedule(context)
        count
    }

    /** The backup file stays where it is. */
    suspend fun turnOff() = oneAtATime.withLock {
        AutoBackupWorker.cancel(context)
        _state.value.place?.let(::release)
        store(AutoBackupState())
    }

    /** Never replaces a backup with an empty one, because then there is nothing left to restore. */
    suspend fun backUpNow() = oneAtATime.withLock {
        val state = _state.value
        val place = state.place ?: return@withLock
        if (files.backUp(place, skipIfEmpty = true) > 0) store(state.copy(lastBackupAt = now(), failed = false))
    }

    suspend fun markFailed() = oneAtATime.withLock {
        if (_state.value.isOn) store(_state.value.copy(failed = true))
    }

    /** Android can copy this setting to a new phone, but not the schedule or the access to the file. */
    suspend fun checkAtStart() {
        val place = _state.value.place ?: return
        AutoBackupWorker.schedule(context)
        if (resolver.persistedUriPermissions.none { it.uri == place && it.isWritePermission }) markFailed()
    }

    private fun release(place: Uri) {
        try {
            resolver.releasePersistableUriPermission(place, ACCESS)
        } catch (_: SecurityException) {
            // Access was already gone.
        }
    }

    private fun load() = AutoBackupState(
        place = prefs.getString(PLACE, null)?.toUri(),
        lastBackupAt = prefs.getLong(LAST, 0).takeIf { it != 0L },
        failed = prefs.getBoolean(FAILED, false),
    )

    private fun store(state: AutoBackupState) {
        prefs.edit {
            clear()
            if (state.place != null) putString(PLACE, state.place.toString())
            if (state.lastBackupAt != null) putLong(LAST, state.lastBackupAt)
            putBoolean(FAILED, state.failed)
        }
        _state.value = state
    }

    private companion object {
        const val PLACE = "place"
        const val LAST = "last"
        const val FAILED = "failed"
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val autoBackup = (applicationContext as PocketNotesApp).autoBackup
        return try {
            autoBackup.backUpNow()
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < MAX_RETRIES) return Result.retry()
            autoBackup.markFailed()
            Result.success() // It tries again tomorrow.
        }
    }

    companion object {
        private const val NAME = "auto-backup"
        private const val MAX_RETRIES = 3

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
