package app.pocketnotes

import androidx.room.Room
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.LinkPreview
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.withPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LinkRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(), LinkDatabase::class.java,
    ).build()
    private val requested = mutableListOf<Long>()
    private val repository = LinkRepository(database.links(), database.collections(), requestPreview = { requested += it })

    @After fun close() = database.close()

    @Test fun savingTheSameLinkTwiceKeepsOneCopy() = runTest {
        val first = repository.save(NewLink("https://example.com/a"))
        val second = repository.save(NewLink("https://example.com/a"))
        assertFalse(first.alreadySaved)
        assertTrue(second.alreadySaved)
        assertEquals(first.id, second.id)
        assertEquals(1, repository.links.first().size)
        assertEquals(listOf(first.id), requested)
    }

    @Test fun previewDoesNotOverwriteEdits() = runTest {
        val id = repository.save(NewLink("https://example.com/a")).id
        repository.setTitle(id, "My title")
        repository.setKind(id, LinkKind.RECIPE)
        repository.setNote(id, "For Sunday")
        database.links().edit(id) { it.withPreview(LinkPreview(title = "Theirs", siteName = "Example", kind = LinkKind.ARTICLE)) }
        val link = repository.link(id).first()!!
        assertEquals("My title", link.title)
        assertEquals(LinkKind.RECIPE, link.kind)
        assertEquals("For Sunday", link.note)
        assertEquals("Example", link.siteName)
    }

    @Test fun undoRestoresADeletedLink() = runTest {
        val id = repository.save(NewLink("https://example.com/a")).id
        repository.setDone(id, true)
        val before = repository.link(id).first()!!
        val deleted = repository.delete(id)!!
        assertTrue(repository.links.first().isEmpty())
        repository.restore(deleted)
        assertEquals(before, repository.link(id).first())
    }

    @Test fun aLoadedPreviewIsSavedWithoutFetchingAgain() = runTest {
        val preview = LinkPreview(title = "Dal", kind = LinkKind.RECIPE, ingredients = listOf("Lentils", "Salt"))
        val id = repository.save(NewLink("https://example.com/dal", preview = preview)).id
        repository.toggleIngredient(id, 1)
        val link = repository.link(id).first()!!
        assertEquals("Dal", link.title)
        assertEquals(listOf("Lentils", "Salt"), link.ingredients)
        assertEquals(setOf(1), link.checkedIngredients)
        assertTrue(requested.isEmpty())
    }

    @Test fun deletingACollectionKeepsItsLinks() = runTest {
        val collection = repository.saveCollection(LinkCollection(name = " Cooking "))
        val id = repository.save(NewLink("https://example.com/a", collectionId = collection)).id
        assertEquals("Cooking", repository.collections.first().single().name)
        repository.deleteCollection(collection)
        assertTrue(repository.collections.first().isEmpty())
        assertEquals(null, repository.link(id).first()!!.collectionId)
    }
}
