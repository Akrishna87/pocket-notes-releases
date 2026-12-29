package app.pocketnotes

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import app.pocketnotes.data.Backup
import app.pocketnotes.data.BackupFiles
import app.pocketnotes.data.ImageStore
import app.pocketnotes.data.LinkDatabase
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.LinkRepository
import app.pocketnotes.data.NewLink
import app.pocketnotes.data.SavedLink
import app.pocketnotes.data.suggestedReminders
import app.pocketnotes.data.toJson
import app.pocketnotes.ui.dayName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class RemindersTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = RuntimeEnvironment.getApplication()

    private fun database() = Room.inMemoryDatabaseBuilder(context, LinkDatabase::class.java).build()

    @Test fun dueRemindersAreTakenOnceAndTheNextOneIsLeft() = runTest {
        val database = database()
        val dao = database.links()
        val repository = LinkRepository(dao, database.collections(), requestPreview = {})
        assertEquals(null, dao.nextReminder().first())
        val ids = listOf(100L, 200L, 300L, null).map { repository.save(NewLink("https://example.com/$it", remindAt = it)).id }
        assertEquals(100L, dao.nextReminder().first())

        assertEquals(ids.take(2), dao.takeDueReminders(200).map { it.id })
        assertEquals(emptyList<SavedLink>(), dao.takeDueReminders(200))
        assertEquals(300L, dao.nextReminder().first())

        repository.setDone(ids[2], true)
        assertEquals(null, dao.nextReminder().first())
        database.close()
    }

    @Test fun aRestoreKeepsOnlyRemindersStillToCome() = runTest {
        val database = database()
        val later = System.currentTimeMillis() + 3_600_000
        fun link(name: String, at: Long?) = SavedLink(url = "https://example.com/$name", title = name, siteName = "x", kind = LinkKind.OTHER, savedAt = 1, remindAt = at)
        val file = folder.newFile().apply { writeText(Backup(emptyList(), listOf(link("past", 5), link("later", later), link("none", null))).toJson()) }
        BackupFiles(context.contentResolver, database.backup(), ImageStore(context.contentResolver, folder.newFolder())) {}.restore(android.net.Uri.fromFile(file))
        assertEquals(mapOf("past" to null, "later" to later, "none" to null), database.links().observeAll().first().associate { it.title to it.remindAt })
        database.close()
    }

    /** People have version 1 on their phones with links in it. */
    @Test fun linksSurviveTheUpdateFromVersion1() = runTest {
        val path = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/app.pocketnotes.data.LinkDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                fun sql(json: JSONObject) = json.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName"))
                old.execSQL(sql(entity))
                entity.optJSONArray("indices")?.let { for (n in 0 until it.length()) old.execSQL(sql(it.getJSONObject(n))) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL(
                "INSERT INTO links (url, title, siteName, kind, note, isDone, ingredients, checkedIngredients, savedAt, previewState, titleEdited, kindEdited) " +
                    "VALUES ('https://example.com/a', 'Dal', 'Example', 'RECIPE', 'For Sunday', 1, 'Salt', '0', 7, 'READY', 0, 0)",
            )
            old.version = 1
        }
        val database = Room.databaseBuilder(context, LinkDatabase::class.java, "old.db").build()
        val link = database.links().observeAll().first().single()
        assertEquals(listOf("Dal", "For Sunday", null), listOf(link.title, link.note, link.remindAt))
        database.close()
    }

    @Test fun suggestedTimesAreAlwaysAheadAndDiffer() {
        fun at(text: String) = suggestedReminders(ZonedDateTime.parse("$text+05:30[Asia/Kolkata]")).map { it.toLocalDateTime().toString() }
        assertEquals(listOf("2026-12-29T20:00", "2026-12-30T09:00", "2027-01-02T10:00"), at("2026-12-29T14:00:30"))
        assertEquals(listOf("2026-12-30T09:00", "2027-01-02T10:00"), at("2026-12-29T19:30:00"))
        assertEquals(listOf("2027-01-01T20:00", "2027-01-02T09:00"), at("2027-01-01T08:00:00"))
        assertEquals(listOf("2027-01-02T20:00", "2027-01-03T09:00"), at("2027-01-02T08:00:00"))
    }

    @Test fun daysAreNamed() {
        val today = LocalDate.of(2026, 12, 29)
        assertEquals(listOf("Yesterday", "Today", "Tomorrow", "Thursday"), listOf(-1L, 0, 1, 2).map { dayName(today.plusDays(it), today, Locale.UK) })
    }
}
