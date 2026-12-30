package app.pocketnotes.ui

import android.app.Activity
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.isImage
import app.pocketnotes.data.isImageKey
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

/** Where to load a picture from: the web, or the app's own copy of a saved image. */
fun imageSource(context: Context, url: String): Any = if (isImageKey(url)) ImageStore.fileIn(ImageStore.folder(context), url) else url

/** The page's own picture, or a saved image. It takes no space when there is none, or when it cannot be loaded. */
@Composable
fun Photo(url: String?, modifier: Modifier = Modifier, shape: Shape = Shapes.photo, instead: @Composable () -> Unit = {}) {
    var failed by remember(url) { mutableStateOf(false) }
    if (url == null || failed) return instead()
    AsyncImage(
        model = imageSource(LocalContext.current, url),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onState = { if (it is AsyncImagePainter.State.Error) failed = true },
        modifier = modifier.clip(shape).background(AppTheme.colors.surface),
    )
}

/** The picture, or else a designed cover. */
@Composable
fun Thumbnail(url: String?, cover: CoverOf, modifier: Modifier = Modifier, shape: Shape = Shapes.photo) =
    Photo(url, modifier, shape) { Cover(cover, modifier, shape) }

val SavedLink.cover get() = CoverOf(url, siteName, kind)

@Composable
fun KindTile(kind: LinkKind, modifier: Modifier = Modifier, iconSize: Dp = 22.dp, shape: Shape = Shapes.photo) =
    IconTile(kind.style.icon, kind.style.soft, kind.style.strong, modifier, iconSize, shape)

@Composable
fun IconTile(icon: ImageVector, fill: Color, tint: Color, modifier: Modifier = Modifier, iconSize: Dp = 22.dp, shape: Shape = Shapes.photo) =
    Box(modifier.clip(shape).background(fill), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(iconSize), tint = tint) }

/** A white block that lies on the page. */
@Composable
fun Modifier.card(shape: Shape = Shapes.card, height: Dp = 6.dp): Modifier {
    val colors = AppTheme.colors
    val shade = Color(0x660B3B4A)
    return (if (colors.isDark) this else shadow(height, shape, ambientColor = shade, spotColor = shade)).clip(shape).background(colors.sheet)
}

/** The coloured block at the top of a screen. [content] goes under the title. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    /** A card that lies half on the block and half below it. */
    overlap: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().padding(bottom = if (overlap == null) 0.dp else 46.dp).background(AppTheme.colors.header, Shapes.header))
        Column {
            HeaderText(title, onBack, actions, content)
            overlap?.invoke()
        }
    }
}

@Composable
private fun HeaderText(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 20.dp)) {
        if (onBack == null) {
            Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.screen, color = colors.onHeader)
                actions()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderButton(Icons.Back, "Back", onBack, Modifier.offset((-11).dp))
                Spacer(Modifier.weight(1f))
                actions()
            }
            Text(title, Modifier.padding(top = 6.dp).semantics { heading() }, style = Type.screen, color = colors.onHeader)
        }
        content()
    }
}

/** Keeps the clock on the header's colour after the header has scrolled away. */
@Composable
fun Modifier.clockStrip(color: Color = AppTheme.colors.header): Modifier {
    val bars = WindowInsets.statusBars
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(size.width, bars.getTop(this).toFloat()))
    }
}

