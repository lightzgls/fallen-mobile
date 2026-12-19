package com.fallen.data.local.room

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

/** The app's own records. The published dictionary and the per-account learning store keep their own SQLite files. */
@Database(
    entities = [HistoryEntry::class, RecentQuery::class, SyncedRow::class, SyncCursor::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = AppDatabase.DropSurvivalWrites::class),
        AutoMigration(from = 3, to = 4, spec = AppDatabase.DropTopicStudyOutbox::class),
    ],
)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun recentQueries(): RecentQueryDao
    abstract fun sync(): SyncDao

    /** Survival runs on the device now, so no turn waits for a server. */
    @DeleteTable(tableName = "survival_writes")
    class DropSurvivalWrites : AutoMigrationSpec

    /** The records on the device already hold these answers; syncing sends those instead. */
    @DeleteTable(tableName = "topic_study_outbox")
    class DropTopicStudyOutbox : AutoMigrationSpec

    companion object {
        /** Kept from when the file held only lookup history, so existing installs keep it. */
        const val FILE_NAME = "fallen-history.db"

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext, FILE_NAME).also { instance = it }
        }

        /** [name] null opens a private in-memory database, for tests; those import nothing unless given [legacy]. */
        fun build(
            context: Context,
            name: String?,
            legacy: LegacyRecordImport? = if (name == null) null else LegacyRecordImport(context),
        ): AppDatabase {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            } else {
                Room.databaseBuilder(context, AppDatabase::class.java, name)
            }
            legacy?.let { import ->
                builder.addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) = import.run(db)
                })
            }
            return builder.build()
        }
    }
}
