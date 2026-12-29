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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.Suggestion
import app.pocketnotes.data.suggestedKinds

/** What the Suggestions screen shows. [savedIds] has the link's id for every suggestion that is already saved. */
data class SuggestionList(
    val kinds: Set<LinkKind> = emptySet(),
    val items: List<Suggestion> = emptyList(),
    val savedIds: Map<String, Long> = emptyMap(),
    val personal: Boolean = false,
    val loading: Boolean = true,
    val taste: String = "",
    /** False when no source has the chosen types in the chosen languages. */
    val hasSources: Boolean = true,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionsScreen(
    list: SuggestionList,
    onKind: (LinkKind, Boolean) -> Unit,
    onRefresh: (force: Boolean) -> Unit,
    onOpen: (Suggestion) -> Unit,
    onSave: (Suggestion) -> Unit,
    onOpenSaved: (Long) -> Unit,
    onTaste: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    StatusBarIcons()
    LifecycleResumeEffect(Unit) {
        onRefresh(false)
        onPauseOrDispose {}
    }
    val content = @Composable {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
            item(key = "header") {
                Column(Modifier.padding(start = Gutter, end = Gutter, top = 20.dp, bottom = 18.dp)) {
                    Text("Suggestions", Modifier.semantics { heading() }, style = Type.screen, color = colors.ink)
                    Text(
                        if (list.personal) "Based on what you save. This stays on your phone." else "Pick what you like, and save anything you want to keep.",
                        Modifier.padding(top = 8.dp, bottom = 18.dp), style = Type.body, color = colors.sub,
                    )
                    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(list.taste, Modifier.weight(1f), style = Type.detail, color = colors.ink)
                        Chip("Change", false, onTaste)
                    }
                    ChipFlow {
                        suggestedKinds.forEach { kind ->
                            val chosen = kind in list.kinds
                            Chip(kind.style.plural, chosen, { onKind(kind, !chosen) })
                        }
                    }
                }
            }
            if (list.items.isEmpty()) {
                item(key = "empty") {
                    when {
                        list.kinds.isEmpty() -> EmptyState("What do you like?", "Pick one or more types above to see suggestions.")
                        !list.hasSources -> EmptyState("Nothing for this choice yet", "Pick another type above, or change your languages.")
                        list.loading -> EmptyState("Finding suggestions", "This takes a few seconds.")
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyState("No suggestions right now", "Check your internet connection and try again.", Modifier.padding(bottom = 0.dp))
                            BigButton("Try again", { onRefresh(true) }, quiet = true)
                        }
                    }
                }
            }
            items(list.items, key = { it.url }) { suggestion ->
                val savedId = list.savedIds[suggestion.url]
                SuggestionRow(
                    suggestion, saved = savedId != null, onOpen = { onOpen(suggestion) },
                    onSave = { if (savedId == null) onSave(suggestion) else onOpenSaved(savedId) },
                )
            }
        }
    }
    val frame = modifier.fillMaxSize().background(colors.background).statusBarsPadding()
    // With nothing chosen there is nothing to refresh.
    if (list.kinds.isEmpty()) Box(frame) { content() } else PullToRefreshBox(list.loading, { onRefresh(true) }, frame) { content() }
}

@Composable
private fun SuggestionRow(suggestion: Suggestion, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.clickable(role = Role.Button, onClickLabel = suggestion.kind.style.open, onClick = onOpen).padding(horizontal = Gutter)) {
        HorizontalDivider(color = colors.line)
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(18.dp)) {
            Column(Modifier.weight(1f)) {
                Text(suggestion.title, style = Type.row, color = colors.ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                    Icon(suggestion.kind.style.icon, suggestion.kind.style.name, Modifier.size(15.dp), tint = colors.sub)
                    Text(suggestion.siteName, style = Type.meta, color = colors.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Chip(if (saved) "Saved" else "Save", saved, onSave, Modifier.padding(top = 12.dp))
            }
            Photo(suggestion.imageUrl, Modifier.size(92.dp))
        }
    }
}
