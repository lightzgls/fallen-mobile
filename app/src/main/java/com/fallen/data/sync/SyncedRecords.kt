package com.fallen.data.sync

internal data class RowKey(val collection: String, val key: String)

/** A record moving from [from], the value the sync read on this device, to [to]; null means there is no record. */
internal data class RowChange(val from: String?, val to: String?)

/** Learner records of one store on this device, as rows of JSON that the learner's devices share. */
internal interface SyncedRecords {
    suspend fun read(owner: String): Map<RowKey, String>

    /**
     * Applies the [changes] that belong to this store. Returns the keys it left alone because the
     * learner changed them after the sync read them.
     */
    suspend fun write(owner: String, changes: Map<RowKey, RowChange>): Set<RowKey>
}
