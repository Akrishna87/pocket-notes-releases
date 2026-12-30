package app.pocketnotes

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import app.pocketnotes.data.findUrl
import app.pocketnotes.ui.PocketNotesTheme
import app.pocketnotes.ui.SaveSheet
import app.pocketnotes.ui.SaveViewModel

/** Opens from Android's Share menu with only the save sheet, so the person stays where they were. */
class ShareActivity : ComponentActivity() {
    private val viewModel: SaveViewModel by viewModels { SaveViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty() // Some apps share styled text.
        val images = sharedImages()
        if (images.isEmpty() && findUrl(text) == null) {
            Toast.makeText(this, "There's no link or image in that to save", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (savedInstanceState == null || viewModel.draft.value.isEmpty) {
            if (images.isNotEmpty()) viewModel.startImages(images, note = text)
            else viewModel.start(text, sharedTitle = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString())
        }
        setContent {
            PocketNotesTheme {
                SaveSheet(viewModel, onDismiss = ::finish) { message ->
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    private fun sharedImages(): List<Uri> = when {
        intent.type?.startsWith("image/") != true -> emptyList()
        intent.action == Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
    }
}
