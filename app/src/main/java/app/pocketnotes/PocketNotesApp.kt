package app.pocketnotes

import android.app.Application
import androidx.room.Room
import app.pocketnotes.data.AutoBackup
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.PreviewFetcher
import app.pocketnotes.data.PreviewWorker
import app.pocketnotes.data.Reminders
import app.pocketnotes.data.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class PocketNotesApp : Application() {
    /** For work that belongs to no screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database by lazy { Room.databaseBuilder(this, LinkDatabase::class.java, "links.db").build() }

    val linkDao by lazy { database.links() }

    private val client by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }

    val previewFetcher by lazy { PreviewFetcher(client) }

    val updateChecker by lazy { UpdateChecker(client, installedVersion = BuildConfig.VERSION_NAME) }

    val repository by lazy { LinkRepository(linkDao, database.collections(), requestPreview = { PreviewWorker.enqueue(this, it) }) }

    val backupFiles by lazy { BackupFiles(contentResolver, database.backup(), requestPreview = { PreviewWorker.enqueue(this, it) }) }

    val autoBackup by lazy { AutoBackup(this, backupFiles) }

    val reminders by lazy { Reminders(this, linkDao) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { reminders.keepArmed() }
        scope.launch { autoBackup.checkAtStart() }
    }
}
