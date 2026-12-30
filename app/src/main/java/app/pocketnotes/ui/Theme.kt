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
 * A dark teal carries the app, amber is kept for Save, and every kind has a colour of its own.
 */

data class AppColors(
    val background: Color,
    val sheet: Color,
    /** The block of colour behind a screen's title. It is dark in both themes. */
    val header: Color,
    val onHeader: Color,
    val onHeaderSub: Color,
    val headerField: Color,
    /** Main buttons and chosen options. */
    val primary: Color,
    val onPrimary: Color,
    /** Quieter buttons. */
    val soft: Color,
    val onSoft: Color,
    /** Only for Save. */
    val accent: Color,
    val onAccent: Color,
    val ink: Color,
    val sub: Color,
    val surface: Color,
    val line: Color,
    val edge: Color,
    val isDark: Boolean,
)

/** Used on top of photos, where the theme does not apply. */
val Ink = Color(0xFF0F1F2E)

private val LightColors = AppColors(
    background = Color(0xFFEEF1F4), sheet = Color.White,
    header = Color(0xFF0B3B4A), onHeader = Color.White, onHeaderSub = Color(0xFFC9DCE2), headerField = Color(0x1FFFFFFF),
    primary = Color(0xFF0B3B4A), onPrimary = Color.White, soft = Color(0xFFE1ECF0), onSoft = Color(0xFF0B3B4A),
    accent = Color(0xFFFFB23E), onAccent = Color(0xFF2B1A00),
    ink = Ink, sub = Color(0xFF556672), surface = Color(0xFFE6EBEF), line = Color(0xFFE4E9ED), edge = Color(0xFFC6D0D6), isDark = false,
)
private val DarkColors = AppColors(
    background = Color(0xFF0B1418), sheet = Color(0xFF16232A),
    header = Color(0xFF0E303C), onHeader = Color.White, onHeaderSub = Color(0xFFB5CBD3), headerField = Color(0x1FFFFFFF),
    primary = Color(0xFF9AD5E4), onPrimary = Color(0xFF05242D), soft = Color(0xFF233842), onSoft = Color(0xFFCDE8F0),
    accent = Color(0xFFFFB23E), onAccent = Color(0xFF2B1A00),
    ink = Color(0xFFEFF4F6), sub = Color(0xFFA4B4BC), surface = Color(0xFF22323A), line = Color(0xFF24343C), edge = Color(0xFF41545E), isDark = true,
)

private val LocalColors = staticCompositionLocalOf { LightColors }

/** For reading long articles only. */
@OptIn(ExperimentalTextApi::class)
private val Serif = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium).map {
        Font(
            R.font.newsreader, it,
            variationSettings = FontVariation.Settings(FontVariation.weight(it.weight), FontVariation.Setting("opsz", 20f)),
        )
    },
)

@OptIn(ExperimentalTextApi::class)
private val Sans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.figtree, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun text(family: FontFamily, size: Int, weight: FontWeight, line: Float, spacing: Float = 0f) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = (size * line).sp, letterSpacing = spacing.em)

object Type {
    val screen = text(Sans, 28, FontWeight.Bold, 1.15f, -0.02f)
    val title = text(Sans, 25, FontWeight.Bold, 1.2f, -0.015f)
    val sheet = text(Sans, 24, FontWeight.Bold, 1.2f, -0.015f)
    val empty = text(Sans, 21, FontWeight.Bold, 1.25f, -0.01f)
    val name = text(Sans, 18, FontWeight.Bold, 1.25f, -0.01f)
    val lead = text(Sans, 18, FontWeight.SemiBold, 1.25f)
    val row = text(Sans, 16, FontWeight.SemiBold, 1.28f)
    val about = text(Sans, 16, FontWeight.Normal, 1.5f)
    val reading = text(Serif, 19, FontWeight.Normal, 1.5f)

