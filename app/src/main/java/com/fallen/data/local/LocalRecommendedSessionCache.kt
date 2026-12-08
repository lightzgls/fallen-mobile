package com.fallen.data.local

import android.content.Context
import com.fallen.domain.model.AdaptationSummary
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.port.RecommendedSessionCache
import org.json.JSONArray
import org.json.JSONObject

internal class LocalRecommendedSessionCache(context: Context) : RecommendedSessionCache {
    private val prefs = context.getSharedPreferences("recommended_sessions", Context.MODE_PRIVATE)

    override fun read(owner: String): RecommendedSession? {
        val raw = prefs.getString(key(owner), null) ?: return null
        return runCatching { decode(JSONObject(raw)) }.getOrNull()
    }

    override fun save(owner: String, session: RecommendedSession) {
        prefs.edit().putString(key(owner), encode(session).toString()).apply()
    }

    override fun clear(owner: String) {
        prefs.edit().remove(key(owner)).apply()
    }

    private fun key(owner: String) = "session:$owner"

    private fun encode(session: RecommendedSession): JSONObject = JSONObject().apply {
        put("id", session.id)
        put("title", session.title)
        put("topicId", session.topicId)
        put("topicLabel", session.topicLabel)
        put("level", session.level.code)
        put("effectiveLevel", session.effectiveLevel.code)
        put("releaseId", session.releaseId)
        put("generatedAtMillis", session.generatedAtMillis)
        session.adaptationSummary?.let { summary ->
            put(
                "adaptationSummary",
                JSONObject().apply {
                    put("reasonLabel", summary.reasonLabel)
                    put("reinforcedWordIds", JSONArray(summary.reinforcedWordIds))
                    put("challengeWordIds", JSONArray(summary.challengeWordIds))
                    put("effectiveLevel", summary.effectiveLevel.code)
                    put("levelAdjusted", summary.levelAdjusted)
                },
            )
        }
        put(
            "items",
            JSONArray().apply {
                session.items.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("wordId", item.wordId)
                            put("wordVersion", item.wordVersion)
                            put("releaseId", item.releaseId)
                            put("spelling", item.spelling)
                            put("phonetic", item.phonetic)
                            put("meaningId", item.meaningId)
                            put("partOfSpeech", item.partOfSpeech)
                            put("meaningText", item.meaningText)
                            put("example", item.example)
                            put("translation", item.translation)
                            item.image?.let { put("image", it) }
                            put("level", item.level.code)
                            put("isChallenge", item.isChallenge)
                            item.topicId?.let { put("topicId", it) }
                        },
                    )
                }
            },
        )
    }

    private fun decode(json: JSONObject): RecommendedSession {
        val levelCode = json.optString("level", CefrLevel.A1.code)
        val sessionLevel = CefrLevel.entries.firstOrNull { it.code == levelCode } ?: CefrLevel.A1
        val effectiveCode = json.optString("effectiveLevel", sessionLevel.code)
        val effectiveLevel = CefrLevel.entries.firstOrNull { it.code == effectiveCode } ?: sessionLevel
        val array = json.optJSONArray("items") ?: JSONArray()
        val items = (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val itemLevelCode = obj.optString("level", sessionLevel.code)
            val itemLevel = CefrLevel.entries.firstOrNull { it.code == itemLevelCode } ?: sessionLevel
            RecommendedWordItem(
                wordId = obj.getString("wordId"),
                wordVersion = obj.optInt("wordVersion", 1),
                releaseId = obj.optString("releaseId"),
                spelling = obj.getString("spelling"),
                phonetic = obj.optString("phonetic"),
                meaningId = obj.getString("meaningId"),
                partOfSpeech = obj.optString("partOfSpeech"),
                meaningText = obj.getString("meaningText"),
                example = obj.optString("example"),
                translation = obj.optString("translation"),
                image = obj.optString("image").takeIf(String::isNotBlank),
                level = itemLevel,
                isChallenge = obj.optBoolean("isChallenge", false),
                topicId = obj.optString("topicId").takeIf(String::isNotBlank),
            )
        }
        val summary = json.optJSONObject("adaptationSummary")?.let { obj ->
            val summaryLevel = CefrLevel.entries.firstOrNull {
                it.code == obj.optString("effectiveLevel", effectiveLevel.code)
            } ?: effectiveLevel
            AdaptationSummary(
                reasonLabel = obj.optString("reasonLabel"),
                reinforcedWordIds = obj.optJSONArray("reinforcedWordIds").toStringList(),
                challengeWordIds = obj.optJSONArray("challengeWordIds").toStringList(),
                effectiveLevel = summaryLevel,
                levelAdjusted = obj.optBoolean("levelAdjusted", false),
            ).takeIf { it.reasonLabel.isNotBlank() }
        }
        return RecommendedSession(
            id = json.getString("id"),
            title = json.getString("title"),
            topicId = json.optString("topicId"),
            topicLabel = json.optString("topicLabel"),
            level = sessionLevel,
            releaseId = json.optString("releaseId"),
            items = items,
            generatedAtMillis = json.optLong("generatedAtMillis", 0L),
            effectiveLevel = effectiveLevel,
            adaptationSummary = summary,
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }
}
