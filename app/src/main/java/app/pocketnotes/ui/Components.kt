package app.pocketnotes.ui

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.isImage
import app.pocketnotes.data.isImageKey
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

/** Where to load a picture from: the web, or the app's own copy of a saved image. */
fun imageSource(context: Context, url: String): Any = if (isImageKey(url)) ImageStore.fileIn(ImageStore.folder(context), url) else url

/** The page's own picture, or a saved image. It takes no space when there is none, or when it cannot be loaded. */
@Composable
fun Photo(url: String?, modifier: Modifier = Modifier, shape: Shape = Shapes.photo) {
    var failed by remember(url) { mutableStateOf(false) }
    if (url == null || failed) return
    AsyncImage(
        model = imageSource(LocalContext.current, url),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onState = { if (it is AsyncImagePainter.State.Error) failed = true },
        modifier = modifier.clip(shape).background(AppTheme.colors.surface),
    )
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
        Icon(link.kind.style.icon, link.kind.style.name, Modifier.size(15.dp), tint = sub)
        Text(link.meta(), Modifier.weight(1f, fill = false), style = Type.meta, color = sub)
        if (offline) Icon(Icons.Offline, "Can be read offline", Modifier.size(15.dp), tint = sub)
        if (link.remindAt != null) Icon(Icons.Bell, "Has a reminder", Modifier.size(15.dp), tint = sub)
    }
}

@Composable
fun LinkRow(link: SavedLink, offline: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, divider: Boolean = true) {
    Column(modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = Gutter)) {
        if (divider) HorizontalDivider(color = AppTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(18.dp)) {
            Column(Modifier.weight(1f)) {
                Text(link.title, style = Type.row, color = AppTheme.colors.ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
                MetaLine(link, offline, Modifier.padding(top = 8.dp))
            }
            Photo(link.imageUrl, Modifier.size(92.dp))
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Box(
        modifier.heightIn(min = 44.dp).clip(Shapes.control)
            .background(if (selected) colors.ink else Color.Transparent)
            .border(1.dp, if (selected) colors.ink else colors.edge, Shapes.control)
            .selectable(selected, role = Role.Button, onClick = onClick).padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.chip, color = if (selected) colors.background else colors.ink) }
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
fun BigButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, quiet: Boolean = false) {
    val colors = AppTheme.colors
    Box(
        modifier.heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.45f).clip(Shapes.control)
            .then(if (quiet) Modifier.border(1.dp, colors.edge, Shapes.control) else Modifier.background(colors.ink))
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (quiet) Type.buttonQuiet else Type.button, color = if (quiet) colors.ink else colors.background, textAlign = TextAlign.Center)
    }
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
    filled: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = AppTheme.colors
    PlainField(value, onChange, label, modifier, Type.body, placeholder, minLines, singleLine, keyboard) { inner ->
        Row(
            Modifier.then(if (filled) Modifier.background(colors.surface, Shapes.control) else Modifier.border(1.dp, colors.edge, Shapes.control))
                .padding(PaddingValues(14.dp, 12.dp)),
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
    frame: @Composable (@Composable () -> Unit) -> Unit = { it() },
) {
    val colors = AppTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = colors.ink),
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboard,
        cursorBrush = SolidColor(colors.ink),
        decorationBox = { inner ->
            frame {
                Box {
                    if (value.isEmpty()) Text(placeholder, style = style, color = colors.sub)
                    inner()
                }
            }
        },
    )
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = Type.empty, color = AppTheme.colors.ink, textAlign = TextAlign.Center)
        Text(body, Modifier.padding(top = 8.dp), style = Type.body, color = AppTheme.colors.sub, textAlign = TextAlign.Center)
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
