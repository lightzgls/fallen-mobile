package com.fallen.presentation.features.survival

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.MotionDurationScale
import com.fallen.R
import com.fallen.domain.model.SurvivalEncounter
import com.fallen.domain.model.SurvivalMotion
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.domain.model.SurvivalTurnEvent
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hands out a frame every 10 ms of simulated time. */
private class FrameClock : MonotonicFrameClock {
    private var frames = 0L
    val elapsedMs get() = (frames - 1) * 10

    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(frames++ * 10_000_000)
}

class SurvivalTimelineTest {
    @Test fun battlePaceIgnoresAFasterSystemAnimatorScale() {
        val halfScale = object : MotionDurationScale { override val scaleFactor = .5f }
        fun playedMs(pace: CoroutineContext): Long = runBlocking {
            val clock = FrameClock()
            withContext(clock + halfScale) {
                withContext(pace) { Animatable(0f).animateTo(1f, tween(1000, easing = LinearEasing)) }
            }
            clock.elapsedMs
        }
        assertEquals(500L, playedMs(EmptyCoroutineContext))
        assertEquals(1000L, playedMs(BattlePace))
    }

    @Test fun normalPacingLeavesMoreTimeForCombatAndTravel() {
        assertEquals(1475, SurvivalMotion.NORMAL.survivalBattleDuration(SurvivalUltimateAnimation.duration))
    }

    @Test fun keepsDamageVisibleAfterTheBeatWithoutMovingTheNextImpact() {
        val run = SurvivalRun(
            id = "pace", version = 1, status = SurvivalStatus.BATTLE, encounter = SurvivalEncounter(1, 1, "MUSHROOM", "FOREST"),
            heroHp = 100.0, heroMaxHp = 100.0, energy = 2, maxEnergy = 5, tokens = 0, wins = 0,
            answers = 0, correct = 0, rest = false, restRewards = null, upgrades = emptyList(), draft = null,
            combat = null, question = null, reviewQuestion = false, feedback = null,
        )
        val beats = survivalBeats(
            listOf(event("MainAttackSuccess", damage = 20.0), event("EnemyIntentResolve", kind = "ATTACK", amount = 6.0)),
            enemyDefeated = false, heroDefeated = false,
        )
        val (attack, reply) = beats
        val playback = SurvivalPlayback(run, run, beats)
        assertEquals(null, playback.damageBeatAt(attack.hitsAt - 1))
        assertEquals(attack, playback.damageBeatAt(attack.hitsAt))
        assertEquals(attack, playback.damageBeatAt(reply.startsAt))
        assertEquals(150, SurvivalMotion.NORMAL.survivalBattleDuration(attack.damageLabelEndsAt - attack.endsAt))
        assertEquals(null, playback.damageBeatAt(attack.damageLabelEndsAt))
        assertEquals(reply, playback.damageBeatAt(reply.hitsAt))
        assertEquals(reply, playback.damageBeatAt(playback.durationWithDamage - 1))
        assertEquals(null, playback.damageBeatAt(playback.durationWithDamage))
    }

    @Test fun appliesHealthChangesOnlyWhenEachServerImpactLands() {
        val timeline = survivalBeats(
            listOf(
                event("MainAttackSuccess", damage = 20.0),
                event("BonusHit", damage = 4.0),
                event("EnemyIntentResolve", kind = "ATTACK", amount = 6.0),
                event("StatusTick", damage = 3.0),
            ),
            enemyDefeated = false,
            heroDefeated = false,
        )
        val (attack, retaliation, burn) = timeline
        assertEquals(SurvivalBeatKind.HERO_ATTACK, attack.kind)
        assertEquals(SurvivalBeatKind.ENEMY_ATTACK, retaliation.kind)
        val before = SurvivalVitals(100.0, 40.0)
        assertEquals(before, timeline.vitalsAt(attack.hitsAt - 1, before))
        assertEquals(SurvivalVitals(100.0, 16.0), timeline.vitalsAt(attack.hitsAt, before))
        assertEquals(SurvivalVitals(94.0, 16.0), timeline.vitalsAt(retaliation.hitsAt, before))
        assertEquals(SurvivalVitals(94.0, 13.0), timeline.vitalsAt(burn.hitsAt, before))
    }

