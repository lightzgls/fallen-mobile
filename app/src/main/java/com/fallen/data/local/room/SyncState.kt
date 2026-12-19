package com.fallen.data.local.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** One learner record as this device last exchanged it, or as it still has to send it. */
@Entity(tableName = "sync_rows", primaryKeys = ["ownerId", "collection", "itemKey"])
internal data class SyncedRow(
    val ownerId: String,
    val collection: String,
    val itemKey: String,
    /** Null once the record was removed. */
    val value: String?,
    /** Epoch milliseconds; 0 for a record from before this device joined the account. */
    val changedAt: Long,
    val pending: Boolean,
)

/** How far into the account's stored rows this device has read. */
@Entity(tableName = "sync_cursors")
internal data class SyncCursor(@PrimaryKey val ownerId: String, val position: Long, val joined: Boolean)

@Dao
internal interface SyncDao {
    @Query("SELECT * FROM sync_rows WHERE ownerId = :ownerId")
    suspend fun rows(ownerId: String): List<SyncedRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(rows: List<SyncedRow>)

    @Query("UPDATE sync_rows SET pending = 1 WHERE ownerId = :ownerId AND value IS NOT NULL")
    suspend fun sendAllAgain(ownerId: String)

    @Query("SELECT * FROM sync_cursors WHERE ownerId = :ownerId")
    suspend fun cursor(ownerId: String): SyncCursor?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(cursor: SyncCursor)

    @Query("DELETE FROM sync_rows WHERE ownerId = :ownerId")
    suspend fun clearRows(ownerId: String)

    @Query("DELETE FROM sync_cursors WHERE ownerId = :ownerId")
    suspend fun clearCursor(ownerId: String)
}
