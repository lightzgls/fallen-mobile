package com.fallen.presentation.features.survival

import com.fallen.R
import com.fallen.domain.model.SurvivalMotion
import kotlin.math.roundToInt
import com.fallen.domain.model.V4Status
import com.fallen.domain.model.V4Action
import com.fallen.domain.model.V4TurnEvent
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.SurvivalChallenge

internal enum class V4BeatKind {
    STAGE_TRAVEL, BOSS_ARRIVAL, HERO_ATTACK, GUARD, ENEMY_ATTACK, ENEMY_INTENT, COUNTER, STATUS, ULTIMATE,
    DEFEAT, BOSS_SETTLE, VICTORY, TRAVEL,
}

private const val damageLabelLinger = 120
internal const val v4BossArrivalDuration = 920
internal const val v4BossDefeatDuration = 960
internal const val v4BossSettleDuration = 280
internal const val v4StageTravelDuration = 1800

internal fun SurvivalMotion.survivalV4BattleDuration(timelineMs: Int): Int =
    duration(if (this == SurvivalMotion.NORMAL) timelineMs * 1.25f else timelineMs.toFloat())

internal object V4UltimateAnimation {
    private val frameStarts = intArrayOf(0, 110, 220, 320, 420, 510, 570, 640, 710, 800, 890, 990, 1180)
    val impact get() = frameStarts[6]
    val duration get() = frameStarts.last()

    fun frameAt(elapsed: Int): Int {
        val position = frameStarts.binarySearch(elapsed)
        val index = if (position >= 0) position else -position - 2
        return index.coerceIn(0, frameStarts.lastIndex - 1)
    }
}