    @Test fun guardPrecedesTheCounterAndDefeatWithoutCreatingAnotherAttack() {
        val timeline = survivalBeats(
            listOf(
                event("GuardCastSuccess"),
                event("EnemyIntentResolve", kind = "ATTACK", amount = 2.0),
                event("CounterHit", damage = 4.0),
            ),
            enemyDefeated = true,
            heroDefeated = false,
        )
        val (retaliation, counter, defeat) = timeline
        assertTrue(retaliation.guarded)
        assertEquals(SurvivalBeatKind.COUNTER, counter.kind)
        assertEquals(SurvivalBeatKind.DEFEAT, defeat.kind)
        assertEquals(counter.endsAt, defeat.startsAt)
        val before = SurvivalVitals(11.0, 4.0)
        assertEquals(SurvivalVitals(9.0, 4.0), timeline.vitalsAt(counter.hitsAt - 1, before))
        assertEquals(SurvivalVitals(9.0, 0.0), timeline.vitalsAt(defeat.startsAt, before))
    }

    @Test fun wrongAnswerPlaysOnlyTheAnnouncedIntentAndHeroDefeat() {
        val timeline = survivalBeats(
            listOf(event("AnswerIncorrect"), event("EnemyIntentResolve", kind = "ATTACK", amount = 7.0)),
            enemyDefeated = false,
            heroDefeated = true,
        )
        assertEquals(listOf(SurvivalBeatKind.ENEMY_ATTACK, SurvivalBeatKind.DEFEAT), timeline.map { it.kind })
        assertEquals(SurvivalVitals(0.0, 16.0), timeline.vitalsAt(timeline.last().startsAt, SurvivalVitals(7.0, 16.0)))
    }

    @Test fun travelsOnlyAfterDefeatingAnEnemyWhenTheJourneyContinues() {
        val events = listOf(event("MainAttackSuccess", damage = 20.0))
        val timeline = survivalBeats(events, enemyDefeated = true, heroDefeated = false, journeyContinues = true)
        val (attack, defeat, travel) = timeline
        assertEquals(SurvivalBeatKind.TRAVEL, travel.kind)
        assertEquals(SurvivalBeatKind.DEFEAT, defeat.kind)
        assertEquals(attack.endsAt, defeat.startsAt)
        assertEquals(defeat.endsAt, travel.startsAt)
        assertEquals(600, SurvivalMotion.NORMAL.survivalBattleDuration(travel.duration))
        assertEquals(0, SurvivalMotion.REDUCED.survivalBattleDuration(travel.duration))
        val before = SurvivalVitals(11.0, 20.0)
        assertEquals(timeline.vitalsAt(defeat.startsAt, before), timeline.vitalsAt(travel.endsAt, before))
        val finalVictory = survivalBeats(events, enemyDefeated = true, heroDefeated = false)
        assertEquals(SurvivalBeatKind.DEFEAT, finalVictory.last().kind)
    }

    @Test fun shieldAndHpMoveSeparatelyAndAPassiveBlockPlaysTheShieldSound() {
        val timeline = survivalBeats(
            listOf(
                event("MainAttackSuccess", damage = 12.0, shieldDamage = 8.0),
                event("ShieldGranted", amount = 10.0),
                event("EnemyIntentResolve", kind = "ATTACK", shieldDamage = 6.0),
                event("BlockSuccess", amount = 6.0),
            ),
            enemyDefeated = false,
            heroDefeated = false,
        )
        val (attack, retaliation) = timeline
        val before = SurvivalVitals(100.0, 26.0, enemyShield = 8.0)
        assertEquals(before, timeline.vitalsAt(attack.hitsAt - 1, before))
        assertEquals(SurvivalVitals(100.0, 14.0), timeline.vitalsAt(attack.hitsAt, before))
        assertEquals(SurvivalVitals(100.0, 14.0, 10.0), timeline.vitalsAt(retaliation.hitsAt - 1, before))
        assertEquals(SurvivalVitals(100.0, 14.0, 4.0), timeline.vitalsAt(retaliation.hitsAt, before))
        val sounds = survivalSoundCues(timeline, SurvivalStatus.BATTLE, correct = true, animate = true)
        assertEquals(SurvivalSoundCue(retaliation.hitsAt, R.raw.survival_shield), sounds.last())
    }

    @Test fun enemyIntentCreatesAShieldBeforeBurnDamagesIt() {
        val timeline = survivalBeats(
            listOf(
                event("EnemyIntentResolve", kind = "SHIELD", amount = 6.0),
                event("StatusTick", shieldDamage = 3.0),
            ),
            enemyDefeated = false,
            heroDefeated = false,
        )
        val (intent, burn) = timeline
        val before = SurvivalVitals(100.0, 20.0)
        assertEquals(before, timeline.vitalsAt(intent.hitsAt - 1, before))
        assertEquals(before.copy(enemyShield = 6.0), timeline.vitalsAt(intent.hitsAt, before))
        assertEquals(before.copy(enemyShield = 3.0), timeline.vitalsAt(burn.hitsAt, before))
    }

