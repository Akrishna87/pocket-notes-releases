package app.pocketnotes

import android.app.Application
import androidx.room.Room
import app.pocketnotes.data.ArticleWorker
import app.pocketnotes.data.AutoBackup
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.OfflineArticles
import app.pocketnotes.data.PreviewFetcher
import app.pocketnotes.data.PreviewWorker
import app.pocketnotes.data.Reminders
import app.pocketnotes.data.SiteLogos
import app.pocketnotes.data.SuggestionStore
import app.pocketnotes.data.UpdateChecker
import app.pocketnotes.data.isImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class PocketNotesApp : Application() {
    /** For work that belongs to no screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database by lazy { Room.databaseBuilder(this, LinkDatabase::class.java, "links.db").build() }

    val linkDao by lazy { database.links() }

    private val client by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }

    val previewFetcher by lazy { PreviewFetcher(client) }

    val siteLogos by lazy { SiteLogos(File(cacheDir, "logos"), previewFetcher) }

    val updateChecker by lazy { UpdateChecker(client, installedVersion = BuildConfig.VERSION_NAME) }

    val suggestions by lazy { SuggestionStore(this, read = SuggestionStore.reader(client)) }

    val repository by lazy { LinkRepository(linkDao, database.collections(), requestPreview = { PreviewWorker.enqueue(this, it) }) }

    val images by lazy { ImageStore(contentResolver, ImageStore.folder(this)) }

    val backupFiles by lazy { BackupFiles(contentResolver, database.backup(), images, requestPreview = { PreviewWorker.enqueue(this, it) }) }

    val autoBackup by lazy { AutoBackup(this, backupFiles) }

    val offlineArticles by lazy { OfflineArticles(File(noBackupFilesDir, "articles"), previewFetcher) { ArticleWorker.enqueue(this, it) } }

    val reminders by lazy { Reminders(this, linkDao) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { reminders.keepArmed() }
        scope.launch { offlineArticles.keepSaved(repository.links) }
        scope.launch { images.tidy(repository.links.first().filter { it.isImage }.mapTo(mutableSetOf()) { it.url }) }
        scope.launch { autoBackup.checkAtStart() }
    }
}
