package com.fallen.presentation.features.survival

import androidx.compose.ui.MotionDurationScale
import com.fallen.R
import com.fallen.domain.model.SurvivalAction
import com.fallen.domain.model.SurvivalChallenge
import com.fallen.domain.model.SurvivalMotion
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.domain.model.SurvivalTurnEvent
import kotlin.math.roundToInt

internal enum class SurvivalBeatKind {
    STAGE_TRAVEL, BOSS_ARRIVAL, HERO_ATTACK, GUARD, ENEMY_ATTACK, ENEMY_INTENT, COUNTER, STATUS, ULTIMATE,
    DEFEAT, BOSS_SETTLE, VICTORY, TRAVEL,
}

private const val damageLabelLinger = 120
internal const val bossArrivalDuration = 920
internal const val bossDefeatDuration = 960
internal const val bossSettleDuration = 280
internal const val stageTravelDuration = 1800

internal fun SurvivalMotion.survivalBattleDuration(timelineMs: Int): Int = duration(timelineMs * 1.25f)

/**
 * Plays battle animations at their authored speed. Phones set to a 0.5x system animator scale would
 * otherwise run them twice as fast. Turning system animations off still skips them, see `animate`.
 */
internal object BattlePace : MotionDurationScale {
    override val scaleFactor = 1f
}

internal object SurvivalUltimateAnimation {
    private val frameStarts = intArrayOf(0, 110, 220, 320, 420, 510, 570, 640, 710, 800, 890, 990, 1180)
    val impact get() = frameStarts[6]
    val duration get() = frameStarts.last()

    fun frameAt(elapsed: Int): Int {
        val position = frameStarts.binarySearch(elapsed)
        val index = if (position >= 0) position else -position - 2
        return index.coerceIn(0, frameStarts.lastIndex - 1)
    }
}

internal data class SurvivalBeat(
    val kind: SurvivalBeatKind,
    val startsAt: Int,
    val duration: Int,
    val impact: Int,
    val damageToEnemy: Double = 0.0,
    val damageToHero: Double = 0.0,
    val enemyHealing: Double = 0.0,
    val intent: String? = null,
    val guarded: Boolean = false,
    val heroShieldGrant: Double? = null,
    val heroShieldDamage: Double = 0.0,
    val enemyShieldDamage: Double = 0.0,
    val enemyShieldDelta: Double = 0.0,
    val heroHealing: Double = 0.0,
) {
    val endsAt get() = startsAt + duration
    val hitsAt get() = startsAt + impact
    val hasDamageLabel get() = damageToEnemy > 0 || damageToHero > 0 || heroShieldDamage > 0 || enemyShieldDamage > 0
    val damageLabelEndsAt get() = endsAt + damageLabelLinger
}

internal data class SurvivalVitals(
    val heroHp: Double,
    val enemyHp: Double,
    val heroShield: Double = 0.0,
    val enemyShield: Double = 0.0,
    val energy: Int = 0,
)

internal data class SurvivalAnswerCast(val word: String, val action: SurvivalAction, val beat: SurvivalBeat) {
    val releaseAt = if (beat.kind == SurvivalBeatKind.GUARD) beat.hitsAt else beat.startsAt + beat.impact * 3 / 5
    fun gatheringAt(time: Int) = time in beat.startsAt until releaseAt
}

