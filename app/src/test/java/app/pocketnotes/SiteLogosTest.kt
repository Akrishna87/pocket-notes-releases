package app.pocketnotes

import app.pocketnotes.data.logoAddresses
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

class SiteLogosTest {
    private fun logos(head: String) = logoAddresses(Jsoup.parse("<head>$head</head>", "https://site.in/"))

    @Test
    fun `takes the smallest logo that is large enough, then smaller ones`() = assertEquals(
        listOf("https://site.in/192.png", "https://site.in/512.png", "https://site.in/apple.png", "https://site.in/any.ico"),
        logos(
            """<link rel="icon" href="/any.ico"><link rel="icon" sizes="32x32" href="/32.png"><link rel="icon" sizes="512x512" href="/512.png">
            <link rel="ICON" sizes="192x192" href="/192.png"><link rel="apple-touch-icon" href="apple.png">""",
        ),
    )

    @Test
    fun `leaves out what is no picture the app can show`() =
        assertEquals(emptyList<String>(), logos("""<link rel="mask-icon" href="/m.svg"><link rel="icon" href="/i.svg"><link rel="icon" href="http://site.in/i.png"><link rel="stylesheet" href="/s.css">"""))
}
