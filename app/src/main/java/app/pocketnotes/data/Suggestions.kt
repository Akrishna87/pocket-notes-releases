package app.pocketnotes.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

data class Suggestion(val url: String, val title: String, val siteName: String, val imageUrl: String?, val kind: LinkKind)

/** A public feed the app reads directly. None of them needs an account or a key. */
data class SuggestionSource(
    val kind: LinkKind,
    val name: String,
    val url: String,
    /** Leaves out items whose address has this in it, such as the videos in a feed of articles. */
    val skip: String? = null,
)

/** Apple's chart is per country, so [country] is the two-letter code of the phone's region. */
fun suggestionSources(country: String): List<SuggestionSource> = listOf(
    SuggestionSource(LinkKind.ARTICLE, "Aeon", "https://aeon.co/feed.rss", skip = "/videos/"),
    SuggestionSource(LinkKind.ARTICLE, "Smithsonian Magazine", "https://www.smithsonianmag.com/rss/latest_articles/"),
    SuggestionSource(LinkKind.ARTICLE, "Quanta Magazine", "https://www.quantamagazine.org/feed/"),
    SuggestionSource(LinkKind.ARTICLE, "Mongabay India", "https://india.mongabay.com/feed/"),
    SuggestionSource(LinkKind.PODCAST, "Apple Podcasts", "https://rss.marketingtools.apple.com/api/v2/${country.lowercase()}/podcasts/top/25/podcast-episodes.json"),
    SuggestionSource(LinkKind.RECIPE, "Hebbar's Kitchen", "https://hebbarskitchen.com/feed/"),
    SuggestionSource(LinkKind.RECIPE, "Dassana's Veg Recipes", "https://www.vegrecipesofindia.com/feed/"),
    SuggestionSource(LinkKind.RECIPE, "Budget Bytes", "https://www.budgetbytes.com/feed/"),
    youTube("TED", "UCAuUUnT6oDeKwE6v1NGQxug"),
    youTube("TED-Ed", "UCsooa4yRKGN_zEE8iknghZA"),
    youTube("Veritasium", "UCHnyfMqiRRG1u-2MsSQLbXA"),
    youTube("Kurzgesagt", "UCsXVk37bltHxD1rDPwtNM8Q"),
)

private fun youTube(name: String, channel: String) =
    SuggestionSource(LinkKind.VIDEO, name, "https://www.youtube.com/feeds/videos.xml?channel_id=$channel", skip = "/shorts/")

/** The kinds a person can ask for, in the order they are shown. */
val suggestedKinds = listOf(LinkKind.ARTICLE, LinkKind.PODCAST, LinkKind.RECIPE, LinkKind.VIDEO)

/** Reads RSS, Atom and Apple's chart. Items without a title or a web address are left out. */
fun parseSuggestions(text: String, source: SuggestionSource): List<Suggestion> {
    val found = if (text.trimStart().startsWith("{")) chartItems(text, source) else feedItems(text, source)
    return found.filter { source.skip == null || source.skip !in it.url }.distinctBy { it.url }
}

/** Throws JSONException when this is not the chart. */
private fun chartItems(text: String, source: SuggestionSource): List<Suggestion> {
    val results = JSONObject(text).getJSONObject("feed").getJSONArray("results")
    return (0 until results.length()).map(results::getJSONObject)
        .filter { it.optString("contentAdvisoryRating").isEmpty() } // Set only on explicit episodes.
        .mapNotNull { item ->
            suggestion(
                source, item.optString("url"), item.optString("name"),
                image = item.optString("artworkUrl100").replace("/100x100bb", "/600x600bb"),
                site = item.optString("artistName"),
            )
        }
}

private fun feedItems(text: String, source: SuggestionSource): List<Suggestion> =
    Jsoup.parse(text, source.url, Parser.xmlParser()).select("item, entry").mapNotNull { item ->
        val links = item.children().filter { it.normalName() == "link" }
        val link = links.firstOrNull { it.attr("rel") == "alternate" } ?: links.firstOrNull()
        val address = link?.attr("href")?.ifEmpty { link.text() }
        suggestion(source, address.orEmpty(), item.children().firstOrNull { it.normalName() == "title" }?.text().orEmpty(), item.image())
    }

private fun suggestion(source: SuggestionSource, url: String, title: String, image: String?, site: String = ""): Suggestion? {
    // Titles in feeds are often HTML inside XML, so "&amp;" is still there after the first reading.
    val plainTitle = Jsoup.parse(title).text().trim()
    val address = url.trim().secure()?.let(::cleanUrl)
    if (plainTitle.isEmpty() || address == null) return null
    return Suggestion(address, plainTitle, site.trim().ifEmpty { source.name }, image?.secure(), source.kind)
}

