package com.fallen.data.local.room;

import android.database.Cursor;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface HistoryDao {
    @Query("SELECT * FROM history_entries WHERE ownerId = :ownerId ORDER BY recordedAt DESC, canonicalWordId ASC LIMIT 30")
    List<HistoryEntry> list(String ownerId);
    @Query("SELECT canonicalWordId, wordJson FROM history_entries WHERE ownerId = :ownerId ORDER BY recordedAt DESC, canonicalWordId ASC")
    Cursor listVocabularyCandidates(String ownerId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(HistoryEntry entry);

    @Query("SELECT COALESCE(MAX(recordedAt), 0) FROM history_entries WHERE ownerId = :ownerId")
    long latestTimestamp(String ownerId);


    @Query("DELETE FROM history_entries WHERE ownerId = :ownerId")
    void clear(String ownerId);
}
