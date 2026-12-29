package app.pocketnotes.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.pocketnotes.PocketNotesApp
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkPreview
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.NoPreviewException
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.findUrl
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class Draft(
    val text: String = "",
    val sharedTitle: String? = null,
    val url: String? = null,
    val preview: LinkPreview? = null,
    /** Keys of the images to save. Then there is no link. */
    val images: List<String> = emptyList(),
    /** What the person calls the images. */
    val title: String = "",
    val problem: String? = null,
    val looking: Boolean = false,
    val alreadySaved: Boolean = false,
    val collectionId: Long? = null,
    val note: String = "",
    val remindAt: Long? = null,
    val saving: Boolean = false,
) {
    val canSave get() = (url != null || images.isNotEmpty() && !looking) && !alreadySaved && !saving
    val isEmpty get() = url == null && images.isEmpty()
}

/** Backs the save sheet, both inside the app and when another app shares a link or images. */
class SaveViewModel(
    private val repository: LinkRepository,
    private val images: ImageStore,
    private val fetchPreview: suspend (String) -> LinkPreview,
) : ViewModel() {
    private val _draft = MutableStateFlow(Draft())
    val draft = _draft.asStateFlow()
    val collections = repository.collections.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var lookup: Job? = null

    fun start(text: String = "", sharedTitle: String? = null, collectionId: Long? = null) {
        lookup?.cancel()
        _draft.value = Draft(sharedTitle = sharedTitle, collectionId = collectionId)
        // A shared message may hold more than the link, so show only the link.
        setText(findUrl(text) ?: text)
    }

    fun setText(text: String) {
        val url = findUrl(text)
        if (url == _draft.value.url) return _draft.update { it.copy(text = text) }
        lookup?.cancel()
        _draft.update { it.copy(text = text, url = url, preview = null, looking = url != null, alreadySaved = false) }
        if (url != null) lookup = viewModelScope.launch { lookUp(url) }
    }

    /** Starts anew with images that another app shared. */
    fun startImages(from: List<Uri>, note: String = "") {
        _draft.value = Draft(note = note.trim())
        addImages(from)
    }

    /** Takes these images in place of what the sheet held, and keeps the note, collection and reminder. */
    fun addImages(from: List<Uri>) {
        if (from.isEmpty()) return
        lookup?.cancel()
        _draft.update { it.copy(text = "", url = null, preview = null, sharedTitle = null, images = emptyList(), alreadySaved = false, problem = null, looking = true) }
        lookup = viewModelScope.launch {
            val kept = from.take(MAX_IMAGES).mapNotNull {
                try {
                    images.add(it)
                } catch (_: IOException) {
                    null
                }
            }.distinct()
            val saved = kept.filter { repository.isSaved(it) }
            val problem = when {
                kept.isEmpty() -> "That image couldn't be opened. Try another."
                from.size > MAX_IMAGES -> "Only the first $MAX_IMAGES images are here."
                else -> null
            }
            _draft.update { it.copy(images = kept, looking = false, alreadySaved = kept.isNotEmpty() && saved.size == kept.size, problem = problem) }
        }
    }

    fun setTitle(title: String) = _draft.update { it.copy(title = title) }

    fun setCollection(id: Long?) = _draft.update { it.copy(collectionId = id) }

    fun setNote(note: String) = _draft.update { it.copy(note = note) }

    fun setReminder(at: Long?) = _draft.update { it.copy(remindAt = at) }

    fun createCollection(collection: LinkCollection) {
        viewModelScope.launch { setCollection(repository.saveCollection(collection)) }
    }

    /** Calls back with what to tell the person. */
    fun save(onSaved: (message: String) -> Unit) {
        val draft = _draft.value
        if (!draft.canSave) return
        _draft.update { it.copy(saving = true) }
        lookup?.cancel()
        viewModelScope.launch {
            val newImages = if (draft.url != null) {
                repository.save(NewLink(draft.url, draft.sharedTitle, draft.preview, draft.collectionId, draft.note, draft.remindAt))
                0
            } else {
                // The newest is listed first, so save the last one first. Some may be here already.
                draft.images.asReversed().count { !repository.saveImage(it, draft.title, draft.collectionId, draft.note, draft.remindAt).alreadySaved }
            }
            onSaved(savedMessage(collections.value.find { it.id == draft.collectionId }?.name, newImages))
        }
    }

    private suspend fun lookUp(url: String) {
        if (repository.isSaved(url)) return _draft.update { it.copy(looking = false, alreadySaved = true) }
        delay(TYPING_PAUSE_MS)
        val preview = try {
            fetchPreview(url)
        } catch (_: IOException) {
            null // Saving still works. The preview is fetched again in the background.
        } catch (_: NoPreviewException) {
            null
        }
        _draft.update { it.copy(looking = false, preview = preview) }
    }

    companion object {
        private const val TYPING_PAUSE_MS = 350L
        const val MAX_IMAGES = 20

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PocketNotesApp
                SaveViewModel(app.repository, app.images, app.previewFetcher::fetch)
            }
        }
    }
}