internal data class SurvivalPlayback(
    val before: SurvivalRun,
    val after: SurvivalRun,
    val beats: List<SurvivalBeat>,
    val events: List<SurvivalTurnEvent> = after.feedback?.events.orEmpty(),
    val selectedOption: Int? = null,
    val stageFrom: String? = null,
) {
    private val damageBeats = beats.filter { it.hasDamageLabel }
    val stageTravel = beats.firstOrNull()?.takeIf { it.kind == SurvivalBeatKind.STAGE_TRAVEL }
    val victory = beats.lastOrNull()?.takeIf { it.kind == SurvivalBeatKind.VICTORY }
    val answerReveal = before.question?.let { question ->
        val miss = after.feedback?.takeUnless { it.correct || it.solution.isBlank() } ?: return@let null
        val correctOption = question.options.indexOf(miss.solution)
        when {
            question.challenge == SurvivalChallenge.SPELLING -> SurvivalAnswerReveal.Spelling(miss.solution)
            selectedOption != null && selectedOption in question.options.indices &&
                correctOption >= 0 && selectedOption != correctOption ->
                SurvivalAnswerReveal.Choices(correctOption, wrongIndex = selectedOption)
            else -> null
        }
    }
    val duration get() = beats.lastOrNull()?.endsAt ?: 0
    val durationWithDamage get() = maxOf(duration, damageBeats.lastOrNull()?.damageLabelEndsAt ?: 0)
    val enemyDefeated get() = after.wins > before.wins
    val heroDefeated get() = after.status == SurvivalStatus.LOST
    val answerCast = before.question?.let { after.feedback?.takeIf { it.correct } }
        ?.solution?.trim()?.takeIf(String::isNotEmpty)?.let { word ->
            val attack = beats.firstOrNull { it.kind == SurvivalBeatKind.HERO_ATTACK }
            if (attack != null) SurvivalAnswerCast(word, SurvivalAction.ATTACK, attack)
            else if (events.any { it.type == "GuardCastSuccess" }) {
                beats.firstOrNull { it.kind == SurvivalBeatKind.GUARD || it.kind == SurvivalBeatKind.ENEMY_ATTACK }
                    ?.let { SurvivalAnswerCast(word, SurvivalAction.GUARD, it) }
            } else null
        }
    private val lastEnemyImpact = if (enemyDefeated) beats.lastOrNull { it.damageToEnemy > 0 }?.hitsAt else null
    private val initialVitals = SurvivalVitals(
        before.heroHp,
        before.combat?.enemyHp ?: 0.0,
        before.combat?.heroShield ?: 0.0,
        before.combat?.shield ?: 0.0,
        before.energy,
    )
    private val energyChanges = survivalEnergyChanges(
        events, beats, after.energy - before.energy,
    )

    fun beatAt(time: Int) = beats.firstOrNull { time in it.startsAt until it.endsAt }

    fun damageBeatAt(time: Int) = damageBeats.lastOrNull { time in it.hitsAt until it.damageLabelEndsAt }

    fun vitalsAt(time: Int): SurvivalVitals {
        val vitals = beats.vitalsAt(time, initialVitals)
        val enemyHp = if (lastEnemyImpact != null && time >= lastEnemyImpact) 0.0 else vitals.enemyHp
        val energy = if (time >= duration) after.energy else {
            val change = energyChanges.sumOf { if (it.at <= time) it.amount else 0 }
            (before.energy + change).coerceIn(0, before.maxEnergy)
        }
        return vitals.copy(enemyHp = enemyHp, energy = energy)
    }
}

internal data class SurvivalEnergyChange(val at: Int, val amount: Int)

internal fun survivalEnergyChanges(
    events: List<SurvivalTurnEvent>,
    beats: List<SurvivalBeat>,
    confirmedDelta: Int,
): List<SurvivalEnergyChange> {
    val intentBeat = beats.firstOrNull { it.kind == SurvivalBeatKind.ENEMY_ATTACK || it.kind == SurvivalBeatKind.ENEMY_INTENT }
    val cast = beats.firstOrNull { it.kind == SurvivalBeatKind.HERO_ATTACK || it.kind == SurvivalBeatKind.GUARD }
    val castAt = cast?.hitsAt ?: intentBeat?.startsAt ?: 0
    val ultimate = beats.firstOrNull { it.kind == SurvivalBeatKind.ULTIMATE }
    if (ultimate != null || events.any { it.type == "ActionEnergyGained" }) {
        var at = castAt
        return buildList {
            for (event in events) {
                when (event.type) {
                    "EnemyIntentResolve" -> {
                        at = intentBeat?.hitsAt ?: at
                        if (event.kind == "DRAIN") add(SurvivalEnergyChange(at, -event.amount.roundToInt()))
                    }
                    "ActionEnergyGained", "EnergyGained" -> add(SurvivalEnergyChange(at, event.amount.roundToInt()))
                    "UltimateCast" -> {
                        at = ultimate?.startsAt ?: at
                        add(SurvivalEnergyChange(at, -event.amount.roundToInt()))
                    }
                }
            }
        }
    }
    var beforeIntent = true
    var afterIntentGain = 0
    var drained = 0
    for (event in events) {
        when (event.type) {
            "EnemyIntentResolve" -> {
                beforeIntent = false
                if (event.kind == "DRAIN") drained = event.amount.roundToInt()
            }
            "EnergyGained" -> if (!beforeIntent) afterIntentGain += event.amount.roundToInt()
        }
    }
    val atEnemyImpact = afterIntentGain - drained
    return buildList {
        val atCast = confirmedDelta - atEnemyImpact
        if (atCast != 0) add(SurvivalEnergyChange(castAt, atCast))
        if (intentBeat != null && atEnemyImpact != 0) add(SurvivalEnergyChange(intentBeat.hitsAt, atEnemyImpact))
    }
}

internal data class SurvivalSoundCue(val at: Int, val resource: Int)

