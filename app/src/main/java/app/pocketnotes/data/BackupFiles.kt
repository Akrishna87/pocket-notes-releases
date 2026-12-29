package app.pocketnotes.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Writes and reads backups at places the person picked, such as Downloads or Google Drive. A backup is plain JSON, or,
 * once images are saved, a zip file with that JSON first and then the images.
 */
class BackupFiles(
    private val resolver: ContentResolver,
    private val dao: BackupDao,
    private val images: ImageStore,
    private val requestPreview: (Long) -> Unit,
) {
    /**
     * Returns how many links were written. With no links saved, [skipIfEmpty] writes nothing, and [keepIfEmpty] writes
     * only when the file has nothing in it yet.
     */
    suspend fun backUp(to: Uri, skipIfEmpty: Boolean = false, keepIfEmpty: Boolean = false): Int = withContext(Dispatchers.IO) {
        val backup = dao.read()
        if (skipIfEmpty && backup.links.isEmpty()) return@withContext 0
        if (keepIfEmpty && backup.links.isEmpty() && hasContent(to)) return@withContext 0
        reachingFile {
            // "wt" empties the file first, so replacing a longer backup leaves nothing of it behind.
            val stream = resolver.openOutputStream(to, "wt") ?: throw IOException("No access to the file")
            stream.use { out ->
                val saved = backup.links.filter { it.isImage }.map { images.file(it.url) }.filter { it.exists() }
                if (saved.isEmpty()) out.write(backup.toJson().toByteArray()) else writeZip(ZipOutputStream(out.buffered()), backup, saved)
            }
        }
        backup.links.size
    }

    private fun hasContent(file: Uri): Boolean = reachingFile {
        val stream = resolver.openInputStream(file) ?: throw IOException("No access to the file")
        stream.use { it.read() != -1 }
    }

    /** Throws [UnreadableBackupException] when the file is something else. Nothing is changed then. */
    suspend fun restore(from: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val drafts = mutableMapOf<String, File>()
        try {
            val backup = reachingFile {
                val stream = resolver.openInputStream(from) ?: throw IOException("No access to the file")
                stream.use { read(BufferedInputStream(it), drafts) }
            }
            // First, so that a restored image always has its file. A full phone stops the restore here.
            drafts.forEach { (key, draft) -> images.put(key, draft.readBytes()) }
            merge(backup)
        } finally {
            drafts.values.forEach { it.delete() }
        }
    }

    private suspend fun merge(backup: Backup): RestoreResult {
        val now = System.currentTimeMillis()
        // Reminders that passed since the backup would all go off at once.
        val added = dao.merge(backup.copy(links = backup.links.map { if ((it.remindAt ?: now) < now) it.copy(remindAt = null) else it }))
        added.links.filter { it.previewState == PreviewState.PENDING }.forEach { requestPreview(it.id) }
        return RestoreResult(added.links.size, added.alreadyHere)
    }

    private fun writeZip(zip: ZipOutputStream, backup: Backup, saved: List<File>) {
        zip.putNextEntry(ZipEntry(LINKS))
        zip.write(backup.toJson().toByteArray())
        zip.setLevel(Deflater.NO_COMPRESSION) // Images are compressed already.
        saved.forEach { file ->
            zip.putNextEntry(ZipEntry(IMAGES + file.name))
            file.inputStream().use { it.copyTo(zip) }
        }
        zip.putNextEntry(ZipEntry(END))
        zip.finish()
        zip.flush()
    }

    private fun read(stream: BufferedInputStream, drafts: MutableMap<String, File>): Backup {
        stream.mark(2)
        val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        if (!isZip) return parseBackup(stream.text())
        try {
            val zip = ZipInputStream(stream)
            if (zip.nextEntry?.name != LINKS) throw UnreadableBackupException()
            val backup = parseBackup(zip.text())
            val wanted = backup.links.filter { it.isImage }.mapTo(mutableSetOf()) { it.url }
            while (true) {
                // Reading does not fail when a file was cut off between two entries.
                val name = zip.nextEntry?.name ?: throw UnreadableBackupException()
                if (name == END) return backup
                val key = "image:" + name.removePrefix(IMAGES)
                if (!wanted.remove(key) || images.file(key).exists()) continue
                val draft = File.createTempFile("restore", null)
                drafts[key] = draft
                draft.writeBytes(zip.readLimited(ImageStore.MAX_BYTES))
            }
        } catch (_: ZipException) {
            throw UnreadableBackupException()
        } catch (_: EOFException) {
            throw UnreadableBackupException() // Only part of the file is here.
        }
    }

    private fun InputStream.text(): String {
        val limited = try {
            readLimited(MAX_BYTES)
        } catch (_: TooLargeException) {
            throw UnreadableBackupException()
        }
        return limited.decodeToString()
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
        const val LINKS = "pocket-notes.json"
        const val IMAGES = "images/"
        const val END = "end"
    }
}
