package app.pocketnotes

import android.graphics.Bitmap
import app.pocketnotes.data.ArticleBlock
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.OfflineArticles
import app.pocketnotes.data.OfflineState
import app.pocketnotes.data.PreviewFetcher
import app.pocketnotes.data.PreviewState
import app.pocketnotes.data.SavedLink
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OfflineArticlesTest {
    @get:Rule val folder = TemporaryFolder()

    private val requested = mutableListOf<Long>()
    private var pageCode = 200
    private var pictureCode = 200
    private val text = "Bread needs time, flour, water and salt, and not much else at all. ".repeat(10)
    private val picture = ByteArrayOutputStream().also {
        Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val isPicture = chain.request().url.encodedPath.endsWith(".jpg")
        val body = if (isPicture) picture.toResponseBody("image/png".toMediaType())
        else "<title>Bread</title><article><p>$text</p><p>$text</p><img src='/a.jpg'></article>".toResponseBody("text/html".toMediaType())
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("")
            .code(if (isPicture) pictureCode else pageCode).body(body).build()
    }.build()

    private fun articles() = OfflineArticles(folder.root, PreviewFetcher(client)) { requested += it }

    private fun link(id: Long, kind: LinkKind = LinkKind.ARTICLE) =
        SavedLink(id = id, url = "https://example.com/$id", title = "Bread", siteName = "example.com", kind = kind, savedAt = id, previewState = PreviewState.READY)

    @Test fun savesTextAndPicturesOnThePhone() = runTest {
        val articles = articles()
        articles.save(link(1))
        assertEquals(OfflineState.SAVED, articles.states.value[1])
        val blocks = articles.read(1)!!
        assertTrue((blocks.first() as ArticleBlock.Text).text.startsWith("Bread needs time"))
        val image = blocks.filterIsInstance<ArticleBlock.Image>().single()
        assertEquals(1200 to 600, image.width to image.height)
        assertTrue(File(image.source).length() > 0)
    }

    @Test fun aMissingPictureDoesNotStopTheArticle() = runTest {
        pictureCode = 404
        val articles = articles()
        articles.save(link(1))
        assertTrue(articles.read(1)!!.none { it is ArticleBlock.Image })
    }

    @Test fun aLostConnectionKeepsTheTextAndAsksToTryAgain() = runTest {
        pictureCode = 503
        val articles = articles()
        try {
            articles.save(link(1))
            fail()
        } catch (_: IOException) {
        }
        assertEquals(OfflineState.SAVED, articles.states.value[1])
        pageCode = 403
        articles.save(link(1))
        assertEquals("a later failure must not drop it", OfflineState.SAVED, articles.states.value[1])
    }

    @Test fun aSiteThatRefusesIsRemembered() = runTest {
        pageCode = 403
        val articles = articles()
        articles.save(link(1))
        assertEquals(OfflineState.UNAVAILABLE, articles.states.value[1])
        assertNull(articles.read(1))
        val later = articles()
        later.keepSaved(flowOf(listOf(link(1))))
        assertTrue(requested.isEmpty())
        later.retry(1)
        assertEquals(listOf(1L), requested)
    }

    @Test fun asksOnceForUnreadArticlesAndTidiesUp() = runTest {
        articles().run { save(link(1)); save(link(9)) }
        val articles = articles()
        val links = listOf(
            link(1), link(2), link(3, LinkKind.OTHER), link(4, LinkKind.VIDEO), link(5).copy(isDone = true), link(6).copy(previewState = PreviewState.PENDING),
        )
        articles.keepSaved(flowOf(links, links))
        assertEquals(listOf(2L, 3L), requested)
        assertEquals(mapOf(1L to OfflineState.SAVED), articles.states.value)
        assertEquals(listOf("1"), folder.root.list()!!.toList())
    }
}
