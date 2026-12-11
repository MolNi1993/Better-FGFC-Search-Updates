package lu.fgfc.jobs

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import lu.fgfc.jobs.data.db.AppDatabase
import lu.fgfc.jobs.data.db.SeenJobEntity
import lu.fgfc.jobs.data.repo.AppSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class MigrationAndDefaultsTest {

    @Test
    fun defaultsOnFirstInstall() {
        val s = AppSettings()
        assertFalse(s.backgroundScan)
        assertFalse(s.autoScanOnOpen)
        assertTrue(s.loadEmployerPages)
        assertTrue(s.fetchDetailsOnBaseline)
        assertTrue(s.markAllNewOnFirstImport)
    }

    /** Installing V2 over V1 keeps all data and adds the "Gesehen" table. */
    @Test
    fun migratesVersion1Database() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val schema = JSONObject(File("schemas/lu.fgfc.jobs.data.db.AppDatabase/1.json").readText()).getJSONObject("database")
        val path = context.getDatabasePath("migration-test.db").apply { parentFile?.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = e.optJSONArray("indices")
                if (indices != null) for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO scan_logs (scanId, timestamp, level, message) VALUES (1, 1, 'INFO', 'aus V1')")
            db.version = 1
        }

        val room = Room.databaseBuilder(context, AppDatabase::class.java, "migration-test.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        assertEquals("aus V1", room.logDao().latest(10).single().message)
        room.seenDao().upsert(SeenJobEntity("k1", 5L))
        assertEquals(listOf(SeenJobEntity("k1", 5L)), room.seenDao().observeAll().first())
        room.close()
    }
}
