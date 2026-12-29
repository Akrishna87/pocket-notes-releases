package app.pocketnotes.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.sqrt

private val imageKey = Regex("image:[0-9a-f]{64}")

/** A saved image has a key in place of a web address. It is made from the image itself, so the same image is saved once. */
fun isImageKey(url: String) = imageKey.matches(url)

val SavedLink.isImage: Boolean get() = isImageKey(url)

/** Keeps copies of images, because the original may be deleted from the phone or the chat it came from. */
class ImageStore(private val resolver: ContentResolver, private val folder: File) {

    fun file(key: String): File = fileIn(folder, key)

    /** Returns the key of the copy. Throws [IOException] when this is not an image the phone can show. */
    suspend fun add(from: Uri): String = withContext(Dispatchers.IO) {
        // Other apps choose this address, and only this kind is checked against what they may read.
        if (from.scheme != ContentResolver.SCHEME_CONTENT) throw IOException("Not a shared file")
        val bytes = try {
            (resolver.openInputStream(from) ?: throw IOException("No access to the image")).use { it.readLimited(MAX_BYTES) }
        } catch (e: SecurityException) {
            throw IOException(e)
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }
        val key = "image:" + MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        put(key, fitting(bytes))
        key
    }

    /** Stores an image from a backup, unless it is here already. */
    fun put(key: String, bytes: ByteArray) {
        val place = file(key)
        // Anew even when it is here, so that tidying up does not take a copy that was just picked again.
        if (place.exists() && place.setLastModified(System.currentTimeMillis())) return
        folder.mkdirs()
        val draft = File.createTempFile("draft", null, folder)
        try {
            draft.writeBytes(bytes)
            if (!draft.renameTo(place)) throw IOException("Could not store the image")
        } finally {
            draft.delete()
        }
    }

    /** Drops images that nothing uses any more. Recent ones stay, because the person may be about to save them. */
    suspend fun tidy(used: Set<String>) = withContext(Dispatchers.IO) {
        val names = used.mapTo(mutableSetOf()) { file(it).name }
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        folder.listFiles().orEmpty().filter { it.name !in names && it.lastModified() < dayAgo }.forEach { it.delete() }
    }

    /** Most images stay exactly as they are. Large photos are made smaller, so that backups stay small too. */
    private fun fitting(bytes: ByteArray): ByteArray {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        if (size.outWidth <= 0 || size.outHeight <= 0) throw IOException("Not an image")
        val pixels = size.outWidth.toLong() * size.outHeight
        if (bytes.size <= KEEP_BYTES && pixels <= 2 * PIXELS) return bytes
        var sample = 1
        while (pixels / (sample * sample) > 2 * PIXELS) sample *= 2
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Not an image")
        val ratio = sqrt(PIXELS.toDouble() / (bitmap.width.toLong() * bitmap.height))
        if (ratio < 1) bitmap = bitmap.scale(maxOf((bitmap.width * ratio).toInt(), 1), maxOf((bitmap.height * ratio).toInt(), 1))
        bitmap = upright(bitmap, bytes)
        @Suppress("DEPRECATION") // Its replacement needs Android 11. WebP can't hold very long screenshots.
        val format = if (maxOf(bitmap.width, bitmap.height) > 16_000) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.WEBP
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(format, 88, out)) throw IOException("Could not store the image")
        return out.toByteArray()
    }

    /** Cameras note which way up a photo goes instead of turning it, and that note is lost when it is made smaller. */
    private fun upright(bitmap: Bitmap, bytes: ByteArray): Bitmap {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: IOException) {
            return bitmap
        }
        val turn = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> turn.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> turn.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> turn.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { turn.setRotate(90f); turn.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> turn.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { turn.setRotate(270f); turn.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> turn.setRotate(270f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, turn, true)
    }

    companion object {
        const val MAX_BYTES = 60 * 1024 * 1024
        private const val KEEP_BYTES = 1_500_000
        private const val PIXELS = 6_000_000L

        fun folder(context: Context) = File(context.filesDir, "images")

        fun fileIn(folder: File, key: String): File {
            require(isImageKey(key))
            return File(folder, key.removePrefix("image:"))
        }
    }
}

class TooLargeException : IOException()

/** Someone may pick a film by mistake, so stop long before it fills the memory. */
fun InputStream.readLimited(limit: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return bytes.toByteArray()
        bytes.write(buffer, 0, count)
        if (bytes.size() > limit) throw TooLargeException()
    }
}
