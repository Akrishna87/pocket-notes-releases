package app.pocketnotes

import android.content.Intent
import app.pocketnotes.ui.appIntent
import androidx.core.net.toUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class AppIntentTest {
    @Test fun aPageCannotReachFilesOrStopTheApp() {
        assertNull(appIntent("file:///sdcard/a.txt".toUri()))
        assertNull(appIntent("intent:///sdcard/a.txt#Intent;scheme=file;end".toUri()))
        assertNull(appIntent("intent://some.app/1#Intent;scheme=content;end".toUri()))
        assertNull(appIntent("intent://a#Intent;scheme=market;i.count=many;end".toUri()))
    }

    @Test fun aPageCannotNameOneScreenOfAnApp() {
        val intent = appIntent("intent://a#Intent;scheme=market;component=other.app/.Hidden;launchFlags=0x3;end".toUri())!!
        assertNull(intent.component)
        assertEquals(0, intent.flags)
        assertTrue(Intent.CATEGORY_BROWSABLE in intent.categories)
        assertEquals("mailto:a@b.in", appIntent("mailto:a@b.in".toUri())!!.dataString)
    }
}