internal fun survivalSoundCues(
    beats: List<SurvivalBeat>,
    status: SurvivalStatus,
    correct: Boolean,
    animate: Boolean,
): List<SurvivalSoundCue> {
    val result = when (status) {
        SurvivalStatus.WON -> R.raw.survival_victory
        SurvivalStatus.LOST -> R.raw.survival_defeat
        else -> null
    }
    val answer = if (correct) R.raw.survival_correct else R.raw.survival_wrong
    if (!animate || beats.isEmpty()) return listOf(SurvivalSoundCue(0, result ?: answer))

    return buildList {
        for (beat in beats) {
            when (beat.kind) {
                SurvivalBeatKind.BOSS_ARRIVAL -> add(SurvivalSoundCue(beat.hitsAt, R.raw.survival_counter))
                SurvivalBeatKind.HERO_ATTACK -> {
                    add(SurvivalSoundCue(beat.startsAt, R.raw.survival_cast))
                    add(SurvivalSoundCue(beat.hitsAt, R.raw.survival_strike))
                }
                SurvivalBeatKind.ENEMY_ATTACK -> {
                    add(SurvivalSoundCue(beat.startsAt, R.raw.survival_projectile))
                    val sound = if (beat.guarded) R.raw.survival_shield else R.raw.survival_counter
                    add(SurvivalSoundCue(beat.hitsAt, sound))
                }
                SurvivalBeatKind.ENEMY_INTENT -> {
                    val sound = when (beat.intent) {
                        "CHARGE" -> R.raw.survival_cast
                        "SHIELD" -> R.raw.survival_shield
                        "DRAIN" -> R.raw.survival_drain
                        "REST" -> R.raw.survival_energy
                        else -> answer
                    }
                    add(SurvivalSoundCue(beat.hitsAt, sound))
                }
                SurvivalBeatKind.GUARD -> add(SurvivalSoundCue(beat.hitsAt, R.raw.survival_shield))
                SurvivalBeatKind.COUNTER, SurvivalBeatKind.STATUS -> add(SurvivalSoundCue(beat.hitsAt, R.raw.survival_strike))
                SurvivalBeatKind.ULTIMATE -> {
                    add(SurvivalSoundCue(beat.startsAt, R.raw.survival_energy))
                    add(SurvivalSoundCue(beat.hitsAt, R.raw.survival_strike))
                }
                SurvivalBeatKind.DEFEAT -> {
                    val sound = if (status == SurvivalStatus.LOST) R.raw.survival_defeat else R.raw.survival_vanish
                    add(SurvivalSoundCue(beat.hitsAt, sound))
                }
                SurvivalBeatKind.VICTORY -> add(SurvivalSoundCue(beat.startsAt, R.raw.survival_victory))
                SurvivalBeatKind.STAGE_TRAVEL, SurvivalBeatKind.BOSS_SETTLE, SurvivalBeatKind.TRAVEL -> Unit
            }
        }
    }
}

internal fun List<SurvivalBeat>.vitalsAt(time: Int, before: SurvivalVitals): SurvivalVitals {
    var heroHp = before.heroHp
    var enemyHp = before.enemyHp
    var heroShield = before.heroShield
    var enemyShield = before.enemyShield
    for (beat in this) {
        if (beat.startsAt > time) break
        heroShield = beat.heroShieldGrant ?: heroShield
        if (beat.hitsAt > time) break
        heroHp += beat.heroHealing - beat.damageToHero
        enemyHp += beat.enemyHealing - beat.damageToEnemy
        heroShield -= beat.heroShieldDamage
        enemyShield += beat.enemyShieldDelta - beat.enemyShieldDamage
    }
    return SurvivalVitals(
        heroHp.coerceAtLeast(0.0), enemyHp.coerceAtLeast(0.0),
        heroShield.coerceAtLeast(0.0), enemyShield.coerceAtLeast(0.0), before.energy,
    )
}

