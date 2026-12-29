package app.pocketnotes.ui

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import app.pocketnotes.PocketNotesApp
import app.pocketnotes.data.AutoBackup
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.ArticleBlock
import app.pocketnotes.data.LINKS_TO_LEARN_FROM
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.Language
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.OfflineArticles
import app.pocketnotes.data.OfflineState
import app.pocketnotes.data.Place
import app.pocketnotes.data.RestoreResult
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.Suggestion
import app.pocketnotes.data.SuggestionStore
import app.pocketnotes.data.UnreadableBackupException
import app.pocketnotes.data.UpdateChecker
import app.pocketnotes.data.UpdateStatus
import app.pocketnotes.data.arrangeSuggestions
import app.pocketnotes.data.canBeOffline
import app.pocketnotes.data.isImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

/** Everything saved. [loaded] is false until the first read, so an empty state never flashes at launch. */
data class Library(
    val links: List<SavedLink> = emptyList(),
    val collections: List<LinkCollection> = emptyList(),
    private val offline: Map<Long, OfflineState> = emptyMap(),
    val loaded: Boolean = false,
) {
    fun offlineState(link: SavedLink): OfflineState? = offline[link.id].takeIf { link.canBeOffline }
    fun isOffline(link: SavedLink) = offlineState(link) == OfflineState.SAVED
    fun link(id: Long) = links.find { it.id == id }
    fun collection(id: Long?) = collections.find { it.id == id }
    fun inCollection(id: Long) = links.filter { it.collectionId == id }
}

fun List<SavedLink>.matching(query: String, kind: LinkKind?): List<SavedLink> {
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }
    return filter { link ->
        (kind == null || link.kind == kind) && words.all { word ->
            sequenceOf(link.title, link.siteName, link.note, link.author, link.description, link.url.takeUnless { link.isImage }, link.kind.style.plural)
                .any { it != null && word in it.lowercase() }
        }
    }
}

