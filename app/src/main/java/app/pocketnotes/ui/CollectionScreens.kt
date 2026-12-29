package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.SavedLink

@Composable
fun CollectionsScreen(library: Library, onOpen: (Long) -> Unit, onNew: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    StatusBarIcons()
    LazyColumn(
        modifier.fillMaxSize().background(colors.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Collections", Modifier.weight(1f).semantics { heading() }, style = Type.screen, color = colors.ink)
                Chip("New", false, onNew)
            }
        }
        if (library.collections.isEmpty() && library.loaded) {
            item { EmptyState("No collections yet", "Make one for recipes to try, episodes for the commute, or anything else.") }
        }
        items(library.collections, key = { it.id }) { CollectionCard(it, library.inCollection(it.id)) { onOpen(it.id) } }
    }
}

@Composable
private fun CollectionCard(collection: LinkCollection, links: List<SavedLink>, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Mosaic(links.mapNotNull { it.imageUrl }.take(3))
        Row(Modifier.padding(top = 11.dp), Arrangement.spacedBy(12.dp)) {
            Text(collection.name, Modifier.weight(1f).alignByBaseline(), style = Type.name, color = colors.ink)
            Text(countLinks(links.size), Modifier.alignByBaseline(), style = Type.meta, color = colors.sub)
        }
    }
}

/** One large photo and up to two small ones beside it. */
@Composable
private fun Mosaic(photos: List<String>) {
    Row(Modifier.fillMaxWidth().height(168.dp).clip(Shapes.photo).background(AppTheme.colors.surface), Arrangement.spacedBy(3.dp)) {
        photos.firstOrNull()?.let { Photo(it, Modifier.weight(2f).fillMaxHeight(), RectangleShape) }
        if (photos.size > 1) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                photos.drop(1).forEach { Photo(it, Modifier.weight(1f).fillMaxWidth(), RectangleShape) }
            }
        }
    }
}

@Composable
fun CollectionScreen(collection: LinkCollection, links: List<SavedLink>, isOffline: (SavedLink) -> Boolean, onBack: () -> Unit, onOpen: (Long) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var confirming by rememberSaveable { mutableStateOf(false) }
    StatusBarIcons()
    LazyColumn(modifier.fillMaxSize().background(colors.background).statusBarsPadding(), contentPadding = PaddingValues(bottom = 12.dp)) {
        item {
            Column(Modifier.padding(start = Gutter, end = Gutter, top = 4.dp, bottom = 22.dp)) {
                Row {
                    RoundIconButton(Icons.Back, "Back to collections", onBack, Modifier.offset((-11).dp), Color.Transparent, colors.ink)
                    Box(Modifier.weight(1f))
                    RoundIconButton(Icons.Edit, "Rename collection", onEdit, Modifier.offset(11.dp), fill = Color.Transparent, ink = colors.ink)
                    RoundIconButton(Icons.Delete, "Delete collection", { confirming = true }, Modifier.offset(11.dp), Color.Transparent, colors.ink)
                }
                Text(collection.name, Modifier.padding(top = 14.dp).semantics { heading() }, style = Type.screen, color = colors.ink)
                Text(countLinks(links.size), Modifier.padding(top = 6.dp), style = Type.detail, color = colors.sub)
            }
        }
        if (links.isEmpty()) item { EmptyState("Nothing here yet", "Links you save to ${collection.name} will show here.") }
        items(links, key = { it.id }) { LinkRow(it, isOffline(it), { onOpen(it.id) }) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            shape = Shapes.control,
            title = { Text("Delete ${collection.name}?", style = Type.empty) },
            text = { Text("The links inside stay in Links.", style = Type.body) },
            confirmButton = { TextButton({ confirming = false; onDelete() }) { Text("Delete", style = Type.section) } },
            dismissButton = { TextButton({ confirming = false }) { Text("Keep it", style = Type.chip) } },
        )
    }
}