    @Test fun victoryRestoresOnlyTheHealthConfirmedByTheServer() {
        val timeline = survivalBeats(
            listOf(event("MainAttackSuccess", damage = 20.0), event("HpRestored", amount = 6.0)),
            enemyDefeated = true,
            heroDefeated = false,
        )
        val (strike, defeat) = timeline
        val before = SurvivalVitals(94.0, 20.0)
        assertEquals(SurvivalVitals(94.0, 0.0), timeline.vitalsAt(strike.hitsAt, before))
        assertEquals(SurvivalVitals(94.0, 0.0), timeline.vitalsAt(defeat.startsAt - 1, before))
        assertEquals(SurvivalVitals(100.0, 0.0), timeline.vitalsAt(defeat.startsAt, before))
        assertEquals(SurvivalVitals(100.0, 0.0), timeline.vitalsAt(defeat.endsAt, before))
    }

    @Test fun displaysCastEnergyBeforeTheAnnouncedDrain() {
        val events = listOf(
            event("MainAttackSuccess", damage = 20.0),
            event("EnergyGained", amount = 1.0),
            event("EnemyIntentResolve", kind = "DRAIN", amount = 2.0),
        )
        val (attack, drain) = survivalBeats(events, enemyDefeated = false, heroDefeated = false)
        assertEquals(
            listOf(SurvivalEnergyChange(attack.hitsAt, 2), SurvivalEnergyChange(drain.hitsAt, -2)),
            survivalEnergyChanges(events, listOf(attack, drain), confirmedDelta = 0),
        )
    }

    @Test fun displaysGuardCostBeforeTheEnergyReturnedAtContact() {
        val events = listOf(
            event("GuardCastSuccess"),
            event("EnemyIntentResolve", kind = "ATTACK"),
            event("BlockSuccess", amount = 6.0),
            event("EnergyGained", amount = 1.0),
            event("CounterHit", damage = 3.0),
        )
        val beats = survivalBeats(events, enemyDefeated = false, heroDefeated = false)
        val retaliation = beats.first()
        assertEquals(
            listOf(SurvivalEnergyChange(retaliation.startsAt, -1), SurvivalEnergyChange(retaliation.hitsAt, 1)),
            survivalEnergyChanges(events, beats, confirmedDelta = 0),
        )
    }

    @Test fun wrongGuardOnlyDisplaysTheDrainReportedByTheServer() {
        val events = listOf(event("AnswerIncorrect"), event("EnemyIntentResolve", kind = "DRAIN", amount = 1.0))
        val beats = survivalBeats(events, enemyDefeated = false, heroDefeated = false)
        assertEquals(
            listOf(SurvivalEnergyChange(beats.single().hitsAt, -1)),
            survivalEnergyChanges(events, beats, confirmedDelta = -1),
        )
    }

    @Test fun fillsEnergyBeforeTheUltimateAndUpdatesHealthAtImpact() {
        val events = listOf(
            event("MainAttackSuccess", damage = 20.0),
            event("ActionEnergyGained", amount = 1.0),
            event("UltimateCast", amount = 5.0, damage = 30.0),
        )
        val beats = survivalBeats(events, enemyDefeated = false, heroDefeated = false)
        val (attack, ultimate) = beats
        val initial = SurvivalVitals(100.0, 60.0, energy = 4)
        assertEquals(SurvivalBeatKind.ULTIMATE, ultimate.kind)
        assertEquals(5, SurvivalUltimateAnimation.frameAt(ultimate.impact - 1))
        assertEquals(6, SurvivalUltimateAnimation.frameAt(ultimate.impact))
        assertEquals(11, SurvivalUltimateAnimation.frameAt(ultimate.duration - 1))
        assertEquals(
            listOf(SurvivalEnergyChange(attack.hitsAt, 1), SurvivalEnergyChange(ultimate.startsAt, -5)),
            survivalEnergyChanges(events, beats, confirmedDelta = -4),
        )
        assertEquals(40.0, beats.vitalsAt(ultimate.hitsAt - 1, initial).enemyHp, 0.0)
        assertEquals(10.0, beats.vitalsAt(ultimate.hitsAt, initial).enemyHp, 0.0)
    }

