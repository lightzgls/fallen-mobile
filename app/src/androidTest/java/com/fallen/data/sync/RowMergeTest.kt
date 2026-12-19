package com.fallen.data.sync

import com.fallen.data.preferences.mergeOutcomes
import com.fallen.data.database.SyncedRow
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RowMergeTest {
    private fun merge(collection: String, mine: String?, theirs: String?, mineAt: Long = 2, theirsAt: Long = 1, key: String = "key") =
        mergeRows(SyncedRow("owner", collection, key, mine, mineAt, pending = true), RemoteRow(RowKey(collection, key), theirs, theirsAt))

    private fun saved(active: Boolean) = """{"active":$active}"""

    @Test fun theLaterChangeWins() {
        assertEquals("mine", merge(LearningRecords.ACCOUNT, "mine", "theirs"))
        assertEquals("theirs", merge(LearningRecords.ACCOUNT, "mine", "theirs", mineAt = 1, theirsAt = 2))
        assertNull(merge(LearningRecords.ACCOUNT, null, "theirs"))
        assertNull(merge(HistoryRecords.HISTORY, "mine", null, mineAt = 1, theirsAt = 2))
    }

    @Test fun aDeviceThatJoinsAddsItsRecordsButNotItsChoices() {
        assertEquals("theirs", merge(LearningRecords.ACCOUNT, "mine", "theirs", mineAt = 0))
        assertEquals("mine", merge(LearningRecords.ACCOUNT, "mine", null, mineAt = 0))
        assertEquals(saved(true), merge(LearningRecords.SAVED, saved(true), saved(false), mineAt = 0))
        assertEquals("""{"level":3}""", merge(LearningRecords.PLANS, """{"level":3}""", """{"level":1}""", mineAt = 0))
        assertEquals("""{"level":4}""", merge(LearningRecords.PLANS, """{"level":3}""", """{"level":4}""", mineAt = 0))
    }

    @Test fun bothDevicesKeepTheirPartOfTheTruth() {
        assertEquals("2026-12-01", merge(LearningRecords.REMEMBERED, "2026-12-05", "2026-12-01"))
        assertEquals("6", merge(LearningRecords.DAYS, "6", "5", mineAt = 1, theirsAt = 2))
        assertEquals("9", merge(PreferenceRecords.COLLECTION, "7", "9", key = PreferenceRecords.SURVIVAL_RECORD))
        assertEquals("20", merge(HistoryRecords.QUERIES, "10", "20"))
        assertEquals(
            """{"learned":true}""",
            merge(LearningRecords.TOPIC_WORDS, """{"learned":false}""", """{"learned":true}"""),
        )
        val memory = JSONObject(
            merge(
                LearningRecords.TOPIC_MEMORIES,
                """{"learnedAt":"2026-12-02T00:00:00Z","lastReviewDay":"2026-12-09"}""",
                """{"learnedAt":"2026-12-01T00:00:00Z"}""",
            )!!,
        )
        assertEquals("2026-12-01T00:00:00Z", memory.getString("learnedAt"))
        assertEquals("2026-12-09", memory.getString("lastReviewDay"))
    }

    @Test fun finishedSessionsOfBothDevicesStayInOrder() {
        fun sessions(vararg at: Int) = at.joinToString(",", "[", "]") { """{"sessionId":"s$it","completedAtMillis":$it}""" }
        val merged = JSONArray(mergeOutcomes(sessions(1, 4, 5), sessions(2, 4, 6), limit = 4))
        assertEquals(listOf("s2", "s4", "s5", "s6"), (0 until merged.length()).map { merged.getJSONObject(it).getString("sessionId") })
    }
}