internal fun survivalBeats(
    events: List<SurvivalTurnEvent>,
    enemyDefeated: Boolean,
    heroDefeated: Boolean,
    journeyContinues: Boolean = false,
    journeyWon: Boolean = false,
    bossArrival: Boolean = false,
    stageArrival: Boolean = false,
    bossDefeated: Boolean = journeyWon,
): List<SurvivalBeat> = buildList {
    fun addBeat(
        kind: SurvivalBeatKind,
        duration: Int,
        impact: Int,
        damageToEnemy: Double = 0.0,
        damageToHero: Double = 0.0,
        enemyHealing: Double = 0.0,
        intent: String? = null,
        guarded: Boolean = false,
        heroShieldGrant: Double? = null,
        heroShieldDamage: Double = 0.0,
        enemyShieldDamage: Double = 0.0,
        enemyShieldDelta: Double = 0.0,
        heroHealing: Double = 0.0,
    ) {
        add(SurvivalBeat(
            kind, lastOrNull()?.endsAt ?: 0, duration, impact,
            damageToEnemy, damageToHero, enemyHealing, intent, guarded,
            heroShieldGrant, heroShieldDamage, enemyShieldDamage, enemyShieldDelta, heroHealing,
        ))
    }

    val guard = events.any { it.type == "GuardCastSuccess" }
    val primary = events.firstOrNull { it.type == "MainAttackSuccess" }
    val enemyIntent = events.firstOrNull { it.type == "EnemyIntentResolve" }
    val shieldGrant = events.firstOrNull { it.type == "ShieldGranted" }?.amount
    val ultimate = events.firstOrNull { it.type == "UltimateCast" }
    val earlyUltimate = ultimate != null && (enemyIntent == null || events.indexOf(ultimate) < events.indexOf(enemyIntent))
    fun addUltimate(event: SurvivalTurnEvent) {
        addBeat(SurvivalBeatKind.ULTIMATE, SurvivalUltimateAnimation.duration, SurvivalUltimateAnimation.impact,
            damageToEnemy = event.damage, enemyShieldDamage = event.shieldDamage,
            heroShieldGrant = shieldGrant.takeIf { enemyIntent == null })
    }
    if (stageArrival) addBeat(SurvivalBeatKind.STAGE_TRAVEL, stageTravelDuration, 0)
    if (bossArrival) addBeat(SurvivalBeatKind.BOSS_ARRIVAL, bossArrivalDuration, 440)
    if (primary != null) {
        val hits = events.filter { it.type == "BonusHit" || it.type == "BurnBurst" }
        addBeat(
            SurvivalBeatKind.HERO_ATTACK, 520, 330,
            damageToEnemy = primary.damage + hits.sumOf { it.damage },
            enemyShieldDamage = primary.shieldDamage + hits.sumOf { it.shieldDamage },
        )
    } else if (guard && enemyIntent?.kind != "ATTACK") {
        addBeat(SurvivalBeatKind.GUARD, 230, 130, guarded = true)
    }
    if (earlyUltimate) addUltimate(ultimate)
    if (enemyIntent?.kind == "ATTACK") {
        addBeat(
            SurvivalBeatKind.ENEMY_ATTACK, 480, 290,
            damageToHero = enemyIntent.amount,
            guarded = guard || events.any { it.type == "BlockSuccess" },
            heroShieldGrant = shieldGrant,
            heroShieldDamage = enemyIntent.shieldDamage,
        )
    } else if (enemyIntent != null) {
        addBeat(
            SurvivalBeatKind.ENEMY_INTENT, 240, 150,
            enemyHealing = if (enemyIntent.kind == "REST") enemyIntent.amount else 0.0,
            enemyShieldDelta = if (enemyIntent.kind == "SHIELD") enemyIntent.amount else 0.0,
            heroShieldGrant = shieldGrant,
            intent = enemyIntent.kind,
        )
    }

    val secondary = events.filter { it.type == "CounterHit" || it.type == "StatusTick" }
    if (secondary.isNotEmpty()) {
        val kind = if (secondary.any { it.type == "CounterHit" }) SurvivalBeatKind.COUNTER else SurvivalBeatKind.STATUS
        addBeat(
            kind, 240, 125,
            damageToEnemy = secondary.sumOf { it.damage },
            enemyShieldDamage = secondary.sumOf { it.shieldDamage },
        )
    }
    if (!earlyUltimate && ultimate != null) addUltimate(ultimate)
    if (enemyDefeated || heroDefeated) {
        val heal = if (enemyDefeated && !heroDefeated) {
            events.filter { it.type == "HpRestored" }.sumOf { it.amount }
        } else 0.0
        val duration = if (bossDefeated && enemyDefeated && !heroDefeated) bossDefeatDuration else 420
        addBeat(SurvivalBeatKind.DEFEAT, duration, 0, heroShieldGrant = shieldGrant.takeIf { enemyIntent == null }, heroHealing = heal)
    }
    if (bossDefeated && enemyDefeated && !heroDefeated) {
        addBeat(SurvivalBeatKind.BOSS_SETTLE, bossSettleDuration, 0)
        if (journeyWon) addBeat(SurvivalBeatKind.VICTORY, 680, 0)
    }
    if (journeyContinues && enemyDefeated && !heroDefeated) addBeat(SurvivalBeatKind.TRAVEL, 480, 0)
}