    @Test fun guardGainsEnergyAtContactAndUltimateFollowsTheCounter() {
        val events = listOf(
            event("GuardCastSuccess"),
            event("EnemyIntentResolve", kind = "ATTACK", amount = 2.0),
            event("ActionEnergyGained", amount = 1.0),
            event("CounterHit", damage = 3.0),
            event("UltimateCast", amount = 5.0, damage = 30.0),
        )
        val beats = survivalBeats(events, enemyDefeated = false, heroDefeated = false)
        val (retaliation, counter, ultimate) = beats
        assertEquals(SurvivalBeatKind.COUNTER, counter.kind)
        assertEquals(SurvivalBeatKind.ULTIMATE, ultimate.kind)
        assertEquals(
            listOf(SurvivalEnergyChange(retaliation.hitsAt, 1), SurvivalEnergyChange(ultimate.startsAt, -5)),
            survivalEnergyChanges(events, beats, confirmedDelta = -4),
        )
    }

    @Test fun combatSoundsFollowWindupGuardCounterAndDefeat() {
        val timeline = survivalBeats(
            listOf(
                event("GuardCastSuccess"),
                event("EnemyIntentResolve", kind = "ATTACK", amount = 2.0),
                event("CounterHit", damage = 4.0),
            ),
            enemyDefeated = true,
            heroDefeated = false,
        )
        val (retaliation, counter, defeat) = timeline
        assertEquals(
            listOf(
                SurvivalSoundCue(retaliation.startsAt, R.raw.survival_projectile),
                SurvivalSoundCue(retaliation.hitsAt, R.raw.survival_shield),
                SurvivalSoundCue(counter.hitsAt, R.raw.survival_strike),
                SurvivalSoundCue(defeat.hitsAt, R.raw.survival_vanish),
            ),
            survivalSoundCues(timeline, SurvivalStatus.CHECKPOINT, correct = true, animate = true),
        )
    }

    @Test fun withoutAnimationOnlyPlaysTheConfirmedResult() {
        val timeline = survivalBeats(
            listOf(event("MainAttackSuccess", damage = 20.0)),
            enemyDefeated = true,
            heroDefeated = false,
        )
        assertEquals(
            listOf(SurvivalSoundCue(0, R.raw.survival_victory)),
            survivalSoundCues(timeline, SurvivalStatus.WON, correct = true, animate = false),
        )
        assertEquals(
            listOf(SurvivalSoundCue(0, R.raw.survival_defeat)),
            survivalSoundCues(emptyList(), SurvivalStatus.LOST, correct = false, animate = false),
        )
        assertEquals(
            listOf(SurvivalSoundCue(0, R.raw.survival_wrong)),
            survivalSoundCues(emptyList(), SurvivalStatus.BATTLE, correct = false, animate = false),
        )
    }

    @Test fun finalVictoryCelebratesAfterTheEnemyFalls() {
        val timeline = survivalBeats(
            listOf(event("MainAttackSuccess", damage = 20.0)),
            enemyDefeated = true,
            heroDefeated = false,
            journeyWon = true,
        )
        val (_, defeat, settle, celebration) = timeline
        assertEquals(SurvivalBeatKind.DEFEAT, defeat.kind)
        assertEquals(SurvivalBeatKind.BOSS_SETTLE, settle.kind)
        assertEquals(SurvivalBeatKind.VICTORY, celebration.kind)
        assertEquals(defeat.endsAt, settle.startsAt)
        assertEquals(settle.endsAt, celebration.startsAt)
        val cues = survivalSoundCues(timeline, SurvivalStatus.WON, correct = true, animate = true)
        assertEquals(SurvivalSoundCue(defeat.startsAt, R.raw.survival_vanish), cues[cues.lastIndex - 1])
        assertEquals(SurvivalSoundCue(celebration.startsAt, R.raw.survival_victory), cues.last())
    }

    @Test fun enemyDrainHasItsOwnSoundAtTheIntentResolution() {
        val timeline = survivalBeats(
            listOf(event("EnemyIntentResolve", kind = "DRAIN", amount = 1.0)),
            enemyDefeated = false,
            heroDefeated = false,
        )
        assertEquals(
            listOf(SurvivalSoundCue(timeline.single().hitsAt, R.raw.survival_drain)),
            survivalSoundCues(timeline, SurvivalStatus.BATTLE, correct = false, animate = true),
        )
    }

    private fun event(type: String, kind: String? = null, amount: Double = 0.0, damage: Double = 0.0, shieldDamage: Double = 0.0) =
        SurvivalTurnEvent(type, kind, null, amount, damage, shieldDamage)
}
