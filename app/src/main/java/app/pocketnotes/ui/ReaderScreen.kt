package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.ArticleBlock
import app.pocketnotes.data.Run
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.TextStyle
import coil3.compose.AsyncImage
import java.io.File

/** Shows a saved article. Nothing here needs the internet, except the links in the text. */
@Composable
fun ReaderScreen(
    link: SavedLink,
    article: List<ArticleBlock>,
    onBack: () -> Unit,
    onOpenLink: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    StatusBarIcons()
    Column(modifier.fillMaxSize().background(colors.sheet).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Back, "Back", onBack, Modifier.offset((-11).dp), Color.Transparent, colors.ink)
            Box(Modifier.weight(1f))
            Chip("Open website", false, { onOpenLink(link.url) })
        }
        LazyColumn(
            // Long lines are hard to read on a tablet.
            Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Gutter, end = Gutter, top = 14.dp, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
        ) {
            item(contentType = "title") {
                Text(link.title, Modifier.semantics { heading() }, style = Type.title, color = colors.ink)
                Text(listOfNotNull(link.author, link.meta()).joinToString(" · "), Modifier.padding(top = 10.dp, bottom = 8.dp), style = Type.detail, color = colors.sub)
            }
            items(article, contentType = { it::class }) { block ->
                when (block) {
                    is ArticleBlock.Text -> TextBlock(block, onOpenLink)
                    is ArticleBlock.Image -> ImageBlock(block)
                    ArticleBlock.Divider -> HorizontalDivider(Modifier.padding(top = 24.dp, bottom = 8.dp), color = colors.line)
                }
            }
            if (!link.isDone) {
                item(contentType = "done") {
                    BigButton(link.kind.style.markDone, onDone, Modifier.fillMaxWidth().padding(top = 36.dp), quiet = true)
                }
            }
        }
    }
}

@Composable
private fun ImageBlock(image: ArticleBlock.Image) {
    val size = if (image.width != null && image.height != null) Modifier.aspectRatio(image.width.toFloat() / image.height) else Modifier
    AsyncImage(
        model = File(image.source),
        contentDescription = image.description,
        contentScale = ContentScale.Fit,
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp).fillMaxWidth().then(size).clip(Shapes.photo).background(AppTheme.colors.surface),
    )
}

@Composable
private fun TextBlock(block: ArticleBlock.Text, onOpenLink: (String) -> Unit) {
    val colors = AppTheme.colors
    val text = remember(block) { styled(block.runs, onOpenLink) }
    val indent = Modifier.padding(start = (20 * (block.depth - 1)).coerceIn(0, 80).dp)
    when (block.style) {
        TextStyle.HEADING -> Text(text, Modifier.padding(top = 30.dp).semantics { heading() }, style = Type.empty, color = colors.ink)
        TextStyle.CAPTION -> Text(text, Modifier.padding(top = 6.dp, bottom = 4.dp), style = Type.meta, color = colors.sub)
        TextStyle.CODE -> Box(
            Modifier.padding(top = 16.dp).fillMaxWidth().background(colors.surface, Shapes.control).horizontalScroll(rememberScrollState()).padding(14.dp),
        ) { Text(text, style = Type.meta.copy(fontFamily = FontFamily.Monospace), color = colors.ink, softWrap = false) }
        TextStyle.QUOTE -> Row(Modifier.padding(top = 16.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(colors.accent, Shapes.round))
            if (block.depth == 0) Text(text, style = Type.reading, color = colors.sub)
            else Marked(block.marker) { Text(text, style = Type.reading, color = colors.sub) }
        }
        TextStyle.PARAGRAPH ->
            if (block.depth == 0) Text(text, Modifier.padding(top = 16.dp), style = Type.reading, color = colors.ink)
            else Box(indent.padding(top = 10.dp)) { Marked(block.marker) { Text(text, style = Type.reading, color = colors.ink) } }
    }
}

/** A list item. Without a marker it is a later paragraph of the item above, and lines up with it. */
@Composable
private fun Marked(marker: String?, content: @Composable () -> Unit) = Row {
    Text(marker.orEmpty(), Modifier.widthIn(min = 24.dp).padding(end = 6.dp), style = Type.reading, color = AppTheme.colors.sub)
    content()
}

private fun styled(runs: List<Run>, onOpenLink: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    runs.forEach { run ->
        val style = SpanStyle(
            fontWeight = if (run.bold) FontWeight.Medium else null,
            fontStyle = if (run.italic) FontStyle.Italic else null,
            fontFamily = if (run.code) FontFamily.Monospace else null,
        )
        withStyle(style) {
            val address = run.link
            if (address == null) append(run.text)
            else withLink(LinkAnnotation.Clickable(address, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))) { onOpenLink(address) }) { append(run.text) }
        }
    }
}
