package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.AppUpdate
import app.pocketnotes.data.AutoBackupState
import app.pocketnotes.data.UpdateStatus

@Composable
fun SettingsScreen(
    version: String,
    updateStatus: UpdateStatus?,
    autoBackup: AutoBackupState,
    canBackUp: Boolean,
    taste: String,
    onTaste: () -> Unit,
    onBack: () -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onAutoBackup: () -> Unit,
    onAutoBackupOff: () -> Unit,
    onUpdate: (AppUpdate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    StatusBarIcons()
    Column(
        modifier.fillMaxSize().background(colors.background).statusBarsPadding().verticalScroll(rememberScrollState())
            .navigationBarsPadding().padding(start = Gutter, end = Gutter, top = 4.dp, bottom = 28.dp),
    ) {
        RoundIconButton(Icons.Back, "Back", onBack, Modifier.offset((-11).dp), Color.Transparent, colors.ink)
        Text("Settings", Modifier.padding(top = 14.dp, bottom = 26.dp).semantics { heading() }, style = Type.screen, color = colors.ink)

        Heading("Backup")
        Text(
            "Uninstalling the app deletes what you saved. A backup is a file with all your links, images, notes and collections. " +
                "Keep it somewhere safe, such as Google Drive.",
            Modifier.padding(top = 8.dp), style = Type.body, color = colors.sub,
        )
        AutoBackupSection(autoBackup, canBackUp, onAutoBackup, onAutoBackupOff)

        HorizontalDivider(Modifier.padding(vertical = 26.dp), color = colors.line)
        BigButton("Save a backup now", onBackUp, Modifier.fillMaxWidth(), enabled = canBackUp, quiet = true)
        BigButton("Restore a backup", onRestore, Modifier.fillMaxWidth().padding(top = 10.dp), quiet = true)
        Text("Restoring adds what's missing. What you already have stays as it is.", Modifier.padding(top = 12.dp), style = Type.meta, color = colors.sub)

        HorizontalDivider(Modifier.padding(vertical = 26.dp), color = colors.line)
        Heading("Suggestions")
        Text(taste, Modifier.padding(top = 8.dp), style = Type.body, color = colors.sub)
        BigButton("Change languages and place", onTaste, Modifier.fillMaxWidth().padding(top = 18.dp), quiet = true)

        HorizontalDivider(Modifier.padding(vertical = 26.dp), color = colors.line)
        Row(Modifier.fillMaxWidth()) {
            Heading("App version", Modifier.weight(1f).alignByBaseline())
            Text(version, Modifier.alignByBaseline(), style = Type.body, color = colors.ink)
        }
        when (updateStatus) {
            null -> {}
            UpdateStatus.UpToDate -> Text("You have the latest version.", Modifier.padding(top = 8.dp), style = Type.body, color = colors.sub)
            is UpdateStatus.Available -> {
                Text("Version ${updateStatus.update.version} is available.", Modifier.padding(top = 8.dp), style = Type.body, color = colors.sub)
                BigButton("Download update", { onUpdate(updateStatus.update) }, Modifier.fillMaxWidth().padding(top = 18.dp))
            }
        }
    }
}

@Composable
private fun AutoBackupSection(state: AutoBackupState, canBackUp: Boolean, onChoosePlace: () -> Unit, onTurnOff: () -> Unit) {
    val colors = AppTheme.colors
    if (!state.isOn) {
        BigButton("Back up automatically", onChoosePlace, Modifier.fillMaxWidth().padding(top = 18.dp), enabled = canBackUp)
        Text("Choose a place once. The app then updates your backup there every day.", Modifier.padding(top = 12.dp), style = Type.meta, color = colors.sub)
        return
    }
    val last = state.lastBackupAt?.let { dayAndTime(LocalContext.current, it) }
    Text(if (state.failed) "Automatic backup has stopped" else "Automatic backup is on", Modifier.padding(top = 18.dp), style = Type.section, color = colors.ink)
    Text(
        listOfNotNull(
            if (state.failed) "The app can't reach your backup file any more. Choose a new place." else "Your backup is updated every day.",
            last?.let { "Last backup: $it." },
        ).joinToString(" "),
        Modifier.padding(top = 4.dp, bottom = 14.dp), style = Type.body, color = colors.sub,
    )
    ChipFlow {
        Chip(if (state.failed) "Choose a new place" else "Change place", state.failed, onChoosePlace)
        Chip("Turn off", false, onTurnOff)
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = Type.name, color = AppTheme.colors.ink)
