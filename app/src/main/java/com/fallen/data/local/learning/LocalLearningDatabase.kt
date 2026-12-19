package com.fallen.data.local.learning

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.fallen.data.local.LearnerDataChanges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Owner-scoped records; touched entities and command receipts commit together. */
internal class LocalLearningDatabase(context: Context) {
    private val helper = Helper(context.applicationContext)

    suspend fun removeOwner(owner: String) {
        inTransaction { db -> db.delete("learning_item", "owner = ?", arrayOf(owner)) }
    }

    suspend fun <T> read(owner: String, vararg collections: String, action: (LocalLearningState) -> T): T =
        inTransaction { db -> action(LocalLearningCodec.decode(assemble(db.records(owner, *collections)))) }

    suspend fun <T> readItem(owner: String, key: String, vararg collections: String, action: (LocalLearningState) -> T): T =
        inTransaction { db ->
            action(LocalLearningCodec.decode(assemble(db.records(owner, *collections, key = key))))
        }

    suspend fun isEmpty(owner: String, vararg collections: String): Boolean = inTransaction { db ->
        db.rawQuery(
            "SELECT 1 FROM learning_item WHERE owner = ? AND collection IN (${collections.joinToString { "?" }}) LIMIT 1",
            arrayOf(owner, *collections),
        ).use { !it.moveToFirst() }
    }

    suspend fun contains(owner: String, collection: String, key: String): Boolean = inTransaction { db ->
        db.rawQuery(
            "SELECT 1 FROM learning_item WHERE owner = ? AND collection = ? AND item_key = ?",
            arrayOf(owner, collection, key),
        ).use { it.moveToFirst() }
    }

    /** Adds to counters without reading the rest of the owner's records. */
    suspend fun increment(owner: String, amount: Int, vararg counters: Pair<String, String>) = inTransaction { db ->
        for ((collection, key) in counters) {
            val stored = db.records(owner, collection, key = key).values.firstOrNull()
            val value = stored?.let { JSONObject(it).getInt("value") } ?: 0
            db.put(owner, collection to key, JSONObject().put("value", value + amount).toString())
        }
    }

    suspend fun <T> transaction(
        owner: String,
        persist: Boolean = true,
        action: (LocalLearningState) -> T,
    ): T = inTransaction { db ->
        val before = db.records(owner)
        val state = LocalLearningCodec.decode(assemble(before))
        val result = action(state)
        if (persist) db.persist(owner, before, state)
        result
    }

    suspend fun transfer(from: String, to: String, action: (LocalLearningState, LocalLearningState) -> Unit) = inTransaction { db ->
        require(from != to)
        val sourceRecords = db.records(from)
        val targetRecords = db.records(to)
        val source = LocalLearningCodec.decode(assemble(sourceRecords))
        val target = LocalLearningCodec.decode(assemble(targetRecords))
        action(source, target)
        db.persist(from, sourceRecords, source)
        db.persist(to, targetRecords, target)
    }

    private suspend fun <T> inTransaction(action: (SQLiteDatabase) -> T): T = withContext(Dispatchers.IO) {
        synchronized(gate) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                val result = action(db)
                db.setTransactionSuccessful()
                result
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun SQLiteDatabase.records(owner: String, vararg collections: String, key: String? = null): Map<Pair<String, String>, String> = buildMap {
        val filter = if (collections.isEmpty()) "" else " AND collection IN (${collections.joinToString { "?" }})"
        val keyFilter = if (key == null) "" else " AND item_key = ?"
        val arguments = arrayOf(owner, *collections) + listOfNotNull(key)
        rawQuery("SELECT collection, item_key, item_json FROM learning_item WHERE owner = ?$filter$keyFilter", arguments).use { cursor ->
            while (cursor.moveToNext()) put(cursor.getString(0) to cursor.getString(1), cursor.getString(2))
        }
    }

    private fun SQLiteDatabase.persist(owner: String, before: Map<Pair<String, String>, String>, state: LocalLearningState) {
        val after = flatten(LocalLearningCodec.encode(state))
        before.keys.filterNot(after::containsKey).forEach { (collection, key) ->
            delete("learning_item", "owner = ? AND collection = ? AND item_key = ?", arrayOf(owner, collection, key))
            LearnerDataChanges.mark()
        }
        after.forEach { (address, json) ->
            if (before[address] != json) put(owner, address, json)
        }
    }

    private fun SQLiteDatabase.put(owner: String, address: Pair<String, String>, json: String) {
        replaceOrThrow("learning_item", null, ContentValues().apply {
            put("owner", owner)
            put("collection", address.first)
            put("item_key", address.second)
            put("item_json", json)
        })
        LearnerDataChanges.mark()
    }

    private fun assemble(items: Map<Pair<String, String>, String>): String {
        val root = JSONObject()
        items.forEach { (address, json) ->
            if (address.first == "meta") {
                root.put(address.second, JSONObject(json).get("value"))
            } else if (address.first != "sessionItems") {
                val collection = root.optJSONObject(address.first) ?: JSONObject().also {
                    root.put(address.first, it)
                }
                collection.put(address.second, JSONObject(json).get("value"))
            }
        }
        val sessions = root.optJSONObject("sessions")
        if (sessions != null) {
            val grouped = items.filterKeys { it.first == "sessionItems" }.entries.groupBy { row ->
                row.key.second.substringBeforeLast(':')
            }
            sessions.keys().forEach { sessionId ->
                val rows = grouped[sessionId].orEmpty()
                val session = sessions.optJSONObject(sessionId) ?: return@forEach
                val ordered = rows.sortedBy { it.key.second.substringAfterLast(':').toInt() }
                session.put("items", JSONArray().apply {
                    ordered.forEach { row ->
                        put(JSONObject(row.value).getJSONObject("value"))
                    }
                })
            }
        }
        return root.toString()
    }

    private fun flatten(json: String): Map<Pair<String, String>, String> {
        val root = JSONObject(json)
        val result = linkedMapOf<Pair<String, String>, String>()
        root.keys().forEach { collectionName ->
            if (collectionName in META) {
                result["meta" to collectionName] = JSONObject().put("value", root.get(collectionName)).toString()
            } else {
                val collection = root.getJSONObject(collectionName)
                collection.keys().forEach { key ->
                    val value = collection.get(key)
                    if (collectionName == "sessions") {
                        val session = value as JSONObject
                        val sessionItems = session.getJSONArray("items")
                        for (index in 0 until sessionItems.length()) {
                            val item = sessionItems.getJSONObject(index)
                            result["sessionItems" to "$key:$index"] = JSONObject().put("value", item).toString()
                        }
                        session.remove("items")
                    }
                    result[collectionName to key] = JSONObject().put("value", value).toString()
                }
            }
        }
        return result
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "fallen-local-learning.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE learning_item (" +
                    "owner TEXT NOT NULL, collection TEXT NOT NULL, " +
                    "item_key TEXT NOT NULL, item_json TEXT NOT NULL, " +
                    "PRIMARY KEY (owner, collection, item_key))",
            )
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            error("Unexpected local learning schema upgrade: $oldVersion -> $newVersion")
        }

        override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion != 2 || newVersion != 1) {
                super.onDowngrade(db, oldVersion, newVersion)
                return
            }
            // Version 2 added a derived lookup table. All learning records remain in learning_item.
            db.execSQL("DROP TABLE IF EXISTS learning_meaning_ref")
        }
    }

    private companion object {
        val gate = Any()
        /** Single values of a learner rather than collections. */
        val META = setOf("serial", "lastStudyTopicId", "deviceId", "accountImported")
    }
}
