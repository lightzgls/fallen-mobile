package com.fallen.presentation.features.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurvivalTurnTest {
    @Test fun fireHitsBeforeEnemyDefeatAndAllowsAdvanceOnlyAfterSettling() {
        val before = session(enemyHealth = 40)
        val after = before.copy(version = 2, round = 2, enemyHealth = 80)
        val turn = SurvivalTurn(before, after, feedback(correct = true, skill = SurvivalSkill.FIRE))

        assertEquals(SurvivalStrike.FIRE, turn.strike)
        assertEquals(SurvivalPhase.WINDUP, turn.phase(0f))
        assertEquals(SurvivalPhase.CASTING, turn.phase(turn.castMs))
        assertEquals(40, turn.enemyHpAt(SurvivalPhase.CASTING))
        assertEquals(SurvivalPhase.STRIKE, turn.phase(turn.releaseMs))
        assertEquals(SurvivalPhase.STRIKE, turn.phase(turn.impactMs - 1f))
        assertEquals(40, turn.enemyHpAt(SurvivalPhase.STRIKE))
        assertEquals(SurvivalPhase.IMPACT, turn.phase(turn.impactMs.toFloat()))
        assertEquals(SurvivalPhase.IMPACT, turn.phase(turn.recoverMs - 1f))
        assertTrue(turn.takeCue(SurvivalCue.CONTACT))
        assertFalse(turn.takeCue(SurvivalCue.CONTACT))
        assertTrue(turn.takeCue(SurvivalCue.RELEASE))
        assertFalse(turn.takeCue(SurvivalCue.CONTACT))
        assertEquals(0, turn.enemyHpAt(SurvivalPhase.IMPACT))
        assertTrue(turn.enemyDefeated)
        assertEquals(SurvivalPhase.RECOVERY, turn.phase(turn.recoverMs.toFloat()))
        assertEquals(SurvivalPhase.DEFEAT, turn.phase(turn.durationMs - 1f))
        assertEquals(SurvivalPhase.COMPLETE, turn.phase(turn.durationMs.toFloat()))
        turn.elapsedMs = turn.durationMs - 1f
        assertFalse(turn.isComplete)
        turn.elapsedMs = turn.durationMs.toFloat()
        assertTrue(turn.isComplete)
    }

    @Test fun shieldAndDefeatUseServerHeartsAtTheirOwnImpact() {
        val before = session(round = 3, health = 1)
        val blocked = SurvivalTurn(before, before.copy(version = 2), feedback(false, SurvivalSkill.GUARD))
        val lost = SurvivalTurn(
            before, before.copy(version = 2, health = 0, status = SurvivalStatus.LOST), feedback(false),
        )

        assertEquals(SurvivalStrike.BREATH, blocked.strike)
        assertTrue(blocked.guarded)
        assertEquals(1, blocked.playerHpAt(SurvivalPhase.IMPACT))
        assertFalse(blocked.playerDefeated)
        assertEquals(1, lost.playerHpAt(SurvivalPhase.STRIKE))
        assertEquals(0, lost.playerHpAt(SurvivalPhase.IMPACT))
        assertTrue(lost.playerDefeated)
        assertEquals(SurvivalPhase.DEFEAT, lost.phase(lost.settleMs.toFloat()))
    }

    @Test fun regularEliteAndBossCounterWithDistinctTiming() {
        val turns = (1..3).map { wave ->
            val before = session(round = wave)
            SurvivalTurn(before, before.copy(health = 2), feedback(false))
        }
        assertEquals(listOf(SurvivalStrike.CHARGE, SurvivalStrike.LEAF, SurvivalStrike.BREATH), turns.map { it.strike })
        assertTrue(turns.zipWithNext().all { (first, second) -> first.impactMs < second.impactMs })
        assertTrue(turns.all { it.phase(it.releaseMs - 1f) == SurvivalPhase.WINDUP })
    }

    @Test fun healingShowsTheServerHeartAtContactEvenBeforeTheNextWave() {
        val before = session(round = 2, health = 2, enemyHealth = 20)
        val after = before.copy(round = 3, health = 3, enemyHealth = 80)
        val turn = SurvivalTurn(before, after, feedback(true).copy(healed = true))

        assertEquals(2, turn.playerHpAt(SurvivalPhase.STRIKE))
        assertEquals(3, turn.playerHpAt(SurvivalPhase.IMPACT))
        assertEquals(1, turn.healing)
        assertEquals(3, turn.nextRound)
    }

    @Test fun bossEnrageOccursAfterImpactAndBeforeTheNextQuestion() {
        val before = session(round = 3, enemyHealth = 60).copy(bossPhase = SurvivalBossPhase.NORMAL)
        val after = before.copy(enemyHealth = 40, bossPhase = SurvivalBossPhase.ENRAGED)
        val turn = SurvivalTurn(before, after, feedback(true).copy(bossEnraged = true))

        assertEquals(60, turn.enemyHpAt(SurvivalPhase.STRIKE))
        assertEquals(40, turn.enemyHpAt(SurvivalPhase.IMPACT))
        assertEquals(SurvivalPhase.RECOVERY, turn.phase(turn.settleMs - 1f))
        assertEquals(SurvivalPhase.ENRAGE, turn.phase(turn.settleMs.toFloat()))
        turn.elapsedMs = turn.durationMs - 1f
        assertFalse(turn.isComplete)
        assertEquals(SurvivalPhase.ENRAGE, turn.phase(turn.elapsedMs))
        turn.elapsedMs = turn.durationMs.toFloat()
        assertTrue(turn.isComplete)
        assertEquals(SurvivalPhase.COMPLETE, turn.phase(turn.elapsedMs))
    }

    @Test fun eachQuestionFormatCastsADifferentAttackOnTheSameServerDamage() {
        val base = session()
        val question = requireNotNull(base.question)
        val formats = listOf(question, question.copy(direction = "WORD")) +
            SurvivalChallenge.entries.map { question.copy(challenge = it) }
        val attacks = formats.map { format ->
            val turn = SurvivalTurn(base.copy(question = format), base.copy(enemyHealth = 60), feedback(true))
            assertEquals(20, turn.damage)
            turn.strike
        }
        assertEquals(formats.size, attacks.toSet().size)
    }

    private fun session(round: Int = 1, health: Int = 3, enemyHealth: Int = 80) = SurvivalSession(
        id = "session", version = 1, status = SurvivalStatus.ACTIVE, health = health, round = round,
        xp = 0, streak = 0, correct = 0, incorrect = 0, bestStreak = 0, practiced = 0,
        enemyHealth = enemyHealth, question = SurvivalQuestion("q1", "MEANING", "word", emptyList()),
        missed = emptyList(), remainingWords = 12, reviewSize = 0, stage = 1, sourceSize = 12,
        seenCount = 0, activityDay = null,
    )

    private fun feedback(correct: Boolean, skill: SurvivalSkill? = null) = SurvivalFeedback(
        selected = 0, correct = correct, correctIndex = 0, healed = false, answer = "từ", skillTriggered = skill,
        damage = if (correct) 20 else 0,
    )
}