    val body = text(Sans, 16, FontWeight.Normal, 1.4f)
    val button = text(Sans, 16, FontWeight.SemiBold, 1.3f)
    val section = text(Sans, 15, FontWeight.SemiBold, 1.3f)
    val chip = text(Sans, 15, FontWeight.Medium, 1.3f)
    val detail = text(Sans, 15, FontWeight.Normal, 1.4f)
    val meta = text(Sans, 14, FontWeight.Normal, 1.4f)
    val nav = text(Sans, 12, FontWeight.SemiBold, 1.3f)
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
    val header = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    val card = RoundedCornerShape(20.dp)
    val photo = RoundedCornerShape(14.dp)
    val control = RoundedCornerShape(14.dp)
    val chip = RoundedCornerShape(12.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val tick = RoundedCornerShape(6.dp)
    val round = RoundedCornerShape(50)
}

/** A pale and a strong shade of one colour. In the dark theme the pale one becomes deep, and the strong one light. */
class KindColors(val soft: Color, val strong: Color, val softDark: Color, val strongDark: Color)

class KindStyle(
    /** One of them, such as "Recipe". */
    val name: String,
    /** All of them, for the tabs. */
    val plural: String,
    val icon: ImageVector,
    val open: String,
    val markDone: String,
    val done: String,
    private val colors: KindColors,
) {
    val soft: Color @Composable get() = if (AppTheme.colors.isDark) colors.softDark else colors.soft
    val strong: Color @Composable get() = if (AppTheme.colors.isDark) colors.strongDark else colors.strong
}

private val Blue = KindColors(Color(0xFFDDEBFC), Color(0xFF1C5FB4), Color(0xFF17324F), Color(0xFF9CC7FA))
private val Purple = KindColors(Color(0xFFECE4FB), Color(0xFF6A3BB8), Color(0xFF33254F), Color(0xFFCDB4FA))
private val Orange = KindColors(Color(0xFFFFE9D6), Color(0xFFA8490A), Color(0xFF47290F), Color(0xFFFFBE8A))
private val Red = KindColors(Color(0xFFFDE0E2), Color(0xFFB82839), Color(0xFF4A1D24), Color(0xFFFFB0B8))
private val Green = KindColors(Color(0xFFD9F1E4), Color(0xFF126B42), Color(0xFF133C29), Color(0xFF8FDDB5))
private val Slate = KindColors(Color(0xFFDFE7EC), Color(0xFF3F5665), Color(0xFF263740), Color(0xFFB4C8D3))

private val kindStyles = mapOf(
    LinkKind.ARTICLE to KindStyle("Article", "Articles", Icons.Book, "Open article", "Finished", "Read", Blue),
    LinkKind.PODCAST to KindStyle("Podcast", "Podcasts", Icons.Headphones, "Play episode", "Finished", "Heard", Purple),
    LinkKind.RECIPE to KindStyle("Recipe", "Recipes", Icons.Cutlery, "Open recipe", "Cooked it", "Cooked", Orange),
    LinkKind.VIDEO to KindStyle("Video", "Videos", Icons.Play, "Watch video", "Watched", "Watched", Red),
    LinkKind.IMAGE to KindStyle("Image", "Images", Icons.Image, "View image", "Finished", "Done", Green),
    LinkKind.OTHER to KindStyle("Link", "Other", Icons.Link, "Open link", "Finished", "Done", Slate),
)

val LinkKind.style: KindStyle get() = kindStyles.getValue(this)

object AppTheme {
    val colors: AppColors @Composable get() = LocalColors.current
}

@Composable
fun PocketNotesTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.primary, onPrimary = colors.onPrimary,
        background = colors.background, onBackground = colors.ink,
        surface = colors.background, onSurface = colors.ink, onSurfaceVariant = colors.sub,
        surfaceContainerHigh = colors.sheet,
        // The rest is for the date and time pickers.
        surfaceContainer = colors.sheet, surfaceContainerHighest = colors.surface, outline = colors.edge, outlineVariant = colors.line,
        primaryContainer = colors.soft, onPrimaryContainer = colors.onSoft,
        secondaryContainer = colors.primary, onSecondaryContainer = colors.onPrimary,
        tertiaryContainer = colors.primary, onTertiaryContainer = colors.onPrimary,
    )
    CompositionLocalProvider(LocalColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = PickerType, content = content)
    }
}
