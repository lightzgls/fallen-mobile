package com.fallen.data.local.dictionary

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryChange
import com.fallen.domain.port.DictionaryChanges
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

class PublishedDictionaryBundleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val names = mutableListOf<String>()

    private class FakeBundle(private val bytes: ByteArray, private val hash: String = sha256(bytes)) : DictionaryBundle {
        var opens = 0
        override fun hash() = hash
        override fun open(): InputStream { opens++; return bytes.inputStream() }
    }

    @After fun deleteDatabases() {
        names.forEach { name ->
            context.deleteDatabase(name)
            context.getDatabasePath("$name.bundle").delete()
        }
    }

    @Test fun freshInstallOpensTheBundleOnceAndServesItsRelease() = runBlocking {
        val bundle = FakeBundle(release("bundled", Word("book", 3, "book")))
        val name = name()
        PublishedDictionaryDatabase(context, name, bundle = bundle).use { database ->
            assertTrue(database.hasCompleteRelease())
            assertEquals(Word("book", 3, "book", releaseId = "bundled"), database.word("book"))
            assertEquals(listOf("book"), database.search("bo").map { it.id })
        }
        PublishedDictionaryDatabase(context, name, bundle = bundle).use { database ->
            assertEquals("bundled", database.word("book")?.releaseId)
        }
        assertEquals(1, bundle.opens)
    }

    @Test fun badChecksumKeepsTheCurrentReleaseAndIsNotRetriedOnEveryRead() = runBlocking {
        val name = name()
        PublishedDictionaryDatabase(context, name).use { database ->
            database.update { _, _, _ -> DictionaryChanges("synced", null, listOf(DictionaryChange("run", Word("run", 1, "run")))) }
        }
        val broken = FakeBundle(release("bundled", Word("book", 1, "book")), hash = "0".repeat(64))
        PublishedDictionaryDatabase(context, name, bundle = broken).use { database ->
            assertEquals("synced", database.word("run")?.releaseId)
            assertNull(database.word("book"))
            database.search("ru")
        }
        assertEquals(1, broken.opens)
        assertTrue(context.getDatabasePath("$name.bundle.tmp").exists().not())
    }

    @Test fun aNewerBundleReplacesTheOneInstalledBefore() = runBlocking {
        val name = name()
        PublishedDictionaryDatabase(context, name, bundle = FakeBundle(release("first", Word("book", 1, "book")))).use {
            assertEquals("first", it.word("book")?.releaseId)
        }
        PublishedDictionaryDatabase(context, name, bundle = FakeBundle(release("second", Word("pen", 1, "pen")))).use {
            assertEquals("second", it.word("pen")?.releaseId)
            assertNull(it.word("book"))
        }
    }

    @Test fun versionOneDatabaseUpgradesAndCanStillSync() = runBlocking {
        val name = name()
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE word (slot INTEGER, id TEXT, payload TEXT NOT NULL, PRIMARY KEY(slot, id)) WITHOUT ROWID")
            db.execSQL("CREATE TABLE lookup (slot INTEGER, kind INTEGER, lookup TEXT COLLATE NOCASE, word_id TEXT, PRIMARY KEY(slot, kind, lookup, word_id)) WITHOUT ROWID")
            db.execSQL("CREATE INDEX lookup_word ON lookup(slot, word_id)")
            db.execSQL("CREATE TABLE checkpoint (id INTEGER PRIMARY KEY, base TEXT, target TEXT, cursor TEXT)")
            db.version = 1
        }
        PublishedDictionaryDatabase(context, name).use { database ->
            database.update { base, _, _ ->
                assertNull(base)
                DictionaryChanges("upgraded", null, listOf(DictionaryChange("book", Word("book", 1, "book"))))
            }
            assertEquals("upgraded", database.word("book")?.releaseId)
        }
    }

    private fun name() = "dictionary-bundle-${UUID.randomUUID()}.db".also(names::add)

    /** Builds a complete release with the production class and returns the file's bytes. */
    private fun release(id: String, vararg words: Word): ByteArray = runBlocking {
        val name = name()
        PublishedDictionaryDatabase(context, name).use { database ->
            database.update { _, _, _ -> DictionaryChanges(id, null, words.map { DictionaryChange(it.id, it) }) }
        }
        context.getDatabasePath(name).readBytes()
    }

    private companion object {
        fun sha256(bytes: ByteArray) =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
