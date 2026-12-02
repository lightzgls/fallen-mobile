package com.fallen.domain.model

import com.fallen.data.store.SamplePlacementRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementScorerTest {
    private val pack = SamplePlacementRepository().loadTest()

    @Test fun perfectScoreAssignsB1WithNoPrioritySkills() {
        val answers = pack.questions.associate { it.id to it.correctIndex }
        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.B1, result.level)
        assertEquals(9, result.totalCorrect)
        assertEquals(9, result.totalQuestions)
        assertEquals(100, result.scorePercent)
        assertTrue(result.prioritySkills.isEmpty())
    }

    @Test fun midScoreAssignsA2AndFlagsWeakSkills() {
        // 5/9 = 55% -> A2; Vocab 3/3 (100%), Reading 2/3 (66%), Listening 0/3 (0%)
        val answers = pack.questions.associate { q ->
            val choice = when {
                q.skill == PlacementSkill.VOCABULARY_IN_CONTEXT -> q.correctIndex
                q.skill == PlacementSkill.READING && q.targetLevel != CefrLevel.B1 -> q.correctIndex
                else -> (q.correctIndex + 1) % q.options.size
            }
            q.id to choice
        }
        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.A2, result.level)
        assertEquals(5, result.totalCorrect)
        assertEquals(55, result.scorePercent)
        assertEquals(100, result.skillScores[PlacementSkill.VOCABULARY_IN_CONTEXT])
        assertEquals(66, result.skillScores[PlacementSkill.READING])
        assertEquals(0, result.skillScores[PlacementSkill.LISTENING])
        assertEquals(listOf(PlacementSkill.LISTENING), result.prioritySkills)
    }

    @Test fun lowScoreAssignsA1AndFlagsAllWeakSkillsInOrder() {
        // 2/9 = 22% -> A1; Vocab 2/3 (66%), Reading 0/3 (0%), Listening 0/3 (0%)
        val answers = pack.questions.associate { q ->
            val choice = if (q.skill == PlacementSkill.VOCABULARY_IN_CONTEXT && q.targetLevel != CefrLevel.B1) {
                q.correctIndex
            } else {
                (q.correctIndex + 1) % q.options.size
            }
            q.id to choice
        }
        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.A1, result.level)
        assertEquals(22, result.scorePercent)
        assertEquals(listOf(PlacementSkill.READING, PlacementSkill.LISTENING), result.prioritySkills)
    }

    @Test fun highNonPerfectScoreFallsBackToLowestSkillWhenNoneBelowThreshold() {
        // 8/9 = 88% -> B1; Reading is 66% (>60% threshold), Vocab/Listening are 100%
        val answers = pack.questions.associate { q ->
            val choice = if (q.id == "r-b1") (q.correctIndex + 1) % q.options.size else q.correctIndex
            q.id to choice
        }
        val result = PlacementScorer.grade(pack, answers)

        assertEquals(CefrLevel.B1, result.level)
        assertEquals(88, result.scorePercent)
        assertEquals(listOf(PlacementSkill.READING), result.prioritySkills)
    }
}
