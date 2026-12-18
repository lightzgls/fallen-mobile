package com.fallen.data.store

import com.fallen.domain.model.GUEST_OWNER
import android.content.Context
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Local ownership transfer is atomic; its account import is durably queued before guest data is cleared. */
internal class GuestProgressTransfer(
    context: Context,
    private val guest: SQLiteLocalLearningStore,
    private val account: (String) -> SQLiteLocalLearningStore,
    callable: LearningCallable,
    private val guestOwner: String = GUEST_OWNER,
    preferenceName: String = "guest_transfers",
) {
    private val prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val receipts = CommandReceipts(callable)

    suspend fun adopt(uid: String) = mutex.withLock {
        val snapshot = guest.guestProgress()
        if (snapshot.getJSONArray("remembered").length() > 0 || snapshot.getJSONArray("positions").length() > 0) {
            val remembered = snapshot.getJSONArray("remembered")
            val positions = snapshot.getJSONArray("positions")
            val batches = maxOf((remembered.length() + 99) / 100, (positions.length() + 19) / 20)
            val editor = prefs.edit()
            repeat(batches) { batch ->
                val id = UUID.randomUUID().toString()
                val payload = JSONObject().put("commandId", id)
                    .put("remembered", JSONArray().apply { for (index in batch * 100 until minOf(remembered.length(), (batch + 1) * 100)) put(remembered.get(index)) })
                    .put("positions", JSONArray().apply { for (index in batch * 20 until minOf(positions.length(), (batch + 1) * 20)) put(positions.get(index)) })
                editor.putString("$uid:$id", payload.toString())
            }
            check(editor.commit())
        }
        account(uid).adoptGuestVocabularyFrom(guestOwner)
    }

    suspend fun flush(uid: String): Boolean = mutex.withLock {
        var changed = false
        for ((key, value) in prefs.all.filterKeys { it.startsWith("$uid:") }) {
            val payload = JSONObject(value as String).toValues()
            val id = payload.getValue("commandId") as String
            receipts.submit("importGuestProgress", id, payload - "commandId", "commandId")
            check(prefs.edit().remove(key).commit())
            changed = true
        }
        changed
    }

    private fun JSONObject.toValues(): Map<String, Any?> = keys().asSequence().associateWith { key -> value(get(key)) }
    private fun value(item: Any?): Any? = when (item) {
        JSONObject.NULL -> null
        is JSONObject -> item.toValues()
        is JSONArray -> (0 until item.length()).map { value(item.get(it)) }
        else -> item
    }
}
