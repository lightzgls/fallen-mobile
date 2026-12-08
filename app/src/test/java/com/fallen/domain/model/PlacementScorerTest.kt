package com.fallen.domain.model

import com.fallen.data.store.SamplePlacementRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class PlacementScorerTest {
    private val samplePack = SamplePlacementRepository().loadTest()

    private fun packWithQuestions(count: Int) = PlacementTestPack(
        version = "test-v1",
        estimatedMinutes = 5,
        thresholds = PlacementThresholds(),
        questions = (1..count).map { index ->
            PlacementQuestion(
                id = "q$index",
                skill = PlacementSkill.VOCABULARY_IN_CONTEXT,
                prompt = "Question $index",
                options = listOf("A", "B", "C", "D"),
                correctIndex = 0,
                targetLevel = CefrLevel.A2,
            )
        },
    )

    @Test fun score90PercentAssignsB1() {
        val pack = packWithQuestions(10)
        val answers = pack.questions.mapIndexed { index, q ->
            q.id to if (index < 9) q.correctIndex else 1
        }.toMap()

        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.B1, result.level)
        assertEquals(9, result.totalCorrect)
        assertEquals(10, result.totalQuestions)
        assertEquals(90, result.scorePercent)
    }

    @Test fun score60PercentAssignsA2() {
        val pack = packWithQuestions(10)
        val answers = pack.questions.mapIndexed { index, q ->
            q.id to if (index < 6) q.correctIndex else 1
        }.toMap()

        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.A2, result.level)
        assertEquals(6, result.totalCorrect)
        assertEquals(10, result.totalQuestions)
        assertEquals(60, result.scorePercent)
    }

    @Test fun score30PercentAssignsA1() {
        val pack = packWithQuestions(10)
        val answers = pack.questions.mapIndexed { index, q ->
            q.id to if (index < 3) q.correctIndex else 1
        }.toMap()

        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.A1, result.level)
        assertEquals(3, result.totalCorrect)
        assertEquals(10, result.totalQuestions)
        assertEquals(30, result.scorePercent)
    }

    @Test fun allCorrectAnswersAssigns100PercentAndB1() {
        val answers = samplePack.questions.associate { it.id to it.correctIndex }

        val result = PlacementScorer.grade(samplePack, answers)

        assertEquals(CefrLevel.B1, result.level)
        assertEquals(9, result.totalCorrect)
        assertEquals(9, result.totalQuestions)
        assertEquals(100, result.scorePercent)
    }

    @Test fun allIncorrectAnswersAssigns0PercentAndA1() {
        val answers = samplePack.questions.associate { q ->
            q.id to (q.correctIndex + 1) % q.options.size
        }

        val result = PlacementScorer.grade(samplePack, answers)

        assertEquals(CefrLevel.A1, result.level)
        assertEquals(0, result.totalCorrect)
        assertEquals(9, result.totalQuestions)
        assertEquals(0, result.scorePercent)
    }

    @Test fun noSubmittedAnswersAssigns0PercentAndA1() {
        val result = PlacementScorer.grade(samplePack, emptyMap())

        assertEquals(CefrLevel.A1, result.level)
        assertEquals(0, result.totalCorrect)
        assertEquals(9, result.totalQuestions)
        assertEquals(0, result.scorePercent)
    }

    @Test fun emptyQuestionPackAssigns0PercentAndA1() {
        val emptyPack = packWithQuestions(0)

        val result = PlacementScorer.grade(emptyPack, emptyMap())

        assertEquals(CefrLevel.A1, result.level)
        assertEquals(0, result.totalCorrect)
        assertEquals(0, result.totalQuestions)
        assertEquals(0, result.scorePercent)
    }
}
