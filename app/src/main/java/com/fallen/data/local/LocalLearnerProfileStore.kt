package com.fallen.data.local

import android.content.Context
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementSkill
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.LearnerProfileStore
import org.json.JSONArray
import org.json.JSONObject

internal class LocalLearnerProfileStore(context: Context) : LearnerProfileStore {
    private val prefs = context.getSharedPreferences("learner_profiles", Context.MODE_PRIVATE)

    override fun read(owner: String): LearnerProfile {
        val raw = prefs.getString(key(owner), null) ?: return LearnerProfile()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(LearnerProfile())
    }

    override fun save(owner: String, profile: LearnerProfile) {
        prefs.edit().putString(key(owner), encode(profile).toString()).apply()
    }

    override fun clear(owner: String) {
        prefs.edit().remove(key(owner)).apply()
    }

    private fun key(owner: String) = "profile:$owner"

    private fun encode(profile: LearnerProfile): JSONObject = JSONObject().apply {
        put("usesCatalogTopicIds", true)
        put("selectedTopicIds", JSONArray(profile.selectedTopicIds))
        profile.level?.let { put("level", it.code) }
        profile.levelSource?.let { put("levelSource", it.name) }
        put("prioritySkills", JSONArray(profile.prioritySkills.map(PlacementSkill::code)))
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
        prioritySkills = json.optJSONArray("prioritySkills").toStringList().mapNotNull { code ->
            PlacementSkill.entries.firstOrNull { it.code == code }
        },
        placementVersion = json.optString("placementVersion").takeIf(String::isNotBlank),
        lastScorePercent = if (json.has("lastScorePercent")) json.optInt("lastScorePercent") else null,
        updatedAtMillis = json.optLong("updatedAtMillis", 0L),
    )

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }
}
