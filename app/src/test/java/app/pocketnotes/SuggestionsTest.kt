package app.pocketnotes

import app.pocketnotes.data.Language
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.Place
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.Suggestion
import app.pocketnotes.data.SuggestionSource
import app.pocketnotes.data.SuggestionStore
import app.pocketnotes.data.arrangeSuggestions
import app.pocketnotes.data.parseSuggestions
import app.pocketnotes.data.suggestionSources
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class SuggestionsTest {
    private val articles = SuggestionSource(LinkKind.ARTICLE, "Aeon", "https://aeon.co/feed.rss", skip = "/videos/")
    private val recipes = SuggestionSource(LinkKind.RECIPE, "Budget Bytes", "https://www.budgetbytes.com/feed/")
    private val videos = SuggestionSource(LinkKind.VIDEO, "TED", "https://www.youtube.com/feeds/videos.xml?channel_id=a", skip = "/shorts/")
    private val podcasts = SuggestionSource(LinkKind.PODCAST, "Apple Podcasts", "https://rss.marketingtools.apple.com/a.json")

    @Test fun readsRss() {
        val rss = """<?xml version="1.0"?><rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"><channel>
            <title>Aeon</title><link>https://aeon.co</link><image><url>https://aeon.co/logo.png</url></image>
            <item><title><![CDATA[Salt &amp; light]]></title><link>http://aeon.co/essays/salt?utm_source=rss</link><enclosure url="https://a.co/1.jpg" type="image/jpeg"/></item>
            <item><title>In the text</title><link>https://aeon.co/essays/text</link><description>&lt;img src="https://a.co/2.jpg"&gt; Words</description></item>
            <item><title>Media</title><link>https://aeon.co/essays/media</link><media:content url="https://a.co/3.jpg" medium="image"/></item>
            <item><title>Audio only</title><link>https://aeon.co/essays/audio</link><enclosure url="https://a.co/4.mp3" type="audio/mpeg"/></item>
            <item><title>A film</title><link>https://aeon.co/videos/film</link></item>
            <item><title>No address</title></item>
            </channel></rss>"""
        assertEquals(
            listOf(
                Suggestion("https://aeon.co/essays/salt", "Salt & light", "Aeon", "https://a.co/1.jpg", LinkKind.ARTICLE),
                Suggestion("https://aeon.co/essays/text", "In the text", "Aeon", "https://a.co/2.jpg", LinkKind.ARTICLE),
                Suggestion("https://aeon.co/essays/media", "Media", "Aeon", "https://a.co/3.jpg", LinkKind.ARTICLE),
                Suggestion("https://aeon.co/essays/audio", "Audio only", "Aeon", null, LinkKind.ARTICLE),
            ),
            parseSuggestions(rss, articles),
        )
    }

    @Test fun readsYouTubeAtom() {
        val atom = """<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
            <link rel="self" href="http://www.youtube.com/feeds/videos.xml?channel_id=a"/><title>TED</title>
            <entry><title>How ice moves</title><link rel="alternate" href="https://www.youtube.com/watch?v=abc"/>
            <media:group><media:title>How ice moves</media:title><media:content url="https://www.youtube.com/v/abc" type="application/x-shockwave-flash"/>
            <media:thumbnail url="https://i1.ytimg.com/vi/abc/hqdefault.jpg" width="480" height="360"/></media:group></entry>
            <entry><title>Short</title><link rel="alternate" href="https://www.youtube.com/shorts/xyz"/></entry></feed>"""
        assertEquals(
            listOf(Suggestion("https://www.youtube.com/watch?v=abc", "How ice moves", "TED", "https://i1.ytimg.com/vi/abc/hqdefault.jpg", LinkKind.VIDEO)),
            parseSuggestions(atom, videos),
        )
    }

    @Test fun readsTheApplePodcastChartWithoutExplicitEpisodes() {
        val json = """{"feed":{"results":[
            {"artistName":"The Show","name":"Episode one","url":"https://podcasts.apple.com/in/podcast/one/id1?i=2","artworkUrl100":"https://is1.mzstatic.com/a/100x100bb.png"},
            {"artistName":"Other","name":"Rude","contentAdvisoryRating":"Explict","url":"https://podcasts.apple.com/in/podcast/two/id2?i=3"}]}}"""
        assertEquals(
            listOf(Suggestion("https://podcasts.apple.com/in/podcast/one/id1?i=2", "Episode one", "The Show", "https://is1.mzstatic.com/a/600x600bb.png", LinkKind.PODCAST)),
            parseSuggestions(json, podcasts),
        )
    }

    private fun item(kind: LinkKind, site: String, title: String) = Suggestion("https://$site.com/${title.replace(' ', '-')}", title, site, null, kind)

    private fun saved(count: Int, kind: LinkKind, title: String, site: String = "example") =
        List(count) { SavedLink(url = "https://$site.com/$kind$it", title = title, siteName = site, kind = kind, savedAt = 0) }

    @Test fun newPeopleGetEveryKindAndSourceInTurn() {
        val sources = listOf(
            listOf(item(LinkKind.ARTICLE, "a", "one"), item(LinkKind.ARTICLE, "a", "two")),
            listOf(item(LinkKind.ARTICLE, "b", "three")),
            emptyList(),
            listOf(item(LinkKind.RECIPE, "c", "four"), item(LinkKind.RECIPE, "c", "five")),
        )
        val order = arrangeSuggestions(sources, saved(9, LinkKind.RECIPE, "Five")).map { it.title }
        assertEquals(listOf("one", "four", "three", "five", "two"), order)
    }

    @Test fun afterEnoughLinksTheirKindsAndSubjectsComeFirst() {
        val sources = listOf(
            listOf(item(LinkKind.ARTICLE, "a", "history of glass"), item(LinkKind.ARTICLE, "a", "history of salt")),
            listOf(item(LinkKind.RECIPE, "c", "lemon cake"), item(LinkKind.RECIPE, "c", "plain toast"), item(LinkKind.RECIPE, "c", "paneer curry")),
        )
        val order = arrangeSuggestions(sources, saved(10, LinkKind.RECIPE, "Quick Paneer recipe")).map { it.title }
        assertEquals("paneer curry", order.first())
        assertEquals(3, order.take(4).count { it != "history of glass" && it != "history of salt" })
        assertTrue("history of glass" in order) // A chosen kind never disappears.
    }

    @Test fun aFailingSourceKeepsWhatItHadAndTheChoiceIsRemembered() = runTest {
        val context = RuntimeEnvironment.getApplication()
        var time = 1_000_000_000_000
        var online = true
        val asked = mutableListOf<String>()
        fun store() = SuggestionStore(context, "in", listOf(articles, recipes), now = { time }) { url ->
            synchronized(asked) { asked += url }
            if (!online) throw IOException("offline")
            "<rss><channel><item><title>Bread</title><link>https://example.com/bread</link></item></channel></rss>"
        }
        val first = store()
        assertEquals(null, first.state.value.place) // So the app asks.
        first.setTaste(setOf(Language.ENGLISH), Place.KERALA)
        assertEquals(4, first.state.value.kinds.size) // Everything, until the person picks.
        listOf(LinkKind.ARTICLE, LinkKind.PODCAST, LinkKind.VIDEO).forEach { first.setKind(it, false) }
        first.refresh()
        first.refresh()
        assertEquals(listOf(recipes.url), asked) // Only the chosen kind, and not again while it is fresh.

        online = false
        time += 24 * 60 * 60 * 1000L
        val reopened = store()
        reopened.refresh()
        assertEquals(2, asked.size)
        assertEquals(setOf(LinkKind.RECIPE), reopened.state.value.kinds)
        assertEquals(setOf(Language.ENGLISH), reopened.state.value.languages)
        assertEquals(Place.KERALA, reopened.state.value.place)
        assertEquals(listOf("Bread"), reopened.bySource(reopened.state.value).flatten().map { it.title })
        assertEquals(false, reopened.state.value.loading)
    }

    @Test fun readsTheNewestEpisodesOfShowsInTurn() {
        fun episode(show: Long, name: String, date: String, rating: String = "Clean") =
            """{"kind":"podcast-episode","collectionId":$show,"collectionName":"Show $show","trackName":"$name","releaseDate":"$date",
            "contentAdvisoryRating":"$rating","trackViewUrl":"https://podcasts.apple.com/in/podcast/x/id$show?i=${name.hashCode()}&uo=4","artworkUrl600":"https://a.co/$show.jpg"}"""
        val json = """{"resultCount":5,"results":[{"kind":"podcast","collectionId":1,"trackName":"Show 1"},
            ${episode(1, "old", "2026-12-01")},${episode(1, "new", "2026-12-20")},${episode(1, "rude", "2026-12-21", "Explicit")},${episode(2, "other", "2026-11-01")}]}"""
        val found = parseSuggestions(json, podcasts)
        assertEquals(listOf("new", "other", "old"), found.map { it.title })
        assertEquals("https://podcasts.apple.com/in/podcast/x/id1?i=${"new".hashCode()}", found.first().url)
        assertEquals("Show 1", found.first().siteName)
    }

    @Test fun onlyChosenLanguagesAndTheOwnPlaceAreAsked() {
        val chosen = suggestionSources("in").filter { it.suits(setOf(Language.ENGLISH, Language.TELUGU), Place.TELANGANA) }
        assertEquals(setOf(Language.ENGLISH, Language.TELUGU), chosen.map { it.language }.toSet())
        assertEquals(listOf("https://www.thenewsminute.com/api/v1/collections/telangana.rss"), chosen.map { it.url }.filter { "collections" in it })
        assertEquals(LinkKind.entries.toSet() - LinkKind.OTHER - LinkKind.IMAGE, chosen.map { it.kind }.toSet())
        val urls = suggestionSources("in").map { it.url }
        assertEquals(urls.size, urls.toSet().size) // What was fetched is kept by address.
    }

    @Test fun titlesInAnotherLanguageAreLeftOut() {
        assertTrue(Language.TELUGU.canRead("చికెన్ కర్రీ | Chicken Curry 😋 2027"))
        assertTrue(Language.ENGLISH.canRead("Café – “A Dravidian Ayodhya”: 3 things"))
        assertEquals(false, Language.ENGLISH.canRead("खीर | Rice Kheer"))
        assertEquals(false, Language.TELUGU.canRead("चावल की खीर"))
        assertTrue(Language.MARATHI.canRead("पनीर टिक्का"))
    }
}
