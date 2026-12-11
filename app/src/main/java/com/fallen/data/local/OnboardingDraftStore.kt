package com.fallen.data.local

import android.content.Context
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.normalizeLegacyTopicIds
import org.json.JSONArray
import org.json.JSONObject

internal interface InterestDraftStore {
    fun read(owner: String): InterestDraft
    fun hasDraftOrDecision(owner: String): Boolean
    fun save(owner: String, draft: InterestDraft)
    fun clear(owner: String)
}

internal class OnboardingDraftStore(context: Context) : InterestDraftStore {
    private val prefs = context.getSharedPreferences("onboarding_drafts", Context.MODE_PRIVATE)

    override fun hasDraftOrDecision(owner: String): Boolean = prefs.contains(key(owner))

    override fun read(owner: String): InterestDraft {
        val raw = prefs.getString(key(owner), null) ?: return InterestDraft()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(InterestDraft())
    }

    override fun save(owner: String, draft: InterestDraft) {
        prefs.edit().putString(key(owner), encode(draft).toString()).apply()
    }

    override fun clear(owner: String) {
        prefs.edit().remove(key(owner)).apply()
    }

    private fun key(owner: String) = "draft:$owner"

    private fun encode(draft: InterestDraft): JSONObject = JSONObject()
        .put("usesCatalogTopicIds", true)
        .put("selectedTopicIds", JSONArray(draft.selectedTopicIds))
        .put("skipped", draft.skipped)
        .put("completed", draft.completed)

    private fun decode(json: JSONObject): InterestDraft = InterestDraft(
        selectedTopicIds = json.optJSONArray("selectedTopicIds").toStringList().let { ids ->
            if (json.optBoolean("usesCatalogTopicIds")) ids.distinct() else normalizeLegacyTopicIds(ids)
        },
        skipped = json.optBoolean("skipped", false),
        completed = json.optBoolean("completed", false),
    )

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }
}
