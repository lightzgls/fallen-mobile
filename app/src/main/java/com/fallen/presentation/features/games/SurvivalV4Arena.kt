package com.fallen.presentation.features.games

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private data class Sprite(
    val file: String,
    val width: Int,
    val height: Int,
    val baseY: Int,
    val scale: Int = 1,
    val idleFrameMs: Int = 125,
)

private val wizard = Sprite("wizard", 231, 190, 141)
internal const val v4HeroPosition = .23f
private fun wizardBattleScale(width: Float, height: Float) = minOf(1.23f, height / width * 2.6f)

internal fun v4WizardBookOffset(arena: IntSize) = wizardBookOffset(arena.width.toFloat(), arena.height.toFloat())

private fun wizardBookOffset(width: Float, height: Float): Offset {
    val scale = width / 384f * wizardBattleScale(width, height)
    return Offset(width * v4HeroPosition + 13f * scale, height * .92f - 71f * scale)
}

private val fireBallSprite = Sprite("fire_ball", 46, 46, 23, 2)
private val ultimateSprite = Sprite("ultimate_explosion", 192, 144, 121)
private val enemies = mapOf(
    "MUSHROOM" to Sprite("mushroom", 150, 150, 101),
    "GOBLIN" to Sprite("goblin", 150, 150, 101),
    "GOBLIN_ELITE" to Sprite("goblin_elite", 150, 150, 101),
    "BAT" to Sprite("bat", 87, 87, 66),
    "SKELETON" to Sprite("skeleton", 150, 150, 101),
    "SKELETON_ELITE" to Sprite("skeleton_elite", 150, 150, 101),
    "SEA_SLIME" to Sprite("slime", 156, 156, 87, 2),
    "CRAB" to Sprite("crab", 32, 32, 31, 2, 167),
    "CRAB_ELITE" to Sprite("crab_elite", 32, 32, 31, 2, 167),
    "WALKING_CACTUS" to Sprite("cactus", 32, 32, 31, 2, 167),
    "SCORPION_ELITE" to Sprite("scorpion_elite", 32, 32, 31, 2, 167),
    "FIRE_WORM" to Sprite("fire_worm", 90, 90, 58, 2),
)
private val enemyColors = mapOf(
    "GOBLIN_ELITE" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .36f, .82f, 0f, 0f, 0f,
        .66f, .12f, 0f, 0f, 0f,
        .14f, .10f, .76f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
    "SKELETON_ELITE" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        1.06f, 0f, .15f, 0f, 0f,
        0f, .83f, 0f, 0f, 0f,
        .38f, 0f, .82f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
    "CRAB_ELITE" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .34f, 0f, .60f, 0f, 0f,
        .18f, .80f, 0f, 0f, 0f,
        .84f, 0f, .20f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
    "SEA_SLIME" to ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .58f, 0f, 0f, 0f, 0f,
        0f, .59f, .33f, 0f, 0f,
        0f, .86f, .46f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))),
)

internal data class SurvivalV4Clip(val image: ImageBitmap, val bounds: IntRect)
private data class ActorArt(val idle: SurvivalV4Clip, val attack: SurvivalV4Clip, val hit: SurvivalV4Clip, val death: SurvivalV4Clip)
private data class WizardArt(
    val actor: ActorArt,
    val run: SurvivalV4Clip,
    val guard: SurvivalV4Clip,
    val ultimate: SurvivalV4Clip,
    val victory: SurvivalV4Clip,
)
private data class FireBallArt(val move: SurvivalV4Clip, val explosion: SurvivalV4Clip)
private data class Scene(
    val background: ImageBitmap,
    val wizard: WizardArt,
    val enemy: ActorArt,
    val intents: Map<String, SurvivalV4Clip>,
    val fireBall: FireBallArt?,
    val ultimate: SurvivalV4Clip,
)
private data class ImpactLabels(
    val damage: TextLayoutResult?,
    val shield: TextLayoutResult?,
    val heal: TextLayoutResult?,
    val announcement: String?,
)
private val damageLabelStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)
private val shieldDamageLabelStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)

internal class SurvivalV4Art(private val assets: AssetManager) {
    private val bitmaps = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val clipBounds = LruCache<String, IntRect>(96)
    private val portraits = LruCache<String, IntRect>(12)

