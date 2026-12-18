package com.fallen.data.local.room

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.core.errors.LearningException
import com.fallen.data.game.SurvivalWrite
import com.fallen.data.game.SurvivalWriteJournal
import com.fallen.domain.model.PendingTopicStudyBatch
import com.fallen.domain.model.TopicStudyAttempt
import com.fallen.domain.model.TopicStudyOutcome
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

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
            // Room upgrades the file and checks every table against version 2 before the first query returns.
            val database = AppDatabase.build(context, name, legacy = null).also { opened += it }
            val history = RoomHistoryStore(database)
            assertEquals(listOf("apple"), history.list("owner").map { it.spelling })
            assertEquals(listOf("w1"), history.vocabularyLookupIds("owner"))
            assertTrue(RoomTopicStudyOutbox(database.topicStudyOutbox()).pending("owner").isEmpty())
            assertEquals(2, database.openHelper.readableDatabase.version)
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun oldPreferenceRecordsMoveIntoTablesOnceAndTheFilesGo() = runBlocking {
        val suffix = UUID.randomUUID().toString()
        val queries = "legacy-queries-$suffix"
        val outbox = "legacy-outbox-$suffix"
        val writes = "legacy-writes-$suffix"
        context.getSharedPreferences(queries, Context.MODE_PRIVATE).edit().putString(
            "owner",
            JSONArray()
                .put(JSONObject().put("text", "apple").put("visitedAt", 2_000L))
                .put(JSONObject().put("text", "a").put("visitedAt", 1_500L))
                .put(JSONObject().put("text", "banana").put("visitedAt", 1_000L))
                .toString(),
        ).commit()
        context.getSharedPreferences(outbox, Context.MODE_PRIVATE).edit()
            .putString(
                "outbox:owner",
                JSONArray().put(
                    JSONObject().put("commandId", "c1").put("releaseId", "r1").put("topicId", "food").put("createdAtMillis", 7L)
                        .put("attempts", JSONArray().put(JSONObject().put("meaningId", "m1").put("outcome", "LEARNED").put("occurredAtIso", "2026-12-01T00:00:00Z"))),
                ).toString(),
            )
            .putString("outbox:broken", "not json")
            .commit()
        context.getSharedPreferences(writes, Context.MODE_PRIVATE).edit().putString(
            "v4:owner",
            JSONObject().put("name", "answerSurvivalV4").put("id", "cmd-9").put("request", JSONObject().put("answer", "cat")).toString(),
        ).commit()

        val database = memory(LegacyRecordImport(context, queries, outbox, writes))
        val history = RoomHistoryStore(database)
        assertEquals(listOf("apple", "banana"), history.recentQueries("owner"))

        val batches = RoomTopicStudyOutbox(database.topicStudyOutbox()).pending("owner")
        assertEquals(listOf("c1"), batches.map(PendingTopicStudyBatch::commandId))
        assertEquals(TopicStudyOutcome.LEARNED, batches.single().attempts.single().outcome)

        val pending = SurvivalWriteJournal(database, "v4:owner").pending()
        assertEquals("cmd-9", pending?.id)
        assertEquals("cat", pending?.request?.get("answer"))

        listOf(queries, outbox, writes).forEach { name ->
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

    @Test fun outboxKeepsEachCommandOnceInOrder() = runBlocking {
        val outbox = RoomTopicStudyOutbox(memory().topicStudyOutbox())
        fun batch(id: String, at: Long) = PendingTopicStudyBatch(
            commandId = id, releaseId = "r", topicId = "t", createdAtMillis = at,
            attempts = listOf(TopicStudyAttempt("m-$id", TopicStudyOutcome.REMEMBERED, "2026-12-01T00:00:00Z")),
        )
        outbox.enqueue("u", batch("late", 20))
        outbox.enqueue("u", batch("early", 10))
        outbox.enqueue("u", batch("early", 30))
        outbox.enqueue("other", batch("x", 5))
        outbox.enqueue("u", batch("empty", 1).copy(attempts = emptyList()))
        assertEquals(listOf("early", "late"), outbox.pending("u").map(PendingTopicStudyBatch::commandId))
        assertEquals(10, outbox.pending("u").first().createdAtMillis)

        outbox.remove("u", "early")
        assertEquals(listOf("late"), outbox.pending("u").map(PendingTopicStudyBatch::commandId))
        outbox.clear("u")
        assertTrue(outbox.pending("u").isEmpty())
        assertEquals(listOf("x"), outbox.pending("other").map(PendingTopicStudyBatch::commandId))
    }

    @Test fun survivalJournalHoldsOneCommandAndClearsOnlyItsOwn() = runBlocking {
        val database = memory()
        val journal = SurvivalWriteJournal(database, "v4:me")
        journal.save(SurvivalWrite("startSurvivalV4", "one", mapOf("mode" to "ENDLESS", "words" to listOf("a", "b"))), requireEmpty = true)
        try {
            journal.save(SurvivalWrite("startSurvivalV4", "two", emptyMap()), requireEmpty = true)
            fail("A second command must wait for the first")
        } catch (expected: LearningException) {
            assertEquals("COMMAND_PENDING", expected.code)
        }
        assertEquals(listOf("a", "b"), journal.pending()?.request?.get("words"))

        journal.clear("someone-else")
        assertEquals("one", journal.pending()?.id)
        journal.clear("one")
        assertNull(journal.pending())
        assertNull(SurvivalWriteJournal(database, "v4:other").pending())
    }
}
