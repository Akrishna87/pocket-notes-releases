package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    StatusBarIcons()
    Column(modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = Gutter, end = Gutter, top = if (onBack == null) 28.dp else 4.dp, bottom = 24.dp)) {
            if (onBack != null) RoundIconButton(Icons.Back, "Back", onBack, Modifier.offset((-11).dp), Color.Transparent, colors.ink)
            Text("Languages and place", Modifier.padding(top = if (onBack == null) 0.dp else 14.dp).semantics { heading() }, style = Type.screen, color = colors.ink)
            Text(
                "Pocket Notes suggests articles, podcasts, recipes and videos that fit you." + if (onBack == null) " You can change this later in Settings." else "",
                Modifier.padding(top = 10.dp), style = Type.body, color = colors.sub,
            )
            Question("Which languages do you know?")
            ChipFlow {
                Language.entries.forEach { language ->
                    val chosen = language in known
                    Chip(language.label, chosen, { known = ArrayList(if (chosen) known - language else known + language) })
                }
            }
            Question("Where do you live?")
            ChipFlow { Place.entries.forEach { Chip(it.label, it == home, { home = it }) } }
        }
        HorizontalDivider(color = colors.line)
        BigButton(
            if (onBack == null) "Continue" else "Save", { home?.let { onDone(known.toSet(), it) } },
            Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 14.dp), enabled = known.isNotEmpty() && home != null,
        )
    }
}

@Composable
private fun Question(text: String) =
    Text(text, Modifier.padding(top = 30.dp, bottom = 14.dp).semantics { heading() }, style = Type.name, color = AppTheme.colors.ink)

fun tasteSummary(languages: Set<Language>, place: Place?): String =
    listOfNotNull(Language.entries.filter { it in languages }.joinToString(", ") { it.english }.ifEmpty { null }, place?.label).joinToString(" · ")
