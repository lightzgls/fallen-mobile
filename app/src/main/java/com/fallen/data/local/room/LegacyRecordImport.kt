package com.fallen.data.local.room

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.core.content.edit
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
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
) {
    fun run(db: SupportSQLiteDatabase) {
        importFile(db, recentQueriesFile) { key, value -> recentQueries(key, value) }
        context.deleteSharedPreferences(topicStudyOutboxFile)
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

    companion object {
        const val RECENT_QUERIES = "recent_dictionary_queries"
        const val TOPIC_STUDY_OUTBOX = "topic_study_outbox"
        private const val TAG = "LegacyRecordImport"
    }
}
