package com.fallen.data.local.room;

import androidx.room.Database;
import androidx.room.RoomDatabase;

@Database(entities = {HistoryEntry.class}, version = 1, exportSchema = false)
public abstract class HistoryDatabase extends RoomDatabase {
    public abstract HistoryDao historyDao();
}