class PocketNotesViewModel(private val repository: LinkRepository, private val articles: OfflineArticles, private val backupFiles: BackupFiles, private val autoBackup: AutoBackup, private val updates: UpdateChecker, private val suggestions: SuggestionStore) : ViewModel() {
    val library: StateFlow<Library> = combine(repository.links, repository.collections, articles.states) { links, collections, offline -> Library(links, collections, offline, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Library())

    /** The links as they were when Suggestions was opened, so that saving one does not shuffle the list under the finger. */
    private val linksAtOpening = MutableStateFlow<List<SavedLink>?>(null)

    private val arranged = combine(suggestions.state, linksAtOpening) { state, links ->
        val saved = links.orEmpty()
        val savedUrls = saved.mapTo(mutableSetOf()) { it.url }
        state to if (links == null) emptyList() else arrangeSuggestions(suggestions.bySource(state), saved).filter { it.url !in savedUrls }
    }

    val suggestionList: StateFlow<SuggestionList> = combine(arranged, linksAtOpening, repository.links) { (state, items), atOpening, links ->
        SuggestionList(
            state.kinds, items,
            savedIds = links.associate { it.url to it.id },
            personal = atOpening.orEmpty().size >= LINKS_TO_LEARN_FROM,
            loading = state.loading,
            taste = tasteSummary(state.languages, state.place),
            hasSources = suggestions.hasSources(state),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SuggestionList())

    val suggestionState = suggestions.state

    fun setTaste(languages: Set<Language>, place: Place) = suggestions.setTaste(languages, place)

    /** Called whenever the Suggestions screen comes to the front. */
    fun refreshSuggestions(force: Boolean) = run {
        linksAtOpening.value = repository.links.first().filterNot { it.isImage }
        suggestions.refresh(force)
    }

    fun setSuggestedKind(kind: LinkKind, wanted: Boolean) {
        suggestions.setKind(kind, wanted)
        if (wanted) run { suggestions.refresh() }
    }

    fun saveSuggestion(suggestion: Suggestion, onSaved: () -> Unit) = run {
        repository.save(NewLink(suggestion.url, sharedTitle = suggestion.title, kind = suggestion.kind))
        onSaved()
    }

    fun setDone(id: Long, done: Boolean) = run { repository.setDone(id, done) }
    fun setCollection(id: Long, collectionId: Long?) = run { repository.setCollection(id, collectionId) }
    fun setKind(id: Long, kind: LinkKind) = run { repository.setKind(id, kind) }
    fun setTitle(id: Long, title: String) = run { repository.setTitle(id, title) }
    fun setNote(id: Long, note: String) = run { repository.setNote(id, note) }
    fun setReminder(id: Long, at: Long?) = run { repository.setReminder(id, at) }
    fun toggleIngredient(id: Long, position: Int) = run { repository.toggleIngredient(id, position) }
    fun retryPreview(id: Long) = run {
        repository.retryPreview(id)
        articles.retry(id)
    }
    fun retryArticle(id: Long) = articles.retry(id)
    suspend fun article(id: Long): List<ArticleBlock>? = articles.read(id)
    fun restore(link: SavedLink) = run { repository.restore(link) }
    fun deleteCollection(id: Long) = run { repository.deleteCollection(id) }
    fun saveCollection(collection: LinkCollection, onSaved: (Long) -> Unit = {}) = run { onSaved(repository.saveCollection(collection)) }
    fun delete(id: Long, onDeleted: (SavedLink) -> Unit) = run { repository.delete(id)?.let(onDeleted) }

    private val _linkToOpen = MutableStateFlow<Long?>(null)

    /** The link of a tapped reminder, until it is on screen. */
    val linkToOpen = _linkToOpen.asStateFlow()

    fun openLink(id: Long) {
        _linkToOpen.value = id
    }

    fun linkOpened() {
        _linkToOpen.value = null
    }

    private val _updateStatus = MutableStateFlow<UpdateStatus?>(null)
    private val updateNoticeHidden = MutableStateFlow(false)
    private var lastUpdateCheck: Long? = null

    /** Null until it is known. */
    val updateStatus = _updateStatus.asStateFlow()

    /** The update to announce on the Links screen. "Later" hides it until the app is next started. */
    val updateNotice = combine(_updateStatus, updateNoticeHidden) { status, hidden ->
        (status as? UpdateStatus.Available)?.update?.takeUnless { hidden }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun hideUpdateNotice() {
        updateNoticeHidden.value = true
    }

    /** Called whenever the app comes to the front, and asks at most every few hours once it has an answer. */
    fun checkForUpdate() {
        val now = SystemClock.elapsedRealtime()
        if (lastUpdateCheck?.let { now - it < UPDATE_CHECK_INTERVAL_MS } == true) return
        lastUpdateCheck = now
        run { updates.check().let { if (it != null) _updateStatus.value = it else lastUpdateCheck = null } }
    }

    private val _backupMessage = MutableStateFlow<String?>(null)

    /** How the last backup or restore went, until it has been shown. */
    val backupMessage = _backupMessage.asStateFlow()

    fun backupMessageShown() {
        _backupMessage.value = null
    }

    fun nothingToBackUp() {
        _backupMessage.value = "Nothing to back up yet. Save a link or image first."
    }

    fun backUp(to: Uri) = run {
        _backupMessage.value = try {
            "Backed up ${countItems(backupFiles.backUp(to))}"
        } catch (_: IOException) {
            "The backup couldn't be saved. Try another place."
        }
    }

    val autoBackupState = autoBackup.state

    fun turnOnAutoBackup(place: Uri) = run {
        _backupMessage.value = try {
            when (val count = autoBackup.turnOn(place)) {
                0 -> "Automatic backup is on. It starts once you save something."
                else -> "Automatic backup is on. Backed up ${countItems(count)}."
            }
        } catch (_: IOException) {
            "The app can't back up to that place. Try another."
        }
    }

    fun turnOffAutoBackup() = run {
        autoBackup.turnOff()
        _backupMessage.value = "Automatic backup is off. Your last backup file is still there."
    }

    fun restoreBackup(from: Uri) = run {
        _backupMessage.value = try {
            restoredMessage(backupFiles.restore(from))
        } catch (_: IOException) {
            "That file couldn't be opened. Try again."
        } catch (e: UnreadableBackupException) {
            if (e.fromNewerApp) "Update Pocket Notes to restore this backup" else "That file isn't a Pocket Notes backup"
        }
    }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PocketNotesApp
                PocketNotesViewModel(app.repository, app.offlineArticles, app.backupFiles, app.autoBackup, app.updateChecker, app.suggestions)
            }
        }
    }
}

fun restoredMessage(result: RestoreResult): String = when {
    result.added == 0 && result.alreadyHere == 0 -> "That backup has nothing in it"
    result.added == 0 -> "Everything in that backup is already here"
    result.alreadyHere == 0 -> "Restored ${countItems(result.added)}"
    else -> "Restored ${countItems(result.added)}. ${result.alreadyHere} already here."
}
