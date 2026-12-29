package app.pocketnotes

import app.pocketnotes.data.AppUpdate
import app.pocketnotes.data.UpdateStatus
import app.pocketnotes.data.isNewer
import app.pocketnotes.data.updateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class UpdatesTest {
    private val apk = "https://github.com/Akrishna87/pocket-notes-releases/raw/main/pocket-notes.apk"
    private fun latest(version: String, apk: String = this.apk) = """{"version":"$version","apk":"$apk"}"""

    @Test fun versionsCompareAsNumbers() {
        assertTrue(isNewer("0.10.0", than = "0.9.0"))
        assertTrue(isNewer("1.0", than = "0.9.9"))
        assertFalse(isNewer("0.3.0", than = "0.3.0"))
        assertFalse(isNewer("0.3", than = "0.3.0"))
        assertFalse(isNewer("0.2.9", than = "0.3.0"))
    }

    @Test fun aNewerVersionIsOffered() {
        assertEquals(UpdateStatus.Available(AppUpdate("0.10.0", apk)), updateStatus(latest("0.10.0"), "0.9.0"))
        assertEquals(UpdateStatus.UpToDate, updateStatus(latest("0.10.0"), "0.10.0"))
    }

    @Test fun onlyTheDownloadRepoCanOfferAnUpdate() {
        assertEquals(null, updateStatus(latest("0.10.0", "https://github.com/someone/else/raw/main/a.apk"), "0.9.0"))
        assertEquals(null, updateStatus("""{"version":"0.10.0"}""", "0.9.0"))
        assertEquals(null, updateStatus("<html>", "0.9.0"))
    }
}