/** The kinds as coloured tiles in one card. A chosen one is filled with its strong colour. */
@Composable
fun KindTiles(kinds: List<LinkKind>, isChosen: (LinkKind) -> Boolean, onTap: (LinkKind) -> Unit, modifier: Modifier = Modifier, several: Boolean = false) {
    val colors = AppTheme.colors
    BoxWithConstraints(modifier.padding(horizontal = CardGutter).fillMaxWidth().card(height = 10.dp)) {
        val least = with(LocalDensity.current) { 12.sp.toDp() } * 4.6f
        val width = maxOf(least, (maxWidth - 12.dp) / kinds.size)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp)) {
            kinds.forEach { kind ->
                val chosen = isChosen(kind)
                val style = kind.style
                val fill by animateColorAsState(if (chosen) style.strong else style.soft, tween(QUICK), label = "fill")
                val tint by animateColorAsState(if (chosen) colors.sheet else style.strong, tween(QUICK), label = "tint")
                val tap = if (several) Modifier.toggleable(chosen, role = Role.Checkbox) { onTap(kind) } else Modifier.selectable(chosen, role = Role.Tab) { onTap(kind) }
                Column(Modifier.width(width).clip(Shapes.photo).then(tap).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    IconTile(style.icon, fill, tint, Modifier.size(48.dp), 23.dp)
                    Text(style.plural, Modifier.padding(top = 6.dp), style = Type.nav, color = colors.ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
fun HeaderButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    RoundIconButton(icon, label, onClick, modifier, Color.Transparent, AppTheme.colors.onHeader)

/** A small button on the coloured block. */
@Composable
fun HeaderChip(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Box(
        modifier.heightIn(min = 44.dp).clip(Shapes.chip).background(colors.headerField).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.section, color = colors.onHeader) }
}

/** The name of a part of a page, with something to tap beside it. */
@Composable
fun PartHeading(title: String, modifier: Modifier = Modifier, note: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    val colors = AppTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = Gutter, end = if (action == null) Gutter else Gutter - 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.name, color = colors.ink)
        if (note != null) Text(note, style = Type.meta, color = colors.sub)
        if (action != null) {
            Box(Modifier.heightIn(min = 44.dp).clip(Shapes.chip).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 10.dp), Alignment.Center) {
                Text(action, style = Type.section, color = colors.onSoft)
            }
        }
    }
}

fun SavedLink.meta(): String = listOfNotNull(
    kind.style.done.takeIf { isDone },
    siteName.takeIf { it != title },
    durationMinutes?.let(::formatMinutes),
).ifEmpty { listOf(kind.style.name) }.joinToString(" · ")

fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} hr"
    else -> "${minutes / 60} hr ${minutes % 60} min"
}

fun countLinks(count: Int) = if (count == 1) "1 link" else "$count links"

fun countItems(count: Int) = if (count == 1) "1 item" else "$count items"

fun count(links: List<SavedLink>) = if (links.any { it.isImage }) countItems(links.size) else countLinks(links.size)

@Composable
fun MetaLine(link: SavedLink, offline: Boolean, modifier: Modifier = Modifier) {
    val sub = AppTheme.colors.sub
    Row(modifier, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Icon(link.kind.style.icon, link.kind.style.name, Modifier.size(15.dp), tint = link.kind.style.strong)
        Text(link.meta(), Modifier.weight(1f, fill = false), style = Type.meta, color = sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (offline) Icon(Icons.Offline, "Can be read offline", Modifier.size(15.dp), tint = sub)
        if (link.remindAt != null) Icon(Icons.Bell, "Has a reminder", Modifier.size(15.dp), tint = sub)
    }
}

@Composable
fun LinkRow(link: SavedLink, offline: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = CardGutter, vertical = 5.dp).fillMaxWidth().cardButton(onClick = onClick).padding(11.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Thumbnail(link.imageUrl, link.cover, Modifier.travels(link.id).size(80.dp))
        Column(Modifier.weight(1f)) {
            Text(link.title, style = Type.row, color = AppTheme.colors.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
            MetaLine(link, offline, Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val fill by animateColorAsState(if (selected) colors.primary else colors.sheet, tween(QUICK), label = "fill")
    val edge by animateColorAsState(if (selected) colors.primary else colors.edge, tween(QUICK), label = "edge")
    val ink by animateColorAsState(if (selected) colors.onPrimary else colors.ink, tween(QUICK), label = "ink")
    Box(
        modifier.heightIn(min = 44.dp).clip(Shapes.chip)
            .background(fill)
            .border(1.dp, edge, Shapes.chip)
            .selectable(selected, role = Role.Button, onClick = onClick).padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.chip, color = ink) }
}

@Composable
fun ChipFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { content() }

/** Tapping the selected collection takes the link out of it. */
@Composable
fun CollectionPicker(collections: List<LinkCollection>, selected: Long?, onSelect: (Long?) -> Unit, onNew: () -> Unit) = ChipFlow {
    collections.forEach { Chip(it.name, it.id == selected, { onSelect(if (it.id == selected) null else it.id) }) }
    Row(
        Modifier.heightIn(min = 44.dp).clip(Shapes.control).clickable(role = Role.Button, onClick = onNew).padding(horizontal = 10.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Add, null, Modifier.size(16.dp), tint = AppTheme.colors.ink)
        Text("New", style = Type.chip, color = AppTheme.colors.ink)
    }
}

@Composable
fun BigButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, quiet: Boolean = false, saves: Boolean = false) {
    val colors = AppTheme.colors
    val (fill, ink) = when {
        saves -> colors.accent to colors.onAccent
        quiet -> colors.soft to colors.onSoft
        else -> colors.primary to colors.onPrimary
    }
    Box(
        modifier.heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.45f).clip(Shapes.control).background(fill)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.button, color = ink, textAlign = TextAlign.Center) }
}