    private fun bitmap(file: String): Bitmap =
        bitmaps.get(file) ?: assets.open("survival_v4/$file.png").use { stream ->
            BitmapFactory.decodeStream(stream).also {
                it.prepareToDraw()
                bitmaps.put(file, it)
            }
        }

    fun load(file: String): ImageBitmap = bitmap(file).asImageBitmap()

    fun clip(file: String, frameWidth: Int): SurvivalV4Clip {
        val image = bitmap(file)
        val bounds = clipBounds.get(file) ?: image.frameBounds(frameWidth).also { clipBounds.put(file, it) }
        return SurvivalV4Clip(image.asImageBitmap(), bounds)
    }

    fun portrait(enemyId: String?): BitmapPainter? {
        val sprite = if (enemyId == null) wizard else enemies[enemyId] ?: return null
        val image = bitmap(sprite.file)
        val bounds = portraits.get(sprite.file) ?: image.frameBounds(sprite.width, firstFrameOnly = true)
            .also { portraits.put(sprite.file, it) }
        val portraitSize = if (enemyId == null) (bounds.height * .5f).roundToInt() else maxOf(bounds.width, bounds.height)
        val side = portraitSize.coerceIn(1, minOf(sprite.width, sprite.height))
        val center = bounds.center.x + if (enemyId == null) 5 else 0
        val left = (center - side / 2).coerceIn(0, sprite.width - side)
        val top = (bounds.top - ((side - bounds.height) / 2).coerceAtLeast(2)).coerceIn(0, sprite.height - side)
        return BitmapPainter(image.asImageBitmap(), IntOffset(left, top), IntSize(side, side), FilterQuality.None)
    }
}

private fun Bitmap.frameBounds(frameWidth: Int, firstFrameOnly: Boolean = false): IntRect {
    val row = IntArray(width)
    var left = frameWidth
    var top = height
    var right = 0
    var bottom = 0
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        for (x in 0 until if (firstFrameOnly) frameWidth else width) {
            if (row[x] ushr 24 == 0) continue
            val frameX = x % frameWidth
            left = minOf(left, frameX)
            top = minOf(top, y)
            right = maxOf(right, frameX + 1)
            bottom = y + 1
        }
    }
    return if (right == 0) IntRect(0, 0, frameWidth, height) else IntRect(left, top, right, bottom)
}

@Composable
internal fun SurvivalV4Portrait(artwork: SurvivalV4Art, enemy: String?, modifier: Modifier = Modifier) {
    val painter by produceState<BitmapPainter?>(null, artwork, enemy) {
        value = null
        value = withContext(Dispatchers.IO) { artwork.portrait(enemy) }
    }
    painter?.let { Image(it, contentDescription = null, modifier = modifier, colorFilter = enemyColors[enemy]) }
}

