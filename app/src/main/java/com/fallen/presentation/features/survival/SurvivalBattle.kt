package com.fallen.presentation.features.survival

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.fallen.R
import com.fallen.domain.model.SurvivalAction
import com.fallen.domain.model.SurvivalChallenge
import com.fallen.domain.model.SurvivalEncounter
import com.fallen.domain.model.SurvivalFight
import com.fallen.domain.model.SurvivalQuestion
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.theme.LocalStudyPreferences
import kotlin.math.roundToLong

@Composable
internal fun SurvivalBattle(
    run: SurvivalRun,
    artwork: SurvivalArt,
    enabled: Boolean,
    speech: SpeechPlayer,
    motion: Boolean,
    playback: SurvivalPlayback?,
    elapsed: State<Float>,
    arenaHeight: Dp,
    viewport: Dp,
    questionState: SaveableStateHolder,
    questionKey: String?,
    waitingStageFrom: String?,
    victoryBoard: (@Composable () -> Unit)?,
    failure: @Composable () -> Unit,
    vocabulary: (@Composable () -> Unit)?,
    action: (SurvivalAction) -> Unit,
    answer: (String, Any) -> Unit,
    fallbackListening: (String) -> Unit,
) {
    val combat = run.combat
    val currentVitals = SurvivalVitals(run.heroHp, combat?.enemyHp ?: 0.0, combat?.heroShield ?: 0.0, combat?.shield ?: 0.0, run.energy)
    val vitals = remember(currentVitals, playback, elapsed, motion) {
        derivedStateOf(structuralEqualityPolicy()) {
            playback?.vitalsAt(if (motion) elapsed.value.toInt() else playback.duration) ?: currentVitals
        }
    }
    val charging = combat?.intent == "CHARGE" && playback == null
    val question = run.question
    val spellEffects = motion && LocalStudyPreferences.current.survivalEffects
    val cast = playback?.answerCast?.takeIf { spellEffects }
    val gathering by remember(cast, elapsed) { derivedStateOf { cast?.gatheringAt(elapsed.value.toInt()) == true } }
    val travel = playback?.stageTravel
    val travelling by remember(travel, elapsed) { derivedStateOf { travel != null && elapsed.value < travel.endsAt } }
    val won = run.status == SurvivalStatus.WON
    val closingBattle = won || playback?.after?.status == SurvivalStatus.WON
    var stagePosition by remember { mutableStateOf(Offset.Zero) }
    var answerOrigin by remember(questionKey) { mutableStateOf<Offset?>(null) }
    var bookPosition by remember(run.id, run.encounter.number, viewport, arenaHeight) { mutableStateOf<Offset?>(null) }
    val answerReveal = playback?.answerReveal ?: if (gathering && question != null) {
        playback?.selectedOption?.takeIf { it in question.options.indices }?.let { SurvivalAnswerReveal.Choices(it) }
    } else null
    val showQuestion = question != null && (playback == null || answerReveal != null || gathering)
    Box(Modifier.fillMaxWidth().then(if (spellEffects) {
        Modifier.onGloballyPositioned { stagePosition = it.positionInRoot() }
    } else Modifier)) {
        SurvivalBattleStage(
            viewport, arenaHeight * 1.42f,
            allowBoardOverlap = showQuestion,
            minimumArenaHeight = if (closingBattle && !showQuestion) 116.dp else 0.dp,
            status = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SurvivalBattlePath(run)
                    SurvivalBattleHud(run, combat.takeUnless { travelling }, vitals, artwork, run.encounter.enemyName())
                }
            },
            arena = {
                SurvivalBattlefield(
                    run, artwork, motion, playback, elapsed, charging, waitingStageFrom,
                    Modifier.fillMaxSize().then(if (spellEffects) {
                        Modifier.onGloballyPositioned { bookPosition = it.positionInRoot() + arenaBookOffset(it.size) }
                    } else Modifier),
                )
            },
            board = {
                if (won && victoryBoard != null) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        failure()
                        victoryBoard()
                    }
                } else if (waitingStageFrom != null) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) { failure() }
                } else if (playback != null && !showQuestion) {
                    Spacer(Modifier)
                } else {
                    SurvivalCommandBoard(bottomAligned = question == null) {
                        vocabulary?.invoke()
                        failure()
                        if (question != null && questionKey != null) {
                            questionState.SaveableStateProvider(questionKey) {
                                SurvivalLockedQuestion(
                                    run, question, enabled, speech, viewport < 390.dp, answerReveal,
                                    { if (spellEffects) answerOrigin = it - stagePosition }, answer, fallbackListening,
                                )
                            }
                        } else if (combat != null) {
                            SurvivalActionButtons(combat, enabled, viewport >= 460.dp, action)
                            if (viewport >= 460.dp) Spacer(Modifier.height(66.dp))
                        }
                    }
                }
            },
        )
        val book = bookPosition
        if (gathering && cast != null && book != null) {
            SurvivalAnswerFlight(cast, elapsed, answerOrigin, book - stagePosition, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun SurvivalBattlefield(
    run: SurvivalRun, artwork: SurvivalArt, motion: Boolean, playback: SurvivalPlayback?, elapsed: State<Float>,
    charging: Boolean, waitingStageFrom: String?, modifier: Modifier,
) {
    val tag = when {
        playback != null -> "survival_playback"
        waitingStageFrom != null -> "survival_advancing"
        else -> "survival_battlefield"
    }
    BoxWithConstraints(modifier.testTag(tag)) {
        val won = run.status == SurvivalStatus.WON
        val intent = run.combat?.takeIf { playback == null }?.let { fight ->
            SurvivalEnemyIntent.entries.firstOrNull { it.name == fight.intent } ?: SurvivalEnemyIntent.ATTACK
        }
        SurvivalArena(
            run.encounter, artwork, Modifier.fillMaxSize(),
            motion = motion, playback = playback?.takeIf { motion && it.duration > 0 }, elapsed = elapsed,
            effects = LocalStudyPreferences.current.survivalEffects, charging = charging,
            battleLayout = true,
            waitingStageFrom = waitingStageFrom,
            victoryScene = won,
        )
        val victoryBeat = playback?.victory
        val showVictory by remember(won, victoryBeat, elapsed) {
            derivedStateOf { won || (victoryBeat != null && elapsed.value >= victoryBeat.startsAt) }
        }
        if (showVictory) {
            val compact = maxHeight < 170.dp || maxWidth < 310.dp
            Box(Modifier.matchParentSize().testTag("survival_victory_scene"), contentAlignment = Alignment.TopCenter) {
                SurvivalVictoryBanner(
                    compact, entrance = {
                        if (won || victoryBeat == null) 1f else (elapsed.value - victoryBeat.startsAt) / 240f
                    },
                    modifier = Modifier.padding(top = if (compact) 6.dp else 14.dp, start = 12.dp, end = 12.dp),
                )
            }
        }
        val bossArriving by remember(playback, elapsed) {
            derivedStateOf { playback?.beatAt(elapsed.value.toInt())?.kind == SurvivalBeatKind.BOSS_ARRIVAL }
        }
        if (bossArriving) {
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 12.dp).testTag("survival_boss_entrance")
                    .survivalRewardFrame(SurvivalBattleColors.Heart).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.trum_cuoi), color = SurvivalBattleColors.Gold, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.fire_worm), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (intent != null) {
            val offset = if (run.encounter.enemy in listOf("BAT", "FIRE_WORM")) .22f else .46f
            SurvivalIntentMarker(
                intent,
                Modifier.offset(x = maxWidth * .76f - 19.5.dp, y = maxHeight * offset)
                    .semantics { contentDescription = "Ý định của quái: ${intent.label}" },
            )
            run.combat.pendingAction?.takeIf { run.question != null }?.let { action ->
                val colors = action.commandColors
                val heroHead = maxHeight * .92f - minOf(maxWidth * .29f, maxHeight * .61f)
                SurvivalBattleMarker(
                    action.commandIcon, colors.face, colors.highlight, colors.ink,
                    Modifier.offset(x = maxWidth * arenaHeroPosition - 19.5.dp, y = (heroHead - 45.dp).coerceAtLeast(0.dp))
                        .testTag("survival_selected_action")
                        .semantics { contentDescription = "Đòn đã chọn: ${action.label}" },
                )
            }
        }
        if (charging) {
            Surface(
                Modifier.align(Alignment.TopEnd).padding(8.dp).testTag("survival_charge_warning")
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = MaterialTheme.shapes.small, color = SurvivalBattleColors.Gold, contentColor = SurvivalBattleColors.Ink,
            ) {
                Text(stringResource(R.string.tich_luc), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SurvivalActionButtons(combat: SurvivalFight, enabled: Boolean, roomy: Boolean, action: (SurvivalAction) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 290.dp || LocalDensity.current.fontScale >= 1.3f
        val prominent = roomy && !compact
        val buttons: @Composable (Modifier) -> Unit = { modifier ->
            SurvivalCommandKey(SurvivalAction.ATTACK, modifier.testTag("survival_attack"), enabled, prominent) {
                action(SurvivalAction.ATTACK)
            }
            SurvivalCommandKey(SurvivalAction.GUARD, modifier.testTag("survival_guard"), enabled && combat.guardAvailable, prominent) {
                action(SurvivalAction.GUARD)
            }
        }
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons(Modifier) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SurvivalLockedQuestion(
    run: SurvivalRun,
    question: SurvivalQuestion,
    enabled: Boolean,
    speech: SpeechPlayer,
    dense: Boolean,
    answerReveal: SurvivalAnswerReveal?,
    onCastOrigin: (Offset) -> Unit,
    answer: (String, Any) -> Unit,
    fallbackListening: (String) -> Unit,
) {
    val listening = question.challenge == SurvivalChallenge.LISTEN
    val initializing = if (listening) speech.initializing.collectAsState().value else false
    var hasListeningVoice by remember(run.id, question.id, listening, speech, initializing) {
        mutableStateOf(!listening || voiceAvailable(speech))
    }
    if (listening) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            hasListeningVoice = voiceAvailable(speech)
        }
    }
    key(run.id, question.id, question.challenge) {
        if (answerReveal == null && listening && (initializing || !hasListeningVoice)) {
            if (initializing) {
                Text(stringResource(R.string.dang_chuan_bi_giong_doc_tieng))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.thiet_bi_chua_co_giong_doc))
            }
            SurvivalListeningFallback(enabled) { fallbackListening(question.id) }
        } else {
            SurvivalQuestionInput(
                question,
                "${run.id}/${question.id}",
                enabled = enabled,
                speech = speech,
                select = { answer(question.id, it) },
                spell = { answer(question.id, it) },
                onCastOrigin = onCastOrigin,
                onListeningUnavailable = { fallbackListening(question.id) },
                battleStyle = true,
                compactBattle = true,
                denseBattle = dense,
                answerReveal = answerReveal,
            )
        }
    }
}

internal fun voiceAvailable(speech: SpeechPlayer) =
    speech.configuration(false, false) != null || speech.configuration(true, false) != null

internal fun survivalPoints(value: Double): String {
    val hundredths = (value * 100).roundToLong()
    if (value > 0 && hundredths == 0L) return "<0,01"
    val whole = hundredths / 100
    val fraction = hundredths % 100
    if (fraction == 0L) return whole.toString()
    return "$whole,${fraction.toString().padStart(2, '0').trimEnd('0')}"
}

internal fun SurvivalEncounter.enemyName() = when (enemy) {
    "MUSHROOM" -> "Quái Nấm"
    "GOBLIN" -> "Goblin"
    "GOBLIN_ELITE" -> "Goblin tinh anh"
    "BAT" -> "Dơi"
    "SKELETON" -> "Bộ Xương"
    "SKELETON_ELITE" -> "Bộ Xương tinh anh"
    "SEA_SLIME" -> "Slime biển"
    "CRAB" -> "Cua"
    "CRAB_ELITE" -> "Cua tinh anh"
    "WALKING_CACTUS" -> "Xương Rồng"
    "SCORPION_ELITE" -> "Bọ Cạp tinh anh"
    "FIRE_WORM" -> "Fire Worm"
    else -> enemy
}
