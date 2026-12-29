package app.pocketnotes.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.pocketnotes.R
import app.pocketnotes.data.LinkKind

/**
 * The whole look lives in this file: colours, type, shapes and the words for each kind.
 * There is no accent colour on purpose. Photos bring the colour.
 */

data class AppColors(
    val background: Color,
    val sheet: Color,
    val ink: Color,
    val sub: Color,
    val surface: Color,
    val line: Color,
    val edge: Color,
    val isDark: Boolean,
)

/** Used on top of photos, where the theme does not apply. */
val Ink = Color(0xFF161616)

private val LightColors = AppColors(
    background = Color.White, sheet = Color.White, ink = Ink, sub = Color(0xFF66645F),
    surface = Color(0xFFF3F3F2), line = Color(0xFFE6E5E3), edge = Color(0xFFBDBBB6), isDark = false,
)
private val DarkColors = AppColors(
    background = Color(0xFF131313), sheet = Color(0xFF1C1C1C), ink = Color(0xFFF3F2F0), sub = Color(0xFFA9A7A3),
    surface = Color(0xFF242424), line = Color(0xFF2C2C2C), edge = Color(0xFF55534F), isDark = true,
)

private val LocalColors = staticCompositionLocalOf { LightColors }

/** Newsreader draws finer strokes at large sizes, which its optical size axis controls. */
@OptIn(ExperimentalTextApi::class)
private fun newsreader(opticalSize: Float) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium).map {
        Font(
            R.font.newsreader, it,
            variationSettings = FontVariation.Settings(FontVariation.weight(it.weight), FontVariation.Setting("opsz", opticalSize)),
        )
    },
)

private val Display = newsreader(32f)
private val Serif = newsreader(20f)

@OptIn(ExperimentalTextApi::class)
private val Sans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
        Font(R.font.instrument_sans, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun text(family: FontFamily, size: Int, weight: FontWeight, line: Float, spacing: Float = 0f) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = (size * line).sp, letterSpacing = spacing.em)

object Type {
    val screen = text(Display, 34, FontWeight.Medium, 1.08f, -0.015f)
    val lead = text(Display, 28, FontWeight.Medium, 1.12f, -0.01f)
    val sheet = text(Display, 28, FontWeight.Medium, 1.1f)
    val empty = text(Serif, 24, FontWeight.Medium, 1.2f)
    val name = text(Serif, 21, FontWeight.Medium, 1.2f)
    val row = text(Serif, 20, FontWeight.Medium, 1.2f)
    val about = text(Serif, 19, FontWeight.Normal, 1.45f)

    val body = text(Sans, 16, FontWeight.Normal, 1.4f)
    val button = text(Sans, 16, FontWeight.SemiBold, 1.3f)
    val buttonQuiet = text(Sans, 16, FontWeight.Medium, 1.3f)
    val section = text(Sans, 15, FontWeight.SemiBold, 1.3f)
    val chip = text(Sans, 15, FontWeight.Medium, 1.3f)
    val detail = text(Sans, 15, FontWeight.Normal, 1.4f)
    val meta = text(Sans, 14, FontWeight.Normal, 1.4f)
    val nav = text(Sans, 13, FontWeight.Medium, 1.3f)
}

/** The date and time pickers take their text styles from here. Everything else uses [Type]. */
private val PickerType = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Sans), displayMedium = displayMedium.copy(fontFamily = Sans),
        headlineLarge = Type.sheet, titleMedium = titleMedium.copy(fontFamily = Sans), titleSmall = titleSmall.copy(fontFamily = Sans),
        bodyLarge = bodyLarge.copy(fontFamily = Sans), labelLarge = labelLarge.copy(fontFamily = Sans), labelMedium = labelMedium.copy(fontFamily = Sans),
    )
}

object Shapes {
    val photo = RoundedCornerShape(6.dp)
    val control = RoundedCornerShape(8.dp)
    val sheet = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    val tick = RoundedCornerShape(4.dp)
    val round = RoundedCornerShape(50)
}

class KindStyle(
    /** One of them, such as "Recipe". */
    val name: String,
    /** All of them, for the tabs. */
    val plural: String,
    val icon: ImageVector,
    val open: String,
    val markDone: String,
    val done: String,
)

private val kindStyles = mapOf(
    LinkKind.ARTICLE to KindStyle("Article", "Articles", Icons.Book, "Open article", "Finished", "Read"),
    LinkKind.PODCAST to KindStyle("Podcast", "Podcasts", Icons.Headphones, "Play episode", "Finished", "Heard"),
    LinkKind.RECIPE to KindStyle("Recipe", "Recipes", Icons.Cutlery, "Open recipe", "Cooked it", "Cooked"),
    LinkKind.VIDEO to KindStyle("Video", "Videos", Icons.Play, "Watch video", "Watched", "Watched"),
    LinkKind.IMAGE to KindStyle("Image", "Images", Icons.Image, "View image", "Finished", "Done"),
    LinkKind.OTHER to KindStyle("Link", "Other", Icons.Link, "Open link", "Finished", "Done"),
)

val LinkKind.style: KindStyle get() = kindStyles.getValue(this)

object AppTheme {
    val colors: AppColors @Composable get() = LocalColors.current
}

@Composable
fun PocketNotesTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.ink, onPrimary = colors.background,
        background = colors.background, onBackground = colors.ink,
        surface = colors.background, onSurface = colors.ink, onSurfaceVariant = colors.sub,
        surfaceContainerHigh = colors.sheet,
        // The rest is for the date and time pickers.
        surfaceContainer = colors.sheet, surfaceContainerHighest = colors.surface, outline = colors.edge, outlineVariant = colors.line,
        primaryContainer = colors.line, onPrimaryContainer = colors.ink,
        secondaryContainer = colors.ink, onSecondaryContainer = colors.background,
        tertiaryContainer = colors.ink, onTertiaryContainer = colors.background,
    )
    CompositionLocalProvider(LocalColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = PickerType, content = content)
    }
}
