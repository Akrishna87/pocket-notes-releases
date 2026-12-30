package app.pocketnotes

import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.OpenPlace
import app.pocketnotes.data.encryptedAddress
import app.pocketnotes.data.findUrl
import app.pocketnotes.data.guessKind
import app.pocketnotes.data.placeToOpen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkUrlTest {
    @Test fun findsLinkInsideSharedText() {
        assertEquals("https://example.com/soup", findUrl("Try this (https://example.com/soup). So good!"))
        assertEquals("https://en.wikipedia.org/wiki/Dal_(food)", findUrl("https://en.wikipedia.org/wiki/Dal_(food)"))
    }

    @Test fun acceptsTypedDomainButNotPlainWords() {
        assertEquals("https://example.com/a?b=1", findUrl("  example.com/a?b=1 "))
        assertNull(findUrl("remember the milk"))
        assertNull(findUrl("so good. thanks"))
        assertNull(findUrl(""))
    }

    @Test fun dropsTrackingAndKeepsTheRest() {
        assertEquals("https://example.com/a?id=7", findUrl("https://Example.com/a?utm_source=x&id=7&fbclid=abc"))
        assertEquals("https://example.com/a", findUrl("https://example.com/a?utm_source=x"))
        assertEquals("https://youtu.be/abc", findUrl("https://youtu.be/abc?si=tracker"))
        assertEquals("https://example.com/a?si=7", findUrl("https://example.com/a?si=7"))
    }

    @Test fun guessesKindFromAddress() {
        assertEquals(LinkKind.VIDEO, guessKind("https://m.youtube.com/watch?v=1"))
        assertEquals(LinkKind.PODCAST, guessKind("https://open.spotify.com/episode/1"))
        assertEquals(LinkKind.PODCAST, guessKind("https://pocketcasts.com/episode/1"))
        assertEquals(LinkKind.OTHER, guessKind("https://open.spotify.com/track/1"))
        assertEquals(LinkKind.RECIPE, guessKind("https://food.example/recipes/dal"))
        assertEquals(LinkKind.OTHER, guessKind("https://notyoutube.com/x"))
    }

    @Test fun choosesWhereToOpen() {
        assertEquals(OpenPlace.IN_APP, placeToOpen("https://youtu.be/abc", LinkKind.VIDEO))
        assertEquals(OpenPlace.IN_APP, placeToOpen("https://www.youtube.com/watch?v=abc", LinkKind.PODCAST))
        assertEquals(OpenPlace.IN_APP, placeToOpen("https://example.com/news", LinkKind.ARTICLE))
        assertEquals(OpenPlace.IN_APP, placeToOpen("https://x.com/someone/status/1", LinkKind.OTHER))
        assertEquals(OpenPlace.IN_APP, placeToOpen("https://mobile.twitter.com/someone/status/1", LinkKind.VIDEO))
        assertEquals(OpenPlace.OTHER_APP_IF_INSTALLED, placeToOpen("https://netflix.com/title/1", LinkKind.OTHER))
        assertEquals(OpenPlace.OTHER_APP, placeToOpen("https://open.spotify.com/episode/1", LinkKind.PODCAST))
        assertEquals(OpenPlace.OTHER_APP_IF_INSTALLED, placeToOpen("https://www.instagram.com/reel/1", LinkKind.VIDEO))
        assertEquals(OpenPlace.OTHER_APP_IF_INSTALLED, placeToOpen("https://example.com", LinkKind.OTHER))
    }

    @Test fun usesTheEncryptedAddress() {
        assertEquals("https://example.com/a?u=http://b", encryptedAddress("http://example.com/a?u=http://b"))
        assertEquals("https://example.com/", encryptedAddress("HTTP://example.com/"))
        assertEquals("https://example.com/", encryptedAddress("https://example.com/"))
    }
}
