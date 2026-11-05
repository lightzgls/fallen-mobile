package com.fallen.data.local.room;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;

@Entity(
    tableName = "history_entries",
    primaryKeys = {"ownerId", "canonicalWordId"},
    indices = {@Index(value = {"ownerId", "recordedAt"})}
)
public class HistoryEntry {
    @NonNull public String ownerId;
    @NonNull public String canonicalWordId;
    @NonNull public String wordJson;
    public long recordedAt;

    public HistoryEntry(@NonNull String ownerId, @NonNull String canonicalWordId,
                        @NonNull String wordJson, long recordedAt) {
        this.ownerId = ownerId;
        this.canonicalWordId = canonicalWordId;
        this.wordJson = wordJson;
        this.recordedAt = recordedAt;
    }
}