@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Color = Color.White, ink: Color = Ink) {
    Box(
        modifier.size(44.dp).clip(Shapes.round).background(fill).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(21.dp), tint = ink) }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = label,
    minLines: Int = 1,
    singleLine: Boolean = true,
    onHeader: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = AppTheme.colors
    PlainField(value, onChange, label, modifier, Type.body, placeholder, minLines, singleLine, keyboard, onHeader) { inner ->
        Row(
            Modifier.then(if (onHeader) Modifier.background(colors.headerField, Shapes.control) else Modifier.background(colors.sheet, Shapes.control).border(1.dp, colors.edge, Shapes.control))
                .padding(PaddingValues(15.dp, 14.dp)),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        ) {
            leading?.invoke()
            Box(Modifier.weight(1f)) { inner() }
            trailing?.invoke()
        }
    }
}

/** Editable text with no box around it. */
@Composable
fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    style: TextStyle,
    placeholder: String = label,
    minLines: Int = 1,
    singleLine: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onHeader: Boolean = false,
    frame: @Composable (@Composable () -> Unit) -> Unit = { it() },
) {
    val colors = AppTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = if (onHeader) colors.onHeader else colors.ink),
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboard,
        cursorBrush = SolidColor(if (onHeader) colors.onHeader else colors.primary),
        decorationBox = { inner ->
            frame {
                Box {
                    if (value.isEmpty()) Text(placeholder, style = style, color = if (onHeader) colors.onHeaderSub else colors.sub)
                    inner()
                }
            }
        },
    )
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Search) {
    val colors = AppTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconTile(icon, colors.soft, colors.onSoft, Modifier.size(76.dp), 34.dp, Shapes.card)
        Text(title, Modifier.padding(top = 18.dp), style = Type.empty, color = colors.ink, textAlign = TextAlign.Center)
        Text(body, Modifier.padding(top = 6.dp), style = Type.body, color = colors.sub, textAlign = TextAlign.Center)
    }
}

/** Keeps the clock and battery readable over whatever a screen puts behind them. */
@Composable
fun StatusBarIcons(dark: Boolean = !AppTheme.colors.isDark) {
    val view = LocalView.current
    LifecycleResumeEffect(dark) {
        (view.context as? Activity)?.let { WindowCompat.getInsetsController(it.window, view).isAppearanceLightStatusBars = dark }
        onPauseOrDispose {}
    }
}

val Gutter: Dp = 20.dp

/** Cards reach a little further out than text on the page. */
val CardGutter: Dp = 16.dp
