package com.fallen.presentation.features.games

import android.content.Context
import com.fallen.core.errors.LearningException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

internal data class SurvivalWrite(val name: String, val id: String, val request: Map<String, Any?>)

internal class SurvivalWriteJournal(context: Context, private val owner: String) {
    private val preferences = context.getSharedPreferences("survival_writes", Context.MODE_PRIVATE)

    suspend fun pending(): SurvivalWrite? = withContext(Dispatchers.IO) {
        val value = preferences.getString(owner, null) ?: return@withContext null
        try {
            val json = JSONObject(value)
            SurvivalWrite(json.getString("name"), json.getString("id"), json.getJSONObject("request").request())
        } catch (_: JSONException) {
            preferences.edit().remove(owner).apply()
            null
        }
    }

    suspend fun save(write: SurvivalWrite) = withContext(Dispatchers.IO) {
        val value = JSONObject().put("name", write.name).put("id", write.id).put("request", JSONObject(write.request))
        if (!preferences.edit().putString(owner, value.toString()).commit()) throw LearningException("LOCAL_WRITE_FAILED")
    }

    suspend fun clear(id: String): Unit = withContext(Dispatchers.IO) {
        synchronized(preferences) {
            val value = preferences.getString(owner, null) ?: return@synchronized
            if (JSONObject(value).optString("id") == id) preferences.edit().remove(owner).commit()
        }
    }

    private fun JSONObject.request(): Map<String, Any?> = keys().asSequence().associateWith { key ->
        when (val value = get(key)) {
            is JSONObject -> value.request()
            JSONObject.NULL -> null
            else -> value
        }
    }
}
