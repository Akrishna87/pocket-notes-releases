package app.pocketnotes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.LinkPreview
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.guessKind
import app.pocketnotes.data.siteNameOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Shapes.sheet,
        containerColor = AppTheme.colors.sheet,
        scrimColor = Color(0x8C000000),
        dragHandle = null,
        content = content,
    )
}

@Composable
fun SaveSheet(viewModel: SaveViewModel, onDismiss: () -> Unit, onSaved: (message: String) -> Unit) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    var namingCollection by rememberSaveable { mutableStateOf(false) }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(SaveViewModel.MAX_IMAGES), viewModel::addImages)
    Sheet(onDismiss) {
        if (namingCollection) {
            CollectionForm(null, onSave = { viewModel.createCollection(it); namingCollection = false })
        } else {
            SaveForm(
                draft, collections,
                onText = viewModel::setText, onTitle = viewModel::setTitle,
                onImages = { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onCollection = viewModel::setCollection, onNote = viewModel::setNote, onReminder = viewModel::setReminder,
                onNewCollection = { namingCollection = true }, onSave = { viewModel.save(onSaved) },
            )
        }
    }
}

@Composable
fun CollectionSheet(collection: LinkCollection?, onDismiss: () -> Unit, onSave: (LinkCollection) -> Unit) = Sheet(onDismiss) { CollectionForm(collection, onSave) }

@Composable
fun SaveForm(
    draft: Draft,
    collections: List<LinkCollection>,
    onText: (String) -> Unit,
    onTitle: (String) -> Unit,
    onImages: () -> Unit,
    onCollection: (Long?) -> Unit,
    onNote: (String) -> Unit,
    onReminder: (Long?) -> Unit,
    onNewCollection: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val hasImages = draft.images.isNotEmpty()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 22.dp)) {
        Text(if (hasImages) "Save images".takeIf { draft.images.size > 1 } ?: "Save an image" else "Save a link or image", style = Type.sheet, color = colors.ink)
        if (hasImages) ChosenImages(draft, onTitle, onImages) else {
            Field(
                draft.text, onText, "Link", Modifier.fillMaxWidth().padding(top = 16.dp),
                placeholder = "Paste a link",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
                trailing = if (draft.text.isNotEmpty()) null else {
                    {
                        Text(
                            "Paste",
                            Modifier.clickable(role = Role.Button) {
                                scope.launch {
                                    clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)?.coerceToText(context)?.let { onText(it.toString().trim()) }
                                }
                            }.padding(horizontal = 6.dp),
                            style = Type.section, color = colors.ink,
                        )
                    }
                },
            )
            draft.problem?.let { Text(it, Modifier.padding(top = 12.dp), style = Type.meta, color = colors.ink) }
            if (draft.url == null) {
                BigButton(if (draft.looking) "Adding…" else "Choose images", onImages, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !draft.looking, quiet = true)
                Text(
                    "Links from YouTube and other apps work here. You can also tap Share in YouTube or WhatsApp and pick Pocket Notes.",
                    Modifier.padding(top = 12.dp), style = Type.meta, color = colors.sub,
                )
            }
        }
        if (draft.url != null) FoundLink(draft, draft.url)
        Text("Collection", Modifier.padding(top = 24.dp, bottom = 10.dp), style = Type.section, color = colors.ink)
        CollectionPicker(collections, draft.collectionId, onCollection, onNewCollection)
        Field(
            draft.note, onNote, "Note", Modifier.fillMaxWidth().padding(top = 18.dp),
            placeholder = "Add a note (optional)",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Text("Remind me", Modifier.padding(top = 24.dp, bottom = 10.dp), style = Type.section, color = colors.ink)
        ReminderPicker(draft.remindAt, onReminder)
        BigButton(
            if (draft.alreadySaved) "Already saved" else "Save",
            onSave, Modifier.fillMaxWidth().padding(top = 18.dp), enabled = draft.canSave,
        )
    }
}

@Composable
private fun ChosenImages(draft: Draft, onTitle: (String) -> Unit, onImages: () -> Unit) {
    Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        draft.images.forEach { Photo(it, Modifier.size(96.dp)) }
        Chip("Choose others", false, onImages, Modifier.padding(start = 4.dp))
    }
    val status = draft.problem ?: when {
        !draft.alreadySaved -> null
        draft.images.size == 1 -> "You already saved this one"
        else -> "You already saved these"
    }
    status?.let { Text(it, Modifier.padding(top = 10.dp), style = Type.meta, color = AppTheme.colors.sub) }
    Field(
        draft.title, onTitle, "Title", Modifier.fillMaxWidth().padding(top = 16.dp),
        placeholder = "Add a title (optional)",
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

@Composable
private fun FoundLink(draft: Draft, url: String) {
    val kind = draft.preview?.kind?.takeIf { it != LinkKind.OTHER } ?: guessKind(url)
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Photo(draft.preview?.imageUrl, Modifier.size(96.dp))
        Column(Modifier.weight(1f)) {
            Text(
                draft.preview?.title ?: draft.sharedTitle?.takeIf { it.isNotBlank() } ?: siteNameOf(url),
                style = Type.name, color = AppTheme.colors.ink, maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
            Text(found(draft, kind), Modifier.padding(top = 6.dp), style = Type.meta, color = AppTheme.colors.sub)
        }
    }
}

private fun found(draft: Draft, kind: LinkKind): String = when {
    draft.alreadySaved -> "You already saved this one"
    draft.looking -> "Looking it up…"
    else -> describe(draft.preview, kind)
}

private fun describe(preview: LinkPreview?, kind: LinkKind): String {
    val ingredients = preview?.ingredients.orEmpty().size
    return when {
        ingredients > 0 -> "Recipe with $ingredients ingredients"
        preview?.durationMinutes != null -> "${kind.style.name} · ${formatMinutes(preview.durationMinutes)}"
        else -> kind.style.name
    }
}

@Composable
fun CollectionForm(collection: LinkCollection?, onSave: (LinkCollection) -> Unit) {
    var name by rememberSaveable { mutableStateOf(collection?.name.orEmpty()) }
    Column(Modifier.padding(start = Gutter, end = Gutter, top = 26.dp, bottom = 22.dp)) {
        Text(if (collection == null) "New collection" else "Rename collection", style = Type.sheet, color = AppTheme.colors.ink)
        Field(
            name, { name = it }, "Collection name", Modifier.fillMaxWidth().padding(top = 16.dp), placeholder = "Name",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        BigButton(
            if (collection == null) "Create collection" else "Save name",
            { onSave(collection?.copy(name = name) ?: LinkCollection(name = name)) },
            Modifier.fillMaxWidth().padding(top = 18.dp), enabled = name.isNotBlank(),
        )
    }
}
