package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.SavedLink

@Composable
fun CollectionsScreen(library: Library, onOpen: (Long) -> Unit, onNew: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    StatusBarIcons(dark = false)
    val columns = (LocalConfiguration.current.screenWidthDp / 190).coerceAtLeast(2)
    LazyColumn(modifier.fillMaxSize().background(colors.background).clockStrip(), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ScreenHeader("Collections", Modifier.padding(bottom = 6.dp), actions = { HeaderChip("New", onNew) })
        }
        if (library.collections.isEmpty() && library.loaded) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState("No collections yet", "Make one for recipes to try, episodes for the commute, or anything else.", icon = Icons.Collection)
                    BigButton("New collection", onNew)
                }
            }
        }
        itemsIndexed(library.collections.chunked(columns), key = { _, row -> row.first().id }) { rowIndex, row ->
            Row(Modifier.padding(horizontal = CardGutter).height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { index, collection ->
                    CollectionCard(collection, library.inCollection(collection.id), rowIndex * columns + index, Modifier.weight(1f).fillMaxHeight()) { onOpen(collection.id) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CollectionCard(collection: LinkCollection, links: List<SavedLink>, position: Int, modifier: Modifier, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Column(modifier.card().clickable(role = Role.Button, onClick = onClick)) {
        val photos = links.mapNotNull { it.imageUrl }.take(3)
        if (photos.isEmpty()) {
            // A colour of its own: that of what is inside, or else one by its place in the list.
            val kind = links.firstOrNull()?.kind ?: LinkKind.entries[position % LinkKind.entries.size]
            IconTile(Icons.Collection, kind.style.soft, kind.style.strong, Modifier.fillMaxWidth().height(116.dp), 34.dp, RectangleShape)
        } else {
            Mosaic(photos)
        }
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 14.dp)) {
            Text(collection.name, style = Type.row, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(count(links), Modifier.padding(top = 3.dp), style = Type.meta, color = colors.sub)
        }
    }
}

/** One large photo and up to two small ones beside it. */
@Composable
private fun Mosaic(photos: List<String>) {
    Row(Modifier.fillMaxWidth().height(116.dp).background(AppTheme.colors.surface), Arrangement.spacedBy(2.dp)) {
        photos.firstOrNull()?.let { Photo(it, Modifier.weight(2f).fillMaxHeight(), RectangleShape) }
        if (photos.size > 1) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                photos.drop(1).forEach { Photo(it, Modifier.weight(1f).fillMaxWidth(), RectangleShape) }
            }
        }
    }
}

@Composable
fun CollectionScreen(collection: LinkCollection, links: List<SavedLink>, isOffline: (SavedLink) -> Boolean, onBack: () -> Unit, onOpen: (Long) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var confirming by rememberSaveable { mutableStateOf(false) }
    StatusBarIcons(dark = false)
    LazyColumn(modifier.fillMaxSize().background(colors.background).clockStrip(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            ScreenHeader(
                collection.name, Modifier.padding(bottom = 11.dp), onBack,
                actions = {
                    HeaderButton(Icons.Edit, "Rename collection", onEdit, Modifier.offset(11.dp))
                    HeaderButton(Icons.Delete, "Delete collection", { confirming = true }, Modifier.offset(11.dp))
                },
            ) { Text(count(links), Modifier.padding(top = 4.dp), style = Type.detail, color = colors.onHeaderSub) }
        }
        if (links.isEmpty()) item { EmptyState("Nothing here yet", "What you save to ${collection.name} will show here.", icon = Icons.Collection) }
        items(links, key = { it.id }) { LinkRow(it, isOffline(it), { onOpen(it.id) }) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            shape = Shapes.card,
            title = { Text("Delete ${collection.name}?", style = Type.empty) },
            text = { Text("Everything inside stays in Links.", style = Type.body) },
            confirmButton = { TextButton({ confirming = false; onDelete() }) { Text("Delete", style = Type.section) } },
            dismissButton = { TextButton({ confirming = false }) { Text("Keep it", style = Type.chip) } },
        )
    }
}
