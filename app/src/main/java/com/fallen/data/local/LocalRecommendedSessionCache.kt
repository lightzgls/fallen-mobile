package com.fallen.data.local

import android.content.Context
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
        put("releaseId", session.releaseId)
        put("generatedAtMillis", session.generatedAtMillis)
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
                        },
                    )
                }
            },
        )
    }

    private fun decode(json: JSONObject): RecommendedSession {
        val levelCode = json.optString("level", CefrLevel.A1.code)
        val sessionLevel = CefrLevel.entries.firstOrNull { it.code == levelCode } ?: CefrLevel.A1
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
            )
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
        )
    }
}
