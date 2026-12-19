package com.fallen.data.preferences

import android.content.Context
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.AdaptiveSessionSourceType
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.SessionOutcomeRecord
import com.fallen.domain.port.AdaptiveFeedbackStore
import org.json.JSONArray
import org.json.JSONObject

internal class LocalAdaptiveFeedbackStore(context: Context) : AdaptiveFeedbackStore {
    private val prefs = PreferencesFile.get(context, FILE)

    override fun record(owner: String, outcome: SessionOutcomeRecord) {
        val updated = (history(owner) + outcome)
            .sortedBy(SessionOutcomeRecord::completedAtMillis)
            .takeLast(MAX_RECORDS)
        val array = JSONArray().apply { updated.forEach { put(encode(it)) } }
        prefs.edit { put(outcomesKey(owner), array.toString()) }
    }

    override fun history(owner: String): List<SessionOutcomeRecord> {
        val raw = prefs.string(outcomesKey(owner)) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let(::decode)
            }
        }.getOrDefault(emptyList())
    }

    override fun snapshot(owner: String): AdaptiveFeedbackSnapshot =
        buildAdaptiveFeedbackSnapshot(history(owner))

    override fun encountered(owner: String): Set<String> =
        prefs.stringSet(encounteredKey(owner))

    @Synchronized
    override fun recordEncountered(owner: String, meaningIds: List<String>) {
        val before = encountered(owner)
        val next = before + meaningIds
        if (next.size != before.size) prefs.edit { put(encounteredKey(owner), next) }
    }

    @Synchronized
    override fun clear(owner: String) {
        prefs.edit {
            remove(outcomesKey(owner))
            remove(encounteredKey(owner))
        }
    }

    /** Hands [from]'s finished sessions and seen words to [to]. */
    suspend fun move(from: String, to: String) {
        val outcomes = prefs.string(outcomesKey(from))
        val seen = encountered(from)
        if (outcomes == null && seen.isEmpty()) return
        prefs.commit {
            if (outcomes != null) {
                put(outcomesKey(to), prefs.string(outcomesKey(to))?.let { mergeOutcomes(it, outcomes, MAX_RECORDS) } ?: outcomes)
            }
            if (seen.isNotEmpty()) put(encounteredKey(to), encountered(to) + seen)
            remove(outcomesKey(from))
            remove(encounteredKey(from))
        }
    }

    private fun encode(record: SessionOutcomeRecord): JSONObject = JSONObject().apply {
        put("sessionId", record.sessionId)
        put("sourceType", record.sourceType.name)
        put("modelVersion", record.modelVersion)
        record.topicId?.let { put("topicId", it) }
        record.level?.let { put("level", it.code) }
        put("deliveredWordIds", JSONArray(record.deliveredWordIds))
        put("deliveredMeaningIds", JSONArray(record.deliveredMeaningIds))
        put("rememberedWordIds", JSONArray(record.rememberedWordIds))
        put("forgottenWordIds", JSONArray(record.forgottenWordIds))
        put("practiceMissedWordIds", JSONArray(record.practiceMissedWordIds))
        put("completedAtMillis", record.completedAtMillis)
    }

    private fun decode(json: JSONObject): SessionOutcomeRecord? {
        val sessionId = json.optString("sessionId").takeIf(String::isNotBlank) ?: return null
        val sourceName = json.optString("sourceType")
        val sourceType = AdaptiveSessionSourceType.entries.firstOrNull { it.name == sourceName }
            ?: AdaptiveSessionSourceType.RECOMMENDED
        val levelCode = json.optString("level")
        val level = CefrLevel.entries.firstOrNull { it.code == levelCode }
        return SessionOutcomeRecord(
            sessionId = sessionId,
            sourceType = sourceType,
            modelVersion = json.optString("modelVersion", "sample-v1"),
            topicId = json.optString("topicId").takeIf(String::isNotBlank),
            level = level,
            deliveredWordIds = json.optJSONArray("deliveredWordIds").toStringList(),
            deliveredMeaningIds = json.optJSONArray("deliveredMeaningIds").toStringList(),
            rememberedWordIds = json.optJSONArray("rememberedWordIds").toStringList(),
            forgottenWordIds = json.optJSONArray("forgottenWordIds").toStringList(),
            practiceMissedWordIds = json.optJSONArray("practiceMissedWordIds").toStringList(),
            completedAtMillis = json.optLong("completedAtMillis", 0L),
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }

    companion object {
        const val FILE = "adaptive_feedback"
        private const val MAX_RECORDS = 20
        fun outcomesKey(owner: String) = "outcomes:$owner"
        fun encounteredKey(owner: String) = "encountered:$owner"
    }
}

internal fun buildAdaptiveFeedbackSnapshot(
    outcomes: List<SessionOutcomeRecord>,
): AdaptiveFeedbackSnapshot {
    if (outcomes.isEmpty()) return AdaptiveFeedbackSnapshot()
    val ordered = outcomes.sortedBy(SessionOutcomeRecord::completedAtMillis)
    val needsReinforcement = linkedSetOf<String>()
    val mastered = linkedSetOf<String>()
    val learnedMeanings = linkedSetOf<String>()

    for (outcome in ordered) {
        val meaningByWordId = outcome.deliveredWordIds.zip(outcome.deliveredMeaningIds).toMap()
        val ratedIds = (outcome.rememberedWordIds + outcome.forgottenWordIds).toSet()
        for (wordId in ratedIds) {
            meaningByWordId[wordId]?.let { learnedMeanings += it }
        }
        val missed = (outcome.forgottenWordIds + outcome.practiceMissedWordIds).toSet()
        for (wordId in outcome.rememberedWordIds) {
            if (wordId !in missed) {
                needsReinforcement.remove(wordId)
                mastered += wordId
            }
        }
        for (wordId in missed) {
            mastered.remove(wordId)
            needsReinforcement.remove(wordId)
            needsReinforcement += wordId
        }
    }

    val recentWithRatings = ordered.filter { it.totalRated > 0 }.takeLast(3)
    val recentAccuracy = if (recentWithRatings.isEmpty()) {
        null
    } else {
        val rememberedSum = recentWithRatings.sumOf { it.rememberedWordIds.size }
        val ratedSum = recentWithRatings.sumOf { it.totalRated }
        if (ratedSum == 0) null else (rememberedSum * 100) / ratedSum
    }

    return AdaptiveFeedbackSnapshot(
        recentOutcomes = ordered,
        learnedMeaningIds = learnedMeanings.toSet(),
        forgottenWordIds = needsReinforcement.toList().reversed(),
        masteredWordIds = mastered.toSet(),
        recentAccuracyPercent = recentAccuracy,
        completedSessionCount = ordered.size,
    )
}

/** Finished sessions of both devices, oldest first, as many as a device keeps. */
internal fun mergeOutcomes(first: String, second: String, limit: Int = 20): String {
    val all = listOf(first, second).map(::JSONArray)
        .flatMap { rows -> (0 until rows.length()).map(rows::getJSONObject) }
        .distinctBy { it.getString("sessionId") }
        .sortedBy { it.optLong("completedAtMillis") }
    return JSONArray(all.takeLast(limit)).toString()
}
