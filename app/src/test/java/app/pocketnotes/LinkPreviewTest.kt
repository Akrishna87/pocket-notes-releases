package app.pocketnotes

import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.parseOEmbed
import app.pocketnotes.data.parsePreview
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LinkPreviewTest {
    private fun parsePreview(html: String, url: String) = parsePreview(Jsoup.parse(html, url))

    @Test fun readsRecipeEvenWhenThePageAlsoHasAnArticle() {
        val preview = parsePreview(
            """<html><head><title>Fallback</title>
            <meta property="og:title" content="Dal &amp; rice"><meta property="og:image" content="/dal.jpg">
            <script type="application/ld+json">{"@graph":[{"@type":"Article","headline":"x"},
            {"@type":["Recipe"],"name":"Dal","totalTime":"PT1H10M","recipeIngredient":["1 cup dal","Salt &amp; ghee"],"author":[{"name":"Meera"}]}]}</script></head></html>""",
            "https://food.example/dal",
        )
        assertEquals("Dal & rice", preview.title)
        assertEquals("https://food.example/dal.jpg", preview.imageUrl)
        assertEquals(LinkKind.RECIPE, preview.kind)
        assertEquals(70, preview.durationMinutes)
        assertEquals("Meera", preview.author)
        assertEquals(listOf("1 cup dal", "Salt & ghee"), preview.ingredients)
    }

    @Test fun survivesBrokenStructuredData() {
        val preview = parsePreview(
            """<title> Plain page </title><script type="application/ld+json">{oops</script>""",
            "https://example.com",
        )
        assertEquals("Plain page", preview.title)
        assertNull(preview.imageUrl)
        assertEquals(LinkKind.OTHER, preview.kind)
    }

    @Test fun readsOEmbed() {
        val preview = parseOEmbed(
            """{"title":"Talk","author_name":"Ada","provider_name":"YouTube","thumbnail_url":"https://i.example/t.jpg"}""",
            "https://youtu.be/1",
        )
        assertEquals("Talk", preview.title)
        assertEquals("Ada", preview.author)
        assertEquals(LinkKind.VIDEO, preview.kind)
    }
}
