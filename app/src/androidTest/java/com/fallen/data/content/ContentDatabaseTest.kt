package com.fallen.data.content

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.Word
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Installing the content a build ships, with a tiny database in place of the real one. */
class ContentDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "content-test-${UUID.randomUUID()}").apply { mkdirs() }

    @After fun clean() { directory.deleteRecursively() }

    @Test fun installsOnceAndAnswers() = runBlocking {
        var opened = 0
        val bundle = bundle("one", "cat") { opened++ }
        repeat(2) { assertEquals("cat", spelling(bundle)) }
        assertEquals(1, opened)
        assertEquals(1, installed().size)
    }

    @Test fun aNewBuildReplacesTheContent() = runBlocking {
        assertEquals("cat", spelling(bundle("one", "cat")))
        assertEquals("dog", spelling(bundle("two", "dog")))
        assertEquals(1, installed().size)
    }

    @Test fun aDamagedCopyKeepsThePreviousContent() = runBlocking {
        val damaged = bundle("two", "dog").let { good ->
            object : ContentBundle by good {
                override fun sha256() = "0".repeat(64)
            }
        }
        assertNull(spelling(damaged))
        assertEquals(emptyList<String>(), installed())
        assertEquals("cat", spelling(bundle("one", "cat")))
        assertEquals("cat", spelling(damaged))
    }

    @Test fun aBuildWithoutContentFallsBackToTheSampleWords() = runBlocking {
        val none = object : ContentBundle {
            override fun sha256() = null
            override fun open() = error("Nothing to open")
        }
        ContentDatabase(context, none, directory).use { content ->
            val dictionary = LocalDictionary(content)
            assertEquals("happy", dictionary.search("happ").first().spelling)
            assertEquals("journey", dictionary.word("journey")?.spelling)
            assertEquals(emptyList<Word>(), dictionary.suggest("hapy"))
            assertEquals(emptyList<Any>(), TopicContent(content).topics())
        }
    }

    private suspend fun spelling(bundle: ContentBundle) =
        ContentDatabase(context, bundle, directory).use { content -> content.read { word(1L)?.spelling } }

    private fun installed() = directory.list().orEmpty().filter { it.startsWith("content-") && it.endsWith(".db") }

    private fun bundle(release: String, spelling: String, onOpen: () -> Unit = {}): ContentBundle {
        val file = File(directory, "source-$release")
        file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE release(id TEXT)")
            db.execSQL("INSERT INTO release VALUES(?)", arrayOf(release))
            db.execSQL("CREATE TABLE word(number INTEGER PRIMARY KEY, id TEXT UNIQUE, payload TEXT)")
            val word = Word(spelling, 1, spelling, meanings = listOf(Meaning("m", "noun", spelling)))
            db.execSQL("INSERT INTO word VALUES(1, ?, ?)", arrayOf(word.id, LocalLearningCodec.word(word).toString()))
        }
        val bytes = file.readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        return object : ContentBundle {
            override fun sha256() = hash
            override fun open() = bytes.inputStream().also { onOpen() }
        }
    }
}
