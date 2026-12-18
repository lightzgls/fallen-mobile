package com.fallen.data.local.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** A batch of topic flashcard answers waiting to reach the backend; the attempts travel as one command. */
@Entity(tableName = "topic_study_outbox", primaryKeys = ["ownerId", "commandId"])
internal data class PendingTopicStudy(
    val ownerId: String,
    val commandId: String,
    val topicId: String,
    val releaseId: String,
    val createdAtMillis: Long,
    val attemptsJson: String,
)

@Dao
internal interface TopicStudyOutboxDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(batch: PendingTopicStudy)

    @Query("SELECT * FROM topic_study_outbox WHERE ownerId = :ownerId ORDER BY createdAtMillis ASC, commandId ASC")
    suspend fun pending(ownerId: String): List<PendingTopicStudy>

    @Query("DELETE FROM topic_study_outbox WHERE ownerId = :ownerId AND commandId = :commandId")
    suspend fun remove(ownerId: String, commandId: String)

    @Query("DELETE FROM topic_study_outbox WHERE ownerId = :ownerId")
    suspend fun clear(ownerId: String)
}
