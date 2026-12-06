package com.fallen.presentation.features.games

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.PronounceButton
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
    var reviewRunId by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    val reviewing = run?.id?.let { it == reviewRunId } == true

    suspend fun load(operation: suspend () -> V4Run?, turnFrom: V4Run? = null) {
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
                if (turnFrom.status == V4Status.CHECKPOINT && opening != null && fight != null) {
                    val before = result.copy(energy = turnFrom.energy, combat = fight.copy(enemyHp = fight.enemyHp + opening.damage))
                    val events = listOf(opening)
                    elapsed.snapTo(0f)
                    playback = V4Playback(before, result, survivalV4Beats(events, false, false), events)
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
                    playback = V4Playback(turnFrom, result, beats)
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

    fun submit(turnFrom: V4Run? = null, operation: suspend () -> V4Run?) {
        if (busy || playback != null) return
        busy = true
        scope.launch { load(operation, turnFrom) }
    }

    LaunchedEffect(store) { load(store::recover) }
    LaunchedEffect(foreground, pauseCount, busy) {
        if (!foreground || pauseCount == refreshedPause || busy) return@LaunchedEffect
        refreshedPause = pauseCount
        if (failureCode == null && !reviewing) submit(operation = store::latest)
    }
    LaunchedEffect(playback) {
        val turn = playback ?: return@LaunchedEffect
        val correct = turn.after.feedback?.correct == true || turn.after.openingUltimate != null
        val timed = animate && turn.duration > 0
        val cues = survivalV4SoundCues(turn.beats, turn.after.status, correct, timed)
        var nextCue = 0
        var vibrated = false
        val hapticAt = if (timed) turn.beats.first().hitsAt else 0
        fun playThrough(time: Float) {
            if (lifecycle.currentState != Lifecycle.State.RESUMED) return
            while (nextCue < cues.size && cues[nextCue].at <= time) {
                bank?.play(cues[nextCue].resource)
                nextCue++
            }
            if (!vibrated && time >= hapticAt) {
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
            elapsed.animateTo(turn.duration.toFloat(), tween(motion.survivalV4BattleDuration(turn.duration), easing = LinearEasing)) {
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
            reviewing -> reviewRunId = null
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
                "FEATURE_UNAVAILABLE" -> "Vocabulary Survival V4 chưa mở trên máy chủ này."
                "CONFLICT", "COMMAND_REUSED" -> "Phiên đã thay đổi. Hãy tải lại để tiếp tục."
                "COMMAND_PENDING" -> "Lượt trước đang chờ xác nhận. Hãy thử lại để khôi phục hành trình."
                else -> "Chưa tải được hành trình. Hãy thử lại."
            }
            ErrorText(message, if (busy) null else ({ submit(nextEncounter, store::recover) }))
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
            scrollState, busy, ::navigateBack, questionMode = current.question != null && replay == null,
        ) { arenaHeight, viewport ->
            val battle: @Composable () -> Unit = {
                SurvivalV4Battle(
                    current, artwork, enabled, speech, animate, replay, elapsed.asState(), arenaHeight, viewport,
                    failure = showFailure,
                    action = { action -> submit {
                        val lookup = history?.vocabularyLookupIds(owner).orEmpty()
                            .filter { it.matches(publishedWordId) }.distinct()
                        store.action(current, action, voiceAvailable(speech), lookup)
                    } },
                    answer = { questionId, choice, responseMs ->
                        submit(current) { store.answer(current, questionId, choice, responseMs) }
                    },
                    fallbackListening = { questionId -> submit { store.fallbackListening(current, questionId) } },
                )
            }
            if (questionKey != null) {
                questionState.SaveableStateProvider(questionKey, battle)
            } else battle()
        }
        return
    }
    if (current != null && current == nextEncounter) {
        SurvivalV4BattlePage(scrollState, busy, ::navigateBack) { arenaHeight, _ ->
            SurvivalV4BattlePath(current)
            SurvivalV4Arena(
                current.encounter, artwork, modifier = Modifier.height(arenaHeight), battleLayout = true,
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                if (code == null) {
                    Text("Đang sang trận tiếp theo", Modifier.testTag("v4_advancing"), style = MaterialTheme.typography.labelLarge)
                } else {
                    showFailure()
                }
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
                    SurvivalV4CheckpointBackdrop(artwork, background)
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
            current.feedback?.takeUnless { arriving }?.let {
                Surface(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    color = V4BattleColors.Night.copy(alpha = .92f), shape = MaterialTheme.shapes.medium,
                ) {
                    Column(Modifier.padding(10.dp)) { SurvivalV4TurnFeedback(it, current.upgrades, speech) }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Header(if (reviewing) "Ôn lại từ sai" else "Sinh tồn từ vựng V4", ::navigateBack)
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
                    current.feedback?.let { SurvivalV4TurnFeedback(it, current.upgrades, speech) }
                }
                V4Status.BATTLE -> Unit
                V4Status.WON, V4Status.LOST -> key(current.id) {
                    SurvivalV4Result(
                        current, store, enabled, speech, scrollState, reviewing,
                        animateEntry = animate && resultEntryRunId == current.id,
                        changeReview = { reviewRunId = if (it) current.id else null },
                        restart = { submit(operation = store::start) },
                    )
                }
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
        Text("Năng lượng ${run.energy}/${run.maxEnergy}", style = MaterialTheme.typography.labelLarge)
    }
    if (run.energy == run.maxEnergy) {
        Text("Ultimate sẵn sàng · Tự tung khi vào trận tiếp theo", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SurvivalV4Result(
    run: V4Run,
    store: SurvivalV4Store,
    enabled: Boolean,
    speech: SpeechPlayer,
    scrollState: ScrollState,
    reviewing: Boolean,
    animateEntry: Boolean,
    changeReview: (Boolean) -> Unit,
    restart: () -> Unit,
) {
    var summary by remember { mutableStateOf<V4Summary?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var reviewIndex by rememberSaveable { mutableIntStateOf(0) }
    val entrance = remember { Animatable(if (animateEntry) 0f else 1f) }
    val entranceMs = LocalStudyPreferences.current.effectiveSurvivalMotion.duration(
        if (run.status == V4Status.WON) 320f else 200f,
    )
    LaunchedEffect(entrance) {
        if (entrance.value < 1f) {
            entrance.animateTo(1f, tween(entranceMs, easing = FastOutSlowInEasing))
        }
    }
    val words = summary?.words
    val review = words.orEmpty().filter { it.needsReview }
    val reviewable = review.filter { it.meaning.isNotBlank() }
    val activeWord = reviewable.getOrNull(reviewIndex)
    LaunchedEffect(store, run.id, retry) {
        failed = false
        try {
            summary = store.summary(run.id)
        } catch (_: LearningException) {
            failed = true
        }
    }
    if (reviewing) {
        LaunchedEffect(reviewIndex) { scrollState.scrollTo(0) }
        when {
            failed -> ErrorText("Chưa tải được các từ cần ôn.") { retry++ }
            words == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            activeWord != null -> {
                key(reviewIndex) {
                    SurvivalV4Recall(
                        activeWord, reviewIndex, reviewable.size,
                        exit = { changeReview(false) },
                        next = {
                            if (reviewIndex == reviewable.lastIndex) changeReview(false) else reviewIndex++
                        },
                    )
                }
            }
            else -> Text("Không còn mục từ có nghĩa để tự ôn.")
        }
        if (activeWord == null || failed) {
            OutlineButton("Về tổng kết") { changeReview(false) }
        }
        return
    }

    SurvivalV4ResultOverview(run, entrance.asState(), summary?.rewards)

    if (words != null) {
        Text("Từ cần ôn · ${review.size}", style = MaterialTheme.typography.titleMedium)
    }
    if (reviewable.isNotEmpty()) {
        ActionButton("Ôn lại từ sai", Modifier.testTag("v4_review_start"), enabled = enabled) {
            reviewIndex = 0
            changeReview(true)
        }
        OutlineButton("Bắt đầu hành trình mới", enabled = enabled, onClick = restart)
    } else {
        ActionButton("Bắt đầu hành trình mới", enabled = enabled, onClick = restart)
    }

    run.feedback?.takeUnless { it.correct }?.let { feedback ->
        FallenCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Text("Câu trả lời cuối", style = MaterialTheme.typography.titleMedium)
            SurvivalV4AnswerFeedback(feedback, speech)
        }
    }

    when {
        failed -> ErrorText("Chưa tải được các từ đã luyện.") { retry++ }
        words == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        else -> {
            review.forEach { PracticeWord(it) }
            val others = words.filterNot { it.needsReview }
            if (others.isNotEmpty()) {
                val title = if (review.isEmpty()) "Từ đã luyện" else "Từ đã luyện khác"
                Text("$title · ${others.size}", style = MaterialTheme.typography.titleMedium)
                others.forEach { PracticeWord(it) }
            }
            if (words.isEmpty()) Text("Hành trình này chưa có câu trả lời đã chấm.")
        }
    }
    if (run.upgrades.isNotEmpty()) {
        FallenCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Text("Nâng cấp đã chọn", style = MaterialTheme.typography.titleMedium)
            for (upgrade in run.upgrades) {
                Text("${upgrade.title} · Cấp ${upgrade.level}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SurvivalV4ResultOverview(run: V4Run, entrance: State<Float>, rewards: V4Rewards?) {
    val won = run.status == V4Status.WON
    val colors = MaterialTheme.colorScheme
    val accuracy = if (run.answers == 0) 0 else (100.0 * run.correct / run.answers).roundToInt()
    FallenCard(Modifier.testTag("v4_result_overview"), color = colors.surfaceContainerLow) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                Modifier.size(44.dp).graphicsLayer {
                    val progress = entrance.value
                    val scale = if (won) .7f + .3f * progress else 1f
                    scaleX = scale
                    scaleY = scale
                    alpha = .4f + .6f * progress
                    translationY = (if (won) 10.dp else -6.dp).toPx() * (1f - progress)
                }.testTag(if (won) "v4_result_victory" else "v4_result_defeat"),
                shape = MaterialTheme.shapes.medium,
                color = if (won) colors.primaryContainer else colors.errorContainer,
                contentColor = if (won) colors.onPrimaryContainer else colors.onErrorContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FallenIcon(if (won) AppIcon.Check else AppIcon.Close)
                }
            }
            Text(
                if (won) "Chiến thắng" else "Thất bại",
                Modifier.weight(1f).semantics { heading() },
                color = if (won) colors.primary else colors.error,
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        if (won) {
            Text("Đã hạ ${run.encounter.enemyName()}", style = MaterialTheme.typography.titleMedium)
        } else if (!won) {
            Text("Dừng tại ${run.encounter.enemyName()}", style = MaterialTheme.typography.titleMedium)
        }
        SurvivalV4JourneyProgress(run)
        Text("${run.correct}/${run.answers} câu trả lời đúng · $accuracy% chính xác")
        if (rewards != null && rewards.xp > 0) {
            val xp = remember(rewards.xp) { NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(rewards.xp) }
            Text(
                "+$xp XP",
                color = colors.primary,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (rewards?.firstBossDefeated == true) {
            Text("Thành tích · Lần đầu hạ Fire Worm", style = MaterialTheme.typography.labelLarge)
        }
        if (!won) LifeBar("Pháp sư", run.heroHp, run.heroMaxHp)
    }
}

@Composable
private fun SurvivalV4Recall(word: V4Practice, index: Int, count: Int, exit: () -> Unit, next: () -> Unit) {
    var revealed by rememberSaveable { mutableStateOf(false) }
    val last = index == count - 1
    Text("Từ ${index + 1}/$count", style = MaterialTheme.typography.labelLarge)
    FallenCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(word.spelling, style = MaterialTheme.typography.headlineMedium)
        word.example?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (revealed) {
            Text(
                word.meaning,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
        } else {
            Text("Tự nhớ nghĩa của từ", style = MaterialTheme.typography.bodyMedium)
        }
    }
    ActionButton(
        when {
            !revealed -> "Xem nghĩa"
            last -> "Về tổng kết"
            else -> "Từ tiếp theo"
        },
        Modifier.testTag("v4_review_action"),
    ) {
        if (revealed) next() else revealed = true
    }
    if (!last || !revealed) OutlineButton("Về tổng kết", onClick = exit)
}

@Composable
private fun PracticeWord(word: V4Practice) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(word.spelling, style = MaterialTheme.typography.titleMedium)
        if (word.meaning.isNotBlank()) Text(word.meaning, style = MaterialTheme.typography.bodyMedium)
        Text(
            "${word.correct} đúng · ${word.incorrect} sai",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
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
    failure: @Composable () -> Unit,
    action: (V4Action) -> Unit,
    answer: (String, Any, Int?) -> Unit,
    fallbackListening: (String) -> Unit,
) {
    val combat = run.combat ?: return
    val currentVitals = V4Vitals(run.heroHp, combat.enemyHp, combat.heroShield, combat.shield, run.energy)
    val vitals by remember(currentVitals, playback, elapsed) {
        derivedStateOf(structuralEqualityPolicy()) {
            playback?.vitalsAt(elapsed.value.toInt()) ?: currentVitals
        }
    }
    val charging = combat.intent == "CHARGE" && playback == null
    val question = run.question
    if (question != null && playback == null) {
        SurvivalV4QuestionStage(
            viewport, arenaHeight * 1.35f,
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
                SurvivalV4CommandBoard(compact = true) {
                    failure()
                    SurvivalV4LockedQuestion(run, combat, question, enabled, speech, viewport < 390.dp, answer, fallbackListening)
                }
            },
        )
        return
    }
    failure()
    SurvivalV4BattlePath(run)
    SurvivalV4BattleHud(run, combat, vitals, artwork, run.encounter.enemyName())
    SurvivalV4Battlefield(run, artwork, motion, playback, elapsed, charging, Modifier.fillMaxWidth().height(arenaHeight))
    if (playback != null) {
        val animation by remember(playback, elapsed) {
            derivedStateOf { playback.beatAt(elapsed.value.toInt())?.kind }
        }
        Text(
            when (animation) {
                V4BeatKind.ULTIMATE -> "Ultimate · Bão Từ"
                V4BeatKind.VICTORY -> "Pháp sư chiến thắng"
                else -> "Đang diễn ra lượt đánh"
            },
            Modifier.padding(horizontal = 14.dp).testTag("v4_playback"),
            style = MaterialTheme.typography.labelMedium,
        )
        return
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (charging) {
            val preview = combat.chargePreview
            val nextAttack = preview?.damage?.let { "Lượt sau · ${survivalV4Points(it)} sát thương" }
            Text(nextAttack ?: "Chuẩn bị đòn mạnh ở lượt sau", style = MaterialTheme.typography.labelLarge)
            preview?.let {
                Text("Đỡ đúng ở lượt sau · ${survivalV4Points(it.guardedDamage)} sát thương trước khiên",
                    style = MaterialTheme.typography.bodySmall, color = V4BattleColors.Quiet)
            }
        } else {
            val damage = combat.intentDamage
            val lethal = damage != null && damage >= run.heroHp + combat.heroShield
            Text(
                "Ý định · ${combat.intentPreview()}",
                style = MaterialTheme.typography.labelLarge,
                color = if (lethal) MaterialTheme.colorScheme.error else V4BattleColors.Light,
            )
        }
        if (combat.guardedDamage != null && combat.guardAvailable) {
            Text(
                "Nếu đỡ đúng · ${survivalV4Points(combat.guardedDamage)} sát thương trước khiên",
                style = MaterialTheme.typography.bodySmall, color = V4BattleColors.Quiet,
            )
        }
    }

    SurvivalV4CommandBoard {
        run.feedback?.let { SurvivalV4TurnFeedback(it, run.upgrades, speech) }
        if (run.openingUltimate != null) {
            Text("Bão Từ mở trận · Quái mất ${survivalV4Points(run.openingUltimate.damage)} HP")
        }
        Text("Chọn đòn cho lượt này", style = MaterialTheme.typography.titleMedium)
        SurvivalV4ActionButtons(combat, enabled, action)
        if (run.encounter.number == 1 && run.answers == 0) {
            Text(
                "Chọn kỹ năng theo ý định của quái rồi trả lời đúng để tích năng lượng. Đầy thanh sẽ tự tung Ultimate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SurvivalV4ActiveEffects(combat)
    }
}

@Composable
private fun SurvivalV4Battlefield(
    run: V4Run, artwork: SurvivalV4Art, motion: Boolean, playback: V4Playback?, elapsed: State<Float>,
    charging: Boolean, modifier: Modifier,
) {
    BoxWithConstraints(modifier.testTag("v4_battlefield")) {
        SurvivalV4Arena(
            run.encounter, artwork, motion, playback, elapsed,
            effects = LocalStudyPreferences.current.survivalEffects, charging = charging,
            modifier = Modifier.fillMaxSize(), battleLayout = true,
        )
        if (playback == null && run.combat != null) {
            val offset = if (run.encounter.enemy in listOf("BAT", "FIRE_WORM")) .22f else .46f
            SurvivalV4IntentMarker(run.combat.intent, Modifier.offset(x = maxWidth * .76f - 19.5.dp, y = maxHeight * offset))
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
private fun SurvivalV4ActionButtons(combat: V4Fight, enabled: Boolean, action: (V4Action) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 290.dp || LocalDensity.current.fontScale >= 1.3f
        val buttons: @Composable (Modifier) -> Unit = { modifier ->
            val attackLabel = combat.attackEnergyGain?.let { "${V4Action.ATTACK.label} · +$it EN" } ?: V4Action.ATTACK.label
            ActionButton(attackLabel, modifier.testTag("v4_attack"), enabled = enabled) { action(V4Action.ATTACK) }
            val energyLabel = combat.guardEnergyGain?.let { "+$it EN" } ?: combat.guardCost?.takeIf { it > 0 }?.let { "$it EN" }
            val guardLabel = listOfNotNull(V4Action.GUARD.label, energyLabel).joinToString(" · ")
            OutlineButton(guardLabel, modifier.testTag("v4_guard"), enabled && combat.guardAvailable) { action(V4Action.GUARD) }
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
    combat: V4Fight,
    question: SurvivalQuestion,
    enabled: Boolean,
    speech: SpeechPlayer,
    dense: Boolean,
    answer: (String, Any, Int?) -> Unit,
    fallbackListening: (String) -> Unit,
) {
    combat.pendingAction?.let { selected ->
        val energy = if (selected == V4Action.GUARD) combat.guardEnergyGain else combat.attackEnergyGain
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Lượt này · ${selected.label}", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
                style = if (dense) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge)
            if (energy != null) {
                Text("+$energy EN",
                    Modifier.semantics { stateDescription = "Trả lời đúng cộng $energy năng lượng" },
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    if (run.reviewQuestion) Text("Ôn từ đã sai", style = MaterialTheme.typography.labelMedium)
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
        if (listening && (initializing || !hasListeningVoice)) {
            if (initializing) {
                Text("Đang chuẩn bị giọng đọc tiếng Anh.")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Text("Thiết bị chưa có giọng đọc tiếng Anh phù hợp.")
            }
            OutlineButton("Đổi sang chọn từ", enabled = enabled) { fallbackListening(question.id) }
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
            )
        }
    }
}

@Composable
private fun SurvivalV4ActiveEffects(combat: V4Fight) {
    if (combat.burnStacks > 0) Text("Thiêu Đốt · ${combat.burnStacks} tầng · ${combat.burnTurns} lượt", style = MaterialTheme.typography.labelLarge)
    if (combat.cloneCopies > 0) Text("Phân Thân · ${combat.cloneCopies} đòn còn lại", style = MaterialTheme.typography.labelLarge)
    combat.intentRead?.let { state ->
        val label = when (state) {
            V4IntentRead.WAITING -> "Bắt Bài · Chờ đỡ một đòn tấn công"
            V4IntentRead.READY -> "Bắt Bài · +20% sát thương đòn Tấn Công chính kế tiếp"
            V4IntentRead.SPENT -> "Bắt Bài · Đã dùng trong trận này"
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
    combat.seals?.let { seals ->
        val marks = listOfNotNull(
            "Chiến Ấn".takeIf { seals.war },
            "Hộ Ấn".takeIf { seals.guard },
            "Tuệ Ấn".takeIf { seals.wisdom },
        )
        val label = when {
            seals.used -> "Tam Ấn đã khai phóng"
            marks.size == 3 -> "Tam Ấn sẵn sàng cho đòn Tấn Công kế tiếp"
            marks.isEmpty() -> "Tam Ấn · 0/3"
            else -> "Tam Ấn · ${marks.size}/3 · ${marks.joinToString(", ")}"
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SurvivalV4TurnFeedback(feedback: V4Feedback, upgrades: List<V4Upgrade>, speech: SpeechPlayer) {
    val events = feedback.events
    val impacts = events.filter { it.type in enemyHitEvents }
    val effects = buildList {
        val damage = impacts.sumOf { it.damage }
        val shieldDamage = impacts.sumOf { it.shieldDamage }
        val blocked = events.filter { it.type == "BlockSuccess" }.sumOf { it.amount }
        val healed = events.filter { it.type == "HpRestored" }.sumOf { it.amount }
        val energy = events.filter { it.type == "EnergyGained" || it.type == "ActionEnergyGained" }.sumOf { it.amount }
        val shield = events.lastOrNull { it.type == "ShieldGranted" }?.amount ?: 0.0
        if (damage > 0) add("Quái mất ${survivalV4Points(damage)} HP")
        if (shieldDamage > 0) add("Khiên quái mất ${survivalV4Points(shieldDamage)}")
        if (blocked > 0) add("Chặn ${survivalV4Points(blocked)} sát thương")
        else if (events.any { it.type == "GuardCastSuccess" }) add("Đã thi triển Đỡ Đòn")
        if (shield > 0) add("Tạo khiên ${survivalV4Points(shield)}")
        if (healed > 0) add("Hồi ${survivalV4Points(healed)} HP")
        if (energy > 0) add("Hồi ${energy.roundToInt()} năng lượng")
        if (events.any { it.type == "UltimateCast" }) add("Đã tung Bão Từ")
        val intent = events.firstOrNull { it.type == "EnemyIntentResolve" }
        val change = intent?.amount ?: 0.0
        when (intent?.kind) {
            "ATTACK" -> {
                if (change > 0) add("Bạn mất ${survivalV4Points(change)} HP")
                if (intent.shieldDamage > 0) add("Khiên bạn mất ${survivalV4Points(intent.shieldDamage)}")
            }
            "CHARGE" -> add("Quái đã tích lực")
            "SHIELD" -> if (change > 0) add("Quái thêm ${survivalV4Points(change)} khiên")
            "DRAIN" -> if (change > 0) add("Bạn mất ${change.roundToInt()} năng lượng")
            "REST" -> if (change > 0) add("Quái hồi ${survivalV4Points(change)} HP")
        }
    }
    val activated = events.mapNotNull { it.upgradeId }.distinct()
        .mapNotNull { id -> upgrades.firstOrNull { it.id == id }?.title }
    SurvivalV4AnswerFeedback(feedback, speech) {
        if (effects.isNotEmpty()) {
            Text(effects.joinToString(" · "), Modifier.testTag("v4_turn_effects"), style = MaterialTheme.typography.bodySmall)
        }
        if (activated.isNotEmpty()) {
            Text(activated.joinToString(" · "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SurvivalV4AnswerFeedback(feedback: V4Feedback, speech: SpeechPlayer, effects: @Composable () -> Unit = {}) {
    val message = if (feedback.correct) "Chính xác" else "Đáp án · ${feedback.solution}"
    Column(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(message, Modifier.testTag("v4_feedback"), style = MaterialTheme.typography.bodyLarge)
        if (!feedback.correct && feedback.meaning != feedback.solution) Text(feedback.meaning)
        effects()
        if (!feedback.correct) feedback.explanation?.let { explanation ->
            key(feedback) { SurvivalV4Explanation(explanation, feedback.solution, speech) }
        }
    }
}

@Composable
private fun SurvivalV4Explanation(explanation: V4Explanation, answer: String, speech: SpeechPlayer) {
    var expanded by remember { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp).testTag("v4_explanation")) {
        Text(if (expanded) "Thu gọn giải thích" else "Xem giải thích")
    }
    if (!expanded) return
    var unavailable by remember { mutableStateOf(false) }
    DisposableEffect(speech) { onDispose { speech.stop() } }
    val pronunciation = listOfNotNull(explanation.spelling.takeUnless { it == answer }, explanation.phonetic)
    if (pronunciation.isNotEmpty()) Text(pronunciation.joinToString(" · "), style = MaterialTheme.typography.titleSmall)
    if (explanation.example != null) ExamplePassage(explanation.example, explanation.exampleTranslation.orEmpty())
    PronounceButton("Nghe từ", "v4_explanation_audio", AppIcon.Audio) {
        unavailable = false
        speech.pronounceSurvivalWord("v4-explanation", explanation.spelling) { unavailable = true }
    }
    if (unavailable) Text("Không phát được giọng đọc tiếng Anh.", style = MaterialTheme.typography.bodySmall)
}

private val enemyHitEvents = setOf("MainAttackSuccess", "BonusHit", "CounterHit", "StatusTick", "BurnBurst", "UltimateCast")

private fun voiceAvailable(speech: SpeechPlayer) =
    speech.configuration(false, false) != null || speech.configuration(true, false) != null

private val publishedWordId = Regex("[A-Za-z0-9_-]{1,160}")

@Composable
private fun LifeBar(label: String, hp: Double, maxHp: Double) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Text("${survivalV4Points(hp)}/${survivalV4Points(maxHp)} HP", style = MaterialTheme.typography.bodyMedium)
    LinearProgressIndicator(progress = { (hp / maxHp).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
}

private fun V4Fight.intentPreview(): String {
    val amount = intentAmount?.let(::survivalV4Points)
    val details = when (intent) {
        "ATTACK" -> "Tấn công" to intentDamage?.let { "${survivalV4Points(it)} sát thương" }
        "SHIELD" -> "Dựng khiên" to amount?.let { "$it HP khiên" }
        "DRAIN" -> "Hút năng lượng" to amount?.let { "tối đa $it EN" }
        "REST" -> "Nghỉ nhịp" to amount?.let { "hồi tối đa $it HP" }
        else -> intent to null
    }
    return listOfNotNull(details.first, details.second).joinToString(" · ")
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
