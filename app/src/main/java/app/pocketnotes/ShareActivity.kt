package app.pocketnotes

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.pocketnotes.data.findUrl
import app.pocketnotes.ui.PocketNotesTheme
import app.pocketnotes.ui.SaveSheet
import app.pocketnotes.ui.SaveViewModel
import app.pocketnotes.ui.savedMessage

/** Opens from Android's Share menu with only the save sheet, so the person stays where they were. */
class ShareActivity : ComponentActivity() {
    private val viewModel: SaveViewModel by viewModels { SaveViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (findUrl(text) == null) {
            Toast.makeText(this, "There's no link in that to save", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (savedInstanceState == null || viewModel.draft.value.url == null) {
            viewModel.start(text, sharedTitle = intent.getStringExtra(Intent.EXTRA_SUBJECT))
        }
        setContent {
            PocketNotesTheme {
                SaveSheet(viewModel, onDismiss = ::finish) { collectionName ->
                    Toast.makeText(this, savedMessage(collectionName), Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }
}
