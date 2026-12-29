package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.OfflineState
import app.pocketnotes.data.PreviewState
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.isImage
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import kotlinx.coroutines.delay

class DetailActions(
    val back: () -> Unit,
    val delete: () -> Unit,
    val open: () -> Unit,
    val setDone: (Boolean) -> Unit,
    val setTitle: (String) -> Unit,
    val setNote: (String) -> Unit,
    val setKind: (LinkKind) -> Unit,
    val setReminder: (Long?) -> Unit,
    val setCollection: (Long?) -> Unit,
    val newCollection: () -> Unit,
    val toggleIngredient: (Int) -> Unit,
    val retryPreview: () -> Unit,
    val read: () -> Unit,
    val retryArticle: () -> Unit,
)

@Composable
fun DetailScreen(link: SavedLink, offline: OfflineState?, collections: List<LinkCollection>, actions: DetailActions, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val scroll = rememberScrollState()
    val photoEnd = with(LocalDensity.current) { (PhotoHeight - 48.dp).roundToPx() }
    val underPhoto by remember(link.imageUrl) { derivedStateOf { link.imageUrl != null && !link.isImage && scroll.value < photoEnd } }
    StatusBarIcons(dark = !underPhoto && !colors.isDark)
    val clockStrip = WindowInsets.statusBars
    Column(
        modifier.fillMaxSize().background(colors.background).drawWithContent {
            drawContent()
            // Once the photo has scrolled away, keep text from running behind the clock.
            if (!underPhoto) drawRect(colors.background, size = Size(size.width, clockStrip.getTop(this).toFloat()))
        }.imePadding(),
    ) {
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Hero(link, actions)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 28.dp)) {
                val (title, setTitle) = draftOf(link.title, actions.setTitle)
                PlainField(
                    title, setTitle, "Title", Modifier.fillMaxWidth().semantics { heading() }, Type.screen,
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Text(link.meta(), Modifier.padding(top = 10.dp), style = Type.detail, color = colors.sub)
                PreviewStatus(link, actions.retryPreview)
                if (link.previewState == PreviewState.READY) OfflineStatus(link, offline, actions)
                link.description?.let { Text(it, Modifier.padding(top = 18.dp), style = Type.about, color = colors.ink) }
                if (link.ingredients.isNotEmpty()) Ingredients(link, actions.toggleIngredient)

                Section("Remind me")
                ReminderPicker(link.remindAt, actions.setReminder)
                Section("Your note")
                val (note, setNote) = draftOf(link.note, actions.setNote)
                Field(
                    note, setNote, "Your note", Modifier.fillMaxWidth(), placeholder = "Why did you save this?",
                    minLines = 3, singleLine = false,
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Section("Collection")
                CollectionPicker(collections, link.collectionId, actions.setCollection, actions.newCollection)
                if (!link.isImage) Section("Type")
                if (!link.isImage) ChipFlow {
                    LinkKind.entries.filter { it != LinkKind.IMAGE }.forEach { Chip(it.style.name, link.kind == it, { actions.setKind(it) }) }
                }
            }
        }
        HorizontalDivider(color = colors.line)
        Row(
            Modifier.background(colors.background).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val style = link.kind.style
            BigButton(if (link.isDone) "Undo ${style.done.lowercase()}" else style.markDone, { actions.setDone(!link.isDone) }, quiet = true)
            if (offline == OfflineState.SAVED) BigButton("Read article", actions.read, Modifier.weight(1f))
            else BigButton(style.open, actions.open, Modifier.weight(1f))
        }
    }
}

private val PhotoHeight = 330.dp

@Composable
private fun Hero(link: SavedLink, actions: DetailActions) {
    if (link.isImage) {
        Column {
            HeroButtons(link, actions, onPhoto = false)
            WholeImage(link, actions.open)
        }
        return
    }
    val hasPhoto = link.imageUrl != null
    Box(Modifier.fillMaxWidth()) {
        if (hasPhoto) {
            Photo(link.imageUrl, Modifier.fillMaxWidth().height(PhotoHeight), RectangleShape)
            // Any picture can sit behind the clock, so darken the strip under it.
            Box(Modifier.fillMaxWidth().height(72.dp).background(Brush.verticalGradient(listOf(Color(0x73000000), Color.Transparent))))
        }
        HeroButtons(link, actions, onPhoto = hasPhoto)
    }
}

