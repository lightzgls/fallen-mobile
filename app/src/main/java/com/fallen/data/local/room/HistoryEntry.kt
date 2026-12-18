package com.fallen.data.local.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Entity(
    tableName = "history_entries",
    primaryKeys = ["ownerId", "canonicalWordId"],
    indices = [Index(value = ["ownerId", "recordedAt"])],
)
internal data class HistoryEntry(
    val ownerId: String,
    val canonicalWordId: String,
    val wordJson: String,
    val recordedAt: Long,
)

internal data class HistoryCandidate(val canonicalWordId: String, val wordJson: String)

@Dao
internal interface HistoryDao {
    @Query("SELECT * FROM history_entries WHERE ownerId = :ownerId ORDER BY recordedAt DESC, canonicalWordId ASC LIMIT 30")
    suspend fun list(ownerId: String): List<HistoryEntry>

    @Query("SELECT canonicalWordId, wordJson FROM history_entries WHERE ownerId = :ownerId ORDER BY recordedAt DESC, canonicalWordId ASC")
    suspend fun vocabularyCandidates(ownerId: String): List<HistoryCandidate>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: HistoryEntry)

    @Query("SELECT COALESCE(MAX(recordedAt), 0) FROM history_entries WHERE ownerId = :ownerId")
    suspend fun latestTimestamp(ownerId: String): Long

    @Query("DELETE FROM history_entries WHERE ownerId = :ownerId")
    suspend fun clear(ownerId: String)
}
