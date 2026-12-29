package app.pocketnotes

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.pocketnotes.ui.PocketNotesRoot
import app.pocketnotes.ui.PocketNotesTheme
import app.pocketnotes.ui.PocketNotesViewModel
import app.pocketnotes.ui.SaveViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: PocketNotesViewModel by viewModels { PocketNotesViewModel.Factory }
    private val saveViewModel: SaveViewModel by viewModels { SaveViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openLinkFrom(intent)
        setContent {
            PocketNotesTheme { PocketNotesRoot(viewModel, saveViewModel) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLinkFrom(intent)
    }

    /** A reminder names the link to show. */
    private fun openLinkFrom(intent: Intent) {
        // Opening the app again from Recents repeats the old intent.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.getLongExtra(LINK_ID, 0).takeIf { it != 0L }?.let(viewModel::openLink)
    }

    companion object {
        const val LINK_ID = "linkId"
    }
}
