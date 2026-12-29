package app.pocketnotes.data

import net.dankito.readability4j.extended.Readability4JExtended
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.safety.Cleaner
import org.jsoup.safety.Safelist

/** A stretch of text that looks the same throughout. */
data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val link: String? = null)

enum class TextStyle { PARAGRAPH, HEADING, QUOTE, CODE, CAPTION }

sealed interface ArticleBlock {
    /** [marker] is the bullet or number of a list item, and [depth] how deep its list is nested. */
    data class Text(val runs: List<Run>, val style: TextStyle, val marker: String? = null, val depth: Int = 0) : ArticleBlock {
        val text get() = runs.joinToString("") { it.text }
    }

    /** [source] is a web address on the page, and a file name once the article is saved. */
    data class Image(val source: String, val description: String?, val width: Int?, val height: Int?) : ArticleBlock

    data object Divider : ArticleBlock
}

/**
 * The article on a page, reduced to the few tags that [articleBlocks] reads, or null when there is none to keep.
 * Changes [page].
 */
fun extractArticle(page: Document, minLength: Int): Element? {
    if (page.isPaidFor()) return null // What such a page shows without an account is only the start.
    page.select("img").forEach(::settleImage)
    val title = page.title()
    val found = Readability4JExtended(page.location(), page).parse().articleContent ?: return null
    // Cleaning needs the address of the page, to complete the links in it.
    val article = Cleaner(articleTags).clean(Jsoup.parse(found.outerHtml(), page.location())).body()
    // The reader shows the title itself.
    article.selectFirst("h1, h2")?.takeIf { it.text().isNotBlank() && title.contains(it.text(), ignoreCase = true) }?.remove()
    return article.takeIf { it.text().length >= minLength }
}

private val articleTags = Safelist.none()
    .addTags(
        "p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "ul", "ol", "li", "dl", "dt", "dd",
        "figure", "figcaption", "img", "hr", "br", "table", "tr", "td", "th", "a", "b", "strong", "i", "em", "code",
    )
    .addAttributes("a", "href").addProtocols("a", "href", "http", "https")
    .addAttributes("img", "src", "alt").addProtocols("img", "src", "http", "https")

private fun Document.isPaidFor(): Boolean =
    structuredData().any { it.opt("isAccessibleForFree")?.toString().equals("false", ignoreCase = true) }

/** Many pages load pictures late and keep the real address in another attribute until then. */
private fun settleImage(image: Element) {
    val candidates = sequenceOf(image.attr("data-src"), image.attr("data-lazy-src"), image.attr("data-original")) +
        sequenceOf(image.attr("data-srcset"), image.attr("srcset")).map(::pickFromSet) +
        image.attr("src") +
        image.parents().firstOrNull { it.normalName() == "picture" }?.select("source").orEmpty().asSequence()
            .map { pickFromSet(it.attr("data-srcset").ifBlank { it.attr("srcset") }) }
    val base = image.baseUri().toHttpUrlOrNull()
    val address = candidates.filter { it.isNotBlank() && !it.startsWith("data:") }.firstNotNullOfOrNull { base?.resolve(it.trim()) } ?: return
    // Android blocks plain http, and nearly every site also answers on https.
    image.attr("src", address.newBuilder().scheme("https").apply { if (address.port == 80) port(443) }.build().toString())
    listOf("srcset", "data-src", "data-srcset", "data-lazy-src", "data-original", "loading").forEach(image::removeAttr)
}

private val setEntry = Regex("""(\S*[^\s,])(?:\s+([\d.]+)([wx]))?\s*(?:,|$)""")

/** The smallest picture that still fills a phone screen, or else the largest. */
private fun pickFromSet(set: String): String {
    val sizes = setEntry.findAll(set).map { match ->
        val (address, size, unit) = match.destructured
        address to (size.toFloatOrNull() ?: 1f) * (if (unit == "w") 1f else 600f)
    }.toList()
    return (sizes.filter { it.second >= 1000 }.minByOrNull { it.second } ?: sizes.maxByOrNull { it.second })?.first.orEmpty()
}

