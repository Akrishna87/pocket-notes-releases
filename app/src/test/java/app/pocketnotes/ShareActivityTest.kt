package app.pocketnotes

import android.content.Intent
import android.text.SpannableString
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = PocketNotesApp::class)
class ShareActivityTest {
    @Test fun takesALinkInStyledText() {
        val shared = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, SpannableString("See https://example.com/soup"))
        assertFalse(Robolectric.buildActivity(ShareActivity::class.java, shared).create().get().isFinishing)
    }
}
