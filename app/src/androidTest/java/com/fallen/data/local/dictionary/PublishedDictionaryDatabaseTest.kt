package com.fallen.data.local.dictionary

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryChange
import com.fallen.domain.port.DictionaryChanges
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.util.UUID

class PublishedDictionaryDatabaseTest {
    @Test fun bundledSampleWorksBeforeFirstDownloadAndYieldsToThePublishedRelease() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "dictionary-sample-${UUID.randomUUID()}.db"
        try {
            PublishedDictionaryDatabase(context, name, includeSample = true).use { database ->
                assertEquals(50, SampleDictionary.byId.size)
                assertEquals("run", database.search("running").single().id)
                val book = database.word("book")!!
                assertEquals(SampleDictionary.releaseId, book.releaseId)
                database.update { base, target, cursor ->
                    assertEquals(listOf(null, null, null), listOf(base, target, cursor))
                    DictionaryChanges("next-release", null, listOf(DictionaryChange(book.id, book.copy(version = book.version + 1))))
                }
                assertEquals(book.version + 1, database.word("book")?.version)
                assertNull(database.word("run"))
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test fun downloadResumesWithOldReleaseVisibleUntilFinalPage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "dictionary-test-${UUID.randomUUID()}.db"
        val book = Word("book", 1, "book")
        val obsolete = Word("obsolete", 1, "obsolete")
        try {
            PublishedDictionaryDatabase(context, name).use { database ->
                database.update { _, _, _ ->
                    DictionaryChanges("one", null, listOf(DictionaryChange(book.id, book), DictionaryChange(obsolete.id, obsolete)))
                }
                try {
                    database.update { base, target, cursor ->
                        assertEquals("one", base)
                        if (target == null && cursor == null) {
                            DictionaryChanges("two", "book", listOf(DictionaryChange(book.id, book.copy(version = 2), listOf("books"), listOf("av:books"))))
                        } else throw IOException("connection dropped")
                    }
                    throw AssertionError("Expected the download to stop")
                } catch (_: IOException) { }
                assertEquals(1, database.word(book.id)?.version)
                assertEquals("one", database.word(obsolete.id)?.releaseId)
            }
            PublishedDictionaryDatabase(context, name).use { database ->
                database.update { base, target, cursor ->
                    assertEquals(listOf("one", "two", "book"), listOf(base, target, cursor))
                    DictionaryChanges("two", null, listOf(DictionaryChange(obsolete.id, null)))
                }
                val updated = book.copy(version = 2, releaseId = "two")
                assertEquals(listOf(updated), database.search("BOOKS"))
                assertEquals(updated, database.resolveLegacy(LocalDictionaryEntry(DictionaryDirection.ENGLISH_VIETNAMESE, "books")))
                assertNull(database.word(obsolete.id))
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }
}
