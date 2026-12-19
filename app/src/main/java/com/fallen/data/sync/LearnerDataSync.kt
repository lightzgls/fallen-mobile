package com.fallen.data.sync

import com.fallen.core.errors.LearningException
import com.fallen.data.local.room.SyncCursor
import com.fallen.data.local.room.SyncDao
import com.fallen.data.local.room.SyncedRow
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps an account's records the same on all its devices. Screens never wait for it: they read the
 * stores on the device, and this compares those with what was last exchanged, sends what changed
 * and merges what other devices sent. The backend only keeps the rows.
 */
internal class LearnerDataSync(
    private val callable: LearningCallable,
    private val dao: SyncDao,
    private val records: List<SyncedRecords>,
    private val signedIn: (String) -> Boolean,
    /** Creates the account's profile, which the backend wants before it keeps anything. */
    private val openAccount: suspend () -> Unit = {},
    /** Runs once the account's rows are here; true when it added records. */
    private val importOlderAccount: suspend (String) -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private val mutable = MutableStateFlow(0)

    /** Goes up when records from elsewhere were written to this device. */
    val revision: StateFlow<Int> = mutable.asStateFlow()

    /** Without [pull] this asks the backend only when there is something to send. */
    suspend fun sync(owner: String, pull: Boolean = true) = lock.withLock {
        if (!signedIn(owner)) return@withLock
        val waiting = stage(owner).values.any(SyncedRow::pending)
        if (!waiting && !pull && dao.cursor(owner)?.joined == true) return@withLock
        exchange(owner)
        if (importOlderAccount(owner)) {
            mutable.update { it + 1 }
            exchange(owner)
        }
    }

    suspend fun forget(owner: String) = lock.withLock {
        dao.clearRows(owner)
        dao.clearCursor(owner)
    }

    private suspend fun exchange(owner: String) {
        while (true) {
            val batch = nextBatch(stage(owner))
            val cursor = dao.cursor(owner) ?: SyncCursor(owner, 0, joined = false)
            val answer = call(owner, cursor.position, batch)
            if (answer.saved) {
                dao.put(batch.map { it.copy(pending = false) })
                dao.put(cursor.copy(position = answer.cursor, joined = true))
                if (batch.isEmpty()) return
            } else {
                // The account's rows were reset, for example with the emulator: this device still has them all.
                if (answer.cursor < cursor.position) dao.sendAllAgain(owner)
                catchUp(owner, answer)
            }
        }
    }

    /** Reads every missing row before merging any, so related records arrive together. */
    private suspend fun catchUp(owner: String, first: Answer) {
        val missing = linkedMapOf<RowKey, RemoteRow>()
        var page = first
        while (!page.saved) {
            page.rows.forEach { missing[it.key] = it }
            page = call(owner, page.cursor, emptyList())
        }
        merge(owner, missing)
        val joined = dao.cursor(owner)?.joined == true
        dao.put(SyncCursor(owner, page.cursor, joined))
    }

    private suspend fun merge(owner: String, missing: Map<RowKey, RemoteRow>) {
        if (missing.isEmpty()) return
        val known = stage(owner)
        val merged = missing.mapValues { (key, theirs) ->
            known[key]?.takeIf(SyncedRow::pending)?.let { mergeRows(it, theirs) } ?: theirs.value
        }
        val changes = merged.filter { (key, value) -> known[key]?.value != value }
            .mapValues { (key, value) -> RowChange(known[key]?.value, value) }
        val skipped = records.flatMap { it.write(owner, changes) }.toSet()
        val stored = read(owner)
        dao.put(
            (missing - skipped).map { (key, theirs) ->
                // What the store made of the value, so a difference in form does not count as a change.
                val agreed = merged[key] == theirs.value
                val changedAt = if (agreed) theirs.changedAt else maxOf(theirs.changedAt, known[key]?.changedAt ?: 0)
                SyncedRow(owner, key.collection, key.key, stored[key], changedAt, pending = !agreed)
            },
        )
        if (changes.isNotEmpty()) mutable.update { it + 1 }
    }

    /** Notes what changed on this device since the last look and returns every known row. */
    private suspend fun stage(owner: String): Map<RowKey, SyncedRow> {
        val known = dao.rows(owner).associateBy { RowKey(it.collection, it.itemKey) }
        val now = now()
        val joined = dao.cursor(owner)?.joined == true
        val current = read(owner)
        val changed = current.filter { (key, value) -> value.length <= MAX_VALUE && known[key]?.value != value }
            .map { (key, value) ->
                // A record already here when this device first looked has no date; changing it later gives it one.
                val changedAt = if (joined || key in known) now else 0
                SyncedRow(owner, key.collection, key.key, value, changedAt, pending = true)
            }
        val removed = known.filter { (key, row) -> row.value != null && key !in current }
            .map { (_, row) -> row.copy(value = null, changedAt = now, pending = true) }
        val changes = changed + removed
        if (changes.isNotEmpty()) dao.put(changes)
        return known + changes.associateBy { RowKey(it.collection, it.itemKey) }
    }

    private suspend fun read(owner: String): Map<RowKey, String> =
        records.fold(emptyMap()) { rows, store -> rows + store.read(owner) }

    private fun nextBatch(rows: Map<RowKey, SyncedRow>): List<SyncedRow> {
        var size = 0
        return rows.values.filter(SyncedRow::pending).take(MAX_ROWS).takeWhile { row ->
            size += row.value?.length ?: 0
            size <= MAX_BATCH
        }
    }

    private data class Answer(val saved: Boolean, val cursor: Long, val rows: List<RemoteRow>)

    private suspend fun call(owner: String, cursor: Long, batch: List<SyncedRow>): Answer {
        if (!signedIn(owner)) throw LearningException("UNAUTHENTICATED")
        val request = mapOf(
            "owner" to owner,
            "cursor" to cursor,
            "changes" to batch.map {
                mapOf(
                    "collection" to it.collection,
                    "key" to it.itemKey,
                    "value" to (it.value ?: REMOVED),
                    "changedAt" to it.changedAt,
                )
            },
        )
        val response = try {
            callable.call(CALLABLE, request)
        } catch (error: LearningException) {
            if (error.code != "PROFILE_PENDING") throw error
            openAccount()
            callable.call(CALLABLE, request)
        }
        return try {
            Answer(
                saved = response["saved"] as Boolean,
                cursor = (response["cursor"] as Number).toLong(),
                rows = (response["items"] as List<*>).map { item ->
                    val row = item.asMap()
                    RemoteRow(
                        RowKey(row["collection"] as String, row["key"] as String),
                        (row["value"] as String).takeIf { it != REMOVED },
                        (row["changedAt"] as Number).toLong(),
                    )
                },
            )
        } catch (_: ClassCastException) {
            throw LearningException("INVALID_RESPONSE")
        } catch (_: NullPointerException) {
            throw LearningException("INVALID_RESPONSE")
        }
    }

    private companion object {
        const val CALLABLE = "syncLearnerData"
        const val REMOVED = "null"
        const val MAX_ROWS = 100
        const val MAX_VALUE = 100_000
        const val MAX_BATCH = 400_000
    }
}
