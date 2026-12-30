package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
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
    StatusBarIcons(dark = false)
    LifecycleResumeEffect(Unit) {
        onRefresh(false)
        onPauseOrDispose {}
    }
    val content = @Composable {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
            item(key = "header") {
                ScreenHeader(
                    "Suggestions",
                    overlap = { KindTiles(suggestedKinds, { it in list.kinds }, { onKind(it, it !in list.kinds) }, several = true) },
                ) {
                    Text(
                        if (list.personal) "Based on what you save. This stays on your phone." else "Pick what you like, and save anything you want to keep.",
                        style = Type.detail, color = colors.onHeaderSub,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(list.taste, Modifier.weight(1f), style = Type.section, color = colors.onHeader)
                        HeaderChip("Change", onTaste)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            if (list.items.isEmpty()) {
                item(key = "empty") {
                    when {
                        list.kinds.isEmpty() -> EmptyState("What do you like?", "Pick one or more types above to see suggestions.", icon = Icons.Suggestions)
                        !list.hasSources -> EmptyState("Nothing for this choice yet", "Pick another type above, or change your languages.", icon = Icons.Suggestions)
                        list.loading -> EmptyState("Finding suggestions", "This takes a few seconds.", icon = Icons.Suggestions)
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyState("No suggestions right now", "Check your internet connection and try again.", icon = Icons.Suggestions)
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
    val frame = modifier.fillMaxSize().background(colors.background).clockStrip()
    // With nothing chosen there is nothing to refresh.
    if (list.kinds.isEmpty()) Box(frame) { content() } else {
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            list.loading, { onRefresh(true) }, frame, pull,
            indicator = { PullToRefreshDefaults.Indicator(pull, list.loading, Modifier.align(Alignment.TopCenter).statusBarsPadding(), containerColor = colors.sheet, color = colors.onSoft) },
        ) { content() }
    }
}

@Composable
private fun SuggestionRow(suggestion: Suggestion, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    val colors = AppTheme.colors
    val style = suggestion.kind.style
    Row(
        Modifier.padding(horizontal = CardGutter, vertical = 5.dp).fillMaxWidth().card()
            .clickable(role = Role.Button, onClickLabel = style.open, onClick = onOpen).padding(11.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Thumbnail(suggestion.imageUrl, suggestion.kind, Modifier.size(104.dp))
        Column(Modifier.weight(1f)) {
            Text(suggestion.title, style = Type.row, color = colors.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Icon(style.icon, style.name, Modifier.size(15.dp), tint = style.strong)
                Text(suggestion.siteName, Modifier.weight(1f), style = Type.meta, color = colors.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.padding(top = 6.dp).fillMaxWidth(), Alignment.CenterEnd) { SaveButton(saved, onSave) }
        }
    }
}

@Composable
private fun SaveButton(saved: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val ink = if (saved) colors.onPrimary else colors.onSoft
    Row(
        Modifier.heightIn(min = 44.dp).clip(Shapes.chip).background(if (saved) colors.primary else colors.soft).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 13.dp),
        Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
    ) {
        Icon(if (saved) Icons.Check else Icons.Add, null, Modifier.size(15.dp), tint = ink)
        Text(if (saved) "Saved" else "Save", style = Type.section, color = ink)
    }
}
