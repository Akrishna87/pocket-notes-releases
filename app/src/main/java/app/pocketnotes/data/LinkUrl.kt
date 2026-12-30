package app.pocketnotes.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val webUrl = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
private val bareDomain = Regex("""(?:[a-z0-9-]+\.)+[a-z]{2,}(?:[/?#][^\s<>"]*)?""", RegexOption.IGNORE_CASE)
private val trackingParams = setOf("fbclid", "gclid", "dclid", "msclkid", "igshid", "igsh", "mc_cid", "mc_eid", "at_medium", "at_campaign")
private val siHosts = listOf("youtube.com", "youtu.be", "spotify.com")

/** Finds the first link in shared or typed text, such as "Try this: example.com/soup." */
fun findUrl(text: String): String? {
    val trimmed = text.trim()
    val found = webUrl.find(trimmed)?.value
        ?: bareDomain.matchEntire(trimmed)?.let { "https://${it.value}" }
        ?: return null
    return cleanUrl(trimTrailingPunctuation(found))
}

/** Drops tracking parameters, so the same page shared from two places is saved once. */
fun cleanUrl(url: String): String? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    val tracking = parsed.queryParameterNames.filter { name ->
        name.startsWith("utm_") || name in trackingParams ||
            (name == "si" && siHosts.any(parsed::isOn))
    }
    if (tracking.isEmpty()) return parsed.toString()
    return parsed.newBuilder().apply { tracking.forEach(::removeAllQueryParameters) }.build()
        .let { if (it.querySize == 0) it.newBuilder().query(null).build() else it }
        .toString()
}

fun HttpUrl.isOn(domain: String) = host == domain || host.endsWith(".$domain")

fun siteNameOf(url: String): String = url.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: url

/** A first guess from the address alone, used until the page itself has been read. */
fun guessKind(url: String): LinkKind {
    val parsed = url.toHttpUrlOrNull() ?: return LinkKind.OTHER
    fun on(vararg domains: String) = domains.any(parsed::isOn)
    val path = parsed.encodedPath.lowercase()
    return when {
        on("podcasts.apple.com", "podcasts.google.com", "overcast.fm", "pocketcasts.com", "pca.st", "castbox.fm") -> LinkKind.PODCAST
        on("spotify.com") && ("/episode/" in path || "/show/" in path) -> LinkKind.PODCAST
        on("youtube.com", "youtu.be", "vimeo.com", "twitch.tv", "dailymotion.com") -> LinkKind.VIDEO
        "recipe" in path || "recipe" in parsed.host -> LinkKind.RECIPE
        else -> LinkKind.OTHER
    }
}

enum class OpenPlace { IN_APP, OTHER_APP, OTHER_APP_IF_INSTALLED }

private val alwaysInApp = listOf("twitter.com", "x.com", "t.co")

/**
 * Pages, videos and Twitter posts open inside the app. Podcasts go to their own app, because sound here stops when the screen turns off.
 * Anything else, such as a map or an Instagram post, opens in its own app if the phone has one.
 */
fun placeToOpen(url: String, kind: LinkKind): OpenPlace = when {
    url.toHttpUrlOrNull()?.let { parsed -> alwaysInApp.any(parsed::isOn) } == true -> OpenPlace.IN_APP
    guessKind(url) == LinkKind.VIDEO || kind == LinkKind.ARTICLE || kind == LinkKind.RECIPE -> OpenPlace.IN_APP
    kind == LinkKind.PODCAST -> OpenPlace.OTHER_APP
    else -> OpenPlace.OTHER_APP_IF_INSTALLED
}

/** Android blocks unencrypted pages in apps, and nearly every site has an encrypted address too. */
fun encryptedAddress(url: String): String = if (url.startsWith("http://", ignoreCase = true)) "https://" + url.substring(7) else url

private fun trimTrailingPunctuation(url: String): String {
    var end = url.length
    while (end > 0) {
        val last = url[end - 1]
        val unmatchedBracket = last == ')' && url.substring(0, end).let { s -> s.count { it == ')' } > s.count { it == '(' } }
        if (last in ".,;:!?'\"]}*" || unmatchedBracket) end-- else break
    }
    return url.substring(0, end)
}