/** The picture the feed names, or else the first one in the text. */
private fun Element.image(): String? {
    val stated = (getElementsByTag("media:content") + getElementsByTag("media:thumbnail") + getElementsByTag("enclosure"))
        .firstOrNull { it.normalName() == "media:thumbnail" || it.attr("medium") == "image" || it.attr("type").startsWith("image") }
        ?.attr("url")
    if (!stated.isNullOrBlank()) return stated
    return (getElementsByTag("content:encoded") + getElementsByTag("content") + getElementsByTag("description")).firstNotNullOfOrNull { body ->
        Jsoup.parse(body.text()).select("img[src^=http]").firstOrNull { it.attr("width") != "1" }?.attr("src")
    }
}

/** Android blocks plain http. Null when this is no web address. */
private fun String.secure(): String? =
    toHttpUrlOrNull()?.let { if (it.isHttps) it else it.newBuilder().scheme("https").port(443).build() }?.toString()

/** How many saved links it takes before suggestions follow the person instead of the app's own order. */
const val LINKS_TO_LEARN_FROM = 10

/**
 * Puts suggestions in the order to show them. At first every chosen kind and every source gets an equal turn. Once
 * enough is saved, kinds the person saves more of come up more often, and within a kind the sites and subjects they
 * save come first. This all happens on the phone, and nothing about what they save is sent anywhere.
 */
fun arrangeSuggestions(bySource: List<List<Suggestion>>, saved: List<SavedLink>): List<Suggestion> {
    val taste = if (saved.size < LINKS_TO_LEARN_FROM) null else Taste(saved)
    val turns = bySource.filter { it.isNotEmpty() }.groupBy { it.first().kind }.flatMap { (kind, sources) ->
        val equalTurns = takeTurns(sources)
        val ordered = if (taste == null) equalTurns else equalTurns.sortedByDescending(taste::score) // Ties keep their turn.
        val weight = taste?.weight(kind) ?: 1.0
        ordered.mapIndexed { index, suggestion -> (index + 0.5) / weight to suggestion }
    }
    return turns.sortedBy { it.first }.map { it.second }.distinctBy { it.url }
}

private fun takeTurns(lists: List<List<Suggestion>>): List<Suggestion> =
    (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { turn -> lists.mapNotNull { it.getOrNull(turn) } }

/** What someone's saved links say they like. Links they finished count twice. */
private class Taste(saved: List<SavedLink>) {
    private val total = saved.sumOf { it.votes() }
    private val kinds = saved.groupingBy { it.kind }.fold(0) { sum, link -> sum + link.votes() }
    private val sites = saved.groupingBy { siteNameOf(it.url) }.fold(0) { sum, link -> sum + link.votes() }
    private val names = saved.flatMap { link -> listOfNotNull(link.siteName, link.author).distinct().map { it.lowercase() to link.votes() } }
        .groupingBy { it.first }.fold(0) { sum, vote -> sum + vote.second }
    private val words = saved.flatMap { link -> subjects(link.title).map { it to link.votes() } }
        .groupingBy { it.first }.fold(0) { sum, vote -> sum + vote.second }

    /** Never zero, so a chosen kind always stays in the list. */
    fun weight(kind: LinkKind): Double = 0.5 + 3.0 * (kinds[kind] ?: 0) / total

    fun score(suggestion: Suggestion): Int {
        // Every video is on youtube.com and every episode on Apple's site, so there only the channel or show counts.
        val sharedSite = suggestion.kind == LinkKind.VIDEO || suggestion.kind == LinkKind.PODCAST
        val site = if (sharedSite) 0 else sites[siteNameOf(suggestion.url)] ?: 0
        val source = maxOf(site, names[suggestion.siteName.lowercase()] ?: 0)
        return minOf(source, 3) + subjects(suggestion.title).sumOf { minOf(words[it] ?: 0, 3) }
    }

    private fun SavedLink.votes() = if (isDone) 2 else 1
}

private fun subjects(title: String): Set<String> =
    title.lowercase().split(notAWord).filterTo(mutableSetOf()) { it.length >= 4 && it !in commonWords }

private val notAWord = Regex("""[^\p{L}\p{M}\p{N}]+""")

private val commonWords = setOf(
    "about", "after", "again", "also", "because", "been", "before", "being", "best", "could", "does", "easy", "episode", "every", "first",
    "from", "full", "have", "here", "into", "just", "like", "made", "make", "many", "more", "most", "much", "only", "other", "over",
    "part", "recipe", "recipes", "should", "simple", "some", "style", "than", "that", "their", "them", "then", "there", "these", "they", "this",
    "video", "very", "want", "were", "what", "when", "where", "which", "while", "will", "with", "without", "would", "year", "years", "your",
)
