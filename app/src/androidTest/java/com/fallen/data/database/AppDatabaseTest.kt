package com.fallen.data.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.database.AppDatabase
import com.fallen.data.database.LegacyRecordImport
import com.fallen.data.learner.RoomHistoryStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<AppDatabase>()

    @After fun close() = opened.forEach(AppDatabase::close)

    private fun memory(legacy: LegacyRecordImport? = null) =
        AppDatabase.build(context, null, legacy).also { opened += it }

    /** Builds the file an install from before version 2 left behind, exactly as Room 1 created it. */
    private fun versionOneFile(name: String) {
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `history_entries` (`ownerId` TEXT NOT NULL, `canonicalWordId` TEXT NOT NULL, " +
                    "`wordJson` TEXT NOT NULL, `recordedAt` INTEGER NOT NULL, PRIMARY KEY(`ownerId`, `canonicalWordId`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_entries_ownerId_recordedAt` ON `history_entries` (`ownerId`, `recordedAt`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '69f396a0fc783f0637ac34053647632b')")
            db.execSQL(
                "INSERT INTO history_entries (ownerId, canonicalWordId, wordJson, recordedAt) VALUES (?, ?, ?, ?)",
                arrayOf("owner", "w1", """{"id":"w1","version":1,"spelling":"apple","releaseId":"r1"}""", 42L),
            )
            db.version = 1
        }
    }

    @Test fun versionOneHistoryKeepsItsRowsAfterTheUpgrade() = runBlocking {
        val name = "upgrade-" + UUID.randomUUID() + ".db"
        try {
            versionOneFile(name)
            // Room upgrades the file and checks every table against the current version before the first query returns.
            val database = AppDatabase.build(context, name, legacy = null).also { opened += it }
            val history = RoomHistoryStore(database)
            assertEquals(listOf("apple"), history.list("owner").map { it.spelling })
            assertTrue(database.sync().rows("owner").isEmpty())
            assertEquals(4, database.openHelper.readableDatabase.version)
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun oldPreferenceRecordsMoveIntoTablesOnceAndTheFilesGo() = runBlocking {
        val suffix = UUID.randomUUID().toString()
        val queries = "legacy-queries-$suffix"
        val outbox = "legacy-outbox-$suffix"
        context.getSharedPreferences(queries, Context.MODE_PRIVATE).edit().putString(
            "owner",
            JSONArray()
                .put(JSONObject().put("text", "apple").put("visitedAt", 2_000L))
                .put(JSONObject().put("text", "a").put("visitedAt", 1_500L))
                .put(JSONObject().put("text", "banana").put("visitedAt", 1_000L))
                .toString(),
        ).commit()
        context.getSharedPreferences(outbox, Context.MODE_PRIVATE).edit()
            .putString("outbox:owner", "[]")
            .commit()
        val database = memory(LegacyRecordImport(context, queries, outbox))
        val history = RoomHistoryStore(database)
        assertEquals(listOf("apple", "banana"), history.recentQueries("owner"))

        listOf(queries, outbox).forEach { name ->
            assertFalse("$name should be gone", File(context.dataDir, "shared_prefs/$name.xml").exists())
        }
    }

    @Test fun recentQueriesMergeTypingPausesAndStayPerOwner() = runBlocking {
        val history = RoomHistoryStore(memory())
        history.recordQuery("a", "Pho")
        history.recordQuery("a", "photo")
        history.recordQuery("a", "x")
        history.recordQuery("b", "other")
        assertEquals(listOf("photo"), history.recentQueries("a"))
        assertEquals(listOf("other"), history.recentQueries("b"))

        history.recordQuery("a", "zebra")
        history.recordQuery("a", "photo")
        assertEquals(listOf("photo", "zebra"), history.recentQueries("a"))

        repeat(60) { history.recordQuery("c", "word-$it-${"x".repeat(it % 3)}") }
        assertEquals(50, history.recentQueries("c").size)
        history.clear("a")
        assertTrue(history.recentQueries("a").isEmpty())
    }
}