@Composable
internal fun SurvivalV4Arena(
    encounter: V4Encounter,
    artwork: SurvivalV4Art,
    motion: Boolean = false,
    playback: V4Playback? = null,
    elapsed: State<Float>? = null,
    effects: Boolean = true,
    charging: Boolean = false,
    modifier: Modifier = Modifier,
    battleLayout: Boolean = false,
    victoryScene: Boolean = false,
    enemyIntent: V4EnemyIntent? = null,
    waitingStageFrom: String? = null,
) {
    val enemy = enemies[encounter.enemy] ?: return
    val enemyColor = enemyColors[encounter.enemy]
    val elite = encounter.enemy.endsWith("_ELITE")
    val stageFrom = playback?.stageFrom ?: waitingStageFrom
    val departure by key(stageFrom) {
        produceState<ImageBitmap?>(null, artwork) {
            value = stageFrom?.let { withContext(Dispatchers.IO) { artwork.load(it.lowercase()) } }
        }
    }
    val scene by key(artwork, encounter.background, enemy) {
        produceState<Scene?>(null) {
            value = withContext(Dispatchers.IO) {
                fun clip(sprite: Sprite, suffix: String = "") = artwork.clip(sprite.file + suffix, sprite.width)
                fun actor(sprite: Sprite) = ActorArt(clip(sprite), clip(sprite, "_attack"), clip(sprite, "_hit"), clip(sprite, "_death"))
                val fireBall = if (enemy.file == "fire_worm") {
                    FireBallArt(clip(fireBallSprite, "_move"), clip(fireBallSprite, "_explosion"))
                } else null
                val intents = when (enemy.file) {
                    "fire_worm" -> listOf("CHARGE", "SHIELD", "DRAIN", "REST").associateWith { clip(enemy, "_${it.lowercase()}") }
                    "skeleton", "skeleton_elite" -> mapOf("SHIELD" to clip(enemies.getValue("SKELETON"), "_shield"))
                    else -> emptyMap()
                }
                val hero = WizardArt(actor(wizard), clip(wizard, "_run"), clip(wizard, "_guard"),
                    clip(wizard, "_ultimate"), clip(wizard, "_victory"))
                Scene(artwork.load(encounter.background.lowercase()), hero, actor(enemy), intents, fireBall, clip(ultimateSprite))
            }
        }
    }
    val idleFrames = if (motion && playback == null && !victoryScene) {
        val tick = rememberInfiniteTransition(label = "Battle idle")
        val idleTime = tick.animateFloat(0f, 20160f, infiniteRepeatable(tween(20160, easing = LinearEasing)), label = "Idle time")
        remember(idleTime, enemy) {
            derivedStateOf(structuralEqualityPolicy()) {
                val time = idleTime.value.toInt()
                time / wizard.idleFrameMs to time / enemy.idleFrameMs
            }
        }
    } else null
    val textMeasurer = rememberTextMeasurer()
    val answerCast = playback?.answerCast?.takeIf { motion && effects && battleLayout }
    val enemyPose = v4EnemyPose(encounter.enemy, enemyIntent)
    val impactLabels = remember(playback, textMeasurer, effects) {
        if (!effects) emptyMap() else playback?.beats.orEmpty().associateWith { beat ->
            val damage = beat.damageToHero + beat.damageToEnemy
            val shield = beat.heroShieldDamage + beat.enemyShieldDamage
            val healing = beat.heroHealing + beat.enemyHealing
            val damageText = if (damage > 0) "−${survivalV4Points(damage)}" else null
            val shieldText = if (shield > 0) "Khiên −${survivalV4Points(shield)}" else null
            val target = if (beat.kind == V4BeatKind.ENEMY_ATTACK) "Pháp sư" else "Quái"
            val changes = listOfNotNull(damageText?.let { "$it HP" }, shieldText)
            ImpactLabels(
                damageText?.let { textMeasurer.measure(it, damageLabelStyle) },
                shieldText?.let { textMeasurer.measure(it, shieldDamageLabelStyle) },
                if (healing > 0) textMeasurer.measure("+${survivalV4Points(healing)} HP", damageLabelStyle) else null,
                if (changes.isEmpty()) null else "$target ${changes.joinToString(" · ")}",
            )
        }
    }
    val shownDamage by remember(playback, elapsed, effects) {
        derivedStateOf { if (effects) playback?.damageBeatAt(elapsed?.value?.toInt() ?: 0) else null }
    }
    val travel = playback?.beats?.lastOrNull()?.takeIf { it.kind == V4BeatKind.TRAVEL }
    val stageTravel = playback?.stageTravel
    val guarded = playback?.events?.any { it.type == "GuardCastSuccess" } == true
    val bossDefeated = encounter.enemy == "FIRE_WORM" && (victoryScene || playback?.enemyDefeated == true)
    val victory = playback?.victory
    val bossFall = playback?.beats?.firstOrNull { it.kind == V4BeatKind.DEFEAT && bossDefeated }
    val description by remember(answerCast, playback, elapsed, travel, victoryScene, bossDefeated, enemyPose, waitingStageFrom) {
        derivedStateOf {
            val time = elapsed?.value?.toInt() ?: 0
            val beat = playback?.beatAt(time)
            when {
                beat?.kind == V4BeatKind.STAGE_TRAVEL -> "Đang sang ải ${encounter.stage}"
                waitingStageFrom != null -> "Chuẩn bị sang ải ${encounter.stage}"
                travel != null && time >= travel.startsAt -> "Tiến sang trận tiếp theo"
                victoryScene || (victory != null && time >= victory.startsAt) -> "Pháp sư ăn mừng"
                beat?.kind == V4BeatKind.BOSS_ARRIVAL -> "Fire Worm trồi lên từ cát"
                bossDefeated && beat?.kind == V4BeatKind.DEFEAT -> "Fire Worm gục xuống"
                beat?.kind == V4BeatKind.BOSS_SETTLE -> "Bụi đang lắng sau khi Fire Worm gục"
                beat?.kind == V4BeatKind.ULTIMATE -> "Pháp sư tung Bão Từ"
                beat?.kind == V4BeatKind.GUARD || (beat?.kind == V4BeatKind.ENEMY_ATTACK && guarded) -> "Pháp sư đỡ đòn"
                beat?.intent == "CHARGE" -> "Quái tích lực"
                beat?.intent == "SHIELD" -> "Quái dựng khiên"
                beat?.intent == "DRAIN" -> "Quái hút năng lượng"
                beat?.intent == "REST" -> "Quái hồi máu"
                enemyPose != null -> enemyPose.description
                answerCast != null && answerCast.beat == beat && time < answerCast.beat.hitsAt ->
                    "${answerCast.action.label} · ${answerCast.word}"
                else -> null
            }
        }
    }
    val art = scene
    Box(
        modifier.fillMaxWidth().then(if (battleLayout) Modifier else Modifier.aspectRatio(16f / 9f))
            .clip(if (battleLayout) RectangleShape else MaterialTheme.shapes.medium)
            .background(if (battleLayout) V4BattleColors.Sky else MaterialTheme.colorScheme.surfaceVariant)
            .drawWithCache {
                val destination = IntSize(size.width.roundToInt(), size.height.roundToInt())
                val backdrop = art?.background
                val crop = backdrop?.let { arenaCrop(it, destination) }
                val origin = departure
                val originCrop = origin?.let { arenaCrop(it, destination) }
                onDrawBehind {
                    val time = elapsed?.value ?: 0f
                    val entering = stageTravel != null && time < stageTravel.endsAt
                    when {
                        origin != null && originCrop != null && entering && backdrop != null && crop != null -> {
                            val progress = (time - stageTravel.startsAt) / stageTravel.duration
                            drawV4StagePan(origin, originCrop, backdrop, crop, destination, progress)
                        }
                        origin != null && originCrop != null && (waitingStageFrom != null || entering) ->
                            drawImage(origin, srcOffset = originCrop.topLeft, srcSize = originCrop.size,
                                dstSize = destination, filterQuality = FilterQuality.None)
                        waitingStageFrom == null && backdrop != null && crop != null ->
                            drawImage(backdrop, srcOffset = crop.topLeft, srcSize = crop.size,
                                dstSize = destination, filterQuality = FilterQuality.None)
                    }
                }
            }
            .testTag(if (art == null) "v4_arena_loading" else "v4_arena")
            .semantics {
                if (art != null) {
                    description?.let { stateDescription = it }
                    shownDamage?.let { impactLabels[it]?.announcement }?.let { contentDescription = it }
                }
            },
    ) {
        if (art == null) return@Box
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            val idle = idleFrames?.value
            val time = elapsed?.value?.toInt() ?: 0
            val ground = size.height * .92f
            val heroFeet = Offset(size.width * v4HeroPosition, ground)
            val hero = art.wizard.actor
            val scaleLimit = size.height / size.width * 2.6f
            val heroScale = if (battleLayout) wizardBattleScale(size.width, size.height) else 1f
            val enemyScale = if (battleLayout) {
                val magnification = if (enemy.file == "mushroom" || enemy.file.startsWith("goblin")) 1.62f else 1.4f
                minOf(magnification, scaleLimit)
            } else 1f
            val enemyFeet = Offset(size.width * .76f, if (enemy.file == "bat") ground * .8f else ground)
            if (waitingStageFrom != null) {
                drawSprite(hero.idle, wizard, heroFeet, 0, actorScale = heroScale)
                return@Canvas
            }
            if (stageTravel != null && time < stageTravel.endsAt) {
                val progress = (time - stageTravel.startsAt).toFloat() / stageTravel.duration
                val stride = sin(v4StageEase(progress / .9f) * PI.toFloat()) * size.width * .15f
                val walking = progress < .9f
                val clip = if (walking) art.wizard.run else hero.idle
                val frame = if (walking) (time / 83) % (clip.image.width / wizard.width) else 0
                drawSprite(clip, wizard, heroFeet + Offset(stride, 0f), frame, actorScale = heroScale)
                val arrival = v4StageEase((progress - .81f) / .19f)
                if (arrival > 0f) {
                    val position = enemyFeet + Offset(size.width * .38f * (1f - arrival), 0f)
                    drawSprite(art.enemy.idle, enemy, position, 0, enemyColor, enemyScale)
                }
                return@Canvas
            }
            if (travel != null && time >= travel.startsAt) {
                val progress = ((time - travel.startsAt).toFloat() / travel.duration).coerceAtMost(1f)
                val feet = heroFeet + Offset(size.width * .85f * progress, 0f)
                val frame = frame(art.wizard.run, wizard, hero, 0, progress, 0f)
                drawSprite(art.wizard.run, wizard, feet, frame, actorScale = heroScale)
                return@Canvas
            }
            val beat = playback?.beatAt(time)
            val celebrating = victoryScene || (victory != null && time >= victory.startsAt)
            val settling = beat?.kind == V4BeatKind.BOSS_SETTLE
            val progress = if (beat != null) (time - beat.startsAt).toFloat() / beat.duration else 0f
            val contact = if (beat != null) (time - beat.hitsAt).toFloat() / (beat.endsAt - beat.hitsAt).coerceAtLeast(1) else -1f
            val death = beat?.kind == V4BeatKind.DEFEAT
            val heroAttack = beat?.kind == V4BeatKind.HERO_ATTACK || beat?.kind == V4BeatKind.COUNTER
            val enemyAttack = beat?.kind == V4BeatKind.ENEMY_ATTACK
            val heroHit = beat != null && (beat.damageToHero > 0 || beat.heroShieldDamage > 0)
            val enemyHit = beat != null && (beat.damageToEnemy > 0 || beat.enemyShieldDamage > 0)
            val hitAge = beat?.let { time - it.hitsAt } ?: -1
            val recoil = if (effects && hitAge in 0 until 100) {
                size.width * .022f * (1f - hitAge / 100f)
            } else 0f
            val ultimateFrame = if (beat?.kind == V4BeatKind.ULTIMATE) {
                V4UltimateAnimation.frameAt(time - beat.startsAt)
            } else null

            val heroClip = when {
                death && playback?.heroDefeated == true -> hero.death
                celebrating -> art.wizard.victory
                ultimateFrame != null -> if (ultimateFrame in 1..8) art.wizard.ultimate else hero.idle
                answerCast?.gatheringAt(time) == true -> hero.idle
                beat?.kind == V4BeatKind.GUARD || (enemyAttack && guarded) -> art.wizard.guard
                enemyAttack && contact >= 0 && heroHit -> hero.hit
                heroAttack -> hero.attack
                else -> hero.idle
            }
            val heroFrame = if (heroClip === art.wizard.ultimate && ultimateFrame != null) ultimateFrame
                else frame(heroClip, wizard, hero, idle?.first ?: 0, if (celebrating && beat == null) 1f else progress, contact)
            val heroPosition = if (heroHit) heroFeet - Offset(recoil, 0f) else heroFeet
            drawSprite(heroClip, wizard, heroPosition, heroFrame, actorScale = heroScale)
            if (celebrating) {
                if (bossDefeated) {
                    val fallen = art.enemy.death
                    scale(-1f, 1f, enemyFeet) {
                        drawSprite(fallen, enemy, enemyFeet, fallen.image.width / enemy.width - 1, actorScale = enemyScale)
                    }
                }
                if (effects && beat?.kind == V4BeatKind.VICTORY) {
                    drawV4Celebration(heroFeet - Offset(0f, size.height * .39f), progress)
                }
                return@Canvas
            }
            if (beat?.kind == V4BeatKind.BOSS_ARRIVAL) {
                val rise = ((progress - .1f) / .63f).coerceIn(0f, 1f)
                val sink = (1f - rise) * (1f - rise) * size.height * .66f
                val position = enemyFeet + Offset(0f, sink)
                val clip = art.intents["CHARGE"] ?: art.enemy.idle
                val enemyFrame = frame(clip, enemy, art.enemy, 0, progress, 0f)
                clipRect(bottom = ground + size.height * .018f) {
                    scale(-1f, 1f, position) {
                        drawSprite(clip, enemy, position, enemyFrame, actorScale = enemyScale)
                    }
                }
                if (effects) drawV4BossDust(enemyFeet, progress)
                return@Canvas
            }

            val stance = beat?.intent
            val stanceClip = art.intents[stance]
            val poseClip = when (enemyPose?.clip) {
                V4PoseClip.Windup -> art.enemy.attack
                V4PoseClip.Intent -> art.intents[enemyIntent?.name] ?: art.enemy.idle
                V4PoseClip.Idle -> art.enemy.idle
                null -> null
            }
            val enemyClip = when {
                settling || (death && playback?.enemyDefeated == true) -> art.enemy.death
                enemyHit && contact >= 0 -> art.enemy.hit
                enemyAttack -> art.enemy.attack
                poseClip != null -> poseClip
                stanceClip != null -> stanceClip
                else -> art.enemy.idle
            }
            val enemyStep = if (enemyAttack) (1f - abs(progress * 2f - 1f)) * size.width * .12f else 0f
            val enemyRecoil = if (enemyHit) recoil else 0f
            val spritePixel = size.width / 384f * enemy.scale * enemyScale
            val poseShift = enemyPose?.let { Offset(-it.advance, -it.lift) * spritePixel } ?: Offset.Zero
            val enemyPosition = enemyFeet + Offset(enemyRecoil - enemyStep, 0f) + poseShift
            val enemyPhase = when {
                settling -> 1f
                death && bossDefeated -> (progress / .78f).coerceAtMost(1f)
                enemyAttack && art.fireBall != null -> wormAttackProgress(time - beat.startsAt, beat)
                beat != null -> progress
                else -> 0f
            }
            val lastFrame = enemyClip.image.width / enemy.width - 1
            val enemyFrame = enemyPose?.frame?.coerceAtMost(lastFrame)
                ?: frame(enemyClip, enemy, art.enemy, idle?.second ?: 0, enemyPhase, contact)
            if (elite && !(death && playback?.enemyDefeated == true)) drawEliteMarker(enemyPosition)
            if (charging && effects) drawChargeMarker(enemyPosition)
            val stancePulse = (1f - abs(enemyPhase * 2f - 1f)).takeIf { stance != null && stanceClip == null } ?: 0f
            val stanceScale = when {
                enemyPose != null -> enemyPose.heightScale
                stance == "CHARGE" || stance == "DRAIN" -> 1f + stancePulse * .16f
                else -> 1f - stancePulse * .24f
            }
            scale(-(enemyPose?.widthScale ?: 1f), stanceScale, enemyPosition) {
                drawSprite(enemyClip, enemy, enemyPosition, enemyFrame, enemyColor, enemyScale)
            }
            if (effects) {
                if (enemyPose != null && enemyIntent != null) drawV4IntentPreview(enemyIntent, enemyPosition, idle?.second ?: 0)
                if (bossFall != null && (death || settling)) {
                    val dustStart = bossFall.startsAt + bossFall.duration * .48f
                    val dustEnd = victory?.startsAt ?: bossFall.endsAt
                    if (time >= dustStart) {
                        val dust = ((time - dustStart) / (dustEnd - dustStart)).coerceIn(0f, 1f)
                        drawV4BossDust(enemyPosition, dust, 1f - dust * dust)
                    }
                }
                if (beat != null) {
                    if (ultimateFrame != null) drawUltimateExplosion(art.ultimate, enemyPosition, ultimateFrame)
                    drawBeat(
                        beat, time, heroFeet, enemyPosition, art.fireBall, impactLabels[beat]?.heal,
                        answerCast?.takeIf { it.beat == beat },
                    )
                }
                shownDamage?.let { hit ->
                    impactLabels[hit]?.let { drawDamageLabels(hit, time, heroFeet, enemyPosition, it) }
                }
            }
        }
    }
}

