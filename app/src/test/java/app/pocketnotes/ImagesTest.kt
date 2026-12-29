package app.pocketnotes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.Room
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.RestoreResult
import app.pocketnotes.data.UnreadableBackupException
import app.pocketnotes.data.parseBackup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class ImagesTest {
    @get:Rule val folder = TemporaryFolder()
    private val resolver = RuntimeEnvironment.getApplication().contentResolver

    private inner class Phone {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LinkDatabase::class.java).build()
        val repository = LinkRepository(database.links(), database.collections(), requestPreview = { fail("Images have no preview") })
        val place = folder.newFolder()
        val images = ImageStore(resolver, place)
        val files = BackupFiles(resolver, database.backup(), images) {}
        suspend fun saved() = repository.links.first()
        suspend fun save(key: String, title: String = "") = repository.saveImage(key, title, null, "", null)
    }

    private val old by lazy { Phone() }
    private val new by lazy { Phone() }

    @After fun close() {
        old.database.close()
        new.database.close()
    }

    private fun png(width: Int, height: Int, color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun shared(bytes: ByteArray): Uri = Uri.parse("content://chat/${bytes.contentHashCode()}").also { uri ->
        shadowOf(resolver).registerInputStreamSupplier(uri) { bytes.inputStream() }
    }

    @Test fun theSameImageIsSavedOnceAndKeptAsItIs() = runTest {
        val bytes = png(40, 30, 0xFF00FF00.toInt())
        val key = old.images.add(shared(bytes))
        assertEquals(key, old.images.add(shared(bytes)))
        assertFalse(old.save(key, " Market close ").alreadySaved)
        assertTrue(old.save(key).alreadySaved)
        assertArrayEquals(bytes, old.images.file(key).readBytes())
        val image = old.saved().single()
        assertEquals("Market close", image.title)
        assertEquals(LinkKind.IMAGE, image.kind)
    }

    @Test fun largePhotosAreMadeSmaller() = runTest {
        val key = old.images.add(shared(png(6000, 4000, 0xFF123456.toInt())))
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(old.images.file(key).path, size)
        assertTrue("${size.outWidth} x ${size.outHeight}", size.outWidth in 1500..3100)
        assertEquals(1.5, size.outWidth.toDouble() / size.outHeight, 0.01)
    }

    @Test fun otherFilesAreRefused() = runTest {
        listOf(shared("not an image".toByteArray()), Uri.fromFile(folder.newFile().apply { writeBytes(png(9, 9, -1)) })).forEach {
            try {
                old.images.add(it)
                fail("It should not have worked")
            } catch (_: IOException) {
            }
        }
        assertEquals(0, old.place.listFiles()!!.size)
    }

    @Test fun imagesComeBackFromABackup() = runTest {
        val backup = folder.newFile()
        val key = old.images.add(shared(png(40, 30, -1)))
        old.save(key, "Chart")
        old.database.links().insert(old.saved().single().copy(id = 0, url = "https://example.com/a", kind = LinkKind.ARTICLE))
        assertEquals(2, old.files.backUp(Uri.fromFile(backup)))

        assertEquals(RestoreResult(added = 2, alreadyHere = 0), new.files.restore(Uri.fromFile(backup)))
        assertArrayEquals(old.images.file(key).readBytes(), new.images.file(key).readBytes())
        assertEquals("Chart", new.saved().first { it.kind == LinkKind.IMAGE }.title)

        // Android's own copy to a new phone may bring the entry without its file.
        new.images.file(key).delete()
        assertEquals(RestoreResult(added = 0, alreadyHere = 2), new.files.restore(Uri.fromFile(backup)))
        assertTrue(new.images.file(key).exists())
    }

    @Test fun halfABackupChangesNothing() = runTest {
        val backup = folder.newFile()
        repeat(3) { old.save(old.images.add(shared(png(400 + it, 300, -1)))) }
        old.files.backUp(Uri.fromFile(backup))
        val whole = backup.readBytes()
        listOf(whole.size / 10, whole.size / 3, whole.size / 2, whole.size * 2 / 3).forEach { length ->
            backup.writeBytes(whole.copyOf(length))
            try {
                new.files.restore(Uri.fromFile(backup))
                fail("It should not have worked")
            } catch (_: UnreadableBackupException) {
            }
        }
        assertTrue(new.saved().isEmpty())
        assertEquals(0, new.place.listFiles()!!.size)
    }

    @Test fun aBackupWithoutImagesStaysReadableByOlderVersions() = runTest {
        val backup = folder.newFile()
        val database = old.database
        LinkRepository(database.links(), database.collections(), requestPreview = {}).save(NewLink("https://example.com/a"))
        old.files.backUp(Uri.fromFile(backup))
        assertEquals(1, parseBackup(backup.readText()).links.size)
    }

    @Test fun onlyOldUnusedImagesAreDropped() = runTest {
        val (used, unused, recent) = (1..3).map { old.images.add(shared(png(40, it, -1))) }
        listOf(used, unused).forEach { old.images.file(it).setLastModified(1_000_000) }
        old.images.tidy(setOf(used))
        assertEquals(listOf(true, false, true), listOf(used, unused, recent).map { File(old.images.file(it).path).exists() })
    }
}
