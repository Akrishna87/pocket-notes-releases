package app.pocketnotes.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.time.Duration
import java.time.format.DateTimeParseException

/** What a page says about itself. Anything it does not say is null. */
data class LinkPreview(
    val title: String? = null,
    val description: String? = null,
    val siteName: String? = null,
    val imageUrl: String? = null,
    val author: String? = null,
    val durationMinutes: Int? = null,
    val kind: LinkKind = LinkKind.OTHER,
    val ingredients: List<String> = emptyList(),
)

/** Reads Open Graph tags first, then schema.org data, then plain HTML. */
fun parsePreview(html: String, url: String): LinkPreview {
    val doc = Jsoup.parse(html, url)
    val (statedKind, data) = doc.mainStructuredData()
    val kind = statedKind ?: guessKind(url).takeIf { it != LinkKind.OTHER } ?: doc.openGraphKind()
    return LinkPreview(
        title = doc.meta("og:title", "twitter:title") ?: data?.text("headline", "name") ?: doc.title().orNull(),
        description = doc.meta("og:description", "twitter:description", "description")
            ?: data?.text("description"),
        siteName = doc.meta("og:site_name"),
        imageUrl = (doc.imageUrl() ?: data?.image()?.let { doc.absolute(it) })?.replaceFirst("http://", "https://"),
        author = data?.author() ?: doc.meta("author")?.takeUnless { it.startsWith("http") },
        durationMinutes = data?.minutes("totalTime", "duration", "timeRequired")
            ?: doc.meta("og:video:duration", "video:duration")?.toLongOrNull()?.let { toMinutes(Duration.ofSeconds(it)) }
            ?: if (kind == LinkKind.ARTICLE) doc.readingMinutes() else null,
        kind = kind,
        ingredients = (data?.opt("recipeIngredient") as? JSONArray)?.items().orEmpty()
            .mapNotNull { (it as? String)?.let(Jsoup::parse)?.text().orNull() },
    )
}

/** YouTube, Spotify and others answer oEmbed with JSON where their pages need a browser. */
fun parseOEmbed(json: String, url: String): LinkPreview {
    val data = JSONObject(json)
    return LinkPreview(
        title = data.text("title"),
        siteName = data.text("provider_name"),
        imageUrl = data.text("thumbnail_url"),
        author = data.text("author_name"),
        kind = guessKind(url),
    )
}

private fun Document.meta(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
    select("meta[property=$name], meta[name=$name]").firstNotNullOfOrNull { it.attr("content").orNull() }
}

private fun Document.imageUrl(): String? =
    meta("og:image:secure_url", "og:image", "og:image:url", "twitter:image", "twitter:image:src")?.let { absolute(it) }

private fun Document.absolute(link: String): String? =
    location().toHttpUrlOrNull()?.resolve(link)?.toString()

/** Only for pages that mark up their article text, and only when there is enough of it to be the article. */
private fun Document.readingMinutes(): Int? {
    val words = select("article p").sumOf { it.text().split(' ').size }
    return if (words < 150) null else (words + WORDS_PER_MINUTE / 2) / WORDS_PER_MINUTE
}

private const val WORDS_PER_MINUTE = 220

private fun Document.openGraphKind(): LinkKind {
    val type = meta("og:type").orEmpty()
    return when {
        type.startsWith("video") -> LinkKind.VIDEO
        type.startsWith("article") -> LinkKind.ARTICLE
        else -> LinkKind.OTHER
    }
}

private val kindsByPriority = listOf(
    LinkKind.RECIPE to setOf("Recipe"),
    LinkKind.PODCAST to setOf("PodcastEpisode", "PodcastSeries", "RadioEpisode"),
    LinkKind.ARTICLE to setOf("Article", "NewsArticle", "BlogPosting", "TechArticle", "Report", "ScholarlyArticle"),
    LinkKind.VIDEO to setOf("VideoObject", "Movie", "TVEpisode"),
)

/** Recipe pages often also describe a video and an article, so the most specific type wins. */
private fun Document.mainStructuredData(): Pair<LinkKind?, JSONObject?> {
    val items = structuredData()
    for ((kind, types) in kindsByPriority) {
        items.firstOrNull { item -> item.types().any { it in types } }?.let { return kind to it }
    }
    return null to null
}

internal fun Document.structuredData(): List<JSONObject> = select("script[type=application/ld+json]").flatMap { script ->
    try {
        flatten(JSONTokener(script.data()).nextValue())
    } catch (_: JSONException) {
        emptyList() // Broken structured data is common; the other tags still work.
    }
}

private fun flatten(value: Any?): List<JSONObject> = when (value) {
    is JSONArray -> value.items().flatMap(::flatten)
    is JSONObject -> listOf(value) + flatten(value.opt("@graph"))
    else -> emptyList()
}

private fun JSONArray.items(): List<Any?> = (0 until length()).map(::opt)

private fun JSONObject.types(): List<String> = when (val type = opt("@type")) {
    is JSONArray -> type.items().map { it.toString() }
    is String -> listOf(type)
    else -> emptyList()
}

private fun JSONObject.text(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { key -> (opt(key) as? String)?.let { Jsoup.parse(it).text() }.orNull() }

private fun JSONObject.image(): String? = firstText(opt("image") ?: opt("thumbnailUrl"), "url")

private fun JSONObject.author(): String? = firstText(opt("author"), "name")

private fun firstText(value: Any?, key: String): String? = when (value) {
    is String -> value.orNull()
    is JSONObject -> value.text(key)
    is JSONArray -> value.items().firstNotNullOfOrNull { firstText(it, key) }
    else -> null
}

private fun JSONObject.minutes(vararg keys: String): Int? = keys.firstNotNullOfOrNull { key ->
    try {
        (opt(key) as? String)?.let { toMinutes(Duration.parse(it)) }
    } catch (_: DateTimeParseException) {
        null
    }
}

private fun toMinutes(duration: Duration): Int? =
    ((duration.seconds + 30) / 60).toInt().coerceAtLeast(1).takeIf { duration.seconds > 0 }

private fun String?.orNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
