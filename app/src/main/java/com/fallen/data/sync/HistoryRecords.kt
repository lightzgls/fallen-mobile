package com.fallen.data.sync

import com.fallen.data.local.room.HistoryEntry
import com.fallen.data.local.room.RecentQuery
import com.fallen.data.local.room.RoomHistoryStore
import org.json.JSONObject

/** Words opened and searches typed. */
internal class HistoryRecords(private val history: RoomHistoryStore) : SyncedRecords {
    override suspend fun read(owner: String): Map<RowKey, String> = buildMap {
        history.entries(owner).forEach { put(RowKey(HISTORY, it.canonicalWordId), row(it)) }
        history.queries(owner).forEach { put(RowKey(QUERIES, it.text), it.visitedAt.toString()) }
    }

    override suspend fun write(owner: String, changes: Map<RowKey, RowChange>): Set<RowKey> {
        val own = changes.filterKeys { it.collection == HISTORY || it.collection == QUERIES }
        if (own.isEmpty()) return emptySet()
        return history.replace(owner) { known, searched ->
            val words = known.associateBy { it.canonicalWordId }
            val searches = searched.associateBy { it.text }
            val skipped = own.filter { (key, change) ->
                change.from != if (key.collection == HISTORY) words[key.key]?.let(::row) else searches[key.key]?.visitedAt?.toString()
            }.keys
            for ((key, change) in own - skipped) {
                val value = change.to
                if (key.collection == HISTORY) {
                    this.entries[key.key] = value?.let(::JSONObject)?.let {
                        HistoryEntry(owner, key.key, it.getJSONObject("word").toString(), it.getLong("at"))
                    }
                } else {
                    this.queries[key.key] = value?.let { RecentQuery(owner, key.key, it.toLong()) }
                }
            }
            skipped
        }
    }

    private fun row(entry: HistoryEntry) =
        """{"at":${entry.recordedAt},"word":${entry.wordJson}}"""

    companion object {
        const val HISTORY = "history"
        const val QUERIES = "queries"
    }
}
