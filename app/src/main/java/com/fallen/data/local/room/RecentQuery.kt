package com.fallen.data.local.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** A dictionary search the learner typed, kept so recommendations can skip words they already looked up. */
@Entity(
    tableName = "recent_queries",
    primaryKeys = ["ownerId", "text"],
    indices = [Index(value = ["ownerId", "visitedAt"])],
)
internal data class RecentQuery(val ownerId: String, val text: String, val visitedAt: Long)

@Dao
internal interface RecentQueryDao {
    @Query("SELECT * FROM recent_queries WHERE ownerId = :ownerId ORDER BY visitedAt DESC LIMIT :limit")
    suspend fun list(ownerId: String, limit: Int): List<RecentQuery>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(query: RecentQuery)

    @Query("DELETE FROM recent_queries WHERE ownerId = :ownerId AND text = :text")
    suspend fun delete(ownerId: String, text: String)

    @Query(
        "DELETE FROM recent_queries WHERE ownerId = :ownerId AND text NOT IN " +
            "(SELECT text FROM recent_queries WHERE ownerId = :ownerId ORDER BY visitedAt DESC LIMIT :keep)",
    )
    suspend fun trim(ownerId: String, keep: Int)

    @Query("DELETE FROM recent_queries WHERE ownerId = :ownerId")
    suspend fun clear(ownerId: String): Int
}
