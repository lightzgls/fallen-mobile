package com.fallen.data.local.dictionary

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fallen.domain.port.DictionaryDirection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PackagedLocalDictionaryTest {
    @Test
    fun packagedDictionaryCanBeInstalledSearchedAndRead() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue(
            "Optional local dictionary asset is absent",
            context.assets.list("dictionary")?.contains("kala-9.5.2.sqlite") == true,
        )
        val reader = SQLiteLocalDictionaryReader.open(context)
        assertTrue(reader != null)

        reader!!.use { dictionary ->
            assertTrue(dictionary.search("run").any {
                it.direction == DictionaryDirection.ENGLISH_VIETNAMESE && it.headword == "run"
            })
            val run = dictionary.entry(DictionaryDirection.ENGLISH_VIETNAMESE, "run")
            assertTrue(run != null && run.shortMeaning.isNotBlank())
            assertTrue(run != null && run.entryText.isNotBlank())
            assertTrue(dictionary.search("chạy").any {
                it.direction == DictionaryDirection.VIETNAMESE_ENGLISH && it.headword == "chạy"
            })
            assertTrue(dictionary.search("chay").any {
                it.direction == DictionaryDirection.VIETNAMESE_ENGLISH && it.headword == "chạy"
            })
        }
    }
}