private fun DrawScope.drawUltimateExplosion(clip: SurvivalV4Clip, feet: Offset, frame: Int) {
    val tint = if (frame < 6) .19f + frame * .029f else .24f
    drawRect(Color(0xFF4B132D).copy(alpha = tint))
    val scale = minOf(1f, feet.y * 384f / (size.width * ultimateSprite.baseY))
    drawSprite(clip, ultimateSprite, feet - Offset(size.width * .01f, 0f), frame, actorScale = scale)
}

internal fun arenaCrop(image: ImageBitmap, destination: IntSize, verticalBias: Float = 1f): IntRect {
    val ratio = destination.width.toFloat() / destination.height.coerceAtLeast(1)
    val width = (image.height * ratio).roundToInt().coerceIn(1, image.width)
    val height = (image.width / ratio.coerceAtLeast(.01f)).roundToInt().coerceIn(1, image.height)
    val left = (image.width - width) / 2
    val top = ((image.height - height) * verticalBias).roundToInt()
    return IntRect(left, top, left + width, top + height)
}

private fun DrawScope.drawChargeMarker(feet: Offset) {
    val ring = Size(size.height * .54f, size.height * .10f)
    val topLeft = feet - Offset(ring.width / 2f, ring.height * .46f)
    val amber = Color(0xFFFFCB82)
    drawOval(amber.copy(alpha = .22f), topLeft, ring)
    drawOval(Color(0xFF461D15), topLeft, ring, style = Stroke(size.height * .017f))
    drawOval(amber, topLeft, ring, style = Stroke(size.height * .007f))
}

