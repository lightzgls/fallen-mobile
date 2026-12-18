package com.fallen.data.local.room

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.core.content.edit
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Moves records that older versions kept as JSON in SharedPreferences into [AppDatabase], once.
 * Rows are inserted with IGNORE and each file is deleted only after its rows are committed, so an
 * interrupted import simply runs again on the next open.
 */
internal class LegacyRecordImport(
    private val context: Context,
    private val recentQueriesFile: String = RECENT_QUERIES,
    private val topicStudyOutboxFile: String = TOPIC_STUDY_OUTBOX,
    private val survivalWritesFile: String = SURVIVAL_WRITES,
) {
    fun run(db: SupportSQLiteDatabase) {
        importFile(db, recentQueriesFile) { key, value -> recentQueries(key, value) }
        importFile(db, topicStudyOutboxFile) { key, value -> topicStudyBatches(key, value) }
        importFile(db, survivalWritesFile) { key, value -> listOfNotNull(survivalWrite(key, value)) }
    }

    private fun importFile(
        db: SupportSQLiteDatabase,
        name: String,
        rows: (String, String) -> List<Pair<String, ContentValues>>,
    ) {
        if (!File(context.dataDir, "shared_prefs/$name.xml").exists()) return
        val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val values = preferences.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }
        db.beginTransaction()
        try {
            values.forEach { (key, value) ->
                runCatching { rows(key, value) }
                    .onFailure { Log.w(TAG, "Skipped an unreadable $name entry", it) }
                    .getOrDefault(emptyList())
                    .forEach { (table, row) -> db.insert(table, SQLiteDatabase.CONFLICT_IGNORE, row) }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        // Empty the copy this process holds in memory too, then remove the file.
        preferences.edit(commit = true) { clear() }
        context.deleteSharedPreferences(name)
    }

    private fun recentQueries(owner: String, json: String): List<Pair<String, ContentValues>> {
        val rows = JSONArray(json)
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            val text = row.optString("text")
            val visitedAt = row.optLong("visitedAt")
            if (visitedAt <= 0 || text.length !in 2..100) return@mapNotNull null
            "recent_queries" to ContentValues().apply {
                put("ownerId", owner)
                put("text", text)
                put("visitedAt", visitedAt)
            }
        }
    }

    private fun topicStudyBatches(key: String, json: String): List<Pair<String, ContentValues>> {
        val owner = key.removePrefix("outbox:").takeIf { key.startsWith("outbox:") && it.isNotBlank() } ?: return emptyList()
        val batches = JSONArray(json)
        return (0 until batches.length()).mapNotNull { index ->
            val batch = batches.optJSONObject(index) ?: return@mapNotNull null
            val commandId = batch.optString("commandId").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val topicId = batch.optString("topicId").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val releaseId = batch.optString("releaseId").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val attempts = batch.optJSONArray("attempts")?.takeIf { it.length() > 0 } ?: return@mapNotNull null
            "topic_study_outbox" to ContentValues().apply {
                put("ownerId", owner)
                put("commandId", commandId)
                put("topicId", topicId)
                put("releaseId", releaseId)
                put("createdAtMillis", batch.optLong("createdAtMillis", 0L))
                put("attemptsJson", attempts.toString())
            }
        }
    }

    private fun survivalWrite(owner: String, json: String): Pair<String, ContentValues>? {
        val write = JSONObject(json)
        val request = write.optJSONObject("request") ?: return null
        return "survival_writes" to ContentValues().apply {
            put("ownerId", owner)
            put("name", write.getString("name"))
            put("commandId", write.getString("id"))
            put("requestJson", request.toString())
        }
    }

    companion object {
        const val RECENT_QUERIES = "recent_dictionary_queries"
        const val TOPIC_STUDY_OUTBOX = "topic_study_outbox"
        const val SURVIVAL_WRITES = "survival_writes"
        private const val TAG = "LegacyRecordImport"
    }
}
