package com.fallen.data.local.dictionary

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.BuildConfig
import com.fallen.domain.port.DictionaryDirection.ENGLISH_VIETNAMESE
import com.fallen.domain.port.DictionaryDirection.VIETNAMESE_ENGLISH
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KalaDictionaryTest {
    @Test fun findsRealEntriesInBothDirections() {
        assumeTrue(BuildConfig.USE_KALA_DICTIONARY)
        runBlocking {
            val dictionary = KalaDictionary(ApplicationProvider.getApplicationContext())
            val english = dictionary.search(" Serendipity ").first()
            assertEquals("serendipity", english.headword)
            assertEquals(ENGLISH_VIETNAMESE, english.direction)
            assertTrue(english.shortMeaning.contains("may mắn"))
            assertTrue(dictionary.search("serendip").any { it.headword == english.headword })
            assertTrue(checkNotNull(dictionary.entry(english.direction, english.headword)).entryHtml.isNotBlank())

            val vietnamese = dictionary.search("hoàn thành").first()
            assertEquals("hoàn thành", vietnamese.headword)
            assertEquals(VIETNAMESE_ENGLISH, vietnamese.direction)
            assertTrue(checkNotNull(dictionary.entry(vietnamese.direction, vietnamese.headword)).entryText.isNotBlank())
            assertTrue(dictionary.search("%").none { !it.headword.startsWith("%") })
        }
    }
}
