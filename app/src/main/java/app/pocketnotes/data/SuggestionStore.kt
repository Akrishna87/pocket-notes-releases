package app.pocketnotes.data

import android.content.Context
import android.telephony.TelephonyManager
import android.util.AtomicFile
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** What a source said when it was last read. */
data class Fetched(val at: Long, val items: List<Suggestion>)

data class SuggestionState(
    val kinds: Set<LinkKind> = emptySet(),
    val languages: Set<Language> = emptySet(),
    /** Null until the person has said, which is what the app asks for first. */
    val place: Place? = null,
    /** By address of the source. */
    val fetched: Map<String, Fetched> = emptyMap(),
    /** True from the start, because what was kept has not been read yet. */
    val loading: Boolean = true,
)

/** Remembers the kinds the person picked, and the last suggestions, so that they also show without internet. */
class SuggestionStore(
    context: Context,
    private val country: String = countryOf(context),
    private val sources: List<SuggestionSource> = suggestionSources(country),
    private val now: () -> Long = System::currentTimeMillis,
    /** Throws [IOException] when the source can't be read. */
    private val read: (String) -> String,
) {
    private val prefs = context.getSharedPreferences("suggestions", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(context.cacheDir, "suggestions.json"))
    private val oneAtATime = Mutex()
    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()
    private var cacheRead = false

    fun bySource(state: SuggestionState): List<List<Suggestion>> =
        sourcesFor(state).map { state.fetched[it.url]?.items.orEmpty() }

    /** The person's own area comes first, so that it leads the list. */
    private fun sourcesFor(state: SuggestionState): List<SuggestionSource> =
        sources.filter { it.kind in state.kinds && it.suits(state.languages, state.place) }.sortedBy { it.places == null }

    fun hasSources(state: SuggestionState) = sourcesFor(state).isNotEmpty()

    fun setTaste(languages: Set<Language>, place: Place) {
        _state.update { it.copy(languages = languages, place = place) }
        prefs.edit {
            putStringSet(LANGUAGES, languages.mapTo(mutableSetOf()) { it.name })
            putString(PLACE, place.name)
        }
    }

    fun setKind(kind: LinkKind, wanted: Boolean) {
        _state.update { it.copy(kinds = if (wanted) it.kinds + kind else it.kinds - kind) }
        prefs.edit { putStringSet(KINDS, _state.value.kinds.mapTo(mutableSetOf()) { it.name }) }
    }

    /** Reads the sources of the chosen kinds that have not been read lately. A source that fails keeps what it had. */
    suspend fun refresh(force: Boolean = false) = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            if (!cacheRead) {
                val kept = readCache()
                _state.update { it.copy(fetched = kept) }
                cacheRead = true
            }
            val state = _state.value
            val due = sourcesFor(state).filter { force || now() - (state.fetched[it.url]?.at ?: 0) !in 0 until FRESH_MS }
            if (due.isEmpty()) {
                _state.update { it.copy(loading = false) }
                return@withContext
            }
            _state.update { it.copy(loading = true) }
            try {
                val fresh = coroutineScope { due.map { async { fetch(it) } }.awaitAll() }.filterNotNull().toMap()
                _state.update { it.copy(fetched = it.fetched + fresh) }
                if (fresh.isNotEmpty()) writeCache(_state.value.fetched)
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private fun fetch(source: SuggestionSource): Pair<String, Fetched>? = try {
        // An empty answer is a site in trouble, so it counts as a failure too.
        parseSuggestions(read(source.url), source).take(MAX_PER_SOURCE).ifEmpty { null }?.let { source.url to Fetched(now(), it) }
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    /** Before the person has said, this holds a guess from the phone for them to correct. */
    private fun load(): SuggestionState {
        val saved = prefs.getStringSet(LANGUAGES, null)
        val phone = LocaleListCompat.getDefault().let { list -> (0 until list.size()).mapNotNull { list[it]?.language } }
        return SuggestionState(
            kinds = loadKinds(),
            languages = Language.entries.filterTo(mutableSetOf()) { if (saved != null) it.name in saved else it == Language.ENGLISH || it.code in phone },
            place = prefs.getString(PLACE, null)?.let { name -> Place.entries.find { it.name == name } },
        )
    }

    /** Every kind, until the person has picked. */
    private fun loadKinds(): Set<LinkKind> {
        val names = prefs.getStringSet(KINDS, null) ?: return suggestedKinds.toSet()
        return suggestedKinds.filterTo(mutableSetOf()) { it.name in names }
    }

    private fun readCache(): Map<String, Fetched> = try {
        val saved = JSONObject(file.readFully().decodeToString())
        sources.filter { saved.has(it.url) }.associate { source ->
            val entry = saved.getJSONObject(source.url)
            val items = entry.getJSONArray("items")
            source.url to Fetched(
                entry.getLong("at"),
                (0 until items.length()).map(items::getJSONObject).map {
                    Suggestion(it.getString("url"), it.getString("title"), it.getString("site"), it.optString("image").ifEmpty { null }, source.kind)
                },
            )
        }
    } catch (_: IOException) {
        emptyMap() // Nothing kept yet, or Android cleared it to make room.
    } catch (_: JSONException) {
        emptyMap()
    }

    private fun writeCache(fetched: Map<String, Fetched>) {
        val json = JSONObject()
        fetched.forEach { (address, entry) ->
            val items = entry.items.map { JSONObject().put("url", it.url).put("title", it.title).put("site", it.siteName).put("image", it.imageUrl) }
            json.put(address, JSONObject().put("at", entry.at).put("items", JSONArray(items)))
        }
        try {
            val out = file.startWrite()
            try {
                out.write(json.toString().encodeToByteArray())
                file.finishWrite(out)
            } catch (e: IOException) {
                file.failWrite(out)
                throw e
            }
        } catch (_: IOException) {
            // A full phone. The suggestions still show until the app closes.
        }
    }

    companion object {
        private const val KINDS = "kinds"
        private const val LANGUAGES = "languages"
        private const val PLACE = "place"
        private const val FRESH_MS = 3 * 60 * 60 * 1000L
        private const val MAX_PER_SOURCE = 15
        private const val MAX_BYTES = 5L * 1024 * 1024

        /** One slow site must not hold up the rest for long. */
        fun reader(shared: OkHttpClient): (String) -> String {
            val client = shared.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()
            return { url -> read(client, url) }
        }

        private fun read(client: OkHttpClient, url: String): String =
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.peekBody(MAX_BYTES).string()
            }
    }
}

/** The SIM knows better than the language setting, because many phones outside the US are set to US English. */
private fun countryOf(context: Context): String =
    context.getSystemService(TelephonyManager::class.java)?.simCountryIso?.ifEmpty { null } ?: Locale.getDefault().country.ifEmpty { "us" }
