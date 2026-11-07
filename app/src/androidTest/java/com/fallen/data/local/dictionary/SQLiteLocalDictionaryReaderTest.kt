package com.fallen.data.local.dictionary

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.fallen.domain.port.DictionaryDirection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

class SQLiteLocalDictionaryReaderTest {
    private lateinit var databaseFile: File
    private lateinit var reader: SQLiteLocalDictionaryReader

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        databaseFile = File(context.cacheDir, "local-dictionary-fixture.sqlite")
        databaseFile.delete()
        SQLiteDatabase.openOrCreateDatabase(databaseFile, null).use { database ->
            database.execSQL(
                "CREATE TABLE av (word TEXT PRIMARY KEY COLLATE NOCASE, pro TEXT, mean TEXT, " +
                    "entry_html TEXT, entry_text TEXT, content_source TEXT NOT NULL)",
            )
            database.execSQL(
                "CREATE TABLE va (word TEXT PRIMARY KEY COLLATE NOCASE, word_ko_dau TEXT, mean TEXT, " +
                    "entry_html TEXT, entry_text TEXT, content_source TEXT NOT NULL)",
            )
            insert(database, "av", "apple", "/ˈæpəl/", "quả táo", "<div>fruit</div>", "fruit")
            insert(database, "av", "application", "/ˌæplɪˈkeɪʃən/", "ứng dụng", "", "software")
            insert(database, "av", "ban", "", "cấm", "", "prohibit")
            insert(database, "va", "chạy", "", "run", "<div>to run</div>", "run")
            insert(database, "va", "bàn", "", "table", "", "table")
            insert(database, "va", "đi", "", "to walk", "", "walk")
            database.execSQL("UPDATE va SET word_ko_dau = ? WHERE word = ?", arrayOf("ban", "bàn"))
            database.execSQL("UPDATE va SET word_ko_dau = ? WHERE word = ?", arrayOf("chay", "chạy"))
            database.execSQL("UPDATE va SET word_ko_dau = ? WHERE word = ?", arrayOf("di", "đi"))
        }
        reader = SQLiteLocalDictionaryReader.open(databaseFile)
    }

    @After
    fun tearDown() {
        reader.close()
        databaseFile.delete()
    }

    @Test
    fun exactMatchesComeBeforePrefixesAndRespectLimit() = runBlocking {
        val exact = reader.search(" apple ", limit = 2)
        val prefixes = reader.search("app", limit = 2)

        assertEquals(listOf("apple"), exact.map { it.headword })
        assertEquals(listOf("apple", "application"), prefixes.map { it.headword })
        assertEquals(DictionaryDirection.ENGLISH_VIETNAMESE, exact.first().direction)
        assertEquals("/ˈæpəl/", exact.first().phonetic)
    }

    @Test
    fun exactEnglishMatchDoesNotOverflowLimitWithUnaccentedVietnameseMatch() = runBlocking {
        val oneResult = reader.search("BAN", limit = 1)
        val bothDirections = reader.search("ban", limit = 2)

        assertEquals(listOf("ban"), oneResult.map { it.headword })
        assertEquals(
            listOf(DictionaryDirection.ENGLISH_VIETNAMESE, DictionaryDirection.VIETNAMESE_ENGLISH),
            bothDirections.map { it.direction },
        )
        assertEquals(listOf("ban", "bàn"), bothDirections.map { it.headword })
    }

    @Test
    fun searchCoversBothDirectionsAndDoesNotTreatLikeWildcardsAsInput() = runBlocking {
        val vietnamese = reader.search("chạ", limit = 5)
        val unaccentedExact = reader.search("CHAY", limit = 5)
        val unaccentedPrefix = reader.search("cha", limit = 5)
        val specialVietnameseLetter = reader.search("DI", limit = 5)
        val wildcardText = reader.search("app%", limit = 5)
        val underscoreText = reader.search("app_", limit = 5)

        assertEquals(listOf("chạy"), vietnamese.map { it.headword })
        assertEquals(DictionaryDirection.VIETNAMESE_ENGLISH, vietnamese.single().direction)
        assertEquals(listOf("chạy"), unaccentedExact.map { it.headword })
        assertEquals(listOf("chạy"), unaccentedPrefix.map { it.headword })
        assertEquals(listOf("đi"), specialVietnameseLetter.map { it.headword })
        assertEquals(emptyList<String>(), wildcardText.map { it.headword })
        assertEquals(emptyList<String>(), underscoreText.map { it.headword })
    }

    @Test
    fun entryReadsRequestedDirectionAndReturnsNullForMissingWord() = runBlocking {
        val entry = reader.entry(DictionaryDirection.VIETNAMESE_ENGLISH, "CHẠY")

        assertEquals("run", entry?.shortMeaning)
        assertEquals("<div>to run</div>", entry?.entryHtml)
        assertEquals("run", entry?.entryText)
        assertEquals("", entry?.phonetic)
        assertNull(reader.entry(DictionaryDirection.ENGLISH_VIETNAMESE, "missing"))
    }

    private fun insert(
        database: SQLiteDatabase,
        table: String,
        word: String,
        phonetic: String,
        meaning: String,
        html: String,
        text: String,
    ) {
        val values = ContentValues().apply {
            put("word", word)
            if (table == "av") put("pro", phonetic) else put("word_ko_dau", "")
            put("mean", meaning)
            put("entry_html", html)
            put("entry_text", text)
            put("content_source", "blob-text")
        }
        database.insertOrThrow(table, null, values)
    }
}
