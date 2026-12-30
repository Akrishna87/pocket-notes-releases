package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.pocketnotes.PocketNotesApp
import app.pocketnotes.data.LinkKind
import coil3.compose.AsyncImage
import java.io.File

/** What a cover is made from: the page it stands for, and the name of the site. */
class CoverOf(val page: String, val site: String, val kind: LinkKind)

/**
 * Stands in for a photo. The pattern and colour say which kind it is, and shift a little from site to site. On it lies
 * the site's logo, or the first letter of its name when there is no logo.
 */
@Composable
fun Cover(of: CoverOf, modifier: Modifier = Modifier, shape: Shape = Shapes.photo) {
    val seed = of.site.lowercase().hashCode() and 0xFFFF
    val logo = siteLogo(of.page)
    BoxWithConstraints(
        modifier.clip(shape).drawBehind {
            drawRect(of.kind.coverBrush(seed, size))
            pattern(of.kind, seed)
        }.clearAndSetSemantics {}, // The text beside it says all of this.
        contentAlignment = Alignment.Center,
    ) {
        val plate = minOf(maxWidth * 0.58f, maxHeight * 0.5f, 88.dp)
        when {
            logo != null -> Box(Modifier.size(plate).clip(RoundedCornerShape(plate * 0.26f)).background(Color.White).padding(plate * 0.1f)) {
                AsyncImage(logo, null, Modifier.fillMaxSize().clip(RoundedCornerShape(plate * 0.16f)), contentScale = ContentScale.Fit)
            }
            of.kind == LinkKind.IMAGE -> Icon(Icons.Image, null, Modifier.size(plate), tint = Color.White)
            else -> Text(of.site.firstLetter(), style = Type.screen.copy(fontSize = with(LocalDensity.current) { (plate * 0.85f).toSp() }), color = Color.White)
        }
    }
}

@Composable
private fun siteLogo(page: String): File? {
    // Previews and tests have no app behind them.
    val logos = (LocalContext.current.applicationContext as? PocketNotesApp)?.siteLogos ?: return null
    val logo by produceState(logos.ready(page), page) { value = logos.of(page) }
    return logo
}

private fun String.firstLetter(): String {
    val name = trim().removePrefix("www.")
    if (name.isEmpty()) return "•"
    return String(Character.toChars(name.codePointAt(0))).uppercase()
}

private val LinkKind.hue: Float
    get() = when (this) {
        LinkKind.ARTICLE -> 214f
        LinkKind.PODCAST -> 264f
        LinkKind.RECIPE -> 22f
        LinkKind.VIDEO -> 350f
        LinkKind.IMAGE -> 154f
        LinkKind.OTHER -> 202f
    }

private fun LinkKind.coverBrush(seed: Int, size: Size): Brush {
    val hue = (hue + seed % 25 - 12 + 360) % 360
    val saturation = if (this == LinkKind.OTHER) 0.24f else 0.6f
    val colors = listOf(Color.hsl(hue, saturation, 0.40f), Color.hsl((hue + 350) % 360, saturation, 0.24f))
    return if (seed / 25 % 2 == 0) Brush.linearGradient(colors, Offset.Zero, Offset(size.width, size.height))
    else Brush.linearGradient(colors, Offset(size.width, 0f), Offset(0f, size.height))
}

/** Large, quiet shapes that run off the edge. */
private fun DrawScope.pattern(kind: LinkKind, seed: Int) {
    val unit = maxOf(size.width, size.height)
    val left = seed / 50 % 2 == 0
    val corner = Offset(if (left) size.width * 0.08f else size.width * 0.92f, size.height * (0.8f + seed % 3 * 0.1f))
    val faint = Color.White.copy(alpha = 0.09f)
    when (kind) {
        // Lines of text on a page.
        LinkKind.ARTICLE -> repeat(7) { line ->
            val length = size.width * (0.55f + (seed shr line and 3) * 0.13f)
            val thick = size.height * 0.055f
            drawRoundRect(faint, Offset(if (left) -thick else size.width - length + thick, size.height * (0.06f + line * 0.14f)), Size(length, thick), CornerRadius(thick / 2))
        }
        // Sound that spreads.
        LinkKind.PODCAST -> repeat(5) { ring -> drawCircle(faint, unit * (0.16f + ring * 0.17f), corner, style = Stroke(unit * 0.05f)) }
        // Plates.
        LinkKind.RECIPE -> {
            drawCircle(faint, unit * 0.62f, corner)
            drawCircle(faint, unit * 0.44f, corner)
            drawCircle(faint, unit * 0.13f, Offset(size.width - corner.x, size.height * 0.16f))
        }
        // Play signs behind each other.
        LinkKind.VIDEO -> repeat(3) { step ->
            val x = size.width * (-0.15f + step * 0.34f)
            drawPath(Path().apply { moveTo(x, -size.height * 0.1f); lineTo(x + unit * 0.62f, size.height / 2); lineTo(x, size.height * 1.1f); close() }, faint)
        }
        LinkKind.IMAGE, LinkKind.OTHER -> repeat(3) { step ->
            val side = unit * (0.95f - step * 0.27f)
            drawRoundRect(faint, corner - Offset(side / 2, side / 2), Size(side, side), CornerRadius(side * 0.24f))
        }
    }
}
