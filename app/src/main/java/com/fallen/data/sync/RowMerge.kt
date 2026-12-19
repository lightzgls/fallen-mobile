package com.fallen.data.sync

import com.fallen.data.local.room.SyncedRow
import org.json.JSONArray
import org.json.JSONObject

/** A row as the backend keeps it. */
internal data class RemoteRow(val key: RowKey, val value: String?, val changedAt: Long)

/**
 * What both devices keep of a record that changed on each. The later change wins, except where
 * both hold part of the truth. A record from before this device joined the account gives way.
 */
internal fun mergeRows(mine: SyncedRow, theirs: RemoteRow): String? {
    val a = mine.value
    val b = theirs.value
    val latest = if (mine.changedAt > theirs.changedAt) a else b
    if (a == null || b == null) return if (mine.changedAt == 0L) a ?: b else latest
    val joining = mine.changedAt == 0L
    return when (theirs.key.collection) {
        LearningRecords.REMEMBERED -> minOf(a, b)
        // One device's count of a day only grows.
        LearningRecords.DAYS, LearningRecords.DAY_KINDS -> maxOf(a.toInt(), b.toInt()).toString()
        LearningRecords.TOPIC_MEMORIES -> {
            val (first, second) = JSONObject(a) to JSONObject(b)
            JSONObject(b)
                .put("learnedAt", minOf(first.getString("learnedAt"), second.getString("learnedAt")))
                .put("lastReviewDay", listOf(first, second).map { it.optString("lastReviewDay") }.max().ifEmpty { null })
                .toString()
        }
        LearningRecords.TOPIC_WORDS ->
            if (JSONObject(a).getBoolean("learned")) a else b
        LearningRecords.SAVED ->
            if (joining && JSONObject(a).getBoolean("active")) a else latest
        LearningRecords.PLANS ->
            if (joining && JSONObject(a).getInt("level") > JSONObject(b).getInt("level")) a else latest
        HistoryRecords.HISTORY -> if (JSONObject(a).getLong("at") > JSONObject(b).getLong("at")) a else b
        HistoryRecords.QUERIES -> maxOf(a.toLong(), b.toLong()).toString()
        PreferenceRecords.COLLECTION -> when (theirs.key.key) {
            PreferenceRecords.SURVIVAL_RECORD -> maxOf(a.toInt(), b.toInt()).toString()
            PreferenceRecords.OUTCOMES -> mergeOutcomes(a, b)
            else -> latest
        }
        else -> latest
    }
}

/** Finished sessions of both devices, oldest first, as many as a device keeps. */
internal fun mergeOutcomes(first: String, second: String, limit: Int = 20): String {
    val all = listOf(first, second).map(::JSONArray)
        .flatMap { rows -> (0 until rows.length()).map(rows::getJSONObject) }
        .distinctBy { it.getString("sessionId") }
        .sortedBy { it.optLong("completedAtMillis") }
    return JSONArray(all.takeLast(limit)).toString()
}
