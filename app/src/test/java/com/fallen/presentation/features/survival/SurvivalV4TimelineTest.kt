package com.fallen.presentation.features.survival

import com.fallen.R
import com.fallen.domain.model.SurvivalMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.fallen.domain.model.V4Status
import com.fallen.domain.model.V4Encounter
import com.fallen.domain.model.V4TurnEvent
import com.fallen.domain.model.V4Run

class SurvivalV4TimelineTest {
    @Test fun normalPacingLeavesMoreTimeForCombatAndTravel() {
        assertEquals(1475, SurvivalMotion.NORMAL.survivalV4BattleDuration(V4UltimateAnimation.duration))
    }

    @Test fun keepsDamageVisibleAfterTheBeatWithoutMovingTheNextImpact() {
        val run = V4Run(
            id = "pace", version = 1, status = V4Status.BATTLE, encounter = V4Encounter(1, 1, "MUSHROOM", "FOREST"),
            heroHp = 100.0, heroMaxHp = 100.0, energy = 2, maxEnergy = 5, tokens = 0, wins = 0,
            answers = 0, correct = 0, rest = false, restRewards = null, upgrades = emptyList(), draft = null,
            combat = null, question = null, reviewQuestion = false, feedback = null,
        )
        val beats = survivalV4Beats(
            listOf(event("MainAttackSuccess", damage = 20.0), event("EnemyIntentResolve", kind = "ATTACK", amount = 6.0)),
            enemyDefeated = false, heroDefeated = false,
        )
        val (attack, reply) = beats
        val playback = V4Playback(run, run, beats)
        assertEquals(null, playback.damageBeatAt(attack.hitsAt - 1))
        assertEquals(attack, playback.damageBeatAt(attack.hitsAt))
        assertEquals(attack, playback.damageBeatAt(reply.startsAt))
        assertEquals(150, SurvivalMotion.NORMAL.survivalV4BattleDuration(attack.damageLabelEndsAt - attack.endsAt))
        assertEquals(null, playback.damageBeatAt(attack.damageLabelEndsAt))
        assertEquals(reply, playback.damageBeatAt(reply.hitsAt))
        assertEquals(reply, playback.damageBeatAt(playback.durationWithDamage - 1))
        assertEquals(null, playback.damageBeatAt(playback.durationWithDamage))
    }