private fun DrawScope.drawEliteMarker(feet: Offset) {
    val marker = Size(size.height * .18f, size.height * .04f)
    val position = feet - Offset(marker.width / 2f, marker.height * .3f)
    drawOval(Color(0xFF422A27), position, marker, style = Stroke(size.height * .011f))
    drawOval(Color(0xFFFAA84A), position, marker, style = Stroke(size.height * .005f))
}

private fun wormAttackProgress(relative: Int, beat: V4Beat): Float {
    val release = (beat.impact * .6f).toInt().coerceAtLeast(1)
    val releaseFrame = 11f / 16f
    if (relative < release) return releaseFrame * relative / release
    return releaseFrame + (1f - releaseFrame) * (relative - release) / (beat.duration - release).coerceAtLeast(1)
}

private fun frame(clip: SurvivalV4Clip, sprite: Sprite, actor: ActorArt, idleFrame: Int, progress: Float, contact: Float): Int {
    val count = clip.image.width / sprite.width
    if (clip === actor.idle) return idleFrame % count
    val phase = if (clip === actor.hit) contact else progress
    return (phase * count).toInt().coerceIn(0, count - 1)
}

private fun DrawScope.drawSprite(
    clip: SurvivalV4Clip, sprite: Sprite, feet: Offset, frame: Int, color: ColorFilter? = null, actorScale: Float = 1f,
) {
    val factor = size.width / 384f * sprite.scale * actorScale
    val width = (sprite.width * factor).roundToInt()
    val height = (sprite.height * factor).roundToInt()
    val left = (feet.x - width / 2f).roundToInt()
    val top = (feet.y - sprite.baseY * factor).roundToInt()
    val bounds = clip.bounds
    scale(width.toFloat() / sprite.width, height.toFloat() / sprite.height, pivot = Offset(left.toFloat(), top.toFloat())) {
        drawImage(
            clip.image,
            srcOffset = IntOffset(frame * sprite.width + bounds.left, bounds.top),
            srcSize = bounds.size,
            dstOffset = IntOffset(left + bounds.left, top + bounds.top),
            dstSize = bounds.size,
            colorFilter = color,
            filterQuality = FilterQuality.None,
        )
    }
}

