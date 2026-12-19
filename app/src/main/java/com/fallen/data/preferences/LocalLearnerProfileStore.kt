package com.fallen.data.preferences

import android.content.Context
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.LearnerProfileStore
import org.json.JSONArray
import org.json.JSONObject

internal class LocalLearnerProfileStore(context: Context) : LearnerProfileStore {
    private val prefs = PreferencesFile.get(context, FILE)

    override fun read(owner: String): LearnerProfile {
        val raw = prefs.string(key(owner)) ?: return LearnerProfile()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(LearnerProfile())
    }

    override fun save(owner: String, profile: LearnerProfile) {
        prefs.edit { put(key(owner), encode(profile).toString()) }
    }

    override fun clear(owner: String) {
        prefs.edit { remove(key(owner)) }
    }

    private fun encode(profile: LearnerProfile): JSONObject = JSONObject().apply {
        put("usesCatalogTopicIds", true)
        put("selectedTopicIds", JSONArray(profile.selectedTopicIds))
        profile.level?.let { put("level", it.code) }
        profile.levelSource?.let { put("levelSource", it.name) }
        profile.placementVersion?.let { put("placementVersion", it) }
        profile.lastScorePercent?.let { put("lastScorePercent", it) }
        put("updatedAtMillis", profile.updatedAtMillis)
    }

    private fun decode(json: JSONObject): LearnerProfile = LearnerProfile(
        selectedTopicIds = json.optJSONArray("selectedTopicIds").toStringList().let { ids ->
            if (json.optBoolean("usesCatalogTopicIds")) ids.distinct() else normalizeLegacyTopicIds(ids)
        },
        level = json.optString("level").takeIf(String::isNotBlank)?.let { code ->
            CefrLevel.entries.firstOrNull { it.code == code }
        },
        levelSource = json.optString("levelSource").takeIf(String::isNotBlank)?.let { name ->
            LevelSource.entries.firstOrNull { it.name == name }
        },
        placementVersion = json.optString("placementVersion").takeIf(String::isNotBlank),
        lastScorePercent = if (json.has("lastScorePercent")) json.optInt("lastScorePercent") else null,
        updatedAtMillis = json.optLong("updatedAtMillis", 0L),
    )

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }

    companion object {
        const val FILE = "learner_profiles"
        fun key(owner: String) = "profile:$owner"
    }
}
