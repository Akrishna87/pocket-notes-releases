package app.pocketnotes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException

/** The site answered, but with something no retry will fix. */
class NoPreviewException(message: String) : Exception(message)

class PreviewFetcher(private val client: OkHttpClient) {

    /** Throws [IOException] when it is worth trying again later. */
    suspend fun fetch(url: String): LinkPreview = withContext(Dispatchers.IO) {
        val page = secure(url)
        oEmbedAddress(page)?.let { address ->
            get(address) {
                try {
                    return@withContext parseOEmbed(it.limitedText(), url)
                } catch (_: JSONException) {
                    throw IOException("Not JSON") // A Wi-Fi sign-in page, for example.
                }
            }
        }
        get(page) { response ->
            val type = response.body.contentType()
            when {
                type == null || type.subtype.contains("html") ->
                    parsePreview(response.document())
                type.type == "image" -> LinkPreview(imageUrl = page.toString())
                else -> LinkPreview()
            }
        }
    }

    /** The whole page. Throws [IOException] when it is worth trying again later. */
    suspend fun page(url: String): Document = withContext(Dispatchers.IO) {
        get(secure(url)) { response ->
            val type = response.body.contentType()
            if (type != null && !type.subtype.contains("html")) throw NoPreviewException("Not a page: $type")
            response.document()
        }
    }

    /** Null when the picture is too large. Throws [IOException] when it is worth trying again later. */
    suspend fun picture(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val address = url.toHttpUrlOrNull() ?: return@withContext null
        get(address, accept = "image/webp,image/*;q=0.9,*/*;q=0.5") { response ->
            response.peekBody(MAX_PICTURE_BYTES + 1).bytes().takeIf { it.size <= MAX_PICTURE_BYTES }
        }
    }

    /** Android blocks plain http, and nearly every site also answers on https. */
    private fun secure(url: String): HttpUrl = url.toHttpUrl().let { if (it.isHttps) it else it.newBuilder().scheme("https").build() }

    private inline fun <T> get(url: HttpUrl, accept: String = PAGES, read: (Response) -> T): T {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", accept)
            .build()
        return client.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> read(response)
                response.code == 429 || response.code >= 500 -> throw IOException("HTTP ${response.code}")
                else -> throw NoPreviewException("HTTP ${response.code}")
            }
        }
    }

    /** Without a character set in the answer, jsoup looks for one in the page. */
    private fun Response.document(): Document =
        Jsoup.parse(peekBody(MAX_BYTES).byteStream(), body.contentType()?.charset()?.name(), request.url.toString())

    private fun Response.limitedText(): String = peekBody(MAX_BYTES).string()

    private fun oEmbedAddress(url: HttpUrl): HttpUrl? {
        val endpoint = when {
            url.isOn("youtube.com") || url.isOn("youtu.be") -> "https://www.youtube.com/oembed?format=json"
            url.isOn("open.spotify.com") -> "https://open.spotify.com/oembed"
            else -> return null
        }
        return endpoint.toHttpUrl().newBuilder().addQueryParameter("url", url.toString()).build()
    }

    private companion object {
        const val MAX_BYTES = 3L * 1024 * 1024
        const val MAX_PICTURE_BYTES = 10L * 1024 * 1024
        const val PAGES = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    }
}
