package com.fallen.data.local.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** The one Survival command a learner sent and has not seen acknowledged yet, so it can be replayed. */
@Entity(tableName = "survival_writes")
internal data class SurvivalWriteRow(
    @PrimaryKey val ownerId: String,
    val name: String,
    val commandId: String,
    val requestJson: String,
)

@Dao
internal interface SurvivalWriteDao {
    @Query("SELECT * FROM survival_writes WHERE ownerId = :ownerId")
    suspend fun pending(ownerId: String): SurvivalWriteRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(write: SurvivalWriteRow)

    @Query("DELETE FROM survival_writes WHERE ownerId = :ownerId")
    suspend fun clear(ownerId: String)

    @Query("DELETE FROM survival_writes WHERE ownerId = :ownerId AND commandId = :commandId")
    suspend fun clear(ownerId: String, commandId: String)
}
