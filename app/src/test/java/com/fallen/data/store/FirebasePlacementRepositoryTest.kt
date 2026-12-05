package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DONT_KNOW_OPTION_INDEX
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementSkill
import com.fallen.domain.model.PlacementTestPack
import com.fallen.domain.model.PlacementThresholds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebasePlacementRepositoryTest {
    @Test fun questionMetadataFollowsEachQuestionWhenBackendChangesOrder() = runBlocking {
        val callable = LearningCallable { name, _ ->
            if (name != "getEnglishLevelAssessment") error("Unexpected callable $name")
            mapOf(
                "assessmentVersion" to "assessment-v2",
                "estimatedMinutes" to 4,
                "questions" to listOf(
                    mapOf("id" to "q-b1", "cefrLevel" to "B1", "skill" to "READING", "context" to "B1", "options" to listOf(mapOf("id" to "a", "text" to "a"))),
                    mapOf("id" to "q-a1", "cefrLevel" to "A1", "skill" to "VOCABULARY", "context" to "A1", "options" to listOf(mapOf("id" to "a", "text" to "a"))),
                    mapOf("id" to "q-a2", "cefrLevel" to "A2", "skill" to "LISTENING", "context" to "A2", "options" to listOf(mapOf("id" to "a", "text" to "a"))),
                ),
            )
        }

        val pack = FirebasePlacementRepository(callable).fetchTest()

        assertEquals(4, pack.estimatedMinutes)
        assertEquals(listOf("q-b1", "q-a1", "q-a2"), pack.questions.map { it.id })
        assertEquals(listOf(CefrLevel.B1, CefrLevel.A1, CefrLevel.A2), pack.questions.map { it.targetLevel })
        assertEquals(listOf(PlacementSkill.READING, PlacementSkill.VOCABULARY_IN_CONTEXT, PlacementSkill.LISTENING), pack.questions.map { it.skill })
    }

    @Test fun fetchesGradesAndSavesEstimatedLevelWithDontKnowAndConflictRetry() = runBlocking {
        val calls = mutableListOf<Pair<String, Map<String, Any?>>>()
        var profileVersion = 3
        var failConflictOnce = true
        var cmdSeq = 0

        val callable = LearningCallable { name, payload ->
            calls += name to payload
            when (name) {
                "getEnglishLevelAssessment" -> mapOf(
                    "assessmentVersion" to "en-vocab-v1",
                    "estimatedMinutes" to 3,
                    "questions" to listOf(
                        mapOf(
                            "id" to "q-a1-1",
                            "cefrLevel" to "A1",
                            "skill" to "VOCABULARY",
                            "context" to "I drink water every morning.",
                            "target" to "water",
                            "options" to listOf(
                                mapOf("id" to "a", "text" to "nước"),
                                mapOf("id" to "b", "text" to "lửa"),
                                mapOf("id" to "c", "text" to "đất"),
                                mapOf("id" to "d", "text" to "gió"),
                            ),
                        ),
                        mapOf(
                            "id" to "q-a2-1",
                            "cefrLevel" to "A2",
                            "skill" to "READING",
                            "context" to "Please confirm your reservation.",
                            "target" to "reservation",
                            "options" to listOf(
                                mapOf("id" to "a", "text" to "hành lý"),
                                mapOf("id" to "b", "text" to "đặt trước"),
                                mapOf("id" to "c", "text" to "sân ga"),
                                mapOf("id" to "d", "text" to "hóa đơn"),
                            ),
                        ),
                        mapOf(
                            "id" to "q-b1-1",
                            "cefrLevel" to "B1",
                            "skill" to "LISTENING",
                            "context" to "The itinerary was flexible.",
                            "target" to "itinerary",
                            "options" to listOf(
                                mapOf("id" to "a", "text" to "lịch trình"),
                                mapOf("id" to "b", "text" to "chi phí"),
                                mapOf("id" to "c", "text" to "khách sạn"),
                                mapOf("id" to "d", "text" to "thủ tục"),
                            ),
                        ),
                    ),
                )
                "estimateEnglishLevel" -> mapOf(
                    "cefrLevel" to "A2",
                    "assessmentVersion" to "en-vocab-v1",
                    "correctByLevel" to mapOf("A1" to 4, "A2" to 3, "B1" to 0),
                )
                "getProfile" -> mapOf(
                    "profileVersion" to profileVersion,
                    "user" to mapOf(
                        "displayName" to "Huy",
                        "avatarMode" to "NONE",
                        "englishLevel" to mapOf(
                            "source" to "ESTIMATED",
                            "cefrLevel" to "A2",
                            "assessmentVersion" to "en-vocab-v1",
                        ),
                    ),
                )
                "saveEnglishLevel" -> {
                    if (failConflictOnce) {
                        failConflictOnce = false
                        profileVersion = 4
                        throw LearningException("CONFLICT", "stale profileVersion")
                    }
                    mapOf(
                        "englishLevel" to mapOf("source" to payload["source"], "cefrLevel" to "A2"),
                        "profileVersion" to profileVersion + 1,
                    )
                }
                else -> error("Unexpected callable $name")
            }
        }

        val repo = FirebasePlacementRepository(
            callable = callable,
            commandIdProvider = { "cmd-${++cmdSeq}" },
        )

        val pack = repo.fetchTest()
        assertEquals("en-vocab-v1", pack.version)
        assertTrue(pack.isRemoteGraded)
        assertEquals(3, pack.estimatedMinutes)
        assertEquals("water", pack.questions.first().targetWord)
        assertEquals(listOf(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1), pack.questions.map { it.targetLevel })
        assertEquals(
            listOf(PlacementSkill.VOCABULARY_IN_CONTEXT, PlacementSkill.READING, PlacementSkill.LISTENING),
            pack.questions.map { it.skill },
        )

        val answers = mapOf(
            "q-a1-1" to 0,
            "q-a2-1" to 1,
            "q-b1-1" to DONT_KNOW_OPTION_INDEX,
        )
        val result = repo.gradeTest(pack, answers)
        assertEquals(CefrLevel.A2, result.level)
        assertEquals(mapOf(CefrLevel.A1 to 4, CefrLevel.A2 to 3, CefrLevel.B1 to 0), result.levelCorrectCounts)

        val estimateCall = calls.last { it.first == "estimateEnglishLevel" }.second
        @Suppress("UNCHECKED_CAST")
        val submittedAnswers = estimateCall["answers"] as List<Map<String, Any?>>
        assertEquals("a", submittedAnswers[0]["optionId"])
        assertEquals("b", submittedAnswers[1]["optionId"])
        assertNull(submittedAnswers[2]["optionId"])

        // Triggers CONFLICT once on v3 -> reloads v4 -> succeeds with fresh commandId
        repo.saveEstimatedLevel("uid-1", pack, answers)
        val saveCalls = calls.filter { it.first == "saveEnglishLevel" }.map { it.second }
        assertEquals(2, saveCalls.size)
        assertEquals(3, saveCalls[0]["expectedProfileVersion"])
        assertEquals("cmd-1", saveCalls[0]["commandId"])
        assertEquals(4, saveCalls[1]["expectedProfileVersion"])
        assertEquals("cmd-2", saveCalls[1]["commandId"])

        // Hydrates saved level from getProfile
        val hydrated = repo.fetchSavedLevel("uid-1")
        assertEquals(CefrLevel.A2 to LevelSource.PLACEMENT_TEST, hydrated)

        // Guest skips remote save and hydration
        repo.saveSelfSelectedLevel("guest", CefrLevel.B1)
        assertNull(repo.fetchSavedLevel("guest"))
        assertEquals(2, calls.count { it.first == "saveEnglishLevel" })
    }

    @Test fun fallsBackToSampleTestWhenOfflineAndSavesSelfSelectedLevel() = runBlocking {
        val calls = mutableListOf<Pair<String, Map<String, Any?>>>()
        val callable = LearningCallable { name, payload ->
            calls += name to payload
            when (name) {
                "getEnglishLevelAssessment" -> throw LearningException("UNAVAILABLE", "offline")
                "getProfile" -> mapOf(
                    "profileVersion" to 7,
                    "user" to mapOf("displayName" to "Minh"),
                )
                "saveEnglishLevel" -> mapOf(
                    "englishLevel" to mapOf("source" to "SELF_SELECTED", "cefrLevel" to payload["cefrLevel"]),
                    "profileVersion" to 8,
                )
                else -> error("Unexpected callable $name")
            }
        }

        val repo = FirebasePlacementRepository(callable, commandIdProvider = { "self-cmd-1" })
        val fallbackPack = repo.fetchTest()
        assertEquals("sample-v1", fallbackPack.version)
        assertEquals(false, fallbackPack.isRemoteGraded)

        assertNull(repo.fetchSavedLevel("uid-2"))

        repo.saveSelfSelectedLevel("uid-2", CefrLevel.B1)
        val savedPayload = calls.last { it.first == "saveEnglishLevel" }.second
        assertEquals("SELF_SELECTED", savedPayload["source"])
        assertEquals("B1", savedPayload["cefrLevel"])
        assertEquals(7, savedPayload["expectedProfileVersion"])
        assertEquals("self-cmd-1", savedPayload["commandId"])
    }
}
