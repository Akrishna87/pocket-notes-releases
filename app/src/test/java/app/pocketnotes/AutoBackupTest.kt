package app.pocketnotes

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.WorkManager
import app.pocketnotes.data.AutoBackup
import app.pocketnotes.data.AutoBackupState
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.parseBackup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class AutoBackupTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Context = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder(context, LinkDatabase::class.java).build()
    private val repository = LinkRepository(database.links(), database.collections(), requestPreview = {})
    private val files = BackupFiles(context.contentResolver, database.backup(), ImageStore(context.contentResolver, File(context.filesDir, "images"))) {}
    private val autoBackup by lazy { AutoBackup(context, files, now = { 42 }) }

    @Before fun start() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(context, Configuration.Builder().build())
    }

    @After fun close() = database.close()

    private fun saved(file: File) = parseBackup(file.readText()).links.map { it.url }

    @Test fun laterLinksReachTheSameFileAndTheSettingIsRemembered() = runTest {
        val file = folder.newFile()
        repository.save(NewLink("https://example.com/a"))
        assertEquals(1, autoBackup.turnOn(Uri.fromFile(file)))
        repository.save(NewLink("https://example.com/b"))
        autoBackup.backUpNow()
        assertEquals(setOf("https://example.com/a", "https://example.com/b"), saved(file).toSet())
        assertEquals(AutoBackupState(Uri.fromFile(file), lastBackupAt = 42), AutoBackup(context, files).state.value)

        autoBackup.turnOff()
        repository.save(NewLink("https://example.com/c"))
        autoBackup.backUpNow()
        assertEquals(2, saved(file).size)
        assertFalse(AutoBackup(context, files).state.value.isOn)
    }

    @Test fun anEmptyAppDoesNotWipeTheBackup() = runTest {
        val file = folder.newFile()
        val id = repository.save(NewLink("https://example.com/a")).id
        autoBackup.turnOn(Uri.fromFile(file))
        repository.delete(id)
        assertTrue(repository.links.first().isEmpty())
        autoBackup.backUpNow()
        assertEquals(listOf("https://example.com/a"), saved(file))
    }

    @Test fun itCanBeTurnedOnBeforeAnythingIsSaved() = runTest {
        val file = folder.newFile()
        assertEquals(0, autoBackup.turnOn(Uri.fromFile(file)))
        assertEquals(AutoBackupState(Uri.fromFile(file)), autoBackup.state.value)
        assertTrue(saved(file).isEmpty()) // Already a backup that can be restored.
        repository.save(NewLink("https://example.com/a"))
        autoBackup.backUpNow()
        assertEquals(listOf("https://example.com/a"), saved(file))
    }

    @Test fun turningItOnInAnEmptyAppKeepsTheBackupInThatFile() = runTest {
        val file = folder.newFile()
        val id = repository.save(NewLink("https://example.com/a")).id
        autoBackup.turnOn(Uri.fromFile(file))
        autoBackup.turnOff()
        repository.delete(id)
        assertEquals(0, autoBackup.turnOn(Uri.fromFile(file)))
        assertEquals(listOf("https://example.com/a"), saved(file))
    }

    @Test fun aPlaceThatDoesNotWorkChangesNothing() = runTest {
        repository.save(NewLink("https://example.com/a"))
        val good = Uri.fromFile(folder.newFile())
        autoBackup.turnOn(good)
        try {
            autoBackup.turnOn(Uri.fromFile(File(folder.root, "missing/file.json")))
            fail("It should not have worked")
        } catch (_: IOException) {
        }
        assertEquals(good, autoBackup.state.value.place)
        assertFalse(autoBackup.state.value.failed)
    }

    @Test fun aLostPlaceIsReportedUntilABackupWorks() = runTest {
        val file = folder.newFile()
        repository.save(NewLink("https://example.com/a"))
        autoBackup.turnOn(Uri.fromFile(file))
        autoBackup.markFailed()
        assertTrue(AutoBackup(context, files).state.value.failed)
        autoBackup.backUpNow()
        assertFalse(autoBackup.state.value.failed)
    }
}
