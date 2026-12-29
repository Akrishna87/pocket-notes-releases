package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.AppUpdate
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.SavedLink

@Composable
fun LinksScreen(library: Library, onOpen: (Long) -> Unit, onSettings: () -> Unit, update: AppUpdate?, onUpdate: (AppUpdate) -> Unit, onUpdateLater: () -> Unit, backupFailed: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<LinkKind?>(null) }
    val shown = remember(library.links, query, kind) { library.links.matching(query, kind) }
    // The newest link leads the page, unless it has no photo to carry that size.
    val lead = shown.firstOrNull()?.takeIf { it.imageUrl != null }
    StatusBarIcons()
    LazyColumn(modifier.fillMaxSize().background(colors.background).statusBarsPadding(), contentPadding = PaddingValues(bottom = 12.dp)) {
        item(key = "header") {
            Column(Modifier.padding(start = Gutter, end = Gutter, top = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pocket Notes", Modifier.weight(1f).semantics { heading() }, style = Type.screen, color = colors.ink)
                    RoundIconButton(Icons.Settings, "Settings", onSettings, Modifier.offset(11.dp), Color.Transparent, colors.ink)
                }
                if (update != null) {
                    Notice("Version ${update.version} is available", "Your saved links stay when you update.") {
                        Chip("Download", true, { onUpdate(update) })
                        Chip("Later", false, onUpdateLater)
                    }
                }
                if (backupFailed) {
                    Notice("Automatic backup has stopped", "The app can't reach your backup file any more.") { Chip("Choose a new place", true, onSettings) }
                }
                Field(
                    query, { query = it }, "Search what you saved", Modifier.fillMaxWidth().padding(top = 18.dp),
                    placeholder = "Search", filled = true,
                    leading = { Icon(Icons.Search, null, Modifier.size(19.dp), tint = colors.ink) },
                )
                KindTabs(kind, present = remember(library.links) { library.links.mapTo(mutableSetOf()) { it.kind } }) { kind = it }
            }
        }
        if (shown.isEmpty() && library.loaded) {
            item(key = "empty") {
                if (library.links.isEmpty()) {
                    EmptyState("Nothing saved yet", "Tap Save, or share a link or image here from any app. If you have a backup, restore it in Settings.")
                } else {
                    EmptyState("Nothing here yet", "Try another word, or save a link.")
                }
            }
        }
        if (lead != null) item(key = lead.id) { LeadStory(lead, library.isOffline(lead), { onOpen(lead.id) }, Modifier.animateItem()) }
        items(if (lead == null) shown else shown.drop(1), key = { it.id }) { LinkRow(it, library.isOffline(it), { onOpen(it.id) }, Modifier.animateItem(), divider = it != shown.first()) }
    }
}

@Composable
private fun Notice(title: String, body: String, actions: @Composable () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.padding(top = 18.dp).fillMaxWidth().border(1.dp, colors.edge, Shapes.control).padding(16.dp)) {
        Text(title, style = Type.section, color = colors.ink)
        Text(body, Modifier.padding(top = 4.dp), style = Type.meta, color = colors.sub)
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { actions() }
    }
}

/** "Images" and "Other" appear only once there is something in them. */
@Composable
private fun KindTabs(selected: LinkKind?, present: Set<LinkKind>, onSelect: (LinkKind?) -> Unit) {
    val kinds = LinkKind.entries.filter { (it != LinkKind.OTHER && it != LinkKind.IMAGE) || it in present || it == selected }
    Column(Modifier.padding(top = 8.dp)) {
        BoxWithConstraints {
            Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth), Arrangement.SpaceBetween) {
                Tab("All", selected == null) { onSelect(null) }
                kinds.forEach { Tab(it.style.plural, selected == it) { onSelect(it) } }
            }
        }
        HorizontalDivider(color = AppTheme.colors.line)
    }
}

@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Box(
        Modifier.height(48.dp).widthIn(min = 44.dp).selectable(selected, role = Role.Tab, onClick = onClick).drawBehind {
            val bar = 2.dp.toPx()
            if (selected) drawRect(colors.ink, Offset(0f, size.height - bar), Size(size.width, bar))
        }.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.chip, color = if (selected) colors.ink else colors.sub) }
}

@Composable
private fun LeadStory(link: SavedLink, offline: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(start = Gutter, end = Gutter, top = 20.dp, bottom = 22.dp)) {
        Photo(link.imageUrl, Modifier.fillMaxWidth().height(250.dp))
        Text(link.title, Modifier.padding(top = 16.dp), style = Type.lead, color = AppTheme.colors.ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
        MetaLine(link, offline, Modifier.padding(top = 8.dp))
    }
}