private fun DrawScope.drawBeat(
    beat: V4Beat,
    time: Int,
    hero: Offset,
    enemy: Offset,
    fireBall: FireBallArt?,
    healingLabel: TextLayoutResult?,
    answerCast: V4AnswerCast?,
) {
    val heroCenter = hero - Offset(0f, size.height * .24f)
    val enemyCenter = enemy - Offset(0f, size.height * .13f)
    val relative = time - beat.startsAt
    val answerGuard = answerCast?.action == V4Action.GUARD
    val shieldCenter = heroCenter + Offset(size.width * .072f, 0f)
    if (beat.guarded && !answerGuard) {
        val color = Color(0xFF9DE8FF)
        val radius = size.height * .19f
        drawCircle(color.copy(alpha = .22f), radius, heroCenter)
        drawCircle(color.copy(alpha = .87f), radius, heroCenter, style = Stroke(size.height * .012f))
    }
    if (answerCast != null && time >= answerCast.releaseAt) {
        drawV4AnswerSpell(answerCast, time, wizardBookOffset(size.width, size.height), enemyCenter, shieldCenter)
    }
    val flames = fireBall?.takeIf { beat.kind == V4BeatKind.ENEMY_ATTACK }
    val projectile = when (beat.kind) {
        V4BeatKind.HERO_ATTACK -> if (answerCast == null) Triple(heroCenter, enemyCenter, Color(0xFFC4B5FD)) else null
        V4BeatKind.COUNTER -> Triple(heroCenter, enemyCenter, Color(0xFFC4B5FD))
        V4BeatKind.ENEMY_ATTACK -> Triple(enemyCenter, if (answerGuard) shieldCenter else heroCenter, Color(0xFFFFC190))
        else -> null
    }
    if (projectile != null) {
        val (from, to, color) = projectile
        val launch = (beat.impact * .6f).toInt()
        if (relative in launch until beat.impact) {
            val travel = (relative - launch).toFloat() / (beat.impact - launch)
            if (flames != null) {
                val mouth = from - Offset(size.width * .045f, 0f)
                val center = mouth + (to - mouth) * travel
                scale(-1f, 1f, center) { drawFireBallFrame(flames.move, center, travel) }
            } else {
                val center = from + (to - from) * travel
                drawLine(color.copy(alpha = .45f), center - (to - from) * .09f, center, size.height * .024f)
                drawCircle(color, size.height * .036f, center)
                drawCircle(Color.White, size.height * .014f, center)
            }
        } else if (flames != null && relative >= beat.impact) {
            val contact = (relative - beat.impact).toFloat() / (beat.duration - beat.impact)
            drawFireBallFrame(flames.explosion, to, contact)
        } else if (relative in beat.impact until beat.impact + 95) {
            val fade = 1f - (relative - beat.impact) / 95f
            drawCircle(color.copy(alpha = fade), size.height * (.14f - fade * .06f), to, style = Stroke(size.height * .013f))
        }
    }
    if (beat.kind == V4BeatKind.ENEMY_INTENT) {
        drawV4EnemyIntent(beat.intent, heroCenter, enemyCenter, relative.toFloat() / beat.duration)
    } else if (beat.kind == V4BeatKind.STATUS && time >= beat.hitsAt) {
        val progress = (time - beat.hitsAt).toFloat() / (beat.endsAt - beat.hitsAt)
        drawCircle(Color(0xFFFFAB6D).copy(alpha = 1f - progress), size.height * (.14f + progress * .12f), enemyCenter,
            style = Stroke(size.height * .013f))
    }
    if (time >= beat.hitsAt && healingLabel != null) {
        val rise = (time - beat.hitsAt).toFloat() / (beat.endsAt - beat.hitsAt)
        val healed = if (beat.enemyHealing > 0) enemyCenter else heroCenter
        if (beat.heroHealing > 0) drawV4EnemyIntent("REST", heroCenter, heroCenter, rise)
        drawImpactLabel(healingLabel, Color(0xFF96E1B2), healed - Offset(0f, size.height * (.20f + rise * .12f)))
    }
}

