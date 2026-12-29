package app.pocketnotes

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
        setContent {
            PocketNotesTheme { PocketNotesRoot(viewModel, saveViewModel) }
        }
    }
}
