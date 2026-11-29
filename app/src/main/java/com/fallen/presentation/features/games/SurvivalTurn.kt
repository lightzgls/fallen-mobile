package com.fallen.presentation.features.games

internal enum class SurvivalPhase { READY, WINDUP, CASTING, STRIKE, IMPACT, RECOVERY, ENRAGE, DEFEAT, COMPLETE }
internal enum class SurvivalCue { ANSWER, CAST, RELEASE, CONTACT, CHARGE, DRAIN, SCENE, RESULT }

internal sealed interface SurvivalAnswerState {
    data object Ready : SurvivalAnswerState
    data class Submitting(val choice: Int?, val commandId: String) : SurvivalAnswerState
    data class Playing(val turn: SurvivalTurn) : SurvivalAnswerState
}

internal enum class SurvivalStrike(val travelMs: Int) {
    GLYPH(145), TRANSLATE(160), GAP(125), RECALL(170), SPELL(180), SYNONYM(165), FIRE(178),
    LEAF(195), CHARGE(155), BREATH(215), WARD(105), FRENZY(185),
}

internal class SurvivalTurn(
    val before: SurvivalSession,
    val after: SurvivalSession,
    val feedback: SurvivalFeedback,
) {
    var elapsedMs = 0f
    private val playedCues = mutableSetOf<SurvivalCue>()

    fun takeCue(cue: SurvivalCue) = playedCues.add(cue)

    val guarded = feedback.blocked || feedback.skillTriggered == SurvivalSkill.GUARD
    val healthLost = feedback.healthLost ?: if (!feedback.correct && !guarded && !feedback.relaxedSave && before.reviewSize == 0) 1 else 0
    val enemyHp = if (before.round == after.round) after.enemyHealth else 0
    val damage = feedback.damage
    val healing = (after.health - before.health).coerceAtLeast(0)
    val heavyImpact = damage > before.baseDamage || feedback.energyLost > 0 || feedback.shieldBroken
    val energyGained = if (before.combat != null && after.combat != null) {
        (after.combat.energy - before.combat.energy).coerceAtLeast(0)
    } else 0
    val comboMilestone = feedback.correct && after.streak > before.streak &&
        (after.streak % 3 == 0 || feedback.comboShield)
    val enemyDefeated = feedback.correct && enemyHp == 0 && before.reviewSize == 0
    val nextRound = after.round.takeIf { enemyDefeated && it == before.round + 1 && after.status == SurvivalStatus.ACTIVE }
    val gameOver = after.status == SurvivalStatus.LOST
    val playerDefeated = gameOver && after.health == 0
    val victorious = after.status == SurvivalStatus.WON
    val bossEnraged = feedback.bossEnraged && !victorious && !gameOver
    val strike = when {
        !feedback.correct && feedback.intent != null -> when (feedback.intent) {
            SurvivalIntent.CHARGE -> SurvivalStrike.CHARGE
            SurvivalIntent.LEAF -> SurvivalStrike.LEAF
            SurvivalIntent.WARD -> SurvivalStrike.WARD
            SurvivalIntent.BREATH -> SurvivalStrike.BREATH
            SurvivalIntent.FRENZY -> SurvivalStrike.FRENZY
        }
        !feedback.correct && before.round == 3 -> SurvivalStrike.BREATH
        !feedback.correct && before.round == 2 -> SurvivalStrike.LEAF
        !feedback.correct -> SurvivalStrike.CHARGE
        feedback.skillTriggered == SurvivalSkill.FIRE -> SurvivalStrike.FIRE
        before.question?.challenge == SurvivalChallenge.SPELLING -> SurvivalStrike.SPELL
        before.question?.challenge == SurvivalChallenge.LISTEN -> SurvivalStrike.RECALL
        before.question?.challenge == SurvivalChallenge.BLANK -> SurvivalStrike.GAP
        before.question?.challenge == SurvivalChallenge.SYNONYM -> SurvivalStrike.SYNONYM
        before.question?.direction == "WORD" -> SurvivalStrike.TRANSLATE
        else -> SurvivalStrike.GLYPH
    }
    val castWord = feedback.castWord?.takeIf { feedback.correct && before.reviewSize == 0 }
    val castMs = 155f
    val releaseMs = when {
        feedback.correct -> castMs + if (castWord != null) 175f else 130f
        strike == SurvivalStrike.FRENZY || strike == SurvivalStrike.BREATH -> 235f
        strike == SurvivalStrike.LEAF -> 205f
        else -> 175f
    }
    val impactMs = releaseMs.toInt() + strike.travelMs
    val recoverMs = impactMs + if (heavyImpact) 66 else 48
    val settleMs = impactMs + if (before.round == 3) 340 else 295
    val durationMs = settleMs + when {
        bossEnraged -> 900
        enemyDefeated || gameOver -> 430
        else -> 100
    }
    val isComplete: Boolean get() = elapsedMs >= durationMs

    fun playerHpAt(phase: SurvivalPhase) =
        if (phase < SurvivalPhase.IMPACT) before.health else after.health

    fun enemyHpAt(phase: SurvivalPhase) =
        if (phase < SurvivalPhase.IMPACT) before.enemyHealth else enemyHp

    fun phase(elapsedMs: Float): SurvivalPhase = when {
        elapsedMs >= durationMs -> SurvivalPhase.COMPLETE
        elapsedMs >= settleMs && (enemyDefeated || gameOver) -> SurvivalPhase.DEFEAT
        elapsedMs >= settleMs && bossEnraged -> SurvivalPhase.ENRAGE
        elapsedMs >= recoverMs -> SurvivalPhase.RECOVERY
        elapsedMs >= impactMs -> SurvivalPhase.IMPACT
        elapsedMs >= releaseMs -> SurvivalPhase.STRIKE
        feedback.correct && elapsedMs >= castMs -> SurvivalPhase.CASTING
        else -> SurvivalPhase.WINDUP
    }

}