private fun DrawScope.drawDamageLabels(beat: V4Beat, time: Int, hero: Offset, enemy: Offset, labels: ImpactLabels) {
    val toHero = beat.kind == V4BeatKind.ENEMY_ATTACK
    val feet = if (toHero) hero else enemy
    val headOffset = if (toHero) .24f else .13f
    val rise = (time - beat.hitsAt).toFloat() / (beat.damageLabelEndsAt - beat.hitsAt)
    val anchor = feet - Offset(0f, size.height * (headOffset + .19f + rise * .1f))
    labels.damage?.let { drawImpactLabel(it, Color(0xFFFFE7AE), anchor) }
    labels.shield?.let {
        val shieldAnchor = if (labels.damage == null) anchor else anchor + Offset(0f, size.height * .12f)
        drawImpactLabel(it, Color(0xFF9DE8FF), shieldAnchor)
    }
}

private fun DrawScope.drawFireBallFrame(clip: SurvivalV4Clip, center: Offset, progress: Float) {
    val frames = clip.image.width / fireBallSprite.width
    val frame = (progress * frames).toInt().coerceIn(0, frames - 1)
    drawSprite(clip, fireBallSprite, center, frame)
}

private fun DrawScope.drawImpactLabel(
    label: TextLayoutResult,
    color: Color,
    anchor: Offset,
) {
    val position = anchor - Offset(label.size.width / 2f, 0f)
    drawText(label, color = Color(0xFF211723), topLeft = position + Offset(1.5f, 1.5f))
    drawText(label, color = color, topLeft = position)
}