internal data class V4Beat(
    val kind: V4BeatKind,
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

internal data class V4Vitals(
    val heroHp: Double,
    val enemyHp: Double,
    val heroShield: Double = 0.0,
    val enemyShield: Double = 0.0,
    val energy: Int = 0,
)

internal data class V4AnswerCast(val word: String, val action: V4Action, val beat: V4Beat) {
    val releaseAt = if (beat.kind == V4BeatKind.GUARD) beat.hitsAt else beat.startsAt + beat.impact * 3 / 5
    fun gatheringAt(time: Int) = time in beat.startsAt until releaseAt
}

internal data class V4Playback(
    val before: V4Run,
    val after: V4Run,
    val beats: List<V4Beat>,
    val events: List<V4TurnEvent> = after.feedback?.events.orEmpty(),
    val selectedOption: Int? = null,
    val stageFrom: String? = null,
) {
    private val damageBeats = beats.filter { it.hasDamageLabel }
    val stageTravel = beats.firstOrNull()?.takeIf { it.kind == V4BeatKind.STAGE_TRAVEL }
    val victory = beats.lastOrNull()?.takeIf { it.kind == V4BeatKind.VICTORY }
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
    val heroDefeated get() = after.status == V4Status.LOST
    val answerCast = before.question?.let { after.feedback?.takeIf { it.correct } }
        ?.solution?.trim()?.takeIf(String::isNotEmpty)?.let { word ->
            val attack = beats.firstOrNull { it.kind == V4BeatKind.HERO_ATTACK }
            if (attack != null) V4AnswerCast(word, V4Action.ATTACK, attack)
            else if (events.any { it.type == "GuardCastSuccess" }) {
                beats.firstOrNull { it.kind == V4BeatKind.GUARD || it.kind == V4BeatKind.ENEMY_ATTACK }
                    ?.let { V4AnswerCast(word, V4Action.GUARD, it) }
            } else null
        }
    private val lastEnemyImpact = if (enemyDefeated) beats.lastOrNull { it.damageToEnemy > 0 }?.hitsAt else null
    private val initialVitals = V4Vitals(
        before.heroHp,
        before.combat?.enemyHp ?: 0.0,
        before.combat?.heroShield ?: 0.0,
        before.combat?.shield ?: 0.0,
        before.energy,
    )
    private val energyChanges = survivalV4EnergyChanges(
        events, beats, after.energy - before.energy,
    )

    fun beatAt(time: Int) = beats.firstOrNull { time in it.startsAt until it.endsAt }

    fun damageBeatAt(time: Int) = damageBeats.lastOrNull { time in it.hitsAt until it.damageLabelEndsAt }

    fun vitalsAt(time: Int): V4Vitals {
        val vitals = beats.vitalsAt(time, initialVitals)
        val enemyHp = if (lastEnemyImpact != null && time >= lastEnemyImpact) 0.0 else vitals.enemyHp
        val energy = if (time >= duration) after.energy else {
            val change = energyChanges.sumOf { if (it.at <= time) it.amount else 0 }
            (before.energy + change).coerceIn(0, before.maxEnergy)
        }
        return vitals.copy(enemyHp = enemyHp, energy = energy)
    }
}

internal data class V4EnergyChange(val at: Int, val amount: Int)

internal fun survivalV4EnergyChanges(
    events: List<V4TurnEvent>,
    beats: List<V4Beat>,
    confirmedDelta: Int,
): List<V4EnergyChange> {
    val intentBeat = beats.firstOrNull { it.kind == V4BeatKind.ENEMY_ATTACK || it.kind == V4BeatKind.ENEMY_INTENT }
    val cast = beats.firstOrNull { it.kind == V4BeatKind.HERO_ATTACK || it.kind == V4BeatKind.GUARD }
    val castAt = cast?.hitsAt ?: intentBeat?.startsAt ?: 0
    val ultimate = beats.firstOrNull { it.kind == V4BeatKind.ULTIMATE }
    if (ultimate != null || events.any { it.type == "ActionEnergyGained" }) {
        var at = castAt
        return buildList {
            for (event in events) {
                when (event.type) {
                    "EnemyIntentResolve" -> {
                        at = intentBeat?.hitsAt ?: at
                        if (event.kind == "DRAIN") add(V4EnergyChange(at, -event.amount.roundToInt()))
                    }
                    "ActionEnergyGained", "EnergyGained" -> add(V4EnergyChange(at, event.amount.roundToInt()))
                    "UltimateCast" -> {
                        at = ultimate?.startsAt ?: at
                        add(V4EnergyChange(at, -event.amount.roundToInt()))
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
        if (atCast != 0) add(V4EnergyChange(castAt, atCast))
        if (intentBeat != null && atEnemyImpact != 0) add(V4EnergyChange(intentBeat.hitsAt, atEnemyImpact))
    }
}

internal data class V4SoundCue(val at: Int, val resource: Int)

internal fun survivalV4SoundCues(
    beats: List<V4Beat>,
    status: V4Status,
    correct: Boolean,
    animate: Boolean,
): List<V4SoundCue> {
    val result = when (status) {
        V4Status.WON -> R.raw.survival_victory
        V4Status.LOST -> R.raw.survival_defeat
        else -> null
    }
    val answer = if (correct) R.raw.survival_correct else R.raw.survival_wrong
    if (!animate || beats.isEmpty()) return listOf(V4SoundCue(0, result ?: answer))

    return buildList {
        for (beat in beats) {
            when (beat.kind) {
                V4BeatKind.BOSS_ARRIVAL -> add(V4SoundCue(beat.hitsAt, R.raw.survival_counter))
                V4BeatKind.HERO_ATTACK -> {
                    add(V4SoundCue(beat.startsAt, R.raw.survival_cast))
                    add(V4SoundCue(beat.hitsAt, R.raw.survival_strike))
                }
                V4BeatKind.ENEMY_ATTACK -> {
                    add(V4SoundCue(beat.startsAt, R.raw.survival_projectile))
                    val sound = if (beat.guarded) R.raw.survival_shield else R.raw.survival_counter
                    add(V4SoundCue(beat.hitsAt, sound))
                }
                V4BeatKind.ENEMY_INTENT -> {
                    val sound = when (beat.intent) {
                        "CHARGE" -> R.raw.survival_cast
                        "SHIELD" -> R.raw.survival_shield
                        "DRAIN" -> R.raw.survival_drain
                        "REST" -> R.raw.survival_energy
                        else -> answer
                    }
                    add(V4SoundCue(beat.hitsAt, sound))
                }
                V4BeatKind.GUARD -> add(V4SoundCue(beat.hitsAt, R.raw.survival_shield))
                V4BeatKind.COUNTER, V4BeatKind.STATUS -> add(V4SoundCue(beat.hitsAt, R.raw.survival_strike))
                V4BeatKind.ULTIMATE -> {
                    add(V4SoundCue(beat.startsAt, R.raw.survival_energy))
                    add(V4SoundCue(beat.hitsAt, R.raw.survival_strike))
                }
                V4BeatKind.DEFEAT -> {
                    val sound = if (status == V4Status.LOST) R.raw.survival_defeat else R.raw.survival_vanish
                    add(V4SoundCue(beat.hitsAt, sound))
                }
                V4BeatKind.VICTORY -> add(V4SoundCue(beat.startsAt, R.raw.survival_victory))
                V4BeatKind.STAGE_TRAVEL, V4BeatKind.BOSS_SETTLE, V4BeatKind.TRAVEL -> Unit
            }
        }
    }
}

internal fun List<V4Beat>.vitalsAt(time: Int, before: V4Vitals): V4Vitals {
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
    return V4Vitals(
        heroHp.coerceAtLeast(0.0), enemyHp.coerceAtLeast(0.0),
        heroShield.coerceAtLeast(0.0), enemyShield.coerceAtLeast(0.0), before.energy,
    )
}

internal fun survivalV4Beats(
    events: List<V4TurnEvent>,
    enemyDefeated: Boolean,
    heroDefeated: Boolean,
    journeyContinues: Boolean = false,
    journeyWon: Boolean = false,
    bossArrival: Boolean = false,
    stageArrival: Boolean = false,
    bossDefeated: Boolean = journeyWon,
): List<V4Beat> = buildList {
    fun addBeat(
        kind: V4BeatKind,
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
        add(V4Beat(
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
    fun addUltimate(event: V4TurnEvent) {
        addBeat(V4BeatKind.ULTIMATE, V4UltimateAnimation.duration, V4UltimateAnimation.impact,
            damageToEnemy = event.damage, enemyShieldDamage = event.shieldDamage,
            heroShieldGrant = shieldGrant.takeIf { enemyIntent == null })
    }
    if (stageArrival) addBeat(V4BeatKind.STAGE_TRAVEL, v4StageTravelDuration, 0)
    if (bossArrival) addBeat(V4BeatKind.BOSS_ARRIVAL, v4BossArrivalDuration, 440)
    if (primary != null) {
        val hits = events.filter { it.type == "BonusHit" || it.type == "BurnBurst" }
        addBeat(
            V4BeatKind.HERO_ATTACK, 520, 330,
            damageToEnemy = primary.damage + hits.sumOf { it.damage },
            enemyShieldDamage = primary.shieldDamage + hits.sumOf { it.shieldDamage },
        )
    } else if (guard && enemyIntent?.kind != "ATTACK") {
        addBeat(V4BeatKind.GUARD, 230, 130, guarded = true)
    }
    if (earlyUltimate) addUltimate(ultimate)
    if (enemyIntent?.kind == "ATTACK") {
        addBeat(
            V4BeatKind.ENEMY_ATTACK, 480, 290,
            damageToHero = enemyIntent.amount,
            guarded = guard || events.any { it.type == "BlockSuccess" },
            heroShieldGrant = shieldGrant,
            heroShieldDamage = enemyIntent.shieldDamage,
        )
    } else if (enemyIntent != null) {
        addBeat(
            V4BeatKind.ENEMY_INTENT, 240, 150,
            enemyHealing = if (enemyIntent.kind == "REST") enemyIntent.amount else 0.0,
            enemyShieldDelta = if (enemyIntent.kind == "SHIELD") enemyIntent.amount else 0.0,
            heroShieldGrant = shieldGrant,
            intent = enemyIntent.kind,
        )
    }

    val secondary = events.filter { it.type == "CounterHit" || it.type == "StatusTick" }
    if (secondary.isNotEmpty()) {
        val kind = if (secondary.any { it.type == "CounterHit" }) V4BeatKind.COUNTER else V4BeatKind.STATUS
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
        val duration = if (bossDefeated && enemyDefeated && !heroDefeated) v4BossDefeatDuration else 420
        addBeat(V4BeatKind.DEFEAT, duration, 0, heroShieldGrant = shieldGrant.takeIf { enemyIntent == null }, heroHealing = heal)
    }
    if (bossDefeated && enemyDefeated && !heroDefeated) {
        addBeat(V4BeatKind.BOSS_SETTLE, v4BossSettleDuration, 0)
        if (journeyWon) addBeat(V4BeatKind.VICTORY, 680, 0)
    }
    if (journeyContinues && enemyDefeated && !heroDefeated) addBeat(V4BeatKind.TRAVEL, 480, 0)
}
