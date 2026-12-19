package com.fallen.data.remote

import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirebaseDeckDownloadsTest {
    private val requests = mutableListOf<Pair<String, Map<String, Any?>>>()

    @Test fun aDeckKeepsItsOwnExamplesAndImages() = runBlocking {
        val callable = LearningCallable { name, payload ->
            requests += name to payload
            when (name) {
                "getPublicDeckSource" -> mapOf(
                    "source" to mapOf("sourceType" to "SYSTEM_DECK", "wordSetId" to "travel", "revisionId" to "travel-r4"),
                    "words" to listOf(mapOf(
                        "wordId" to "bank",
                        "wordVersion" to 2,
                        "word" to mapOf(
                            "wordId" to "bank", "version" to 2, "spelling" to "bank", "releaseId" to "release-9",
                            "meanings" to listOf(
                                mapOf("id" to "finance", "partOfSpeech" to "noun", "definition" to "Tổ chức nhận gửi tiền.", "example" to "Base example.", "exampleTranslation" to "Ví dụ gốc."),
                                mapOf("id" to "river", "partOfSpeech" to "noun", "definition" to "Vùng đất cạnh sông.", "example" to "We sat on the bank.", "exampleTranslation" to "Chúng tôi ngồi bên bờ sông."),
                            ),
                        ),
                        "entry" to mapOf("focusMeaningId" to "river", "example" to "The children played on the bank.", "exampleTranslation" to "Bọn trẻ chơi bên bờ sông.", "imageAssetId" to "topic-bank-image"),
                    )),
                )
                "getPublicImageAsset" -> mapOf("url" to "https://storage.example/topic-bank.png")
                else -> error("Unexpected callable: $name")
            }
        }
        val source = FirebaseDeckDownloads(callable, PublicImages(callable, null)).publicSource(StudySource("travel", "travel-r4"))
        val word = source.words.single()

        assertEquals(StudySource("travel", "travel-r4"), source.source)
        assertEquals(listOf("river"), word.meanings.map { it.id })
        assertEquals("The children played on the bank.", word.meanings.single().example)
        assertEquals("Bọn trẻ chơi bên bờ sông.", word.meanings.single().translation)
        assertEquals("https://storage.example/topic-bank.png", word.meanings.single().image)
        val image = requests.last().second
        assertEquals(listOf("travel", "travel-r4", "bank"), listOf("wordSetId", "revisionId", "wordId").map(image::get))
        assertNull(image["releaseId"])
    }

    @Test fun emulatorImagesUseTheHostThisDeviceCanReach() = runBlocking {
        val images = PublicImages({ _, _ -> mapOf("url" to "http://127.0.0.1:9199/v0/b/demo/o/journey.png?alt=media") }, "10.0.2.2")
        assertEquals(
            "http://10.0.2.2:9199/v0/b/demo/o/journey.png?alt=media",
            images.resolve(Word("journey", 2, "journey", image = "asset://photo-1")).image,
        )
        assertEquals("figma/local.png", images.resolve(Word("journey", 2, "journey", image = "figma/local.png")).image)
    }
}
