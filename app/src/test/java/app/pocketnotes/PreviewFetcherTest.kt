package app.pocketnotes

import app.pocketnotes.data.PreviewFetcher
import app.pocketnotes.data.SiteLogos
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class PreviewFetcherTest {
    @get:Rule val folder = TemporaryFolder()
    private val asked = mutableListOf<String>()

    private fun fetcher(page: ByteArray) = PreviewFetcher(
        OkHttpClient.Builder().addInterceptor { chain ->
            asked += chain.request().url.toString()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("").code(200)
                .body(page.toResponseBody("text/html".toMediaType())).build()
        }.build(),
    )

    @Test fun aSignInPageInPlaceOfAVideoIsTriedAgainLater() = runTest {
        try {
            fetcher("<html>Sign in to this Wi-Fi</html>".toByteArray()).fetch("https://youtu.be/1")
            fail()
        } catch (_: IOException) {
        }
    }

    @Test fun readsTheCharacterSetFromThePage() = runTest {
        val page = """<meta charset="windows-1252"><title>Crème brûlée</title>""".toByteArray(charset("windows-1252"))
        assertEquals("Crème brûlée", fetcher(page).fetch("https://example.com/").title)
    }

    @Test fun asksASiteWithANumericAddressForItsLogo() = runTest {
        assertNull(SiteLogos(folder.root, fetcher(ByteArray(0))).of("https://[2001:db8::1]/page"))
        assertEquals("https://[2001:db8::1]/", asked.first())
    }
}
