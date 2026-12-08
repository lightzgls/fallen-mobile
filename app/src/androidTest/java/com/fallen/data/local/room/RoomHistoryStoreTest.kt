package com.fallen.data.local.room

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.fallen.domain.model.Word
import com.fallen.domain.model.Meaning
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RoomHistoryStoreTest {
    @Test
    fun keepsOnlyFiftyLatestLookupEventsForEachOwner() = runBlocking {
        val store = RoomHistoryStore(ApplicationProvider.getApplicationContext())
        val owner = "recent-queries-${UUID.randomUUID()}"
        try {
            for (number in 1..52) store.recordQuery(owner, "query $number")
            assertEquals((52 downTo 3).map { "query $it" }, store.recentQueries(owner))
            assertTrue(store.recentQueries(owner + "-other").isEmpty())
            store.clear(owner)
            assertTrue(store.recentQueries(owner).isEmpty())
        } finally {
            store.clear(owner)
        }
    }

    @Test
    fun localSnapshotSurvivesReopenAndRemainsOwnerScoped() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val owner = "local-history-${UUID.randomUUID()}"
        val otherOwner = "account-history-${UUID.randomUUID()}"
        val first = RoomHistoryStore(context)
        val snapshot = Word(
            id = "local:ENGLISH_VIETNAMESE:run", version = 1, spelling = "run", phonetic = "/rʌn/",
            meanings = listOf(Meaning("local:run:meaning", "verb", "chạy", "I run", "Tôi chạy")),
            releaseId = null, speechText = "run",
        )
        val other = snapshot.copy(spelling = "different owner")
        try {
            first.record(owner, snapshot)
            first.record(owner, snapshot)
            first.record(otherOwner, other)

            val reopened = RoomHistoryStore(context)
            assertEquals(listOf(snapshot), reopened.list(owner))
            assertEquals(listOf(other), reopened.list(otherOwner))
            reopened.clear(owner)
            assertTrue(first.list(owner).isEmpty())
            assertEquals(listOf(other), first.list(otherOwner))
        } finally {
            first.clear(owner)
            first.clear(otherOwner)
        }
    }

    @Test
    fun showsThirtyRecentWordsAndKeepsOlderPublishedLookupsForPractice() = runBlocking {
        val store = RoomHistoryStore(ApplicationProvider.getApplicationContext())
        val ownerA = "history-test-a"
        val ownerB = "history-test-b"
        store.clear(ownerA)
        store.clear(ownerB)

        try {
            store.record(ownerA, Word(id = "shared-id", version = 1, spelling = "first", releaseId = "test"))
            store.record(ownerB, Word(id = "other-id", version = 1, spelling = "other owner", releaseId = "test"))
            store.record(ownerA, Word(id = "shared-id", version = 2, spelling = "updated", releaseId = "test"))
            assertEquals("updated", store.list(ownerA).single().spelling)
            for (index in 0 until 35) {
                store.record(ownerA, Word(id = "word-$index", version = 1, spelling = "word $index", releaseId = "test"))
            }
            store.record(ownerA, Word(id = "offline-only", version = 0, spelling = "local word"))

            val historyA = store.list(ownerA)
            val historyB = store.list(ownerB)

            assertEquals(30, historyA.size)
            assertEquals(1, historyB.size)
            assertEquals("other owner", historyB.single().spelling)
            assertEquals(30, historyA.map { it.id }.distinct().size)
            assertTrue(historyA.none { it.id == "shared-id" })
            assertTrue(historyA.none { it.id == "word-0" || it.id == "word-1" || it.id == "word-2" || it.id == "word-3" })
            val reopened = RoomHistoryStore(ApplicationProvider.getApplicationContext())
            assertEquals((34 downTo 0).map { "word-$it" } + "shared-id", reopened.vocabularyLookupIds(ownerA))
            assertEquals(listOf("other-id"), reopened.vocabularyLookupIds(ownerB))
            reopened.clear(ownerA)
            assertTrue(store.vocabularyLookupIds(ownerA).isEmpty())
            assertEquals(listOf("other-id"), store.vocabularyLookupIds(ownerB))
        } finally {
            store.clear(ownerA)
            store.clear(ownerB)
        }
    }
}
