package app.pocketnotes.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class LinkKind { ARTICLE, PODCAST, RECIPE, VIDEO, IMAGE, OTHER }

@Entity(tableName = "collections")
data class LinkCollection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

enum class PreviewState { PENDING, READY, FAILED }

@Entity(tableName = "links", indices = [Index("url", unique = true)])
data class SavedLink(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The web address, or the key of an image in [ImageStore]. */
    val url: String,
    val title: String,
    val description: String? = null,
    val siteName: String,
    val imageUrl: String? = null,
    val author: String? = null,
    /** Reading, listening, watching or cooking time, when the page states one. */
    val durationMinutes: Int? = null,
    val kind: LinkKind,
    val collectionId: Long? = null,
    val note: String = "",
    val isDone: Boolean = false,
    /** From the page's recipe data. Empty for everything that is not a recipe. */
    val ingredients: List<String> = emptyList(),
    /** Positions in [ingredients] that the person has ticked off. */
    val checkedIngredients: Set<Int> = emptySet(),
    val savedAt: Long,
    val previewState: PreviewState = PreviewState.PENDING,
    /** Set once the person edits these or picks a suggestion of that kind, so that a refreshed preview never overwrites them. */
    val titleEdited: Boolean = false,
    val kindEdited: Boolean = false,
    /** When to remind about this link. Cleared once the reminder has been shown. */
    val remindAt: Long? = null,
)

fun SavedLink.withPreview(preview: LinkPreview): SavedLink = copy(
    title = if (titleEdited) title else preview.title ?: title,
    description = preview.description ?: description,
    siteName = preview.siteName ?: siteName,
    imageUrl = preview.imageUrl ?: imageUrl,
    author = preview.author ?: author,
    durationMinutes = preview.durationMinutes ?: durationMinutes,
    kind = if (kindEdited || preview.kind == LinkKind.OTHER) kind else preview.kind,
    ingredients = preview.ingredients.ifEmpty { ingredients },
    checkedIngredients = if (preview.ingredients.isEmpty() || preview.ingredients == ingredients) checkedIngredients else emptySet(),
    previewState = PreviewState.READY,
)
