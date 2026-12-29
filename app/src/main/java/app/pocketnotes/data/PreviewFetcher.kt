package app.pocketnotes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/** The site answered, but with something no retry will fix. */
class NoPreviewException(message: String) : Exception(message)

class PreviewFetcher(private val client: OkHttpClient) {

    /** Throws [IOException] when it is worth trying again later. */
    suspend fun fetch(url: String): LinkPreview = withContext(Dispatchers.IO) {
        // Android blocks plain http, and nearly every site also answers on https.
        val page = url.toHttpUrl().let { if (it.isHttps) it else it.newBuilder().scheme("https").build() }
        oEmbedAddress(page)?.let { address ->
            get(address) { return@withContext parseOEmbed(it.limitedText(), url) }
        }
        get(page) { response ->
            val type = response.body.contentType()
            when {
                type == null || type.subtype.contains("html") ->
                    parsePreview(response.limitedText(), response.request.url.toString())
                type.type == "image" -> LinkPreview(imageUrl = page.toString())
                else -> LinkPreview()
            }
        }
    }

    private inline fun <T> get(url: HttpUrl, read: (Response) -> T): T {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .build()
        return client.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> read(response)
                response.code == 429 || response.code >= 500 -> throw IOException("HTTP ${response.code}")
                else -> throw NoPreviewException("HTTP ${response.code}")
            }
        }
    }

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
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    }
}
