package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.RatingContext
import com.fallen.domain.model.RatingRequest
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseLearningStoreTest {
    @Test fun quickLookupReturnsCompleteWordsAndAlternativesInOneRequest() = runBlocking {
        val calls = mutableListOf<Pair<String, Map<String, Any?>>>()
        val store = FirebaseLearningStore(LearningCallable { name, payload ->
            calls += name to payload
            mapOf("releaseId" to "kala-local-test", "items" to listOf(mapOf(
                "wordId" to "photosynthesis", "wordVersion" to 2, "spelling" to "photosynthesis",
                "meanings" to listOf(mapOf("id" to "meaning-1", "partOfSpeech" to "noun", "text" to "quang hợp")),
            ), mapOf("wordId" to "photosynthesis-related", "version" to 1, "spelling" to "photosynthetic")))
        }, null)

        val page = store.quickLookup("photosynthesis")
        val word = page.items.first()
        assertEquals("quang hợp", word.meanings.single().text)
        assertEquals(2, word.version)
        assertEquals("kala-local-test", word.releaseId)
        assertEquals("photosynthetic", page.items[1].spelling)
        assertEquals(listOf("findWords" to mapOf("query" to "photosynthesis", "pageSize" to 20)), calls)
    }

    @Test fun vocabularySyncResolvesImageBeforeCachingOfflineWord() = runBlocking {
        val calls = mutableListOf<String>()
        val store = FirebaseLearningStore(LearningCallable { name, _ ->
            calls += name
            when (name) {
                "syncVocabulary" -> mapOf("items" to listOf(mapOf(
                    "wordId" to "journey", "membershipVersion" to 1, "active" to true,
                    "word" to mapOf("wordId" to "journey", "version" to 2, "spelling" to "journey", "releaseId" to "release-1",
                        "meanings" to listOf(mapOf("id" to "m1", "partOfSpeech" to "noun", "text" to "hành trình", "imageAssetId" to "photo-1"))),
                )))
                "getPublicImageAsset" -> mapOf("url" to "http://127.0.0.1:9199/v0/b/demo/o/journey.png?alt=media")
                else -> error(name)
            }
        }, "10.0.2.2")
        val result = store.syncSaved("demo-learner", null)
        assertEquals("http://10.0.2.2:9199/v0/b/demo/o/journey.png?alt=media", result.items.single().word!!.meanings.single().image)
        assertEquals(listOf("syncVocabulary", "getPublicImageAsset"), calls)
    }

    @Test fun deckProgressUsesPinnedBookmarkWithoutHydratingWords() = runBlocking {
        val deck = com.fallen.domain.model.Deck("travel", "revision-2", "Travel")
        for ((bookmark, expected) in listOf(
            emptyMap<String, Any?>() to 0,
            mapOf("nextWordId" to "b", "completed" to false) to 1,
            mapOf("nextWordId" to null, "completed" to true) to 3,
            mapOf("nextWordId" to "removed", "completed" to false) to 0,
        )) {
            val store = FirebaseLearningStore(LearningCallable { name, payload ->
                assertEquals("getStudySource", name)
                assertEquals(mapOf("sourceType" to "SYSTEM_DECK", "wordSetId" to "travel", "revisionId" to "revision-2"), payload["source"])
                mapOf("wordRefs" to listOf("a", "b", "c").map { mapOf("wordId" to it) }, "bookmark" to bookmark)
            }, null)
            val progress = store.deckProgress(deck)
            assertEquals(expected, progress.studied)
            assertEquals(3, progress.total)
            assertEquals(expected / 3f, progress.fraction, 0.001f)
        }
    }

    @Test fun uncertainRatingUsesEventIdAndReconcilesSameRequestReceipt() = runBlocking {
        val seen = mutableListOf<Pair<String, Map<String, Any?>>>()
        val callable = LearningCallable { name, payload ->
            seen += name to payload
            when (name) {
                "saveRating" -> throw LearningException("UNAVAILABLE")
                "getCommandStatus" -> mapOf(
                    "status" to "SUCCEEDED",
                    "receipt" to mapOf("completed" to true, "nextWordId" to "next-card"),
                )
                else -> error("Unexpected callable: $name")
            }
        }
        val store = FirebaseLearningStore(callable, null)
        val receipt = store.rate(
            RatingRequest(
                sessionId = "study-1",
                wordId = "bank",
                choice = RatingChoice.REMEMBERED,
                eventId = "rating-event-1",
                context = RatingContext(memoryVersion = 4, placeVersion = 2),
            ),
        )

        assertEquals(true, receipt.completed)
        assertEquals("next-card", receipt.nextWordId)
        assertEquals(listOf("saveRating", "getCommandStatus"), seen.map { it.first })
        val request = seen.first().second
        assertEquals("rating-event-1", request["eventId"])
        assertFalse("saveRating uses eventId as its command key" , request.containsKey("commandId"))
        assertEquals("study-1", request["sessionId"])
        assertEquals(4, request["expectedMemoryVersion"])
        assertEquals(2, request["expectedPlaceVersion"])
        assertEquals(mapOf("commandId" to "rating-event-1"), seen.last().second)
    }

    @Test fun absentCommandReceiptReplaysTheIdenticalSavePayload() = runBlocking {
        val saveRequests = mutableListOf<Map<String, Any?>>()
        var saveAttempts = 0
        val callable = LearningCallable { name, payload ->
            when (name) {
                "saveWord" -> {
                    saveRequests += payload
                    if (++saveAttempts == 1) throw LearningException("UNAVAILABLE")
                    mapOf("savedWord" to mapOf("wordId" to "bank", "active" to true, "membershipVersion" to 1))
                }
                "getCommandStatus" -> mapOf("status" to "ABSENT")
                else -> error("Unexpected callable: $name")
            }
        }
        val store = FirebaseLearningStore(callable, null)
        val saved = store.save(Word("bank", 2, "bank", releaseId = "release-9"), "save-command-1")

        assertEquals(1, saved.membershipVersion)
        assertEquals(2, saveRequests.size)
        assertEquals(saveRequests.first(), saveRequests.last())
        assertEquals("save-command-1", saveRequests.first()["commandId"])
        assertEquals("release-9", saveRequests.first()["releaseId"])
    }

    @Test fun studySourceKeepsRevisionOverridesAndResolvesRevisionAsset() = runBlocking {
        val seen = mutableListOf<Pair<String, Map<String, Any?>>>()
        val callable = LearningCallable { name, payload ->
            seen += name to payload
            when (name) {
                "getStudySource" -> mapOf(
                    "source" to mapOf("sourceType" to "SYSTEM_DECK", "wordSetId" to "travel", "revisionId" to "travel-r4"),
                    "wordRefs" to listOf(mapOf("wordId" to "bank", "wordVersion" to 2)),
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
                    "bookmark" to mapOf("nextWordId" to "bank"),
                )
                "getPublicImageAsset" -> mapOf("url" to "https://storage.example/topic-bank.png")
                else -> error("Unexpected callable: $name")
            }
        }
        val store = FirebaseLearningStore(callable, null)
        val source = store.source(StudySource("travel", "travel-r4"))
        val word = source.words.single()

        assertEquals(StudySource("travel", "travel-r4"), source.source)
        assertEquals("bank", source.nextWordId)
        assertEquals(listOf("river"), word.meanings.map { it.id })
        assertEquals("The children played on the bank.", word.meanings.single().example)
        assertEquals("Bọn trẻ chơi bên bờ sông.", word.meanings.single().translation)
        assertEquals("https://storage.example/topic-bank.png", word.meanings.single().image)
        assertEquals(mapOf("source" to mapOf("sourceType" to "SYSTEM_DECK", "wordSetId" to "travel", "revisionId" to "travel-r4")), seen.first().second)
        assertEquals("travel-r4", seen.last().second["revisionId"])
        assertEquals("travel", seen.last().second["wordSetId"])
        assertNull(seen.last().second["releaseId"])
        assertEquals("bank", seen.last().second["wordId"])
    }
}
