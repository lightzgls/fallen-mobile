package com.fallen.presentation.features.survival

import androidx.compose.ui.res.stringResource
import com.fallen.R
import com.fallen.domain.model.GUEST_OWNER
import com.fallen.domain.port.VocabularyStore
import com.fallen.domain.port.SurvivalV4Repository
import com.fallen.domain.port.LearnerProfileStore
import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.SurvivalMotion
import com.fallen.core.network.offline
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.model.Word
import java.util.UUID
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.Header
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import com.fallen.domain.model.V4Status
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4Action
import com.fallen.domain.model.V4Fight
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.SurvivalChallenge
import com.fallen.domain.model.SurvivalQuestion
import com.fallen.domain.model.V4Encounter

private const val answerRevealLingerMs = 650L
private const val staticAnswerRevealMs = 1200L

@Composable
internal fun SurvivalV4Screen(
    survival: SurvivalV4Repository,
    speech: SpeechPlayer,
    owner: String,
    profiles: LearnerProfileStore,
    vocabulary: VocabularyStore? = null,
    history: HistoryStore? = null,
    onLookup: (() -> Unit)? = null,
    onAnimationMeasured: ((startNanos: Long, endNanos: Long) -> Unit)? = null,
    showEntry: Boolean = false,
    savedWordIds: Set<String> = emptySet(),
    onSaveWord: (suspend (Word) -> Unit)? = null,
    back: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val artwork = remember(context) { SurvivalV4Art(context.assets) }
    var localMode by rememberSaveable(owner) { mutableStateOf((owner == GUEST_OWNER || context.offline()) && survival.offlineAvailable) }
    val store = survival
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
    var endlessRecord by remember(store) { mutableStateOf<Int?>(null) }
    var busy by remember(store) { mutableStateOf(true) }
    var failureCode by remember(store) { mutableStateOf<String?>(null) }
    var atEntry by rememberSaveable(owner) { mutableStateOf(showEntry) }
    var mode by rememberSaveable(owner) { mutableStateOf(V4Mode.JOURNEY) }
    var showingVocabulary by remember(owner) { mutableStateOf(false) }
    var preparedVocabularyRun by remember(store) { mutableStateOf<String?>(null) }
    val wordCommands = remember(owner) { mutableMapOf<String, String>() }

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
                        val beats = survivalV4Beats(
                            events, false, false, bossArrival = bossArrival, stageArrival = stageFrom != null,
                        )
                        elapsed.snapTo(0f)
                        if (foreground && pauseCount == refreshedPause) {
                            playback = V4Playback(before, result, beats, events, stageFrom = stageFrom)
                        }
                    }
                } else if (result.feedback != null) {
                    val events = result.feedback.events
                    val beats = survivalV4Beats(
                        events,
                        enemyDefeated = result.wins > turnFrom.wins,
                        heroDefeated = result.status == V4Status.LOST,
                        journeyContinues = result.status == V4Status.CHECKPOINT && !result.isRestCheckpoint,
                        journeyWon = result.status == V4Status.WON,
                        bossDefeated = turnFrom.encounter.enemy == "FIRE_WORM" && result.wins > turnFrom.wins,
                    )
                    elapsed.snapTo(0f)
                    playback = V4Playback(turnFrom, result, beats, selectedOption = selectedOption)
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

    fun submit(turnFrom: V4Run? = null, selectedOption: Int? = null, operation: suspend () -> V4Run?) {
        if (busy || playback != null) return
        busy = true
        scope.launch { load(operation, turnFrom, selectedOption) }
    }

    // Guests run both modes on the device; signed-in learners keep Journey on their account.
    fun runsLocally(mode: V4Mode) = localMode && (mode == V4Mode.ENDLESS || owner == GUEST_OWNER)
    fun journeyUnavailable() = mode == V4Mode.JOURNEY && !runsLocally(mode) && (owner == GUEST_OWNER || context.offline())

    suspend fun refresh(recover: Boolean = true): V4Run? {
        store.localMode = runsLocally(mode)
        if (journeyUnavailable()) throw LearningException("UNAVAILABLE")
        val saved = if (recover) store.recover(mode) else store.latestMode(mode)
        if (mode == V4Mode.ENDLESS) endlessRecord = saved.endlessRecord ?: saved.run?.endlessResult?.record
        return saved.run
    }

    LaunchedEffect(store) {
        if (atEntry && journeyUnavailable()) busy = false
        else load({ refresh() })
    }
    LaunchedEffect(store, run?.id, run?.answers?.div(5), foreground) {
        val active = run ?: return@LaunchedEffect
        if (active.mode != V4Mode.ENDLESS || !foreground || active.status == V4Status.LOST) return@LaunchedEffect
        try {
            val profile = profiles.read(owner)
            store.prepareVocabulary(
                active.id, profile.selectedTopicIds, profile.level?.code ?: "A1",
                history?.recentQueries(owner).orEmpty(),
            )
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            Unit
        }
        preparedVocabularyRun = active.id
    }
    LaunchedEffect(foreground, pauseCount, busy) {
        if (!foreground || pauseCount == refreshedPause || busy) return@LaunchedEffect
        refreshedPause = pauseCount
        if (failureCode == null) submit { refresh(recover = false) }
    }
    LaunchedEffect(playback) {
        val turn = playback ?: return@LaunchedEffect
        val correct = turn.after.feedback?.correct == true || turn.after.openingUltimate != null
        val timed = animate && turn.duration > 0
        val cues = survivalV4SoundCues(turn.beats, turn.after.status, correct, timed)
        var nextCue = 0
        var vibrated = false
        val hapticAt = turn.beats.firstOrNull {
            it.kind != V4BeatKind.BOSS_ARRIVAL && it.kind != V4BeatKind.STAGE_TRAVEL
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
            elapsed.animateTo(duration.toFloat(), tween(motion.survivalV4BattleDuration(duration), easing = LinearEasing)) {
                playThrough(value)
            }
            if (startNanos != null) onAnimationMeasured?.invoke(startNanos, System.nanoTime())
            if (turn.after.status == V4Status.LOST) {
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
    fun selectMode(next: V4Mode) {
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
    val preparingVocabulary = run?.mode == V4Mode.ENDLESS && run?.status != V4Status.LOST && preparedVocabularyRun != run?.id
    val enabled = !busy && !preparingVocabulary && pauseCount == refreshedPause && code == null && playback == null && !showingVocabulary
    val nextEncounter = run?.takeIf { it.status == V4Status.CHECKPOINT && it.draft == null && !it.rest }
    LaunchedEffect(nextEncounter, enabled, foreground, atEntry) {
        if (!atEntry && nextEncounter != null && enabled && foreground) {
            submit(nextEncounter) { store.begin(nextEncounter) }
        }
    }
    val showFailure: @Composable () -> Unit = {
        if (code == "EMPTY_SOURCE" && onLookup != null) {
            Text(stringResource(R.string.hanh_trinh_da_luu), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.chua_du_tu_de_tao_cau))
            ActionButton("Tra cứu thêm từ", Modifier.testTag("v4_lookup"), enabled = !busy, onClick = onLookup)
        } else if (code != null) {
            val message = when (code) {
                "EMPTY_SOURCE" -> "Chưa đủ từ để chơi."
                "FEATURE_UNAVAILABLE" -> "$SurvivalV4Title tạm thời chưa khả dụng."
                "CONFLICT", "COMMAND_REUSED" -> "Phiên đã thay đổi. Hãy tải lại để tiếp tục."
                "COMMAND_PENDING" -> "Lượt trước đang chờ xác nhận. Hãy thử lại để khôi phục hành trình."
                else -> "Chưa tải được hành trình. Hãy thử lại."
            }
            ErrorText(message, if (busy) null else ({ submit(nextEncounter) { refresh() } }))
        }
    }
    if (atEntry) {
        SurvivalV4Entry(artwork, run, busy || preparingVocabulary, enabled, ::navigateBack, showFailure,
            resume = { atEntry = false },
            start = { prior ->
                submit {
                    val next = if (prior == null) store.start(mode) else store.restart(prior)
                    atEntry = false
                    next
                }
            },
            mode = mode,
            endlessRecord = endlessRecord,
            localMode = runsLocally(mode),
            journeyAvailable = owner != GUEST_OWNER || survival.offlineAvailable,
            switchStorage = if (owner != GUEST_OWNER && survival.offlineAvailable) ({
                localMode = !localMode
                selectMode(V4Mode.ENDLESS)
            }) else null,
            selectMode = ::selectMode,
        )
        return
    }
    val waitingStageFrom = nextEncounter?.takeIf { animate && current == it }?.stageDepartureBackground()
    if (showingVocabulary && current?.mode == V4Mode.ENDLESS) {
        SurvivalV4VocabularySheet(current.id, store, speech, savedWordIds,
            save = { word ->
                if (onSaveWord != null) onSaveWord(word) else {
                    val id = wordCommands.getOrPut(word.id) { UUID.randomUUID().toString() }
                    checkNotNull(vocabulary) { "Survival needs onSaveWord or a vocabulary store" }.save(word, id)
                    wordCommands.remove(word.id)
                }
            }, dismiss = { showingVocabulary = false })
    }
    if (current != null && (current.status == V4Status.BATTLE || current.status == V4Status.WON || waitingStageFrom != null)) {
        val winner = run?.takeIf { it.status == V4Status.WON }
        val award = winner?.let { rememberV4VictoryAward(it.id, store) }
        SurvivalV4BattlePage(
            scrollState, busy || preparingVocabulary, ::navigateBack, combatMode = true,
        ) { arenaHeight, viewport ->
            SurvivalV4Battle(
                current, artwork, enabled, speech, animate, replay, elapsed.asState(), arenaHeight, viewport,
                questionState, questionKey, waitingStageFrom,
                victoryBoard = if (winner != null) {
                    {
                        SurvivalV4Result(
                            winner, enabled, animateEntry = false, victoryAward = award,
                            restart = { submit { store.start(winner.mode) } },
                        )
                    }
                } else null,
                failure = showFailure,
                vocabulary = if (current.mode == V4Mode.ENDLESS && current.answers > 0 && replay == null) {
                    { SurvivalV4VocabularyButton(enabled) { speech.stop(); showingVocabulary = true } }
                } else null,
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
            scrollState, busy || preparingVocabulary, ::navigateBack,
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
                Surface(color = V4BattleColors.Night.copy(alpha = .88f), shape = V4KeyRim) {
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
    if (current?.status == V4Status.LOST) {
        SurvivalV4BattlePage(
            scrollState, busy, ::navigateBack,
            backdrop = { SurvivalV4MapBackdrop(artwork, current.encounter.background) },
        ) { _, _ ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                showFailure()
                if (current.mode == V4Mode.ENDLESS && current.answers > 0) {
                    SurvivalV4VocabularyButton(enabled) { showingVocabulary = true }
                }
                key(current.id) {
                    SurvivalV4Result(
                        current, enabled, animate && resultEntryRunId == current.id,
                        restart = { submit { store.start(current.mode) } },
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
                    submit { store.start(mode) }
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
    if (run.mode == V4Mode.ENDLESS) {
        if (run.status == V4Status.LOST) {
            Text(run.scoreLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        } else {
            SurvivalV4BattlePath(run)
        }
        return
    }
    val position = run.positionLabel
    val score = run.scoreLabel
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
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            V4HealthReadout("v4_checkpoint_hp", { run.heroHp }, run.heroMaxHp)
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
    enabled: Boolean,
    animateEntry: Boolean,
    victoryAward: V4VictoryAward? = null,
    restart: () -> Unit,
) {
    val won = run.status == V4Status.WON
    val accent = if (won) V4BattleColors.Gold else V4BattleColors.Heart
    val accuracy = if (run.answers == 0) 0 else (100.0 * run.correct / run.answers).roundToInt()
    var showUpgrades by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Animatable(if (animateEntry) 0f else 1f) }
    val entranceMs = LocalStudyPreferences.current.effectiveSurvivalMotion.duration(200f)

    LaunchedEffect(entrance) {
        if (entrance.value < 1f) {
            entrance.animateTo(1f, tween(entranceMs, easing = FastOutSlowInEasing))
        }
    }
    Column(
        Modifier.fillMaxWidth().testTag("v4_result_overview").survivalV4RewardFrame(accent).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!won) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).graphicsLayer {
                        val progress = entrance.value
                        scaleX = .7f + .3f * progress
                        scaleY = scaleX
                        alpha = .4f + .6f * progress
                        translationY = -6.dp.toPx() * (1f - progress)
                    }.testTag("v4_result_defeat").survivalV4RewardFrame(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    V4PixelMark(V4PixelIcon.Heart, accent, Modifier.size(24.dp))
                }
                Text(
                    stringResource(R.string.that_bai), Modifier.weight(1f).semantics { heading() },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Text("Dừng tại ${run.encounter.enemyName()}", style = MaterialTheme.typography.titleMedium)
        }
        SurvivalV4JourneyProgress(run)
        Text("${run.correct}/${run.answers} câu trả lời đúng · $accuracy% chính xác")
        run.endlessResult?.let { result ->
            Row(
                Modifier.fillMaxWidth().survivalV4RewardFrame(V4BattleColors.Gold).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                V4PixelMark(V4PixelIcon.Laurel, V4BattleColors.Gold, Modifier.size(28.dp))
                Column {
                    if (result.newRecord) {
                        Text(stringResource(R.string.ky_luc_moi), color = V4BattleColors.Gold, fontWeight = FontWeight.Bold)
                    }
                    Text("Kỷ lục cá nhân · ${result.record} trận")
                }
            }
        }
        if (victoryAward != null) {
            if (victoryAward.rewards?.firstBossDefeated == true) {
                Text(stringResource(R.string.thanh_tich_lan_dau_ha_fire), color = accent, style = MaterialTheme.typography.labelLarge)
            }
            when {
                victoryAward.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                victoryAward.failed -> ErrorText("Chưa tải được phần thưởng.", victoryAward.retry)
            }
        }
    }

    val keyColors = if (enabled) V4AttackKeyColors else V4DisabledKeyColors
    SurvivalV4PixelKey(
        Modifier.testTag("v4_result_restart"), keyColors, enabled, 56.dp,
        PaddingValues(horizontal = 14.dp, vertical = 10.dp), Arrangement.Center, restart,
    ) {
        Text(stringResource(R.string.choi_moi), color = keyColors.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    if (run.mode == V4Mode.JOURNEY && run.upgrades.isNotEmpty()) {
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
    waitingStageFrom: String?,
    victoryBoard: (@Composable () -> Unit)?,
    failure: @Composable () -> Unit,
    vocabulary: (@Composable () -> Unit)?,
    action: (V4Action) -> Unit,
    answer: (String, Any, Int?) -> Unit,
    fallbackListening: (String) -> Unit,
) {
    val combat = run.combat
    val currentVitals = V4Vitals(run.heroHp, combat?.enemyHp ?: 0.0, combat?.heroShield ?: 0.0, combat?.shield ?: 0.0, run.energy)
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
    val won = run.status == V4Status.WON
    val closingBattle = won || playback?.after?.status == V4Status.WON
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
        SurvivalV4BattleStage(
            viewport, arenaHeight * 1.42f,
            allowBoardOverlap = showQuestion,
            minimumArenaHeight = if (closingBattle && !showQuestion) 116.dp else 0.dp,
            status = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SurvivalV4BattlePath(run)
                    SurvivalV4BattleHud(run, combat.takeUnless { travelling }, vitals, artwork, run.encounter.enemyName())
                }
            },
            arena = {
                SurvivalV4Battlefield(
                    run, artwork, motion, playback, elapsed, charging, waitingStageFrom,
                    Modifier.fillMaxSize().then(if (spellEffects) {
                        Modifier.onGloballyPositioned { bookPosition = it.positionInRoot() + v4WizardBookOffset(it.size) }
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
                    SurvivalV4CommandBoard(bottomAligned = question == null) {
                        vocabulary?.invoke()
                        failure()
                        if (question != null && questionKey != null) {
                            questionState.SaveableStateProvider(questionKey) {
                                SurvivalV4LockedQuestion(
                                    run, question, enabled, speech, viewport < 390.dp, answerReveal,
                                    { if (spellEffects) answerOrigin = it - stagePosition }, answer, fallbackListening,
                                )
                            }
                        } else if (combat != null) {
                            SurvivalV4ActionButtons(combat, enabled, viewport >= 460.dp, action)
                            if (viewport >= 460.dp) Spacer(Modifier.height(66.dp))
                        }
                    }
                }
            },
        )
        val book = bookPosition
        if (gathering && cast != null && book != null) {
            SurvivalV4AnswerFlight(cast, elapsed, answerOrigin, book - stagePosition, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun SurvivalV4Battlefield(
    run: V4Run, artwork: SurvivalV4Art, motion: Boolean, playback: V4Playback?, elapsed: State<Float>,
    charging: Boolean, waitingStageFrom: String?, modifier: Modifier,
) {
    val tag = when {
        playback != null -> "v4_playback"
        waitingStageFrom != null -> "v4_advancing"
        else -> "v4_battlefield"
    }
    BoxWithConstraints(modifier.testTag(tag)) {
        val won = run.status == V4Status.WON
        val intent = run.combat?.takeIf { playback == null }?.let { fight ->
            V4EnemyIntent.entries.firstOrNull { it.name == fight.intent } ?: V4EnemyIntent.ATTACK
        }
        SurvivalV4Arena(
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
            Box(Modifier.matchParentSize().testTag("v4_victory_scene"), contentAlignment = Alignment.TopCenter) {
                SurvivalV4VictoryBanner(
                    compact, entrance = {
                        if (won || victoryBeat == null) 1f else (elapsed.value - victoryBeat.startsAt) / 240f
                    },
                    modifier = Modifier.padding(top = if (compact) 6.dp else 14.dp, start = 12.dp, end = 12.dp),
                )
            }
        }
        val bossArriving by remember(playback, elapsed) {
            derivedStateOf { playback?.beatAt(elapsed.value.toInt())?.kind == V4BeatKind.BOSS_ARRIVAL }
        }
        if (bossArriving) {
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 12.dp).testTag("v4_boss_entrance")
                    .survivalV4RewardFrame(V4BattleColors.Heart).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.trum_cuoi), color = V4BattleColors.Gold, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.fire_worm), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (intent != null) {
            val offset = if (run.encounter.enemy in listOf("BAT", "FIRE_WORM")) .22f else .46f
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
                Text(stringResource(R.string.tich_luc), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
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
    onCastOrigin: (Offset) -> Unit,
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
                Text(stringResource(R.string.dang_chuan_bi_giong_doc_tieng))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.thiet_bi_chua_co_giong_doc))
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
                enabled = enabled,
                speech = speech,
                select = { answer(question.id, it, timing.elapsed()) },
                spell = { answer(question.id, it, timing.elapsed()) },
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

private fun voiceAvailable(speech: SpeechPlayer) =
    speech.configuration(false, false) != null || speech.configuration(true, false) != null

private val publishedWordId = Regex("[A-Za-z0-9_-]{1,160}")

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
