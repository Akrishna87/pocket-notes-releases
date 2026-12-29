package app.pocketnotes.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Everything a backup file holds. Link and collection ids only have meaning inside one backup. */
data class Backup(val collections: List<LinkCollection>, val links: List<SavedLink>)

data class RestoreResult(val added: Int, val alreadyHere: Int)

/** The file is not a backup this version can read. */
class UnreadableBackupException(val fromNewerApp: Boolean = false) : Exception()

private const val APP = "Pocket Notes"

/** Raise this only when an older app would misread the file. Added fields do not need it. */
private const val FORMAT = 1

fun Backup.toJson(): String = JSONObject()
    .put("app", APP)
    .put("format", FORMAT)
    .put("collections", JSONArray(collections.map { JSONObject().put("id", it.id).put("name", it.name) }))
    .put("links", JSONArray(links.map(::linkToJson)))
    .toString(2)

private fun linkToJson(link: SavedLink) = JSONObject() // Null values are left out.
    .put("url", link.url)
    .put("title", link.title)
    .put("description", link.description)
    .put("siteName", link.siteName)
    .put("imageUrl", link.imageUrl)
    .put("author", link.author)
    .put("durationMinutes", link.durationMinutes)
    .put("kind", link.kind.name)
    .put("collectionId", link.collectionId)
    .put("note", link.note)
    .put("isDone", link.isDone)
    .put("ingredients", JSONArray(link.ingredients))
    .put("checkedIngredients", JSONArray(link.checkedIngredients.sorted()))
    .put("savedAt", link.savedAt)
    .put("previewState", link.previewState.name)
    .put("titleEdited", link.titleEdited)
    .put("kindEdited", link.kindEdited)
    .put("remindAt", link.remindAt)

fun parseBackup(text: String): Backup = try {
    val json = JSONObject(text)
    if (json.optString("app") != APP) throw UnreadableBackupException()
    if (json.getInt("format") > FORMAT) throw UnreadableBackupException(fromNewerApp = true)
    Backup(
        collections = json.getJSONArray("collections").objects().map { LinkCollection(it.getLong("id"), it.getString("name")) },
        links = json.getJSONArray("links").objects().mapNotNull(::linkFromJson),
    )
} catch (_: JSONException) {
    throw UnreadableBackupException()
}

/** The file may have been edited, so only web addresses and image keys are let in: the app opens and loads them later. */
private fun linkFromJson(json: JSONObject): SavedLink? {
    val url = json.getString("url").takeIf { isImageKey(it) || it.toHttpUrlOrNull() != null } ?: return null
    val ingredients = json.optJSONArray("ingredients")?.let { list -> List(list.length(), list::getString) }.orEmpty()
    return SavedLink(
        url = url,
        title = json.getString("title"),
        description = json.textOrNull("description"),
        siteName = json.textOrNull("siteName") ?: siteNameOf(url),
        imageUrl = if (isImageKey(url)) url else json.textOrNull("imageUrl")?.takeIf { it.toHttpUrlOrNull() != null },
        author = json.textOrNull("author"),
        durationMinutes = if (json.isNull("durationMinutes")) null else json.getInt("durationMinutes"),
        kind = if (isImageKey(url)) LinkKind.IMAGE else LinkKind.entries.find { it.name == json.optString("kind") && it != LinkKind.IMAGE } ?: LinkKind.OTHER,
        collectionId = if (json.isNull("collectionId")) null else json.getLong("collectionId"),
        note = json.optString("note"),
        isDone = json.optBoolean("isDone"),
        ingredients = ingredients,
        checkedIngredients = json.optJSONArray("checkedIngredients")
            ?.let { list -> List(list.length(), list::getInt) }.orEmpty().filter { it in ingredients.indices }.toSet(),
        savedAt = json.getLong("savedAt"),
        previewState = if (isImageKey(url)) PreviewState.READY else PreviewState.entries.find { it.name == json.optString("previewState") } ?: PreviewState.PENDING,
        titleEdited = json.optBoolean("titleEdited"),
        kindEdited = json.optBoolean("kindEdited"),
        remindAt = if (json.isNull("remindAt")) null else json.getLong("remindAt"),
    )
}

private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)

private fun JSONObject.textOrNull(key: String): String? = if (isNull(key)) null else getString(key)
