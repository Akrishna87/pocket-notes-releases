package app.pocketnotes.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

@Dao
abstract class LinkDao {
    @Query("SELECT * FROM links ORDER BY savedAt DESC, id DESC")
    abstract fun observeAll(): Flow<List<SavedLink>>

    @Query("SELECT * FROM links WHERE id = :id")
    abstract fun observe(id: Long): Flow<SavedLink?>

    @Query("SELECT * FROM links WHERE id = :id")
    abstract suspend fun find(id: Long): SavedLink?

    @Query("SELECT * FROM links WHERE url = :url")
    abstract suspend fun findByUrl(url: String): SavedLink?

    /** Returns -1 when the URL is already saved. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(link: SavedLink): Long

    @Update
    protected abstract suspend fun update(link: SavedLink)

    @Query("DELETE FROM links WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("SELECT MIN(remindAt) FROM links")
    protected abstract fun earliestReminder(): Flow<Long?>

    /** Emits again only when the time changes, not on every edit. */
    fun nextReminder(): Flow<Long?> = earliestReminder().distinctUntilChanged()

    @Query("SELECT * FROM links WHERE remindAt <= :now ORDER BY remindAt")
    protected abstract suspend fun dueReminders(now: Long): List<SavedLink>

    @Query("UPDATE links SET remindAt = NULL WHERE remindAt <= :now")
    protected abstract suspend fun clearReminders(now: Long)

    /** In one transaction, so that no reminder is shown twice. */
    @Transaction
    open suspend fun takeDueReminders(now: Long): List<SavedLink> = dueReminders(now).also { clearReminders(now) }

    /** Reads and writes in one transaction, so a preview that arrives mid-edit cannot undo the edit. */
    @Transaction
    open suspend fun edit(id: Long, change: (SavedLink) -> SavedLink) {
        find(id)?.let { update(change(it)) }
    }
}

@Dao
abstract class CollectionDao {
    @Query("SELECT * FROM collections ORDER BY id")
    abstract fun observeAll(): Flow<List<LinkCollection>>

    @Insert
    abstract suspend fun insert(collection: LinkCollection): Long

    @Update
    abstract suspend fun update(collection: LinkCollection)

    @Query("DELETE FROM collections WHERE id = :id")
    protected abstract suspend fun deleteRow(id: Long)

    @Query("UPDATE links SET collectionId = NULL WHERE collectionId = :id")
    protected abstract suspend fun emptyOut(id: Long)

    /** The links inside are kept, without a collection. */
    @Transaction
    open suspend fun delete(id: Long) {
        emptyOut(id)
        deleteRow(id)
    }
}

/** What a restore added, with the ids the links have now. */
data class Merged(val links: List<SavedLink>, val alreadyHere: Int)

@Dao
abstract class BackupDao {
    @Query("SELECT * FROM links ORDER BY savedAt DESC, id DESC")
    protected abstract suspend fun allLinks(): List<SavedLink>

    @Query("SELECT * FROM collections ORDER BY id")
    protected abstract suspend fun allCollections(): List<LinkCollection>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insert(link: SavedLink): Long

    @Insert
    protected abstract suspend fun insert(collection: LinkCollection): Long

    @Transaction
    open suspend fun read() = Backup(allCollections(), allLinks())

    /**
     * Adds what is missing and never changes what is already here. A collection from the backup joins the one
     * with the same name. It all happens or none of it does.
     */
    @Transaction
    open suspend fun merge(backup: Backup): Merged {
        val here = allCollections().toMutableList()
        val newIds = backup.collections.associate { collection ->
            val match = here.find { it.name == collection.name }
            here.remove(match) // Two collections may share a name, and then they stay two.
            collection.id to (match?.id ?: insert(collection.copy(id = 0)))
        }
        // Oldest first, because links saved in the same moment are listed by id.
        val added = backup.links.asReversed().mapNotNull { link ->
            val moved = link.copy(id = 0, collectionId = newIds[link.collectionId])
            insert(moved).takeIf { it != -1L }?.let { moved.copy(id = it) }
        }
        return Merged(added, alreadyHere = backup.links.size - added.size)
    }
}

class Converters {
    @TypeConverter fun linesToText(lines: List<String>): String = lines.joinToString("\n")
    @TypeConverter fun textToLines(text: String): List<String> = if (text.isEmpty()) emptyList() else text.split("\n")
    @TypeConverter fun positionsToText(positions: Set<Int>): String = positions.sorted().joinToString(",")
    @TypeConverter fun textToPositions(text: String): Set<Int> =
        if (text.isEmpty()) emptySet() else text.split(",").mapTo(mutableSetOf(), String::toInt)
}

@Database(entities = [SavedLink::class, LinkCollection::class], version = 2, autoMigrations = [AutoMigration(from = 1, to = 2)])
@TypeConverters(Converters::class)
abstract class LinkDatabase : RoomDatabase() {
    abstract fun links(): LinkDao
    abstract fun collections(): CollectionDao
    abstract fun backup(): BackupDao
}