    @Test fun appliesHealthChangesOnlyWhenEachServerImpactLands() {
        val timeline = survivalV4Beats(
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
        assertEquals(V4BeatKind.HERO_ATTACK, attack.kind)
        assertEquals(V4BeatKind.ENEMY_ATTACK, retaliation.kind)
        val before = V4Vitals(100.0, 40.0)
        assertEquals(before, timeline.vitalsAt(attack.hitsAt - 1, before))
        assertEquals(V4Vitals(100.0, 16.0), timeline.vitalsAt(attack.hitsAt, before))
        assertEquals(V4Vitals(94.0, 16.0), timeline.vitalsAt(retaliation.hitsAt, before))
        assertEquals(V4Vitals(94.0, 13.0), timeline.vitalsAt(burn.hitsAt, before))
    }

    @Test fun guardPrecedesTheCounterAndDefeatWithoutCreatingAnotherAttack() {
        val timeline = survivalV4Beats(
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
        assertEquals(V4BeatKind.COUNTER, counter.kind)
        assertEquals(V4BeatKind.DEFEAT, defeat.kind)
        assertEquals(counter.endsAt, defeat.startsAt)
        val before = V4Vitals(11.0, 4.0)
        assertEquals(V4Vitals(9.0, 4.0), timeline.vitalsAt(counter.hitsAt - 1, before))
        assertEquals(V4Vitals(9.0, 0.0), timeline.vitalsAt(defeat.startsAt, before))
    }

    @Test fun wrongAnswerPlaysOnlyTheAnnouncedIntentAndHeroDefeat() {
        val timeline = survivalV4Beats(
            listOf(event("AnswerIncorrect"), event("EnemyIntentResolve", kind = "ATTACK", amount = 7.0)),
            enemyDefeated = false,
            heroDefeated = true,
        )
        assertEquals(listOf(V4BeatKind.ENEMY_ATTACK, V4BeatKind.DEFEAT), timeline.map { it.kind })
        assertEquals(V4Vitals(0.0, 16.0), timeline.vitalsAt(timeline.last().startsAt, V4Vitals(7.0, 16.0)))
    }

    @Test fun travelsOnlyAfterDefeatingAnEnemyWhenTheJourneyContinues() {
        val events = listOf(event("MainAttackSuccess", damage = 20.0))
        val timeline = survivalV4Beats(events, enemyDefeated = true, heroDefeated = false, journeyContinues = true)
        val (attack, defeat, travel) = timeline
        assertEquals(V4BeatKind.TRAVEL, travel.kind)
        assertEquals(V4BeatKind.DEFEAT, defeat.kind)
        assertEquals(attack.endsAt, defeat.startsAt)
        assertEquals(defeat.endsAt, travel.startsAt)
        assertEquals(600, SurvivalMotion.NORMAL.survivalV4BattleDuration(travel.duration))
        assertEquals(312, SurvivalMotion.FAST.survivalV4BattleDuration(travel.duration))
        assertEquals(0, SurvivalMotion.REDUCED.survivalV4BattleDuration(travel.duration))
        val before = V4Vitals(11.0, 20.0)
        assertEquals(timeline.vitalsAt(defeat.startsAt, before), timeline.vitalsAt(travel.endsAt, before))
        val finalVictory = survivalV4Beats(events, enemyDefeated = true, heroDefeated = false)
        assertEquals(V4BeatKind.DEFEAT, finalVictory.last().kind)
    }

    @Test fun shieldAndHpMoveSeparatelyAndAPassiveBlockPlaysTheShieldSound() {
        val timeline = survivalV4Beats(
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
        val before = V4Vitals(100.0, 26.0, enemyShield = 8.0)
        assertEquals(before, timeline.vitalsAt(attack.hitsAt - 1, before))
        assertEquals(V4Vitals(100.0, 14.0), timeline.vitalsAt(attack.hitsAt, before))
        assertEquals(V4Vitals(100.0, 14.0, 10.0), timeline.vitalsAt(retaliation.hitsAt - 1, before))
        assertEquals(V4Vitals(100.0, 14.0, 4.0), timeline.vitalsAt(retaliation.hitsAt, before))
        val sounds = survivalV4SoundCues(timeline, V4Status.BATTLE, correct = true, animate = true)
        assertEquals(V4SoundCue(retaliation.hitsAt, R.raw.survival_shield), sounds.last())
    }

    @Test fun enemyIntentCreatesAShieldBeforeBurnDamagesIt() {
        val timeline = survivalV4Beats(
            listOf(
                event("EnemyIntentResolve", kind = "SHIELD", amount = 6.0),
                event("StatusTick", shieldDamage = 3.0),
            ),
            enemyDefeated = false,
            heroDefeated = false,
        )
        val (intent, burn) = timeline
        val before = V4Vitals(100.0, 20.0)
        assertEquals(before, timeline.vitalsAt(intent.hitsAt - 1, before))
        assertEquals(before.copy(enemyShield = 6.0), timeline.vitalsAt(intent.hitsAt, before))
        assertEquals(before.copy(enemyShield = 3.0), timeline.vitalsAt(burn.hitsAt, before))
    }

    @Test fun victoryRestoresOnlyTheHealthConfirmedByTheServer() {
        val timeline = survivalV4Beats(
            listOf(event("MainAttackSuccess", damage = 20.0), event("HpRestored", amount = 6.0)),
            enemyDefeated = true,
            heroDefeated = false,
        )
        val (strike, defeat) = timeline
        val before = V4Vitals(94.0, 20.0)
        assertEquals(V4Vitals(94.0, 0.0), timeline.vitalsAt(strike.hitsAt, before))
        assertEquals(V4Vitals(94.0, 0.0), timeline.vitalsAt(defeat.startsAt - 1, before))
        assertEquals(V4Vitals(100.0, 0.0), timeline.vitalsAt(defeat.startsAt, before))
        assertEquals(V4Vitals(100.0, 0.0), timeline.vitalsAt(defeat.endsAt, before))
    }

    @Test fun displaysCastEnergyBeforeTheAnnouncedDrain() {
        val events = listOf(
            event("MainAttackSuccess", damage = 20.0),
            event("EnergyGained", amount = 1.0),
            event("EnemyIntentResolve", kind = "DRAIN", amount = 2.0),
        )
        val (attack, drain) = survivalV4Beats(events, enemyDefeated = false, heroDefeated = false)
        assertEquals(
            listOf(V4EnergyChange(attack.hitsAt, 2), V4EnergyChange(drain.hitsAt, -2)),
            survivalV4EnergyChanges(events, listOf(attack, drain), confirmedDelta = 0),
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
        val beats = survivalV4Beats(events, enemyDefeated = false, heroDefeated = false)
        val retaliation = beats.first()
        assertEquals(
            listOf(V4EnergyChange(retaliation.startsAt, -1), V4EnergyChange(retaliation.hitsAt, 1)),
            survivalV4EnergyChanges(events, beats, confirmedDelta = 0),
        )
    }

    @Test fun wrongGuardOnlyDisplaysTheDrainReportedByTheServer() {
        val events = listOf(event("AnswerIncorrect"), event("EnemyIntentResolve", kind = "DRAIN", amount = 1.0))
        val beats = survivalV4Beats(events, enemyDefeated = false, heroDefeated = false)
        assertEquals(
            listOf(V4EnergyChange(beats.single().hitsAt, -1)),
            survivalV4EnergyChanges(events, beats, confirmedDelta = -1),
        )
    }

    @Test fun fillsEnergyBeforeTheUltimateAndUpdatesHealthAtImpact() {
        val events = listOf(
            event("MainAttackSuccess", damage = 20.0),
            event("ActionEnergyGained", amount = 1.0),
            event("UltimateCast", amount = 5.0, damage = 30.0),
        )
        val beats = survivalV4Beats(events, enemyDefeated = false, heroDefeated = false)
        val (attack, ultimate) = beats
        val initial = V4Vitals(100.0, 60.0, energy = 4)
        assertEquals(V4BeatKind.ULTIMATE, ultimate.kind)
        assertEquals(5, V4UltimateAnimation.frameAt(ultimate.impact - 1))
        assertEquals(6, V4UltimateAnimation.frameAt(ultimate.impact))
        assertEquals(11, V4UltimateAnimation.frameAt(ultimate.duration - 1))
        assertEquals(
            listOf(V4EnergyChange(attack.hitsAt, 1), V4EnergyChange(ultimate.startsAt, -5)),
            survivalV4EnergyChanges(events, beats, confirmedDelta = -4),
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
        val beats = survivalV4Beats(events, enemyDefeated = false, heroDefeated = false)
        val (retaliation, counter, ultimate) = beats
        assertEquals(V4BeatKind.COUNTER, counter.kind)
        assertEquals(V4BeatKind.ULTIMATE, ultimate.kind)
        assertEquals(
            listOf(V4EnergyChange(retaliation.hitsAt, 1), V4EnergyChange(ultimate.startsAt, -5)),
            survivalV4EnergyChanges(events, beats, confirmedDelta = -4),
        )
    }

    @Test fun combatSoundsFollowWindupGuardCounterAndDefeat() {
        val timeline = survivalV4Beats(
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
                V4SoundCue(retaliation.startsAt, R.raw.survival_projectile),
                V4SoundCue(retaliation.hitsAt, R.raw.survival_shield),
                V4SoundCue(counter.hitsAt, R.raw.survival_strike),
                V4SoundCue(defeat.hitsAt, R.raw.survival_vanish),
            ),
            survivalV4SoundCues(timeline, V4Status.CHECKPOINT, correct = true, animate = true),
        )
    }

    @Test fun withoutAnimationOnlyPlaysTheConfirmedResult() {
        val timeline = survivalV4Beats(
            listOf(event("MainAttackSuccess", damage = 20.0)),
            enemyDefeated = true,
            heroDefeated = false,
        )
        assertEquals(
            listOf(V4SoundCue(0, R.raw.survival_victory)),
            survivalV4SoundCues(timeline, V4Status.WON, correct = true, animate = false),
        )
        assertEquals(
            listOf(V4SoundCue(0, R.raw.survival_defeat)),
            survivalV4SoundCues(emptyList(), V4Status.LOST, correct = false, animate = false),
        )
        assertEquals(
            listOf(V4SoundCue(0, R.raw.survival_wrong)),
            survivalV4SoundCues(emptyList(), V4Status.BATTLE, correct = false, animate = false),
        )
    }

    @Test fun finalVictoryCelebratesAfterTheEnemyFalls() {
        val timeline = survivalV4Beats(
            listOf(event("MainAttackSuccess", damage = 20.0)),
            enemyDefeated = true,
            heroDefeated = false,
            journeyWon = true,
        )
        val (_, defeat, settle, celebration) = timeline
        assertEquals(V4BeatKind.DEFEAT, defeat.kind)
        assertEquals(V4BeatKind.BOSS_SETTLE, settle.kind)
        assertEquals(V4BeatKind.VICTORY, celebration.kind)
        assertEquals(defeat.endsAt, settle.startsAt)
        assertEquals(settle.endsAt, celebration.startsAt)
        val cues = survivalV4SoundCues(timeline, V4Status.WON, correct = true, animate = true)
        assertEquals(V4SoundCue(defeat.startsAt, R.raw.survival_vanish), cues[cues.lastIndex - 1])
        assertEquals(V4SoundCue(celebration.startsAt, R.raw.survival_victory), cues.last())
    }

    @Test fun enemyDrainHasItsOwnSoundAtTheIntentResolution() {
        val timeline = survivalV4Beats(
            listOf(event("EnemyIntentResolve", kind = "DRAIN", amount = 1.0)),
            enemyDefeated = false,
            heroDefeated = false,
        )
        assertEquals(
            listOf(V4SoundCue(timeline.single().hitsAt, R.raw.survival_drain)),
            survivalV4SoundCues(timeline, V4Status.BATTLE, correct = false, animate = true),
        )
    }

    private fun event(type: String, kind: String? = null, amount: Double = 0.0, damage: Double = 0.0, shieldDamage: Double = 0.0) =
        V4TurnEvent(type, kind, null, amount, damage, shieldDamage)
}
