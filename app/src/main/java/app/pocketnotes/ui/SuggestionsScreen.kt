package app.pocketnotes.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.getValue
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
                        if (list.personal) "Based on what you save, on this phone only." else "Pick what you like, and save what you want.",
                        style = Type.detail, color = colors.onHeaderSub,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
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
                    modifier = Modifier.animateItem(),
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
private fun SuggestionRow(suggestion: Suggestion, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val style = suggestion.kind.style
    Row(
        modifier.padding(horizontal = CardGutter, vertical = 4.dp).fillMaxWidth().cardButton(style.open, onOpen).padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Thumbnail(suggestion.imageUrl, CoverOf(suggestion.url, suggestion.siteName, suggestion.kind), Modifier.size(76.dp))
        Column(Modifier.weight(1f)) {
            Text(suggestion.title, style = Type.row, color = colors.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                Icon(style.icon, style.name, Modifier.size(15.dp), tint = style.strong)
                Text(suggestion.siteName, style = Type.meta, color = colors.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        SaveButton(saved, onSave)
    }
}

/** A plus that turns into a tick. */
@Composable
private fun SaveButton(saved: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val fill by animateColorAsState(if (saved) colors.primary else colors.soft, tween(QUICK), label = "fill")
    Box(Modifier.size(48.dp).clip(Shapes.round).clickable(role = Role.Button, onClickLabel = if (saved) "Open it in Links" else null, onClick = onClick), Alignment.Center) {
        Box(Modifier.size(38.dp).background(fill, Shapes.round), Alignment.Center) {
            AnimatedContent(
                saved, transitionSpec = { (scaleIn(spring(dampingRatio = 0.5f, stiffness = 500f)) + fadeIn(tween(QUICK))) togetherWith fadeOut(tween(90)) },
                label = "saved",
            ) {
                Icon(if (it) Icons.Check else Icons.Add, if (it) "Saved" else "Save", Modifier.size(if (it) 17.dp else 20.dp), tint = if (it) colors.onPrimary else colors.onSoft)
            }
        }
    }
}
