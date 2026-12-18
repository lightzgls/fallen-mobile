package com.fallen.data.game

import android.content.Context
import androidx.room.withTransaction
import com.fallen.data.local.room.AppDatabase
import com.fallen.data.local.room.SurvivalWriteRow
import com.fallen.core.errors.LearningException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class SurvivalWrite(val name: String, val id: String, val request: Map<String, Any?>)

/** The Survival command [owner] sent last and has not seen acknowledged, kept so it can be replayed after a restart. */
internal class SurvivalWriteJournal(private val database: AppDatabase, private val owner: String) {
    constructor(context: Context, owner: String) : this(AppDatabase.get(context), owner)

    private val dao get() = database.survivalWrites()

    suspend fun pending(): SurvivalWrite? {
        val row = dao.pending(owner) ?: return null
        return try {
            SurvivalWrite(row.name, row.commandId, JSONObject(row.requestJson).request())
        } catch (_: JSONException) {
            dao.clear(owner)
            null
        }
    }

    suspend fun save(write: SurvivalWrite, requireEmpty: Boolean = false) {
        val row = SurvivalWriteRow(owner, write.name, write.id, JSONObject(write.request).toString())
        database.withTransaction {
            if (requireEmpty && dao.pending(owner) != null) throw LearningException("COMMAND_PENDING")
            dao.save(row)
        }
    }

    suspend fun clear(id: String) = dao.clear(owner, id)

    private fun JSONObject.request(): Map<String, Any?> = keys().asSequence().associateWith { unwrap(get(it)) }

    private fun unwrap(value: Any?): Any? = when (value) {
        is JSONObject -> value.request()
        is JSONArray -> List(value.length()) { unwrap(value.get(it)) }
        JSONObject.NULL -> null
        else -> value
    }
}
