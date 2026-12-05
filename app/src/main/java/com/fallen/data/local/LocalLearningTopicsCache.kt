package com.fallen.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class CachedBackendTopic(
    val id: String,
    val title: String,
    val description: String? = null,
    val image: String? = null,
)

internal class LocalLearningTopicsCache(context: Context) {
    private val prefs = context.getSharedPreferences("learning_topics_cache", Context.MODE_PRIVATE)

    fun read(): List<CachedBackendTopic>? {
        val raw = prefs.getString(KEY_TOPICS, null) ?: return null
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf(String::isNotBlank) ?: return@mapNotNull null
                val title = obj.optString("title").takeIf(String::isNotBlank) ?: id
                CachedBackendTopic(id = id, title = title,
                    description = obj.optString("description").takeIf(String::isNotBlank),
                    image = obj.optString("image").takeIf(String::isNotBlank))
            }
        }.getOrNull()
    }

    fun save(topics: List<CachedBackendTopic>) {
        val array = JSONArray().apply {
            topics.forEach { topic ->
                put(
                    JSONObject().apply {
                        put("id", topic.id)
                        put("title", topic.title)
                        topic.description?.let { put("description", it) }
                        topic.image?.let { put("image", it) }
                    },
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
