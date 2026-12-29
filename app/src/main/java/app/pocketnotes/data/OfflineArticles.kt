package app.pocketnotes.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.File
import java.io.IOException

enum class OfflineState {
    SAVED,

    /** The page could not be read, or holds no article to keep. */
    UNAVAILABLE,
}

/** Blogs often do not say that a page is an article, so links of no known type are tried too. */
val SavedLink.canBeOffline: Boolean get() = kind == LinkKind.ARTICLE || kind == LinkKind.OTHER

/**
 * Keeps the text and pictures of articles in one folder per link, named after its id. The files stay out of the
 * database and out of backups, because they can always be fetched again.
 */
class OfflineArticles(private val folder: File, private val fetcher: PreviewFetcher, private val request: (Long) -> Unit) {
    private val _states = MutableStateFlow<Map<Long, OfflineState>>(emptyMap())

    /** A link that is not in here has not been tried yet. */
    val states = _states.asStateFlow()

    /** Asks once per run of the app for every unread article that is not here yet. */
    suspend fun keepSaved(links: Flow<List<SavedLink>>) {
        val requested = mutableSetOf<Long>()
        var tidied = false
        links.collect { all ->
            if (!tidied) {
                // Only at the start, so that undoing a delete finds the article still here.
                tidyAndLoad(all.mapTo(mutableSetOf()) { it.id })
                tidied = true
            }
            all.filter { it.canBeOffline && !it.isDone && it.previewState != PreviewState.PENDING && it.id !in states.value && requested.add(it.id) }
                .forEach { request(it.id) }
        }
    }

    private suspend fun tidyAndLoad(ids: Set<Long>) = withContext(Dispatchers.IO) {
        val found = folder.listFiles().orEmpty().mapNotNull { entry ->
            val id = entry.name.toLongOrNull()?.takeIf { it in ids }
            val state = when {
                id == null -> null
                File(entry, ARTICLE).exists() -> OfflineState.SAVED
                File(entry, UNAVAILABLE).exists() -> OfflineState.UNAVAILABLE
                else -> null
            }
            if (state == null) entry.deleteRecursively()
            state?.let { id!! to it }
        }
        _states.update { found.toMap() + it }
    }

    fun retry(id: Long) {
        if (states.value[id] == OfflineState.SAVED) return
        _states.update { it - id }
        request(id)
    }

    /**
     * Throws [IOException] when it is worth trying again later. If only a picture failed, the article is already
     * saved without it by then.
     */
    suspend fun save(link: SavedLink): Unit = withContext(Dispatchers.IO) {
        val article = try {
            // A page of no known type needs more text before it counts as an article.
            extractArticle(fetcher.page(link.url), minLength = if (link.kind == LinkKind.ARTICLE) 400 else 1500)
        } catch (_: NoPreviewException) {
            null
        } ?: return@withContext giveUp(link.id)

        if (articleBlocks(article).take(3).none { it is ArticleBlock.Image }) {
            link.imageUrl?.let { article.prependElement("img").attr("src", it) }
        }
        val draft = File(folder, "${link.id}.new").apply { deleteRecursively(); mkdirs() }
        val problem = savePictures(article, draft)
        File(draft, ARTICLE).writeText(article.html())
        put(draft, link.id, OfflineState.SAVED)
        problem?.let { throw it }
    }

    /** Marks a link that could not be saved, but never drops an article that was. */
    suspend fun giveUp(id: Long): Unit = withContext(Dispatchers.IO) {
        if (File(folder, "$id/$ARTICLE").exists()) return@withContext
        val draft = File(folder, "$id.new").apply { deleteRecursively(); mkdirs() }
        File(draft, UNAVAILABLE).createNewFile()
        put(draft, id, OfflineState.UNAVAILABLE)
    }

    private fun put(draft: File, id: Long, state: OfflineState) {
        val place = File(folder, "$id")
        place.deleteRecursively()
        if (!draft.renameTo(place)) throw IOException("Could not store article $id")
        _states.update { it + (id to state) }
    }

    /** Points each picture at its file, and takes out those that cannot be had. */
    private suspend fun savePictures(article: Element, into: File): IOException? {
        var problem: IOException? = null
        val names = mutableMapOf<String, Picture?>()
        article.select("img").forEachIndexed { position, image ->
            val source = image.attr("src")
            val saved = if (position >= MAX_PICTURES) null else names.getOrPut(source) {
                try {
                    fetcher.picture(source)?.let(::shrink)?.let { bitmap ->
                        val name = "$position.webp"
                        @Suppress("DEPRECATION") // Its replacement needs Android 11.
                        File(into, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP, 80, it) }
                        Picture(name, bitmap.width, bitmap.height)
                    }
                } catch (_: NoPreviewException) {
                    null
                } catch (e: IOException) {
                    problem = e
                    null
                }
            }
            if (saved == null) image.remove()
            else image.attr("src", saved.name).attr("width", "${saved.width}").attr("height", "${saved.height}")
        }
        return problem
    }

    /** Null for what is not a picture, and for icons and tracking dots. */
    private fun shrink(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        if (size.outWidth < 120 || size.outHeight < 60) return null
        val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(maxOf(size.outWidth / PICTURE_WIDTH, 1)) }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return if (bitmap.width <= PICTURE_WIDTH) bitmap else bitmap.scale(PICTURE_WIDTH, maxOf(bitmap.height * PICTURE_WIDTH / bitmap.width, 1))
    }

    /** Null when the article is not here. */
    suspend fun read(id: Long): List<ArticleBlock>? = withContext(Dispatchers.IO) {
        val place = File(folder, "$id")
        try {
            articleBlocks(Jsoup.parseBodyFragment(File(place, ARTICLE).readText()).body())
                .map { if (it is ArticleBlock.Image) it.copy(source = File(place, it.source).path) else it }
        } catch (_: IOException) {
            null
        }
    }

    private class Picture(val name: String, val width: Int, val height: Int)

    private companion object {
        const val ARTICLE = "article.html"
        const val UNAVAILABLE = "unavailable"
        const val MAX_PICTURES = 40
        const val PICTURE_WIDTH = 1200
    }
}
