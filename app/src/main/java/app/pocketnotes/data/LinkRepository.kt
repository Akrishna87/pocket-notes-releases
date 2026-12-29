package app.pocketnotes.data

import kotlinx.coroutines.flow.Flow
import java.text.DateFormat
import java.util.Date

data class SaveResult(val id: Long, val alreadySaved: Boolean)

/** What the save sheet collected. [preview] is null when the page had not loaded yet. */
data class NewLink(
    val url: String,
    val sharedTitle: String? = null,
    val preview: LinkPreview? = null,
    val collectionId: Long? = null,
    val note: String = "",
    val remindAt: Long? = null,
    /** What it was suggested as. It stays that, so a recipe on YouTube is kept with the recipes. */
    val kind: LinkKind? = null,
)

class LinkRepository(
    private val dao: LinkDao,
    private val collectionDao: CollectionDao,
    private val requestPreview: (Long) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    val links: Flow<List<SavedLink>> = dao.observeAll()

    val collections: Flow<List<LinkCollection>> = collectionDao.observeAll()

    fun link(id: Long): Flow<SavedLink?> = dao.observe(id)

    suspend fun isSaved(url: String): Boolean = dao.findByUrl(url) != null

    /** Saves at once with what is known. A missing preview fills in when the network allows. */
    suspend fun save(new: NewLink): SaveResult {
        val site = siteNameOf(new.url)
        val basic = SavedLink(
            url = new.url,
            title = new.sharedTitle?.trim()?.takeIf { it.isNotEmpty() } ?: site,
            siteName = site,
            kind = new.kind ?: guessKind(new.url),
            kindEdited = new.kind != null,
            collectionId = new.collectionId,
            note = new.note.trim(),
            savedAt = now(),
            remindAt = new.remindAt,
        )
        val id = dao.insert(new.preview?.let(basic::withPreview) ?: basic)
        if (id == -1L) return SaveResult(checkNotNull(dao.findByUrl(new.url)).id, alreadySaved = true)
        if (new.preview == null) requestPreview(id)
        return SaveResult(id, alreadySaved = false)
    }

    /** Saves an image that [ImageStore] already holds under [key]. */
    suspend fun saveImage(key: String, title: String, collectionId: Long?, note: String, remindAt: Long?): SaveResult {
        val time = now()
        val id = dao.insert(
            SavedLink(
                url = key,
                imageUrl = key,
                title = title.trim().ifEmpty { "Image, ${DateFormat.getDateInstance().format(Date(time))}" },
                siteName = "Image",
                kind = LinkKind.IMAGE,
                collectionId = collectionId,
                note = note.trim(),
                savedAt = time,
                remindAt = remindAt,
                previewState = PreviewState.READY,
                titleEdited = true,
                kindEdited = true,
            ),
        )
        return if (id == -1L) SaveResult(checkNotNull(dao.findByUrl(key)).id, alreadySaved = true) else SaveResult(id, alreadySaved = false)
    }

    /** Something finished needs no reminder. */
    suspend fun setDone(id: Long, done: Boolean) = dao.edit(id) { it.copy(isDone = done, remindAt = if (done) null else it.remindAt) }

    suspend fun setReminder(id: Long, at: Long?) = dao.edit(id) { it.copy(remindAt = at) }

    suspend fun setCollection(id: Long, collectionId: Long?) = dao.edit(id) { it.copy(collectionId = collectionId) }

    suspend fun toggleIngredient(id: Long, position: Int) = dao.edit(id) {
        val checked = it.checkedIngredients
        it.copy(checkedIngredients = if (position in checked) checked - position else checked + position)
    }

    suspend fun setNote(id: Long, note: String) = dao.edit(id) { it.copy(note = note.trim()) }

    suspend fun setTitle(id: Long, title: String) {
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) dao.edit(id) { if (it.title == trimmed) it else it.copy(title = trimmed, titleEdited = true) }
    }

    suspend fun setKind(id: Long, kind: LinkKind) = dao.edit(id) { it.copy(kind = kind, kindEdited = true) }

    suspend fun retryPreview(id: Long) {
        dao.edit(id) { it.copy(previewState = PreviewState.PENDING) }
        requestPreview(id)
    }

    suspend fun delete(id: Long): SavedLink? = dao.find(id)?.also { dao.delete(id) }

    /** Puts a deleted link back exactly as it was. */
    suspend fun restore(link: SavedLink) {
        dao.insert(link)
        if (link.previewState == PreviewState.PENDING) requestPreview(link.id)
    }

    /** Creates the collection when it has no id yet, and returns its id. */
    suspend fun saveCollection(collection: LinkCollection): Long {
        val named = collection.copy(name = collection.name.trim())
        if (named.id == 0L) return collectionDao.insert(named)
        collectionDao.update(named)
        return named.id
    }

    suspend fun deleteCollection(id: Long) = collectionDao.delete(id)
}
