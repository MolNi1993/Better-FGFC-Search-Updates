package lu.fgfc.jobs.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        JobEntity::class,
        JobDetailEntity::class,
        ScanEntity::class,
        SnapshotEntryEntity::class,
        LogEntryEntity::class,
        SeenJobEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun jobDao(): JobDao
    abstract fun scanDao(): ScanDao
    abstract fun logDao(): LogDao
    abstract fun seenDao(): SeenDao

    companion object {
        private const val NAME = "fgfc-jobs.db"

        /** V1 → V2: table for the "Gesehen" marks. Existing jobs and scans are kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `seen_jobs` (`identityKey` TEXT NOT NULL, " +
                        "`seenAt` INTEGER NOT NULL, PRIMARY KEY(`identityKey`))"
                )
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
