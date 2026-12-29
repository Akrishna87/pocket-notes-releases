package app.pocketnotes.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Writes and reads backups at places the person picked, such as Downloads or Google Drive. */
class BackupFiles(
    private val resolver: ContentResolver,
    private val dao: BackupDao,
    private val requestPreview: (Long) -> Unit,
) {
    /** Returns how many links the file holds. */
    suspend fun backUp(to: Uri, skipIfEmpty: Boolean = false): Int = withContext(Dispatchers.IO) {
        val backup = dao.read()
        if (skipIfEmpty && backup.links.isEmpty()) return@withContext 0
        reachingFile {
            // "wt" empties the file first, so replacing a longer backup leaves nothing of it behind.
            val stream = resolver.openOutputStream(to, "wt") ?: throw IOException("No access to the file")
            stream.use { it.write(backup.toJson().toByteArray()) }
        }
        backup.links.size
    }

    /** Throws [UnreadableBackupException] when the file is something else. Nothing is changed then. */
    suspend fun restore(from: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val text = reachingFile {
            val stream = resolver.openInputStream(from) ?: throw IOException("No access to the file")
            stream.use { it.readLimited() }
        }
        val backup = parseBackup(text)
        val now = System.currentTimeMillis()
        // Reminders that passed since the backup would all go off at once.
        val added = dao.merge(backup.copy(links = backup.links.map { if ((it.remindAt ?: now) < now) it.copy(remindAt = null) else it }))
        added.links.filter { it.previewState == PreviewState.PENDING }.forEach { requestPreview(it.id) }
        RestoreResult(added.links.size, added.alreadyHere)
    }

    /** Someone may pick a film by mistake, so stop long before it fills the memory. */
    private fun InputStream.readLimited(): String {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return bytes.toString("UTF-8")
            bytes.write(buffer, 0, count)
            if (bytes.size() > MAX_BYTES) throw UnreadableBackupException()
        }
    }

    /** Storage apps also report trouble with these two exceptions. */
    private inline fun <T> reachingFile(block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw IOException(e)
    } catch (e: IllegalArgumentException) {
        throw IOException(e)
    }

    private companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
