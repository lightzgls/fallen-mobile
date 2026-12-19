package com.fallen.presentation.features.survival

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fallen.R
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalMotion
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.SurvivalRepository
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.Header
import com.fallen.presentation.theme.LocalStudyPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val answerRevealLingerMs = 650L
private const val staticAnswerRevealMs = 1200L

@Composable
internal fun SurvivalScreen(
    store: SurvivalRepository,
    speech: SpeechPlayer,
    owner: String,
    onLookup: (() -> Unit)? = null,
    onAnimationMeasured: ((startNanos: Long, endNanos: Long) -> Unit)? = null,
    showEntry: Boolean = false,
    savedWordIds: Set<String> = emptySet(),
    onSaveWord: suspend (Word) -> Unit,
    back: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val artwork = remember(context) { SurvivalArt(context.assets) }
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
    var playback by remember(store) { mutableStateOf<SurvivalPlayback?>(null) }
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
    var run by remember(store) { mutableStateOf<SurvivalRun?>(null) }
    var endlessRecord by remember(store) { mutableStateOf<Int?>(null) }
    var busy by remember(store) { mutableStateOf(true) }
    var failureCode by remember(store) { mutableStateOf<String?>(null) }
    var atEntry by rememberSaveable(owner) { mutableStateOf(showEntry) }
    var mode by rememberSaveable(owner) { mutableStateOf(SurvivalMode.JOURNEY) }
    var showingVocabulary by remember(owner) { mutableStateOf(false) }

    suspend fun load(operation: suspend () -> SurvivalRun?, turnFrom: SurvivalRun? = null, selectedOption: Int? = null) {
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
                if (turnFrom.status == SurvivalStatus.CHECKPOINT && fight != null) {
                    val bossArrival = result.encounter.enemy == "FIRE_WORM" && animate
                    val stageFrom = turnFrom.stageDepartureBackground()?.takeIf { animate }
                    if (stageFrom != null) withContext(Dispatchers.IO) {
                        artwork.load(stageFrom.lowercase())
                        artwork.load(result.encounter.background.lowercase())
                    }
                    if (bossArrival || opening != null || stageFrom != null) {
                        val before = result.copy(
                            energy = turnFrom.energy,
                            combat = fight.copy(enemyHp = fight.enemyHp + (opening?.damage ?: 0.0)),
                        )
                        val events = listOfNotNull(opening)
                        val beats = survivalBeats(
                            events, false, false, bossArrival = bossArrival, stageArrival = stageFrom != null,
                        )
                        elapsed.snapTo(0f)
                        if (foreground && pauseCount == refreshedPause) {
                            playback = SurvivalPlayback(before, result, beats, events, stageFrom = stageFrom)
                        }
                    }
                } else if (result.feedback != null) {
                    val events = result.feedback.events
                    val beats = survivalBeats(
                        events,
                        enemyDefeated = result.wins > turnFrom.wins,
                        heroDefeated = result.status == SurvivalStatus.LOST,
                        journeyContinues = result.status == SurvivalStatus.CHECKPOINT && !result.isRestCheckpoint,
                        journeyWon = result.status == SurvivalStatus.WON,
                        bossDefeated = turnFrom.encounter.enemy == "FIRE_WORM" && result.wins > turnFrom.wins,
                    )
                    elapsed.snapTo(0f)
                    playback = SurvivalPlayback(turnFrom, result, beats, selectedOption = selectedOption)
                }
            }
            run = result
            result?.endlessResult?.let { endlessRecord = it.record }
            failureCode = null
        } catch (failure: LearningException) {
            failureCode = failure.code
        } finally {
            busy = false
        }
    }

    fun submit(turnFrom: SurvivalRun? = null, selectedOption: Int? = null, operation: suspend () -> SurvivalRun?) {
        if (busy || playback != null) return
        busy = true
        scope.launch { load(operation, turnFrom, selectedOption) }
    }

    suspend fun refresh(): SurvivalRun? {
        val saved = store.saved(mode)
        endlessRecord = saved.endlessRecord
        return saved.run
    }

    LaunchedEffect(store) {
        load(::refresh)
    }
    LaunchedEffect(foreground, pauseCount, busy) {
        if (!foreground || pauseCount == refreshedPause || busy) return@LaunchedEffect
        refreshedPause = pauseCount
        if (failureCode == null) submit { refresh() }
    }
    LaunchedEffect(playback) {
        val turn = playback ?: return@LaunchedEffect
        val correct = turn.after.feedback?.correct == true || turn.after.openingUltimate != null
        val timed = animate && turn.duration > 0
        val cues = survivalSoundCues(turn.beats, turn.after.status, correct, timed)
        var nextCue = 0
        var vibrated = false
        val hapticAt = turn.beats.firstOrNull {
            it.kind != SurvivalBeatKind.BOSS_ARRIVAL && it.kind != SurvivalBeatKind.STAGE_TRAVEL
        }?.let { if (timed) it.hitsAt else 0 }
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
            withContext(BattlePace) {
                elapsed.animateTo(duration.toFloat(), tween(motion.survivalBattleDuration(duration), easing = LinearEasing)) {
                    playThrough(value)
                }
            }
            if (startNanos != null) onAnimationMeasured?.invoke(startNanos, System.nanoTime())
            if (turn.after.status == SurvivalStatus.LOST) {
                resultEntryRunId = turn.after.id
            }
        } else {
            playThrough(0f)
        }
        if (turn.answerReveal != null) delay(if (timed) answerRevealLingerMs else staticAnswerRevealMs)
        playback = null
    }
    LaunchedEffect(atEntry, run?.id, run?.status, run?.draft, run?.rest, run?.question?.id, failureCode) {
        scrollState.scrollTo(0)
    }
    fun selectMode(next: SurvivalMode) {
        submit {
            run = null
            mode = next
            refresh()
        }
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
    val replay = playback?.takeIf { (animate && it.duration > 0) || it.answerReveal != null }
    val current = replay?.before ?: run
    val questionKey = current?.question?.let { "${current.id}/${it.id}/${it.challenge}" }
    var savedQuestionKey by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    LaunchedEffect(questionKey, busy) {
        if (!busy && savedQuestionKey != questionKey) {
            savedQuestionKey?.let(questionState::removeState)
            savedQuestionKey = questionKey
        }
    }
    val enabled = !busy && pauseCount == refreshedPause && code == null && playback == null && !showingVocabulary
    val nextEncounter = run?.takeIf { it.status == SurvivalStatus.CHECKPOINT && it.draft == null && !it.rest }
    LaunchedEffect(nextEncounter, enabled, foreground, atEntry) {
        if (!atEntry && nextEncounter != null && enabled && foreground) {
            submit(nextEncounter) { store.begin(nextEncounter) }
        }
    }
    val showFailure: @Composable () -> Unit = {
        if (code == "EMPTY_SOURCE" && onLookup != null) {
            Text(stringResource(R.string.hanh_trinh_da_luu), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.chua_du_tu_de_tao_cau))
            ActionButton("Tra cứu thêm từ", Modifier.testTag("survival_lookup"), enabled = !busy, onClick = onLookup)
        } else if (code != null) {
            val message = when (code) {
                "EMPTY_SOURCE" -> "Chưa đủ từ để chơi."
                "CONFLICT" -> "Phiên đã thay đổi. Hãy tải lại để tiếp tục."
                else -> "Chưa tải được hành trình. Hãy thử lại."
            }
            ErrorText(message, if (busy) null else ({ submit(nextEncounter) { refresh() } }))
        }
    }
    if (atEntry) {
        SurvivalEntry(artwork, run, busy, enabled, ::navigateBack, showFailure,
            resume = { atEntry = false },
            start = {
                submit {
                    val next = store.start(mode)
                    atEntry = false
                    next
                }
            },
            mode = mode,
            endlessRecord = endlessRecord,
            selectMode = ::selectMode,
        )
        return
    }
    val waitingStageFrom = nextEncounter?.takeIf { animate && current == it }?.stageDepartureBackground()
    if (showingVocabulary && current?.mode == SurvivalMode.ENDLESS) {
        SurvivalVocabularySheet(current.id, store, speech, savedWordIds, onSaveWord) { showingVocabulary = false }
    }
    if (current != null && (current.status == SurvivalStatus.BATTLE || current.status == SurvivalStatus.WON || waitingStageFrom != null)) {
        val winner = run?.takeIf { it.status == SurvivalStatus.WON }
        val award = winner?.let { rememberVictoryAward(it.id, store) }
        SurvivalBattlePage(
            scrollState, busy, ::navigateBack, combatMode = true,
        ) { arenaHeight, viewport ->
            SurvivalBattle(
                current, artwork, enabled, speech, animate, replay, elapsed.asState(), arenaHeight, viewport,
                questionState, questionKey, waitingStageFrom,
                victoryBoard = if (winner != null) {
                    {
                        SurvivalResult(
                            winner, enabled, animateEntry = false, victoryAward = award,
                            restart = { submit { store.start(winner.mode) } },
                        )
                    }
                } else null,
                failure = showFailure,
                vocabulary = if (current.mode == SurvivalMode.ENDLESS && current.answers > 0 && replay == null) {
                    { SurvivalVocabularyButton(enabled) { speech.stop(); showingVocabulary = true } }
                } else null,
                action = { action -> submit { store.action(current, action, voiceAvailable(speech)) } },
                answer = { questionId, choice ->
                    submit(current, selectedOption = choice as? Int) { store.answer(current, questionId, choice) }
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
        SurvivalBattlePage(scrollState, busy && loading && code == null, ::navigateBack) { arenaHeight, _ ->
            SurvivalBattlePath(current)
            Box(Modifier.fillMaxWidth().testTag("survival_advancing")) {
                SurvivalArena(current.encounter, artwork, modifier = Modifier.height(arenaHeight), battleLayout = true)
            }
            if (code != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) { showFailure() }
            }
        }
        return
    }
    val draft = current?.draft
    if (current?.status == SurvivalStatus.CHECKPOINT && (draft != null || current.rest)) {
        val resting = draft == null
        val arriving = resting && enteringRest && animate && foreground
        val background = if (resting) current.restBackground() else current.draftBackground()
        SurvivalBattlePage(
            scrollState, busy, ::navigateBack,
            backdrop = {
                if (resting) {
                    SurvivalCampBackdrop(artwork, background, motion, arriving) { enteringRest = false }
                } else {
                    SurvivalMapBackdrop(artwork, background, Modifier.testTag("survival_draft_backdrop_$background"))
                }
            },
        ) { arenaHeight, _ ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (code != null) showFailure()
                Surface(color = SurvivalBattleColors.Night.copy(alpha = .88f), shape = SurvivalKeyRim) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SurvivalJourneyProgress(current)
                        SurvivalCheckpointVitals(current)
                    }
                }
            }
            if (draft != null) {
                SurvivalDraftScreen(
                    draft, current.upgrades, current.tokens, enabled, animate,
                    choose = { id -> submit { store.upgrade(current, id) } },
                    reroll = { submit { store.reroll(current) } },
                )
            } else if (!arriving) {
                Spacer(Modifier.height(arenaHeight * 1.12f))
                SurvivalRest(current, enabled) { choice -> submit { store.rest(current, choice) } }
            }
        }
        return
    }
    if (current?.status == SurvivalStatus.LOST) {
        SurvivalBattlePage(
            scrollState, busy, ::navigateBack,
            backdrop = { SurvivalMapBackdrop(artwork, current.encounter.background) },
        ) { _, _ ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                showFailure()
                if (current.mode == SurvivalMode.ENDLESS && current.answers > 0) {
                    SurvivalVocabularyButton(enabled) { showingVocabulary = true }
                }
                key(current.id) {
                    SurvivalResult(
                        current, enabled, animate && resultEntryRunId == current.id,
                        restart = { submit { store.start(current.mode) } },
                    )
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Header(SurvivalTitle, ::navigateBack)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(
            Modifier.fillMaxWidth().verticalScroll(scrollState).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            showFailure()
            when (current?.status) {
                null -> if (enabled) ActionButton("Bắt đầu hành trình", Modifier.testTag("survival_start")) {
                    submit { store.start(mode) }
                }
                SurvivalStatus.CHECKPOINT -> {
                    SurvivalJourneyProgress(current)
                    SurvivalCheckpointVitals(current)
                }
                SurvivalStatus.BATTLE, SurvivalStatus.WON, SurvivalStatus.LOST -> Unit
            }
        }
    }
}
