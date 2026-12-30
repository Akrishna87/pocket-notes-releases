package app.pocketnotes.data

import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** A smaller logo looks blurred on a cover. */
private const val SMALLEST = 48

/** As large as a cover ever shows one, on the sharpest screens. */
private const val WANTED = 180

/**
 * The logos of the sites that links come from. They are asked from the sites themselves and never from a logo service,
 * because such a service would learn what a person saves. Each one is fetched once and kept in [folder].
 */
class SiteLogos(
    private val folder: File,
    private val fetcher: PreviewFetcher,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val known = ConcurrentHashMap<String, File>()
    private val unreachable = ConcurrentHashMap<String, Long>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val atOnce = Semaphore(3)

    /** Without waiting: the logo, when it has been read before. Android may clear the folder at any time. */
    fun ready(page: String): File? = known[siteNameOf(page)]?.takeIf { it.exists() }

    /** Null when the site has no good logo, or cannot be reached now. */
    suspend fun of(page: String): File? {
        val address = page.toHttpUrlOrNull() ?: return null
        val site = siteNameOf(page)
        ready(page)?.let { return it }
        return withContext(Dispatchers.IO) {
            locks.getOrPut(site) { Mutex() }.withLock {
                val file = File(folder, site)
                // An empty file says that there was none to find.
                val stored = file.exists() && (file.length() > 0 || now() - file.lastModified() < TRY_AGAIN_MS)
                val waiting = unreachable[site]?.let { now() - it < OFFLINE_PAUSE_MS } == true
                if (!stored && !waiting) {
                    try {
                        val logo = atOnce.withPermit { find(HttpUrl.Builder().scheme("https").host(address.host).build().toString()) }
                        folder.mkdirs()
                        // A half-written file must never look like a logo.
                        val part = File(folder, "$site.part")
                        part.writeBytes(logo ?: ByteArray(0))
                        part.renameTo(file)
                    } catch (_: IOException) {
                        unreachable[site] = now()
                    }
                }
                file.takeIf { it.length() > 0 }?.also { known[site] = it }
            }
        }
    }

    private suspend fun find(home: String): ByteArray? {
        val stated = try {
            logoAddresses(fetcher.page(home))
        } catch (_: NoPreviewException) {
            emptyList()
        }
        var missed: IOException? = null
        val logo = (stated.take(3) + "${home}apple-touch-icon.png" + "${home}favicon.ico").distinct().firstNotNullOfOrNull { address ->
            try {
                fetcher.picture(address)?.takeIf(::isGoodLogo)
            } catch (_: NoPreviewException) {
                null
            } catch (e: IOException) {
                missed = e
                null
            }
        }
        // One of them may still turn out to be a logo, so this is not the answer yet.
        if (logo == null) missed?.let { throw it }
        return logo
    }

    private companion object {
        const val TRY_AGAIN_MS = 14 * 24 * 60 * 60 * 1000L
        const val OFFLINE_PAUSE_MS = 60_000L
    }
}

private fun isGoodLogo(bytes: ByteArray): Boolean {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    return minOf(size.outWidth, size.outHeight) >= SMALLEST
}

/** The logos a page names, best first: large enough, but no larger than needed. Ones known to be too small are left out. */
fun logoAddresses(page: Document): List<String> = page.select("link[rel~=(?i)^(shortcut |apple-touch-)?icon(-precomposed)?$][href]").mapNotNull { link ->
    val address = link.absUrl("href").toHttpUrlOrNull()?.takeIf { it.isHttps && !it.encodedPath.endsWith(".svg") } ?: return@mapNotNull null
    // Apple's icons are at least this large when no size is given.
    val size = link.attr("sizes").substringBefore('x').substringBefore('X').trim().toIntOrNull()
        ?: if (link.attr("rel").contains("apple", ignoreCase = true)) 120 else 0
    address.toString() to size
}.filter { (_, size) -> size == 0 || size >= SMALLEST }
    .sortedBy { (_, size) -> if (size >= WANTED) size - WANTED else 10_000 - size }
    .map { it.first }.distinct()
