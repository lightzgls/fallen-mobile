package com.fallen.presentation.features.games

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.core.errors.LearningException
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.SurvivalMotion
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.HistoryStore
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.ExamplePassage
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.PronounceButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun SurvivalV4Screen(
    learning: FirebaseLearningStore,
    speech: SpeechPlayer,
    owner: String,
    history: HistoryStore? = null,
    onLookup: (() -> Unit)? = null,
    onAnimationMeasured: ((startNanos: Long, endNanos: Long) -> Unit)? = null,
    showEntry: Boolean = false,
    back: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val artwork = remember(context) { SurvivalV4Art(context.assets) }
    val store = remember(learning, owner) {
        SurvivalV4Store(learning.callable, SurvivalWriteJournal(context, "v4:$owner"))
    }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val questionState = rememberSaveableStateHolder()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val preferences = LocalStudyPreferences.current
    val motion = preferences.effectiveSurvivalMotion
    val animate = motion != SurvivalMotion.REDUCED && ValueAnimator.areAnimatorsEnabled()
    val bank by rememberUpdatedState(rememberSurvivalSoundBank())
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled by rememberUpdatedState(preferences.haptics && preferences.survivalHaptics)
    var playback by remember(store) { mutableStateOf<V4Playback?>(null) }
    var enteringRest by remember(store) { mutableStateOf(false) }
    var resultEntryRunId by remember(store) { mutableStateOf<String?>(null) }
    var pauseCount by remember(store) { mutableIntStateOf(0) }
    var refreshedPause by remember(store) { mutableIntStateOf(0) }
    var foreground by remember(lifecycle) { mutableStateOf(lifecycle.currentState == Lifecycle.State.RESUMED) }
    val elapsed = remember(store) { Animatable(0f) }
    DisposableEffect(lifecycle, speech, store) {
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                foreground = false
                pauseCount++
                playback = null
                enteringRest = false
                speech.stop()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                foreground = true
            }
        }
        lifecycle.addObserver(listener)
        onDispose {
            lifecycle.removeObserver(listener)
            speech.stop()
        }
    }
    var run by remember(store) { mutableStateOf<V4Run?>(null) }
    var busy by remember(store) { mutableStateOf(true) }
    var failureCode by remember(store) { mutableStateOf<String?>(null) }
    var atEntry by rememberSaveable(owner) { mutableStateOf(showEntry) }

    suspend fun load(operation: suspend () -> V4Run?, turnFrom: V4Run? = null, selectedOption: Int? = null) {
        try {
            val result = operation()
            val previous = run
            if (result?.isRestCheckpoint == true && previous != null && previous.id == result.id &&
                !previous.isRestCheckpoint && animate && foreground && pauseCount == refreshedPause
            ) {
                enteringRest = true
            }
            if (turnFrom != null && result != null && result.id == turnFrom.id &&
                result.version > turnFrom.version && foreground && pauseCount == refreshedPause
            ) {
                val opening = result.openingUltimate
                val fight = result.combat
                if (turnFrom.status == V4Status.CHECKPOINT && fight != null) {
                    val bossArrival = result.encounter.enemy == "FIRE_WORM" && animate
                    if (bossArrival || opening != null) {
                        val before = result.copy(
                            energy = turnFrom.energy,
                            combat = fight.copy(enemyHp = fight.enemyHp + (opening?.damage ?: 0.0)),
                        )
                        val events = listOfNotNull(opening)
                        val beats = survivalV4Beats(events, false, false, bossArrival = bossArrival)
                        elapsed.snapTo(0f)
                        playback = V4Playback(before, result, beats, events)
                    }
                } else if (result.feedback != null) {
                    val events = result.feedback.events
                    val beats = survivalV4Beats(
                        events,
                        enemyDefeated = result.wins > turnFrom.wins,
                        heroDefeated = result.status == V4Status.LOST,
                        journeyContinues = result.status == V4Status.CHECKPOINT && !result.isRestCheckpoint,
                        journeyWon = result.status == V4Status.WON,
                    )
                    elapsed.snapTo(0f)
                    playback = V4Playback(turnFrom, result, beats, selectedOption = selectedOption)
                }
            }
            run = result
            failureCode = null
        } catch (failure: LearningException) {
            failureCode = failure.code
        } finally {
            busy = false
        }
    }

    fun submit(turnFrom: V4Run? = null, selectedOption: Int? = null, operation: suspend () -> V4Run?) {
        if (busy || playback != null) return
        busy = true
        scope.launch { load(operation, turnFrom, selectedOption) }
    }

    LaunchedEffect(store) { load(store::recover) }
    LaunchedEffect(foreground, pauseCount, busy) {
        if (!foreground || pauseCount == refreshedPause || busy) return@LaunchedEffect
        refreshedPause = pauseCount
        if (failureCode == null) submit(operation = store::latest)
    }
    LaunchedEffect(playback) {
        val turn = playback ?: return@LaunchedEffect
        val correct = turn.after.feedback?.correct == true || turn.after.openingUltimate != null
        val timed = animate && turn.duration > 0
        val cues = survivalV4SoundCues(turn.beats, turn.after.status, correct, timed)
        var nextCue = 0
        var vibrated = false
        val hapticAt = turn.beats.firstOrNull { it.kind != V4BeatKind.BOSS_ARRIVAL }?.let { if (timed) it.hitsAt else 0 }
        fun playThrough(time: Float) {
            if (lifecycle.currentState != Lifecycle.State.RESUMED) return
            while (nextCue < cues.size && cues[nextCue].at <= time) {
                bank?.play(cues[nextCue].resource)
                nextCue++
            }
            if (!vibrated && hapticAt != null && time >= hapticAt) {
                vibrated = true
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(if (correct) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                }
            }
        }
        if (timed) {
            scrollState.scrollTo(0)
            playThrough(0f)
            val startNanos = onAnimationMeasured?.let { System.nanoTime() }
            val duration = if (preferences.survivalEffects) turn.durationWithDamage else turn.duration
            elapsed.animateTo(duration.toFloat(), tween(motion.survivalV4BattleDuration(duration), easing = LinearEasing)) {
                playThrough(value)
            }
            if (startNanos != null) onAnimationMeasured?.invoke(startNanos, System.nanoTime())
            if (turn.after.status == V4Status.WON || turn.after.status == V4Status.LOST) {
                resultEntryRunId = turn.after.id
            }
        } else {
            playThrough(0f)
        }
        playback = null
    }
    LaunchedEffect(atEntry, run?.id, run?.status, run?.draft, run?.rest, run?.question?.id, failureCode) {
        scrollState.scrollTo(0)
    }
    fun navigateBack() {
        when {
            showEntry && !atEntry && !busy -> {
                playback = null
                enteringRest = false
                atEntry = true
            }
            !showEntry || atEntry -> back()
        }
    }
    BackHandler(onBack = ::navigateBack)
    val code = failureCode
    val replay = playback?.takeIf { animate && it.duration > 0 }
    val current = replay?.before ?: run
    val questionKey = current?.question?.let { "${current.id}/${it.id}/${it.challenge}" }
    var savedQuestionKey by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    LaunchedEffect(questionKey, busy) {
        if (!busy && savedQuestionKey != questionKey) {
            savedQuestionKey?.let(questionState::removeState)
            savedQuestionKey = questionKey
        }
    }
    val enabled = !busy && pauseCount == refreshedPause && code == null && playback == null
    val nextEncounter = run?.takeIf { it.status == V4Status.CHECKPOINT && it.draft == null && !it.rest }
    LaunchedEffect(nextEncounter, enabled, foreground, atEntry) {
        if (!atEntry && nextEncounter != null && enabled && foreground) {
            submit(nextEncounter) { store.begin(nextEncounter) }
        }
    }
    val showFailure: @Composable () -> Unit = {
        if (code == "EMPTY_SOURCE" && onLookup != null) {
            Text("Hành trình đã lưu", style = MaterialTheme.typography.titleMedium)
            Text("Chưa đủ từ để tạo câu hỏi. Tra thêm từ rồi quay lại lượt này.")
            ActionButton("Tra cứu thêm từ", Modifier.testTag("v4_lookup"), enabled = !busy, onClick = onLookup)
        } else if (code != null) {
            val message = when (code) {
                "EMPTY_SOURCE" -> "Hãy học thêm từ để có đủ câu hỏi hợp lệ."
                "FEATURE_UNAVAILABLE" -> "$SurvivalV4Title chưa mở trên máy chủ này."
                "CONFLICT", "COMMAND_REUSED" -> "Phiên đã thay đổi. Hãy tải lại để tiếp tục."
                "COMMAND_PENDING" -> "Lượt trước đang chờ xác nhận. Hãy thử lại để khôi phục hành trình."
                else -> "Chưa tải được hành trình. Hãy thử lại."
            }
            ErrorText(message, if (busy) null else ({ submit(nextEncounter, operation = store::recover) }))
        }
    }
    if (atEntry) {
        SurvivalV4Entry(artwork, run, busy, enabled, ::navigateBack, showFailure,
            resume = { atEntry = false },
            start = { prior ->
                submit {
                    val next = if (prior == null) store.start() else store.restart(prior)
                    atEntry = false
                    next
                }
            },
        )
        return
    }
    if (current?.status == V4Status.BATTLE) {
        SurvivalV4BattlePage(
            scrollState, busy, ::navigateBack, combatMode = true,
        ) { arenaHeight, viewport ->
            SurvivalV4Battle(
                current, artwork, enabled, speech, animate, replay, elapsed.asState(), arenaHeight, viewport,
                questionState, questionKey,
                failure = showFailure,
                action = { action -> submit {
                    val lookup = history?.vocabularyLookupIds(owner).orEmpty()
                        .filter { it.matches(publishedWordId) }.distinct()
                    store.action(current, action, voiceAvailable(speech), lookup)
                } },
                answer = { questionId, choice, responseMs ->
                    submit(current, selectedOption = choice as? Int) { store.answer(current, questionId, choice, responseMs) }
                },
                fallbackListening = { questionId -> submit { store.fallbackListening(current, questionId) } },
            )
        }
        return
    }
    if (current != null && current == nextEncounter) {
        var loading by remember(current.id, current.version) { mutableStateOf(false) }
        LaunchedEffect(busy, code) {
            loading = false
            if (busy && code == null) {
                delay(400)
                loading = true
            }
        }
        SurvivalV4BattlePage(scrollState, busy && loading && code == null, ::navigateBack) { arenaHeight, _ ->
            SurvivalV4BattlePath(current)
            Box(Modifier.fillMaxWidth().testTag("v4_advancing")) {
                SurvivalV4Arena(current.encounter, artwork, modifier = Modifier.height(arenaHeight), battleLayout = true)
            }
            if (code != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) { showFailure() }
            }
        }
        return
    }
    val draft = current?.draft
    if (current?.status == V4Status.CHECKPOINT && (draft != null || current.rest)) {
        val resting = draft == null
        val arriving = resting && enteringRest && animate && foreground
        val background = if (resting) current.restBackground() else current.draftBackground()
        SurvivalV4BattlePage(
            scrollState, busy, ::navigateBack,
            backdrop = {
                if (resting) {
                    SurvivalV4CampBackdrop(artwork, background, motion, arriving) { enteringRest = false }
                } else {
                    SurvivalV4MapBackdrop(artwork, background, Modifier.testTag("v4_draft_backdrop_$background"))
                }
            },
        ) { arenaHeight, _ ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (code != null) showFailure()
                Surface(color = V4BattleColors.Night.copy(alpha = .88f), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SurvivalV4JourneyProgress(current)
                        SurvivalV4CheckpointVitals(current)
                    }
                }
            }
            if (draft != null) {
                SurvivalV4Draft(
                    draft, current.upgrades, current.tokens, enabled, animate,
                    choose = { id -> submit { store.upgrade(current, id) } },
                    reroll = { submit { store.reroll(current) } },
                )
            } else if (!arriving) {
                Spacer(Modifier.height(arenaHeight * 1.12f))
                SurvivalV4Rest(current, enabled) { choice -> submit { store.rest(current, choice) } }
            }
        }
        return
    }
    if (current != null && (current.status == V4Status.WON || current.status == V4Status.LOST)) {
        SurvivalV4BattlePage(
            scrollState, busy, ::navigateBack,
            backdrop = { SurvivalV4MapBackdrop(artwork, current.encounter.background) },
        ) { arenaHeight, _ ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                showFailure()
                key(current.id) {
                    SurvivalV4Result(
                        current, store, artwork, arenaHeight, enabled, animate && resultEntryRunId == current.id,
                        restart = { submit(operation = store::start) },
                    )
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Header(SurvivalV4Title, ::navigateBack)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(
            Modifier.fillMaxWidth().verticalScroll(scrollState).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            showFailure()
            when (current?.status) {
                null -> if (enabled) ActionButton("Bắt đầu hành trình", Modifier.testTag("v4_start")) {
                    submit(operation = store::start)
                }
                V4Status.CHECKPOINT -> {
                    SurvivalV4JourneyProgress(current)
                    SurvivalV4CheckpointVitals(current)
                }
                V4Status.BATTLE, V4Status.WON, V4Status.LOST -> Unit
            }
        }
    }
}

@Composable
private fun SurvivalV4JourneyProgress(run: V4Run) {
    val colors = MaterialTheme.colorScheme
    val position = "Ải ${run.encounter.stage} · Trận ${run.encounter.number}/12"
    val score = "${run.wins}/12 trận thắng"
    val ended = run.status == V4Status.WON || run.status == V4Status.LOST
    val label = when {
        ended -> score
        run.rest -> "Tiếp theo · $position"
        else -> position
    }
    Column(
        Modifier.fillMaxWidth().testTag("v4_journey_progress").semantics(mergeDescendants = true) {
            stateDescription = if (ended) "Kết thúc tại $position" else score
        },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { stage ->
                Row(
                    Modifier.weight(1f).height(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { offset ->
                        val number = stage * 3 + offset + 1
                        val won = number <= run.wins
                        val current = number == run.encounter.number
                        val color = when {
                            won -> colors.primary
                            current && run.status == V4Status.LOST -> colors.error
                            current -> colors.tertiary
                            else -> colors.outlineVariant
                        }
                        Box(Modifier.weight(1f).height(if (won || current) 8.dp else 3.dp)
                            .background(color, RoundedCornerShape(4.dp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun SurvivalV4CheckpointVitals(run: V4Run) {
    Row(
        Modifier.fillMaxWidth().testTag("v4_checkpoint_vitals").semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LifeBar("Pháp sư", run.heroHp, run.heroMaxHp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Năng lượng ${run.energy}/${run.maxEnergy}", style = MaterialTheme.typography.labelLarge)
            V4EnergyTrack(run.energy, run.maxEnergy, Modifier.fillMaxWidth().testTag("v4_checkpoint_energy"))
        }
    }
}

@Composable
private fun SurvivalV4Result(
    run: V4Run,
    store: SurvivalV4Store,
    artwork: SurvivalV4Art,
    arenaHeight: Dp,
    enabled: Boolean,
    animateEntry: Boolean,
    restart: () -> Unit,
) {
    val won = run.status == V4Status.WON
    val accent = if (won) V4BattleColors.Gold else V4BattleColors.Heart
    val accuracy = if (run.answers == 0) 0 else (100.0 * run.correct / run.answers).roundToInt()
    var rewards by remember { mutableStateOf<V4Rewards?>(null) }
    var loadingRewards by remember { mutableStateOf(won) }
    var rewardFailed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var showUpgrades by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Animatable(if (animateEntry) 0f else 1f) }
    val entranceMs = LocalStudyPreferences.current.effectiveSurvivalMotion.duration(if (won) 320f else 200f)

    LaunchedEffect(entrance) {
        if (entrance.value < 1f) {
            entrance.animateTo(1f, tween(entranceMs, easing = FastOutSlowInEasing))
        }
    }
    if (won) {
        LaunchedEffect(store, run.id, retry) {
            loadingRewards = true
            rewardFailed = false
            try {
                rewards = store.summary(run.id).rewards
            } catch (_: LearningException) {
                rewardFailed = true
            } finally {
                loadingRewards = false
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().testTag("v4_result_overview").survivalV4RewardFrame(accent).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).graphicsLayer {
                    val progress = entrance.value
                    scaleX = .7f + .3f * progress
                    scaleY = scaleX
                    alpha = .4f + .6f * progress
                    translationY = (if (won) 10.dp else -6.dp).toPx() * (1f - progress)
                }.testTag(if (won) "v4_result_victory" else "v4_result_defeat")
                    .survivalV4RewardFrame(accent),
                contentAlignment = Alignment.Center,
            ) {
                V4PixelMark(if (won) V4PixelIcon.Blades else V4PixelIcon.Heart, accent, Modifier.size(24.dp))
            }
            Text(
                if (won) "Chiến thắng" else "Thất bại",
                Modifier.weight(1f).semantics { heading() },
                color = if (won) accent else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Text(
            if (won) "Đã hạ ${run.encounter.enemyName()}" else "Dừng tại ${run.encounter.enemyName()}",
            style = MaterialTheme.typography.titleMedium,
        )
        if (won) {
            Box(Modifier.fillMaxWidth().height(minOf(arenaHeight * .86f, 210.dp)).testTag("v4_victory_scene")) {
                SurvivalV4Arena(
                    run.encounter, artwork, effects = LocalStudyPreferences.current.survivalEffects,
                    modifier = Modifier.fillMaxSize(), battleLayout = true, victoryScene = true,
                )
            }
        }
        SurvivalV4JourneyProgress(run)
        Text("${run.correct}/${run.answers} câu trả lời đúng · $accuracy% chính xác")
        rewards?.let { reward ->
            if (reward.xp > 0) {
                val xp = remember(reward.xp) {
                    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(reward.xp)
                }
                Text("+$xp XP", color = accent, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            }
            if (reward.firstBossDefeated) {
                Text("Thành tích · Lần đầu hạ Fire Worm", style = MaterialTheme.typography.labelLarge)
            }
        }
        when {
            loadingRewards -> LinearProgressIndicator(Modifier.fillMaxWidth())
            rewardFailed -> ErrorText("Chưa tải được phần thưởng.") { retry++ }
        }
    }

    val keyColors = if (enabled) V4AttackKeyColors else V4DisabledKeyColors
    SurvivalV4PixelKey(
        Modifier.testTag("v4_result_restart"), keyColors, enabled, 56.dp,
        PaddingValues(horizontal = 14.dp, vertical = 10.dp), Arrangement.Center, restart,
    ) {
        Text("Chơi mới", color = keyColors.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    if (run.upgrades.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().survivalV4RewardFrame(V4BattleColors.Edge).padding(horizontal = 10.dp)) {
            TextButton(onClick = { showUpgrades = !showUpgrades }) {
                Text(if (showUpgrades) "Ẩn nâng cấp" else "Nâng cấp đã chọn")
            }
            if (showUpgrades) {
                for (upgrade in run.upgrades) {
                    Text(
                        "${upgrade.title} · Cấp ${upgrade.level}",
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SurvivalV4Battle(
    run: V4Run,
    artwork: SurvivalV4Art,
    enabled: Boolean,
    speech: SpeechPlayer,
    motion: Boolean,
    playback: V4Playback?,
    elapsed: State<Float>,
    arenaHeight: Dp,
    viewport: Dp,
    questionState: SaveableStateHolder,
    questionKey: String?,
    failure: @Composable () -> Unit,
    action: (V4Action) -> Unit,
    answer: (String, Any, Int?) -> Unit,
    fallbackListening: (String) -> Unit,
) {
    val combat = run.combat ?: return
    val currentVitals = V4Vitals(run.heroHp, combat.enemyHp, combat.heroShield, combat.shield, run.energy)
    val vitals = remember(currentVitals, playback, elapsed) {
        derivedStateOf(structuralEqualityPolicy()) {
            playback?.vitalsAt(elapsed.value.toInt()) ?: currentVitals
        }
    }
    val charging = combat.intent == "CHARGE" && playback == null
    val question = run.question
    val wrongAnswer = playback?.after?.feedback?.takeUnless { it.correct }
    val selectedOption = playback?.selectedOption
    val answerReveal = if (question != null && wrongAnswer != null && selectedOption != null) {
        val correctOption = question.options.indexOf(wrongAnswer.solution)
        if (correctOption >= 0 && selectedOption in question.options.indices && correctOption != selectedOption) {
            SurvivalAnswerReveal(selectedOption, correctOption)
        } else null
    } else null
    SurvivalV4BattleStage(
        viewport, arenaHeight * 1.42f,
        allowBoardOverlap = question != null && (playback == null || answerReveal != null),
        status = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SurvivalV4BattlePath(run)
                SurvivalV4BattleHud(run, combat, vitals, artwork, run.encounter.enemyName())
            }
        },
        arena = {
            SurvivalV4Battlefield(run, artwork, motion, playback, elapsed, charging, Modifier.fillMaxSize())
        },
        board = {
            if (playback != null && answerReveal == null) {
                Spacer(Modifier)
            } else {
                SurvivalV4CommandBoard(bottomAligned = question == null) {
                    failure()
                    if (question != null && questionKey != null) {
                        questionState.SaveableStateProvider(questionKey) {
                            SurvivalV4LockedQuestion(
                                run, question, enabled, speech, viewport < 390.dp, answerReveal, answer, fallbackListening,
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().heightIn(min = 68.dp * LocalDensity.current.fontScale)) {
                            run.feedback?.takeUnless { it.correct }?.let { SurvivalV4Correction(it, speech) }
                        }
                        SurvivalV4ActionButtons(combat, enabled, viewport >= 460.dp, action)
                        if (viewport >= 460.dp) Spacer(Modifier.height(66.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun SurvivalV4Battlefield(
    run: V4Run, artwork: SurvivalV4Art, motion: Boolean, playback: V4Playback?, elapsed: State<Float>,
    charging: Boolean, modifier: Modifier,
) {
    BoxWithConstraints(modifier.testTag(if (playback == null) "v4_battlefield" else "v4_playback")) {
        SurvivalV4Arena(
            run.encounter, artwork, motion, playback, elapsed,
            effects = LocalStudyPreferences.current.survivalEffects, charging = charging,
            modifier = Modifier.fillMaxSize(), battleLayout = true,
        )
        val bossArriving by remember(playback, elapsed) {
            derivedStateOf { playback?.beatAt(elapsed.value.toInt())?.kind == V4BeatKind.BOSS_ARRIVAL }
        }
        if (bossArriving) {
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 12.dp).testTag("v4_boss_entrance")
                    .survivalV4RewardFrame(V4BattleColors.Heart).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Trùm cuối", color = V4BattleColors.Gold, style = MaterialTheme.typography.labelMedium)
                Text("Fire Worm", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (playback == null && run.combat != null) {
            val offset = if (run.encounter.enemy in listOf("BAT", "FIRE_WORM")) .22f else .46f
            val intent = V4EnemyIntent.entries.firstOrNull { it.name == run.combat.intent } ?: V4EnemyIntent.ATTACK
            SurvivalV4IntentMarker(
                intent,
                Modifier.offset(x = maxWidth * .76f - 19.5.dp, y = maxHeight * offset)
                    .semantics { contentDescription = "Ý định của quái: ${intent.label}" },
            )
            run.combat.pendingAction?.takeIf { run.question != null }?.let { action ->
                val colors = action.commandColors
                val heroHead = maxHeight * .92f - minOf(maxWidth * .29f, maxHeight * .61f)
                SurvivalV4BattleMarker(
                    action.commandIcon, colors.face, colors.highlight, colors.ink,
                    Modifier.offset(x = maxWidth * v4HeroPosition - 19.5.dp, y = (heroHead - 45.dp).coerceAtLeast(0.dp))
                        .testTag("v4_selected_action")
                        .semantics { contentDescription = "Đòn đã chọn: ${action.label}" },
                )
            }
        }
        if (charging) {
            Surface(
                Modifier.align(Alignment.TopEnd).padding(8.dp).testTag("v4_charge_warning")
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = MaterialTheme.shapes.small, color = V4BattleColors.Gold, contentColor = V4BattleColors.Ink,
            ) {
                Text("Tích lực", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SurvivalV4ActionButtons(combat: V4Fight, enabled: Boolean, roomy: Boolean, action: (V4Action) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 290.dp || LocalDensity.current.fontScale >= 1.3f
        val prominent = roomy && !compact
        val buttons: @Composable (Modifier) -> Unit = { modifier ->
            SurvivalV4CommandKey(V4Action.ATTACK, modifier.testTag("v4_attack"), enabled, prominent) {
                action(V4Action.ATTACK)
            }
            SurvivalV4CommandKey(V4Action.GUARD, modifier.testTag("v4_guard"), enabled && combat.guardAvailable, prominent) {
                action(V4Action.GUARD)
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
private fun SurvivalV4LockedQuestion(
    run: V4Run,
    question: SurvivalQuestion,
    enabled: Boolean,
    speech: SpeechPlayer,
    dense: Boolean,
    answerReveal: SurvivalAnswerReveal?,
    answer: (String, Any, Int?) -> Unit,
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
                Text("Đang chuẩn bị giọng đọc tiếng Anh.")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Text("Thiết bị chưa có giọng đọc tiếng Anh phù hợp.")
            }
            V4ListeningFallback(enabled) { fallbackListening(question.id) }
        } else {
            val timing = remember { SurvivalResponseTime(SystemClock::elapsedRealtime) }
            if (enabled) {
                LifecycleResumeEffect(timing) {
                    timing.resume()
                    onPauseOrDispose { timing.pause() }
                }
            }
            SurvivalQuestionInput(
                question,
                "${run.id}/${question.id}",
                feedback = null,
                selected = null,
                enabled = enabled,
                speech = speech,
                select = { answer(question.id, it, timing.elapsed()) },
                spell = { answer(question.id, it, timing.elapsed()) },
                onListeningUnavailable = { fallbackListening(question.id) },
                battleStyle = true,
                compactBattle = true,
                denseBattle = dense,
                answerReveal = answerReveal,
            )
        }
    }
}

@Composable
private fun SurvivalV4Correction(feedback: V4Feedback, speech: SpeechPlayer) {
    val explanation = feedback.explanation
    val translation = feedback.meaning.takeIf { it.isNotBlank() && !it.equals(feedback.solution, ignoreCase = true) }
        ?: explanation?.spelling?.takeIf { it.isNotBlank() && !it.equals(feedback.solution, ignoreCase = true) }
    var showExplanation by remember(feedback) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().testTag("v4_feedback")
            .semantics { stateDescription = "Đáp án đúng" }
            .background(V4BattleColors.PaperInset, V4KeyRim).border(1.dp, V4BattleColors.Edge, V4KeyRim)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).background(V4CorrectKeyColors.rim, V4KeyFace),
            contentAlignment = Alignment.Center,
        ) {
            V4PixelMark(V4PixelIcon.Check, V4BattleColors.Light, Modifier.size(20.dp))
        }
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                feedback.solution, color = V4BattleColors.Ink,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
            )
            translation?.let { Text(it, color = V4BattleColors.Rune, style = MaterialTheme.typography.bodyMedium) }
        }
        if (explanation != null) {
            SurvivalV4PixelKey(
                Modifier.size(48.dp).testTag("v4_explanation").semantics { contentDescription = "Xem giải thích" },
                V4KeyColors(V4BattleColors.Edge, V4BattleColors.Paper, V4BattleColors.Light, V4BattleColors.Rune),
                enabled = true, minHeight = 48.dp, padding = PaddingValues(0.dp),
                arrangement = Arrangement.Center, onClick = { showExplanation = true },
            ) {
                V4PixelMark(V4PixelIcon.Info, V4BattleColors.Rune, Modifier.size(20.dp))
            }
        }
    }
    if (showExplanation && explanation != null) {
        SurvivalV4Explanation(explanation, feedback.meaning, speech) { showExplanation = false }
    }
}

@Composable
private fun SurvivalV4Explanation(explanation: V4Explanation, meaning: String, speech: SpeechPlayer, close: () -> Unit) {
    var unavailable by remember { mutableStateOf(false) }
    DisposableEffect(speech) { onDispose { speech.stop() } }
    AlertDialog(
        onDismissRequest = close,
        modifier = Modifier.testTag("v4_explanation_dialog"),
        shape = V4KeyRim,
        containerColor = V4BattleColors.Paper,
        title = { Text(explanation.spelling, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                explanation.phonetic?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (meaning.isNotBlank() && meaning != explanation.spelling) Text(meaning)
                explanation.example?.let { ExamplePassage(it, explanation.exampleTranslation.orEmpty()) }
                PronounceButton("Nghe từ", "v4_explanation_audio", AppIcon.Audio) {
                    unavailable = false
                    speech.pronounceSurvivalWord("v4-explanation", explanation.spelling) { unavailable = true }
                }
                if (unavailable) Text("Không phát được giọng đọc tiếng Anh.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Đóng") } },
    )
}

private fun voiceAvailable(speech: SpeechPlayer) =
    speech.configuration(false, false) != null || speech.configuration(true, false) != null

private val publishedWordId = Regex("[A-Za-z0-9_-]{1,160}")

@Composable
private fun LifeBar(label: String, hp: Double, maxHp: Double) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Text("${survivalV4Points(hp)}/${survivalV4Points(maxHp)} HP", style = MaterialTheme.typography.bodyMedium)
    LinearProgressIndicator(progress = { (hp / maxHp).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
}

internal fun survivalV4Points(value: Double): String {
    val hundredths = (value * 100).roundToLong()
    if (value > 0 && hundredths == 0L) return "<0,01"
    val whole = hundredths / 100
    val fraction = hundredths % 100
    if (fraction == 0L) return whole.toString()
    return "$whole,${fraction.toString().padStart(2, '0').trimEnd('0')}"
}

private fun V4Encounter.enemyName() = when (enemy) {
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
