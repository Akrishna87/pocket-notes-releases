package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.AppUpdate
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.Suggestion

/** With fewer links than this, the screen has room to suggest some. */
private const val FEW_LINKS = 5

/** What the Links screen can do besides showing links. */
class LinksActions(
    val open: (Long) -> Unit,
    val settings: () -> Unit,
    val update: (AppUpdate) -> Unit,
    val updateLater: () -> Unit,
    val paste: () -> Unit,
    val chooseImages: () -> Unit,
    val restoreBackup: () -> Unit,
    val loadSuggestions: () -> Unit,
    val openSuggestion: (Suggestion) -> Unit,
    val allSuggestions: () -> Unit,
)

@Composable
fun LinksScreen(library: Library, suggestions: List<Suggestion>, update: AppUpdate?, backupFailed: Boolean, actions: LinksActions, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<LinkKind?>(null) }
    val shown = remember(library.links, query, kind) { library.links.matching(query, kind) }
    // The newest link leads the page, unless it has no photo to carry that size.
    val lead = shown.firstOrNull()?.takeIf { it.imageUrl != null }
    val everything = kind == null && query.isBlank()
    val suggest = library.loaded && everything && library.links.size < FEW_LINKS
    if (suggest) LaunchedEffect(Unit) { actions.loadSuggestions() }
    StatusBarIcons(dark = false)
    LazyColumn(modifier.fillMaxSize().background(colors.background).clockStrip(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item(key = "header") {
            ScreenHeader(
                "Pocket Notes",
                actions = { HeaderButton(Icons.Settings, "Settings", actions.settings, Modifier.offset(11.dp)) },
                overlap = {
                    val kinds = remember(library.links, kind) { LinkKind.entries.filter { it != LinkKind.OTHER || it == kind || library.links.any { link -> link.kind == LinkKind.OTHER } } }
                    KindTiles(kinds, { it == kind }, { kind = if (it == kind) null else it })
                },
            ) {
                Field(
                    query, { query = it }, "Search what you saved", Modifier.fillMaxWidth().padding(top = 10.dp), onHeader = true,
                    leading = { Icon(Icons.Search, null, Modifier.size(20.dp), tint = colors.onHeaderSub) },
                )
            }
        }
        if (update != null) {
            item(key = "update") {
                Notice("Version ${update.version} is available", "Your saved links stay when you update.", Icons.Offline) {
                    Chip("Download", true, { actions.update(update) })
                    Chip("Later", false, actions.updateLater)
                }
            }
        }
        if (backupFailed) {
            item(key = "backup") {
                Notice("Automatic backup has stopped", "The app can't reach your backup file any more.", Icons.Backup) { Chip("Choose a new place", true, actions.settings) }
            }
        }
        if (library.loaded && library.links.isEmpty() && everything) {
            item(key = "start") { StartCard(actions) }
        } else if (library.loaded) {
            item(key = "heading") {
                PartHeading(
                    when {
                        query.isNotBlank() -> "Results"
                        else -> kind?.style?.plural ?: "Latest"
                    },
                    Modifier.padding(top = 12.dp),
                    note = if (everything) "${library.links.size} saved" else null,
                    action = if (kind != null) "Show all" else null,
                ) { kind = null }
            }
            if (shown.isEmpty()) {
                item(key = "empty") {
                    if (query.isBlank()) EmptyState("Nothing here yet", "What you save will show here.", icon = kind?.style?.icon ?: Icons.Search)
                    else EmptyState("Nothing found", "Try another word.")
                }
            }
        }
        if (lead != null) item(key = lead.id) { LeadStory(lead, library.isOffline(lead), { actions.open(lead.id) }, Modifier.animateItem()) }
        items(if (lead == null) shown else shown.drop(1), key = { it.id }) { LinkRow(it, library.isOffline(it), { actions.open(it.id) }, Modifier.animateItem()) }
        if (suggest && suggestions.isNotEmpty()) {
            item(key = "suggestions") {
                PartHeading("Suggested for you", Modifier.padding(top = 12.dp), action = "See all", onAction = actions.allSuggestions)
                LazyRow(contentPadding = PaddingValues(horizontal = CardGutter, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(suggestions.take(8), key = { it.url }) { SuggestionCard(it) { actions.openSuggestion(it) } }
                }
            }
        }
    }
}

/** What a new app shows in place of links. */
@Composable
private fun StartCard(actions: LinksActions) {
    val colors = AppTheme.colors
    PartHeading("Save your first link", Modifier.padding(top = 12.dp))
    Column(Modifier.padding(horizontal = CardGutter, vertical = 5.dp).fillMaxWidth().card().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp)) {
        Text("Tap Share in YouTube, WhatsApp or your browser and pick Pocket Notes. Or start here.", style = Type.body, color = colors.sub)
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            BigButton("Paste a link", actions.paste, Modifier.weight(1f))
            BigButton("Choose images", actions.chooseImages, Modifier.weight(1f), quiet = true)
        }
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clip(Shapes.control).clickable(role = Role.Button, onClick = actions.restoreBackup), Alignment.Center) {
            Text("Restore a backup", style = Type.section, color = colors.onSoft)
        }
    }
}

@Composable
private fun SuggestionCard(suggestion: Suggestion, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.width(212.dp).card().clickable(role = Role.Button, onClickLabel = suggestion.kind.style.open, onClick = onClick)) {
        Thumbnail(suggestion.imageUrl, suggestion.kind, Modifier.fillMaxWidth().height(118.dp), RectangleShape)
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 14.dp)) {
            // Two lines for every title, so that all cards are equally tall.
            Text(suggestion.title, style = Type.row, color = colors.ink, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(suggestion.siteName, Modifier.padding(top = 5.dp), style = Type.meta, color = colors.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Notice(title: String, body: String, icon: ImageVector, actions: @Composable () -> Unit) {
    val colors = AppTheme.colors
    Row(Modifier.padding(start = CardGutter, end = CardGutter, top = 16.dp).fillMaxWidth().card().padding(16.dp), Arrangement.spacedBy(14.dp)) {
        IconTile(icon, colors.soft, colors.onSoft, Modifier.size(44.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.row, color = colors.ink)
            Text(body, Modifier.padding(top = 3.dp), style = Type.meta, color = colors.sub)
            ChipFlow(Modifier.padding(top = 12.dp)) { actions() }
        }
    }
}

@Composable
private fun LeadStory(link: SavedLink, offline: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = CardGutter, vertical = 5.dp).fillMaxWidth().card().clickable(role = Role.Button, onClick = onClick)) {
        Thumbnail(link.imageUrl, link.kind, Modifier.fillMaxWidth().height(190.dp), RectangleShape)
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
            Text(link.title, style = Type.lead, color = AppTheme.colors.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
            MetaLine(link, offline, Modifier.padding(top = 6.dp))
        }
    }
}
