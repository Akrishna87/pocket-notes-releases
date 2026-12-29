package app.pocketnotes

import android.net.Uri
import androidx.room.Room
import app.pocketnotes.data.Backup
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.PreviewState
import app.pocketnotes.data.RestoreResult
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.UnreadableBackupException
import app.pocketnotes.data.parseBackup
import app.pocketnotes.data.toJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class BackupTest {
    @get:Rule val folder = TemporaryFolder()

    private inner class Phone {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LinkDatabase::class.java).build()
        val requested = mutableListOf<Long>()
        val repository = LinkRepository(database.links(), database.collections(), requestPreview = {})
        val images = ImageStore(RuntimeEnvironment.getApplication().contentResolver, folder.newFolder())
        val files = BackupFiles(RuntimeEnvironment.getApplication().contentResolver, database.backup(), images) { requested += it }
        suspend fun links() = repository.links.first()
        suspend fun collections() = repository.collections.first()
    }

    private val old by lazy { Phone() }
    private val new by lazy { Phone() }

    @After fun close() {
        old.database.close()
        new.database.close()
    }

    private val dal = SavedLink(
        url = "https://example.com/dal?a=1&b=2", title = "Dal \"tadka\"\nदाल 🍲", description = "Good", siteName = "Example",
        imageUrl = "https://example.com/dal.jpg", author = "Asha", durationMinutes = 40, kind = LinkKind.RECIPE, note = "For Sunday",
        isDone = true, ingredients = listOf("Lentils, 1 cup", "Salt"), checkedIngredients = setOf(1), savedAt = 1_700_000_000_000,
        previewState = PreviewState.READY, titleEdited = true, kindEdited = true,
    )

    @Test fun everythingComesBackOnAnEmptyPhone() = runTest {
        val file = Uri.fromFile(folder.newFile())
        old.repository.deleteCollection(old.repository.saveCollection(LinkCollection(name = "Gone"))) // So ids differ.
        val cooking = old.repository.saveCollection(LinkCollection(name = "Cooking"))
        old.repository.saveCollection(LinkCollection(name = "Empty"))
        old.database.links().insert(dal.copy(collectionId = cooking))
        // Saved in the same moment: the order must survive too.
        listOf("a", "b", "c").forEach { old.database.links().insert(SavedLink(url = "https://example.com/$it", title = it, siteName = "x", kind = LinkKind.OTHER, savedAt = 5)) }

        assertEquals(4, old.files.backUp(file))
        assertEquals(RestoreResult(added = 4, alreadyHere = 0), new.files.restore(file))

        assertEquals(listOf("Cooking", "Empty"), new.collections().map { it.name })
        assertEquals(old.links().map { it.url }, new.links().map { it.url })
        val restored = new.links().first()
        assertEquals(dal.copy(id = restored.id, collectionId = new.collections().first().id), restored)
        assertEquals(new.links().drop(1).map { it.id }.toSet(), new.requested.toSet())
    }

    @Test fun restoringKeepsWhatIsAlreadyHere() = runTest {
        val file = Uri.fromFile(folder.newFile())
        val oldCooking = old.repository.saveCollection(LinkCollection(name = "Cooking"))
        old.repository.save(NewLink("https://example.com/a", note = "old", collectionId = oldCooking))
        old.repository.save(NewLink("https://example.com/b", collectionId = oldCooking))
        old.files.backUp(file)

        new.repository.saveCollection(LinkCollection(name = "Travel"))
        val newCooking = new.repository.saveCollection(LinkCollection(name = "Cooking"))
        new.repository.save(NewLink("https://example.com/a", note = "new"))
        assertEquals(RestoreResult(added = 1, alreadyHere = 1), new.files.restore(file))
        assertEquals(RestoreResult(added = 0, alreadyHere = 2), new.files.restore(file))

        val links = new.links().associateBy { it.url }
        assertEquals("new", links.getValue("https://example.com/a").note)
        assertEquals(null, links.getValue("https://example.com/a").collectionId)
        assertEquals(newCooking, links.getValue("https://example.com/b").collectionId)
        assertEquals(listOf("Travel", "Cooking"), new.collections().map { it.name })
    }

    @Test fun collectionsWithTheSameNameStaySeparate() = runTest {
        val backup = Backup(
            listOf(LinkCollection(1, "Read"), LinkCollection(2, "Read")),
            listOf(dal.copy(url = "https://example.com/1", collectionId = 1), dal.copy(url = "https://example.com/2", collectionId = 2)),
        )
        repeat(2) { new.database.backup().merge(backup) }
        assertEquals(2, new.collections().size)
        assertEquals(2, new.links().map { it.collectionId }.distinct().size)
    }

    @Test fun aSmallerBackupReplacesALargerFile() = runTest {
        val file = folder.newFile().apply { writeText("x".repeat(100_000)) }
        old.repository.save(NewLink("https://example.com/a"))
        old.files.backUp(Uri.fromFile(file))
        assertEquals(1, parseBackup(file.readText()).links.size)
    }

    @Test fun otherFilesAreRefused() {
        val whole = Backup(emptyList(), listOf(dal)).toJson()
        listOf("", "hello", "{}", "[]", whole.dropLast(20)).forEach {
            assertFalse(assertThrows(UnreadableBackupException::class.java) { parseBackup(it) }.fromNewerApp)
        }
        val newer = """{"app":"Pocket Notes","format":2}"""
        assertTrue(assertThrows(UnreadableBackupException::class.java) { parseBackup(newer) }.fromNewerApp)
    }

    @Test fun onlyWebAddressesAreLetIn() {
        val backup = Backup(emptyList(), listOf(dal.copy(url = "intent://x"), dal.copy(imageUrl = "file:///data/secret")))
        val link = parseBackup(backup.toJson()).links.single()
        assertEquals(dal.url, link.url)
        assertEquals(null, link.imageUrl)
    }
}
