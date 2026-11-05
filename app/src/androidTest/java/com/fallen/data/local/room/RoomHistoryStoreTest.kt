package com.fallen.data.local.room

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.fallen.domain.model.Word

@RunWith(AndroidJUnit4::class)
class RoomHistoryStoreTest {
    @Test
    fun historyIsIsolatedAndKeepsOnlyThirtyCanonicalWords() = runBlocking {
        val store = RoomHistoryStore(ApplicationProvider.getApplicationContext())
        val ownerA = "history-test-a"
        val ownerB = "history-test-b"
        store.clear(ownerA)
        store.clear(ownerB)

        try {
            store.record(ownerA, Word(id = "shared-id", version = 1, spelling = "first"))
            store.record(ownerB, Word(id = "shared-id", version = 1, spelling = "other owner"))
            store.record(ownerA, Word(id = "shared-id", version = 2, spelling = "updated"))
            assertEquals("updated", store.list(ownerA).single().spelling)
            for (index in 0 until 35) {
                store.record(ownerA, Word(id = "word-$index", version = 1, spelling = "word $index"))
            }

            val historyA = store.list(ownerA)
            val historyB = store.list(ownerB)

            assertEquals(30, historyA.size)
            assertEquals(1, historyB.size)
            assertEquals("other owner", historyB.single().spelling)
            assertEquals(30, historyA.map { it.id }.distinct().size)
            assertTrue(historyA.none { it.id == "shared-id" })
            assertTrue(historyA.none { it.id == "word-0" || it.id == "word-1" || it.id == "word-2" || it.id == "word-3" })
        } finally {
            store.clear(ownerA)
            store.clear(ownerB)
        }
    }
}
