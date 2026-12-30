package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.AppUpdate
import app.pocketnotes.data.AutoBackupState
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.UpdateStatus

@Composable
fun SettingsScreen(
    version: String,
    updateStatus: UpdateStatus?,
    autoBackup: AutoBackupState,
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
    StatusBarIcons(dark = false)
    Column(modifier.fillMaxSize().background(colors.background).clockStrip().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        ScreenHeader("Settings", Modifier.padding(bottom = 6.dp), onBack)

        Group(Icons.Backup, LinkKind.ARTICLE, "Backup") {
            Text(
                "Uninstalling the app deletes what you saved. A backup is a file with all your links, images, notes and collections. " +
                    "Keep it somewhere safe, such as Google Drive.",
                style = Type.detail, color = colors.sub,
            )
            AutoBackupSection(autoBackup, onAutoBackup, onAutoBackupOff)
            HorizontalDivider(Modifier.padding(vertical = 18.dp), color = colors.line)
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                BigButton("Back up now", onBackUp, Modifier.weight(1f).fillMaxHeight(), quiet = true)
                BigButton("Restore", onRestore, Modifier.weight(1f).fillMaxHeight(), quiet = true)
            }
            Text("Restoring adds what's missing. What you already have stays as it is.", Modifier.padding(top = 12.dp), style = Type.meta, color = colors.sub)
        }

        Group(Icons.Suggestions, LinkKind.PODCAST, "Suggestions") {
            Text(taste, style = Type.body, color = colors.ink)
            BigButton("Change languages and place", onTaste, Modifier.fillMaxWidth().padding(top = 14.dp), quiet = true)
        }

        Group(Icons.Phone, LinkKind.IMAGE, "App version", version) {
            when (updateStatus) {
                null -> {}
                UpdateStatus.UpToDate -> Text("You have the latest version.", style = Type.detail, color = colors.sub)
                is UpdateStatus.Available -> {
                    Text("Version ${updateStatus.update.version} is available.", style = Type.detail, color = colors.sub)
                    BigButton("Download update", { onUpdate(updateStatus.update) }, Modifier.fillMaxWidth().padding(top = 14.dp))
                }
            }
        }
    }
}

/** One subject in a card of its own. [colorOf] lends its colour to the icon. */
@Composable
private fun Group(icon: ImageVector, colorOf: LinkKind, title: String, value: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.padding(start = CardGutter, end = CardGutter, top = 12.dp).fillMaxWidth().card().padding(16.dp)) {
        Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconTile(icon, colorOf.style.soft, colorOf.style.strong, Modifier.size(42.dp))
            Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.name, color = colors.ink)
            if (value != null) Text(value, style = Type.body, color = colors.ink)
        }
        content()
    }
}

@Composable
private fun AutoBackupSection(state: AutoBackupState, onChoosePlace: () -> Unit, onTurnOff: () -> Unit) {
    val colors = AppTheme.colors
    if (!state.isOn) {
        BigButton("Back up automatically", onChoosePlace, Modifier.fillMaxWidth().padding(top = 16.dp))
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
        Modifier.padding(top = 4.dp, bottom = 14.dp), style = Type.detail, color = colors.sub,
    )
    ChipFlow {
        Chip(if (state.failed) "Choose a new place" else "Change place", state.failed, onChoosePlace)
        Chip("Turn off", false, onTurnOff)
    }
}
