package com.fallen.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class CachedBackendTopic(
    val id: String,
    val title: String,
)

internal class LocalLearningTopicsCache(context: Context) {
    private val prefs = context.getSharedPreferences("learning_topics_cache", Context.MODE_PRIVATE)

    fun read(): List<CachedBackendTopic> {
        val raw = prefs.getString(KEY_TOPICS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf(String::isNotBlank) ?: return@mapNotNull null
                val title = obj.optString("title").takeIf(String::isNotBlank) ?: id
                CachedBackendTopic(id = id, title = title)
            }
        }.getOrDefault(emptyList())
    }

    fun save(topics: List<CachedBackendTopic>) {
        val array = JSONArray().apply {
            topics.forEach { topic ->
                put(
                    JSONObject()
                        .put("id", topic.id)
                        .put("title", topic.title),
                )
            }
        }
        prefs.edit().putString(KEY_TOPICS, array.toString()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_TOPICS).apply()
    }

    private companion object {
        const val KEY_TOPICS = "catalog:topics"
    }
}
