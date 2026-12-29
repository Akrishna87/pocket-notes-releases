package app.pocketnotes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

data class AppUpdate(val version: String, val downloadUrl: String)

sealed interface UpdateStatus {
    data object UpToDate : UpdateStatus
    data class Available(val update: AppUpdate) : UpdateStatus
}

/** Reads latest.json in the public download repo, which names the newest version and its APK. */
class UpdateChecker(private val client: OkHttpClient, private val installedVersion: String) {

    /** Null when there is no way to tell, such as without internet. */
    suspend fun check(): UpdateStatus? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(LATEST).build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) updateStatus(response.body.string(), installedVersion) else null
            }
        } catch (_: IOException) {
            null
        }
    }

    private companion object {
        const val LATEST = "https://raw.githubusercontent.com/Akrishna87/pocket-notes-releases/main/latest.json"
    }
}

fun updateStatus(latestJson: String, installedVersion: String): UpdateStatus? = try {
    val latest = JSONObject(latestJson)
    val update = AppUpdate(latest.getString("version"), latest.getString("apk"))
    when {
        !isNewer(update.version, installedVersion) -> UpdateStatus.UpToDate
        !update.downloadUrl.startsWith("https://github.com/Akrishna87/pocket-notes-releases/") -> null
        else -> UpdateStatus.Available(update)
    }
} catch (_: JSONException) {
    null
}

/** Compares number by number, because 0.10.0 comes after 0.9.0. */
fun isNewer(version: String, than: String): Boolean {
    fun numbers(text: String) = text.split('.').map { it.toIntOrNull() ?: 0 }
    val (a, b) = numbers(version) to numbers(than)
    return (0 until maxOf(a.size, b.size)).map { a.getOrElse(it) { 0 }.compareTo(b.getOrElse(it) { 0 }) }
        .firstOrNull { it != 0 }?.let { it > 0 } ?: false
}
