package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.Language
import app.pocketnotes.data.Place

/** Asks for languages and place. It is the first screen of a new app, where [onBack] is null, and opens again from Settings. */
@Composable
fun TasteScreen(languages: Set<Language>, place: Place?, onBack: (() -> Unit)?, onDone: (Set<Language>, Place) -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var known by rememberSaveable { mutableStateOf(ArrayList(languages)) }
    var home by rememberSaveable { mutableStateOf(place) }
    StatusBarIcons(dark = false)
    Column(modifier.fillMaxSize().background(colors.background).clockStrip().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            ScreenHeader("Languages and place", Modifier.padding(bottom = 6.dp), onBack) {
                Text(
                    "Pocket Notes suggests articles, podcasts, recipes and videos that fit you." + if (onBack == null) " You can change this later in Settings." else "",
                    Modifier.padding(top = 6.dp), style = Type.detail, color = colors.onHeaderSub,
                )
            }
            Question("Which languages do you know?") {
                Language.entries.forEach { language ->
                    val chosen = language in known
                    Chip(language.label, chosen, { known = ArrayList(if (chosen) known - language else known + language) })
                }
            }
            Question("Where do you live?") { Place.entries.forEach { Chip(it.label, it == home, { home = it }) } }
        }
        Box(Modifier.background(colors.sheet)) {
            BigButton(
                if (onBack == null) "Continue" else "Save", { home?.let { onDone(known.toSet(), it) } },
                Modifier.fillMaxWidth().padding(horizontal = CardGutter, vertical = 12.dp), enabled = known.isNotEmpty() && home != null,
            )
        }
    }
}

@Composable
private fun Question(text: String, answers: @Composable () -> Unit) {
    Column(Modifier.padding(start = CardGutter, end = CardGutter, top = 12.dp).fillMaxWidth().card().padding(16.dp)) {
        Text(text, Modifier.padding(bottom = 14.dp).semantics { heading() }, style = Type.name, color = AppTheme.colors.ink)
        ChipFlow { answers() }
    }
}

fun tasteSummary(languages: Set<Language>, place: Place?): String =
    listOfNotNull(Language.entries.filter { it in languages }.joinToString(", ") { it.english }.ifEmpty { null }, place?.label).joinToString(" · ")