fun articleBlocks(article: Element): List<ArticleBlock> = BlockReader().read(article)

private class BlockReader {
    private data class Place(
        val style: TextStyle = TextStyle.PARAGRAPH,
        val depth: Int = 0,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val code: Boolean = false,
        val link: String? = null,
    )

    private val blocks = mutableListOf<ArticleBlock>()
    private val runs = mutableListOf<Run>()
    private var marker: String? = null

    fun read(article: Element): List<ArticleBlock> {
        visit(article, Place())
        endBlock(Place())
        return blocks
    }

    private fun visit(node: Node, place: Place) {
        if (node is TextNode) return add(if (place.style == TextStyle.CODE) node.wholeText else node.wholeText.replace(spaces, " "), place)
        if (node !is Element) return
        fun children(inside: Place) = node.childNodes().forEach { visit(it, inside) }
        fun block(inside: Place) {
            endBlock(place)
            children(inside)
            endBlock(inside)
        }
        when (node.normalName()) {
            "br" -> add("\n", place)
            "hr" -> {
                endBlock(place)
                blocks += ArticleBlock.Divider
            }
            "img" -> {
                endBlock(place)
                node.attr("src").ifEmpty { null }?.let {
                    blocks += ArticleBlock.Image(it, node.attr("alt").ifBlank { null }, node.attr("width").toIntOrNull(), node.attr("height").toIntOrNull())
                }
            }
            "b", "strong", "dt" -> if (node.normalName() == "dt") block(place.copy(bold = true)) else children(place.copy(bold = true))
            "i", "em" -> children(place.copy(italic = true))
            "code" -> children(place.copy(code = true))
            "a" -> children(place.copy(link = node.attr("href").ifEmpty { null }))
            "h1", "h2", "h3", "h4", "h5", "h6" -> block(place.copy(style = TextStyle.HEADING))
            "blockquote" -> block(place.copy(style = TextStyle.QUOTE))
            "pre" -> block(place.copy(style = TextStyle.CODE))
            "figcaption" -> block(place.copy(style = TextStyle.CAPTION))
            "ul", "ol" -> block(place.copy(depth = place.depth + 1))
            "li" -> {
                endBlock(place)
                val list = node.parent()?.takeIf { it.normalName() == "ol" }
                marker = if (list == null) "•" else "${list.children().filter { it.normalName() == "li" }.indexOf(node) + 1}."
                children(place)
                endBlock(place)
                marker = null // An item with nothing in it leaves its marker behind.
            }
            // Tables rarely fit a phone, so each row becomes one line.
            "td", "th" -> {
                if (node.elementSiblingIndex() > 0 && runs.isNotEmpty()) add(" · ", place)
                children(place)
            }
            "body", "p", "div", "section", "article", "figure", "table", "tr", "dl", "dd" -> block(place)
            else -> children(place)
        }
    }

    private fun add(text: String, place: Place) {
        if (place.style != TextStyle.CODE) {
            val before = runs.lastOrNull()?.text?.last()
            val rest = if (before == null || before == ' ' || before == '\n') text.trimStart(' ') else text
            if (rest.isEmpty() || (before == null && rest.isBlank())) return
            return append(rest, place)
        }
        if (text.isNotEmpty()) append(text, place)
    }

    private fun append(text: String, place: Place) {
        val run = Run(text, place.bold, place.italic, place.code, place.link)
        val last = runs.lastOrNull()
        if (last?.copy(text = "") == run.copy(text = "")) runs[runs.lastIndex] = run.copy(text = last.text + text) else runs += run
    }

    private fun endBlock(place: Place) {
        while (runs.isNotEmpty()) {
            val last = runs.removeAt(runs.lastIndex)
            val trimmed = last.text.trimEnd()
            if (trimmed.isEmpty()) continue
            runs += last.copy(text = trimmed)
            blocks += ArticleBlock.Text(runs.toList(), place.style, marker, place.depth)
            marker = null // A second paragraph in the same item has no bullet of its own.
            runs.clear()
        }
    }

    private companion object {
        val spaces = Regex("""[\s\u00A0]+""")
    }
}
