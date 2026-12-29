package app.pocketnotes

import app.pocketnotes.data.ArticleBlock
import app.pocketnotes.data.TextStyle
import app.pocketnotes.data.articleBlocks
import app.pocketnotes.data.extractArticle
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ArticleTest {
    private val filler = (1..6).joinToString("") { "<p>Paragraph $it is long enough, with commas, to look like part of a real article that somebody wrote.</p>" }

    private fun page(body: String, head: String = "") =
        Jsoup.parse("<html><head><title>Slow bread | Example</title>$head</head><body>$body</body></html>", "https://example.com/posts/bread")

    private fun blocks(html: String) = articleBlocks(Jsoup.parseBodyFragment(html).body())

    @Test fun keepsTheArticleAndLeavesTheRestOfThePage() {
        val article = extractArticle(
            page(
                """<nav><a href="/">Home</a></nav><article><h1>Slow bread</h1>$filler
                <p>See <a href="/flour">this flour</a>.</p><img src="data:image/gif;base64,xx" data-src="/loaf.jpg" alt="A loaf"></article>
                <footer>Cookie settings</footer><script>alert(1)</script>""",
            ),
            minLength = 400,
        )!!
        val text = article.text()
        assertTrue("Paragraph 6" in text)
        assertTrue("Slow bread" !in text)
        assertTrue("Cookie" !in text && "alert" !in article.html())
        assertEquals("https://example.com/flour", article.selectFirst("a")!!.attr("href"))
        assertEquals("https://example.com/loaf.jpg", article.selectFirst("img")!!.attr("src"))
    }

    @Test fun picksAPictureSizeThatFitsAPhone() {
        val article = extractArticle(
            page("""<article>$filler<img src="/s.jpg" srcset="/a,b_400.jpg 400w, /a,b_1100.jpg 1100w, /a,b_3000.jpg 3000w"></article>"""), 400,
        )!!
        assertEquals("https://example.com/a,b_1100.jpg", article.selectFirst("img")!!.attr("src"))
    }

    @Test fun paidAndShortPagesAreNotKept() {
        val paid = """<script type="application/ld+json">{"@type":"NewsArticle","isAccessibleForFree":"False"}</script>"""
        assertNull(extractArticle(page("<article>$filler</article>", paid), 400))
        assertNull(extractArticle(page("<article><p>Please turn on JavaScript.</p></article>"), 400))
    }

    @Test fun readsTextStylesAndLinks() {
        val block = blocks("<p>One <b>two</b>  <i>three</i>\n<a href='https://a.example/'>four</a>.</p>").single() as ArticleBlock.Text
        assertEquals("One two three four.", block.text)
        assertEquals("two", block.runs.single { it.bold }.text)
        assertEquals("https://a.example/", block.runs.single { it.text == "four" }.link)
    }

    @Test fun readsListsQuotesCodeAndTables() {
        val found = blocks(
            """<h2>Steps</h2><ol><li>Mix</li><li><p>Rest</p><p>Overnight</p><ul><li>Covered</li></ul></li></ol>
            <blockquote><p>Patience.</p></blockquote><pre>a
  b</pre><table><tr><th>Flour</th><td>500 g</td></tr></table><hr><figure><img src="1.webp" width="4" height="3"><figcaption>Crumb</figcaption></figure>""",
        )
        val texts = found.filterIsInstance<ArticleBlock.Text>().map { listOf(it.marker, it.text, it.depth, it.style) }
        assertEquals(
            listOf(
                listOf(null, "Steps", 0, TextStyle.HEADING),
                listOf("1.", "Mix", 1, TextStyle.PARAGRAPH),
                listOf("2.", "Rest", 1, TextStyle.PARAGRAPH),
                listOf(null, "Overnight", 1, TextStyle.PARAGRAPH),
                listOf("•", "Covered", 2, TextStyle.PARAGRAPH),
                listOf(null, "Patience.", 0, TextStyle.QUOTE),
                listOf(null, "a\n  b", 0, TextStyle.CODE),
                listOf(null, "Flour · 500 g", 0, TextStyle.PARAGRAPH),
                listOf(null, "Crumb", 0, TextStyle.CAPTION),
            ),
            texts,
        )
        assertTrue(ArticleBlock.Divider in found)
        assertEquals(ArticleBlock.Image("1.webp", null, 4, 3), found.filterIsInstance<ArticleBlock.Image>().single())
    }
}