@Composable
private fun HeroButtons(link: SavedLink, actions: DetailActions, onPhoto: Boolean) {
    Row(Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        val fill = if (onPhoto) Color.White else AppTheme.colors.surface
        val ink = if (onPhoto) Ink else AppTheme.colors.ink
        RoundIconButton(Icons.Back, "Back", actions.back, fill = fill, ink = ink)
        Box(Modifier.weight(1f))
        RoundIconButton(Icons.Delete, if (link.isImage) "Delete image" else "Delete link", actions.delete, fill = fill, ink = ink)
    }
}

/** Not cropped, because an image is often a chart or a page of text. */
@Composable
private fun WholeImage(link: SavedLink, onOpen: () -> Unit) {
    val context = LocalContext.current
    var missing by remember(link.url) { mutableStateOf(false) }
    val place = Modifier.fillMaxWidth().background(AppTheme.colors.surface)
    if (missing) {
        Box(place.height(PhotoHeight), contentAlignment = Alignment.Center) {
            Text(
                "This image isn't on this phone. Restore a backup in Settings to get it back.",
                Modifier.padding(horizontal = 40.dp), style = Type.body, color = AppTheme.colors.sub, textAlign = TextAlign.Center,
            )
        }
    } else {
        AsyncImage(
            imageSource(context, link.url), link.title,
            place.heightIn(min = 240.dp, max = 420.dp).clickable(onClickLabel = link.kind.style.open, role = Role.Button, onClick = onOpen),
            contentScale = ContentScale.Fit,
            onState = { if (it is AsyncImagePainter.State.Error) missing = true },
        )
    }
}

@Composable
private fun PreviewStatus(link: SavedLink, onRetry: () -> Unit) {
    when (link.previewState) {
        PreviewState.READY -> Unit
        PreviewState.PENDING -> Text("The preview fills in when you're online.", Modifier.padding(top = 14.dp), style = Type.meta, color = AppTheme.colors.sub)
        PreviewState.FAILED -> StatusRow("This page didn't share a preview.", "Try again", onRetry)
    }
}

@Composable
private fun OfflineStatus(link: SavedLink, offline: OfflineState?, actions: DetailActions) {
    when {
        offline == OfflineState.SAVED -> StatusRow("You can read this without internet.", "Open website", actions.open)
        link.kind != LinkKind.ARTICLE || link.isDone -> Unit
        offline == OfflineState.UNAVAILABLE -> StatusRow("This article couldn't be saved for reading offline.", "Try again", actions.retryArticle)
        else -> Text("This article is saved for reading offline when you have internet.", Modifier.padding(top = 14.dp), style = Type.meta, color = AppTheme.colors.sub)
    }
}

@Composable
private fun StatusRow(message: String, action: String, onAction: () -> Unit) {
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), style = Type.meta, color = AppTheme.colors.sub)
        Chip(action, false, onAction)
    }
}

@Composable
private fun Section(title: String) =
    Text(title, Modifier.padding(top = 28.dp, bottom = 10.dp).semantics { heading() }, style = Type.section, color = AppTheme.colors.ink)

@Composable
private fun Ingredients(link: SavedLink, onToggle: (Int) -> Unit) {
    val colors = AppTheme.colors
    Section("Ingredients")
    link.ingredients.forEachIndexed { position, name ->
        val have = position in link.checkedIngredients
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).toggleable(have, role = Role.Checkbox) { onToggle(position) },
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(20.dp).background(if (have) colors.ink else Color.Transparent, Shapes.tick)
                    .border(1.5.dp, if (have) colors.ink else colors.sub, Shapes.tick),
                contentAlignment = Alignment.Center,
            ) { if (have) Icon(Icons.Check, null, Modifier.size(13.dp), tint = colors.background) }
            Text(name, style = Type.body, color = if (have) colors.sub else colors.ink, textDecoration = if (have) TextDecoration.LineThrough else null)
        }
        HorizontalDivider(color = colors.line)
    }
}

/**
 * Text being edited here. Until the person types, it follows [saved], so a preview that arrives
 * while the screen is open still shows. Edits are stored after a short pause and when leaving.
 */
@Composable
private fun draftOf(saved: String, onSave: (String) -> Unit): Pair<String, (String) -> Unit> {
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(draft) {
        val text = draft ?: return@LaunchedEffect
        delay(400)
        save(text)
    }
    DisposableEffect(Unit) { onDispose { draft?.let { save(it) } } }
    return (draft ?: saved) to { draft = it }
}
