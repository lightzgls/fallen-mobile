package com.fallen.data.local.room

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/** The app's own records. The published dictionary and the per-account learning store keep their own SQLite files. */
@Database(
    entities = [HistoryEntry::class, RecentQuery::class, PendingTopicStudy::class, SurvivalWriteRow::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun recentQueries(): RecentQueryDao
    abstract fun topicStudyOutbox(): TopicStudyOutboxDao
    abstract fun survivalWrites(): SurvivalWriteDao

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
