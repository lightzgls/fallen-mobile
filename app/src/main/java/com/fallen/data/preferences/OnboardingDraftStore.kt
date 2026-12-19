package com.fallen.data.preferences

import android.content.Context
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.InterestDraftStore
import org.json.JSONArray
import org.json.JSONObject

internal class OnboardingDraftStore(context: Context) : InterestDraftStore {
    private val prefs = PreferencesFile.get(context, FILE)

    override fun hasDraftOrDecision(owner: String): Boolean = prefs.contains(key(owner))

    override fun read(owner: String): InterestDraft {
        val raw = prefs.string(key(owner)) ?: return InterestDraft()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(InterestDraft())
    }

    override fun save(owner: String, draft: InterestDraft) {
        prefs.edit { put(key(owner), encode(draft).toString()) }
    }

    override fun clear(owner: String) {
        prefs.edit { remove(key(owner)) }
    }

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

    companion object {
        const val FILE = "onboarding_drafts"
        fun key(owner: String) = "draft:$owner"
    }
}
