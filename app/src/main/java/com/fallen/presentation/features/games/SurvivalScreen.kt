package com.fallen.presentation.features.games

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.SurvivalMotion
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.ErrorText
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.components.Header
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.SectionHeading
import com.fallen.presentation.features.stats.StatsScreen
import com.fallen.presentation.features.stats.StatsStore

@Composable
internal fun SurvivalScreen(learning: FirebaseLearningStore, speech: SpeechPlayer, owner: String? = null, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val model: SurvivalViewModel = viewModel(key = "survival:$owner") {
        SurvivalViewModel(SurvivalStore(learning, owner?.let { SurvivalWriteJournal(context, it) }))
    }
    val game = model.game
    val turn = model.turn
    val question = turn?.before?.question ?: game?.question
    val scroll = rememberScrollState()
    val art = rememberSurvivalArt()
    val spacing = if (LocalDensity.current.fontScale >= 1.3f) 10.dp else 16.dp
    LaunchedEffect(question?.id, game?.id) { scroll.scrollTo(0) }
    val preferences = LocalStudyPreferences.current
    val motion = preferences.effectiveSurvivalMotion
    val guideKey = owner ?: "device"
    val guides = remember(context) { context.getSharedPreferences("survival_guides", Context.MODE_PRIVATE) }
    var guideSeen by rememberSaveable(guideKey) { mutableStateOf(guides.getBoolean(guideKey, false)) }
    val dismissGuide = {
        guideSeen = true
        guides.edit().putBoolean(guideKey, true).apply()
    }
    val elapsed = remember(turn) { Animatable(turn?.elapsedMs ?: 0f) }
    val turnTime = remember(elapsed) { { elapsed.value } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, speech) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) speech.stop() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            speech.stop()
        }
    }
    LaunchedEffect(turn, motion, lifecycle) {
        if (turn != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val end = turn.durationMs.toFloat()
            val remaining = motion.duration(end - elapsed.value)
            if (remaining <= 0 || turn.before.reviewSize > 0) elapsed.snapTo(end)
            else elapsed.animateTo(end, tween(remaining, easing = LinearEasing)) {
                turn.elapsedMs = value
            }
            turn.elapsedMs = elapsed.value
        }
    }
    SurvivalBattleSound(game, model.answerState, turnTime, game?.let(model::hasIntroduced) == true)
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var showActivity by rememberSaveable { mutableStateOf(false) }
    var pickingSkill by rememberSaveable { mutableStateOf(false) }
    var skill by rememberSaveable { mutableStateOf(SurvivalSkill.BASIC) }
    val chooseSkill = { pickingSkill = true }
    val back: () -> Unit = {
        if (!model.busy && !model.pendingWrite && (turn == null || turn.isComplete)) {
            if (game?.status == SurvivalStatus.ACTIVE) confirmStop = true else {
                model.reset()
                onBack()
            }
        }
    }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        val title = when {
            game == null -> "Sinh tồn từ vựng"
            game.reviewSize > 0 -> "Luyện lại từ sai"
            else -> "Sinh tồn · Ải ${game.stage}"
        }
        Header(title, back)
        BoxWithConstraints(Modifier.weight(1f)) {
            val arenaHeight = maxHeight * if (spacing == 10.dp) .45f else .44f
            if (game != null && question != null && (game.status == SurvivalStatus.ACTIVE || turn != null)) {
                SurvivalBattle(
                    game, question, model, speech, arenaHeight, turnTime, scroll, art,
                    if (guideSeen) null else dismissGuide,
                )
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    model.error?.let { ErrorText(it, model.retry) }
                    if (game == null) {
                        SurvivalSetup(model, skill, chooseSkill) {
                            val listening = speech.configuration(false, false) != null || speech.configuration(true, false) != null
                            model.start(listening, skill, preferences.survivalRelaxed)
                        }
                    } else {
                        SurvivalResult(game, model, art.explorer, skill, chooseSkill, { showActivity = true }, back)
                    }
                }
            }
            if (model.busy) {
                LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
            }
        }
    }
    if (pickingSkill) {
        SurvivalSkillPicker(skill, { pickingSkill = false }) {
            skill = it
            pickingSkill = false
        }
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(if ((game?.reviewSize ?: 0) > 0) "Dừng luyện lại?" else "Dừng ải này?") },
            text = {
                Column {
                    Text("Bạn có thể rời trận và quay lại đúng lượt đang chơi.")
                    TextButton(onClick = {
                        confirmStop = false
                        model.pause()
                        onBack()
                    }) { Text("Tạm dừng và rời") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    model.stop()
                }) { Text("Dừng và xem kết quả") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Chơi tiếp") } },
        )
    }
    if (showActivity && game?.activityDay != null) {
        val stats = remember(learning) { StatsStore(learning.callable) }
        StatsScreen(stats, game.activityDay, showDayFirst = true) { showActivity = false }
    }
}

@Composable
private fun SurvivalSetup(model: SurvivalViewModel, skill: SurvivalSkill, chooseSkill: () -> Unit, start: () -> Unit) {
    var choosingSource by rememberSaveable { mutableStateOf(false) }
    FallenCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Text("Khu rừng từ vựng", style = MaterialTheme.typography.headlineSmall)
        if (LocalStudyPreferences.current.survivalRelaxed) Text("Chế độ thư giãn giữ ít nhất 1 tim để bạn luyện tiếp.")
        else Text("Bạn có 3 tim. Mỗi vòng có một đối thủ. Rồng Rêu chờ ở vòng 3.")
    }
    model.pausedGame?.let { previous ->
        val title = if (previous.status == SurvivalStatus.ACTIVE) "Tiếp tục ải ${previous.stage} · Vòng ${previous.round}"
            else "Xem kết quả ải ${previous.stage}"
        ActionButton(title, enabled = !model.busy && model.retry == null, onClick = model::resume)
    }
    SectionHeading("Nguồn từ")
    OutlineButton(
        model.deck?.name ?: "Kho cá nhân", enabled = !model.busy && !model.pendingWrite,
        onClick = { choosingSource = true },
    )
    model.eligibility?.let {
        Text(
            if (model.ready) "${it.count} từ phù hợp" else "Có ${it.count} từ phù hợp, cần ít nhất ${it.required}.",
            color = if (model.ready) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
    }
    if (model.ready) model.eligibility?.journey?.let {
        SurvivalJourneyMap(it, model.stage, !model.busy && !model.pendingWrite, model::selectStage)
    }
    OutlineButton("Kỹ năng · ${skill.title}", enabled = !model.busy && model.retry == null, onClick = chooseSkill)
    model.eligibility?.let {
        val loot = if (it.leaves > 0) "Túi có ${it.leaves} Lá hồi sức. Dùng tối đa một lá mỗi ải."
            else "Hạ Boss để nhận Lá hồi sức."
        Text(loot, style = MaterialTheme.typography.bodySmall)
    }
    ActionButton("Vào ải", enabled = model.ready && !model.busy && model.retry == null, onClick = start)
    if (choosingSource) {
        GameSourceDialog(model.decks, model.deck, { choosingSource = false }) { selected ->
            choosingSource = false
            model.selectSource(selected)
        }
    }
}

@Composable
private fun SurvivalBattle(
    game: SurvivalSession,
    question: SurvivalQuestion,
    model: SurvivalViewModel,
    speech: SpeechPlayer,
    arenaHeight: Dp,
    turnTime: () -> Float,
    scroll: ScrollState,
    art: SurvivalArt,
    dismissGuide: (() -> Unit)?,
) {
    val turn = model.turn
    val before = turn?.before ?: game
    val phase = remember(turn, turnTime) {
        derivedStateOf { turn?.phase(turnTime()) ?: SurvivalPhase.READY }
    }
    val feedback by remember(turn, phase) {
        derivedStateOf { turn?.feedback?.takeIf { it.correct || phase.value >= SurvivalPhase.IMPACT } }
    }
    val turnComplete by remember(phase) { derivedStateOf { phase.value == SurvivalPhase.COMPLETE } }
    val gatheringWord by remember(turn, phase) {
        derivedStateOf { turn?.castWord != null && phase.value < SurvivalPhase.STRIKE }
    }
    val canAnswer = model.canAnswer
    LaunchedEffect(canAnswer, before.id, question.id) {
        if (canAnswer) model.questionVisible(before.id, question.id)
    }
    val selected = turn?.feedback?.selected ?: (model.answerState as? SurvivalAnswerState.Submitting)?.choice
    var action by rememberSaveable(before.id, question.id) { mutableStateOf(SurvivalCommand.ATTACK) }
    var castOrigin by remember(before.id, question.id) { mutableStateOf<Offset?>(null) }
    var bookPosition by remember { mutableStateOf<Offset?>(null) }
    var battlePosition by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { battlePosition = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize()) {
            if (game.reviewSize == 0) {
                SurvivalArena(game, turn, turnTime, arenaHeight, model.hasIntroduced(before), model::finishIntro, art) {
                    bookPosition = it
                }
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surface)
                    .verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 10.dp).testTag("survival_controls"),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) controls@{
                model.error?.let { ErrorText(it, model.retry) }
                if (turn == null && !model.hasIntroduced(before)) return@controls
                if (game.reviewSize > 0) {
                    Text("Từ ${before.correct + before.incorrect + 1} / ${game.reviewSize}", style = MaterialTheme.typography.titleMedium)
                } else {
                    if (dismissGuide != null && canAnswer && before.stage == 1 && before.correct + before.incorrect == 0) {
                        SurvivalFirstTurn(dismissGuide)
                    }
                    SurvivalCommands(before, action, canAnswer) { action = it }
                    val bonus = before.bossBonus
                    if (turn == null && bonus != null && before.enemyHealth == before.enemyMaxHealth) {
                        val leaves = if (bonus.rewardLeaves > 0) ", thêm ${bonus.rewardLeaves} Lá hồi sức khi thắng" else ""
                        Text(
                            "Đúng ${bonus.target} câu liên tiếp khi đấu Boss để nhận ${bonus.rewardXp} XP$leaves.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                SurvivalQuestionInput(
                    question = question,
                    roundKey = "${before.id}:${question.id}",
                    feedback = feedback,
                    selected = selected,
                    enabled = canAnswer,
                    speech = speech,
                    select = {
                        dismissGuide?.invoke()
                        model.answer(choice = it, action = action)
                    },
                    spell = {
                        dismissGuide?.invoke()
                        model.answer(spelled = it, action = action)
                    },
                    onCastOrigin = { castOrigin = it },
                )
                if (game.reviewSize == 0 && turn == null) {
                    SurvivalCombatKit(game, !model.busy && model.retry == null, model::useLeaf)
                    if (before.correct + before.incorrect == 0) game.journey?.objective?.let {
                        val objective = if (it == "CAST_SKILL") "Thắng sau khi chủ động dùng kỹ năng" else "Thắng mà không mất tim"
                        Text("Mục tiêu phụ · $objective", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (turn != null && turnComplete) {
                    val feedbackPosition = remember { BringIntoViewRequester() }
                    LaunchedEffect(turn) { feedbackPosition.bringIntoView() }
                    Column(Modifier.bringIntoViewRequester(feedbackPosition), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BattleFeedback(turn, speech) {
                            speech.stop()
                            model.advance(turn)
                        }
                    }
                }
            }
        }
        val book = bookPosition
        if (book != null && turn != null && gatheringWord &&
            LocalStudyPreferences.current.effectiveSurvivalMotion != SurvivalMotion.REDUCED
        ) {
            SurvivalWordGather(turn, turnTime, castOrigin?.minus(battlePosition), book - battlePosition, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun BattleFeedback(turn: SurvivalTurn, speech: SpeechPlayer, onNext: () -> Unit) {
    val game = turn.after
    val feedback = turn.feedback
    val nextRound = turn.nextRound
    val colors = MaterialTheme.colorScheme
    val spelling = turn.before.question?.takeIf { it.challenge == SurvivalChallenge.SPELLING }
    val caption = when {
        game.reviewSize > 0 -> if (feedback.correct) "Đúng rồi" else "Chọn chưa đúng"
        game.questionLimitReached -> "Đã dùng hết lượt trả lời"
        feedback.skillTriggered == SurvivalSkill.GUARD -> "Khiên rêu đã chặn đòn"
        feedback.blocked -> "Đã đỡ đòn"
        feedback.relaxedSave -> "Giữ 1 tim · Chế độ thư giãn"
        !feedback.correct && feedback.intent == SurvivalIntent.WARD -> "Quái dựng khiên"
        !feedback.correct -> "Mất 1 tim"
        game.status == SurvivalStatus.WON -> "Đòn kết liễu"
        feedback.bossEnraged -> "Rồng Rêu đã Cuồng nộ"
        nextRound == 3 -> "Sắp gặp Boss Rồng Rêu"
        nextRound != null -> "Đã qua vòng ${turn.before.round}"
        else -> "Gây ${feedback.damage} sát thương"
    }
    val detail = when {
        !feedback.correct -> "Đáp án đúng là ${feedback.answer}."
        feedback.healed -> "Hồi 1 tim khi vào Boss."
        feedback.bossBonus > 0 -> "Đạt thưởng Boss · +${feedback.bossBonus} XP"
        game.reviewSize == 0 && game.streak % 3 == 0 -> "Combo ${game.streak} · Thưởng 50 XP"
        else -> null
    }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        val color = if (feedback.correct || feedback.blocked || feedback.skillTriggered == SurvivalSkill.GUARD) colors.onSurface else colors.error
        Text(caption, color = color, style = MaterialTheme.typography.labelLarge)
        if (detail != null) Text(detail, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (spelling != null && feedback.correct) {
            Text("Từ đúng · ${feedback.answer}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        feedback.explanation?.let { word ->
            Text("${word.spelling} · ${word.meaning}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            word.example?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
        if (feedback.skillTriggered == SurvivalSkill.FIRE) Text("Ấn lửa · ${feedback.damage} sát thương", color = colors.primary)
        if (feedback.skillTriggered == SurvivalSkill.MEND) Text("Hồi sức · +1 tim", color = colors.primary)
        if (feedback.shieldBroken) Text("Đã phá khiên rêu", color = colors.primary)
        if (feedback.enemyShield) Text("Khiên rêu đã giảm sát thương.", color = colors.onSurfaceVariant)
        if (feedback.blocked && (turn.before.combat?.energyThreat ?: 0) > 0) {
            Text("Khiên chặn hút năng lượng.", color = colors.primary)
        }
        if (feedback.shieldRaised) Text(
            if (feedback.comboShield) "Combo 5 · Khiên bảo vệ lượt sau" else "Dựng khiên cho lượt sau",
            color = colors.primary,
        )
    }
    if (spelling != null) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val sounds = LocalStudyPreferences.current.survivalSounds
        val britishAccent = LocalStudyPreferences.current.britishAccent
        var narrated by rememberSaveable(game.id, game.version) { mutableStateOf(false) }
        var unavailable by rememberSaveable(game.id, game.version) { mutableStateOf(false) }
        val play = {
            narrated = true
            unavailable = false
            speech.pronounceSurvivalWord(spelling.id, feedback.answer, britishAccent) { unavailable = true }
        }
        LaunchedEffect(game.id, game.version, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (sounds && !narrated) play()
            }
        }
        TextButton(onClick = play) { Text("Nghe đáp án") }
        if (unavailable) Text("Không phát được cách đọc.", style = MaterialTheme.typography.bodySmall)
    }
    ActionButton(
        when {
            game.status != SurvivalStatus.ACTIVE -> "Xem kết quả"
            nextRound == 3 -> "Đấu Boss Rồng Rêu"
            nextRound != null -> "Sang vòng $nextRound"
            else -> "Tiếp tục"
        },
        modifier = Modifier.testTag("survival_after_turn"),
        onClick = onNext,
    )
}

@Composable
private fun SurvivalResult(
    game: SurvivalSession,
    model: SurvivalViewModel,
    explorer: ImageBitmap,
    skill: SurvivalSkill,
    chooseSkill: () -> Unit,
    onActivity: () -> Unit,
    onBack: () -> Unit,
) {
    val canContinue = game.journey?.let { game.stage < minOf(it.stages, it.unlocked) } ?: (game.remainingWords > 0)
    val reveal = rememberSurvivalResultReveal(game)
    SurvivalOutcome(game, explorer, reveal)
    FallenCard(Modifier.survivalReveal(reveal, .22f, .68f), color = MaterialTheme.colorScheme.primaryContainer) {
        if (game.status == SurvivalStatus.REVIEWED || game.status == SurvivalStatus.STOPPED) {
            Text(
                if (game.status == SurvivalStatus.REVIEWED) "Đã luyện lại các từ sai" else "Đã dừng ải",
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        val attempts = game.correct + game.incorrect
        if (game.reviewSize == 0) {
            val accuracy = if (attempts == 0) "—" else "${(100 * game.correct + attempts / 2) / attempts}%"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("${game.xp} XP", style = MaterialTheme.typography.headlineSmall)
                    Text("Kinh nghiệm", style = MaterialTheme.typography.labelMedium)
                }
                Column(Modifier.weight(1f)) {
                    Text(accuracy, style = MaterialTheme.typography.headlineSmall)
                    Text("Độ chính xác", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text("${game.correct} / $attempts câu đúng")
        val practice = "${game.practiced} từ đã luyện"
        Text(if (game.reviewSize > 0) practice else "$practice · Combo cao nhất ${game.bestStreak}")
        if (game.reviewSize == 0) game.kit?.takeIf { it.skill != SurvivalSkill.BASIC }?.let { kit ->
            val uses = (game.combat?.skillUses ?: 0) + if (kit.skillUsed) 1 else 0
            Text("${kit.skill.title} · Đã dùng $uses lần")
        }
        if (game.sourceSize > 0) Text("Đã gặp ${game.seenCount} / ${game.sourceSize} từ trong nguồn này.")
        if (game.journey?.goalMet == true) Text("Đạt mục tiêu phụ · Thêm 100 XP")
        if (game.reviewSize > 0) {
            Text(if (game.missed.isEmpty()) "Bạn đã luyện đúng tất cả từ sai."
                else "Còn ${game.missed.size} từ cần luyện lại.")
        } else if (game.remainingWords in 1..11) {
            Text("Ải sau có ${game.remainingWords} từ mới, xen với từ đã gặp.")
        }
    }
    if (game.reviewSize == 0) game.kit?.let {
        SurvivalLoot(it, game.bossBonus, Modifier.survivalReveal(reveal, .53f, 1f))
    }
    val canAct = !model.busy && model.retry == null
    if (canContinue) {
        ActionButton("Chơi tiếp · Ải ${game.stage + 1}", enabled = canAct) { model.continueGame(review = false, skill = skill) }
        OutlineButton("Kỹ năng ải sau · ${skill.title}", enabled = canAct, onClick = chooseSkill)
    }
    if (game.missed.isNotEmpty()) {
        if (!canContinue) {
            ActionButton("Luyện lại từ sai", enabled = canAct) { model.continueGame(review = true) }
        } else {
            OutlineButton("Luyện lại từ sai", enabled = canAct) { model.continueGame(review = true) }
        }
    }
    game.journey?.retryWave?.let { wave ->
        OutlineButton("Thử lại vòng $wave", enabled = canAct) {
            model.continueGame(review = false, skill = skill, replay = SurvivalReplay.WAVE)
        }
    }
    if (game.journey != null) {
        OutlineButton("Chơi lại ải ${game.stage}", enabled = canAct) {
            model.continueGame(review = false, skill = skill, replay = SurvivalReplay.STAGE)
        }
    }
    if (game.activityDay != null) {
        OutlineButton("Xem hoạt động ngày chơi", enabled = canAct, onClick = onActivity)
    }
    OutlineButton("Đổi bộ từ", enabled = canAct, onClick = model::reset)
    SurvivalResultWords("Từ cần luyện lại", game.missed)
    SurvivalResultWords("Từ đã trả lời đúng", game.correctWords)
    OutlineButton("Về trò chơi", enabled = canAct, onClick = onBack)
}

@Composable
private fun SurvivalResultWords(title: String, words: List<SurvivalWord>) {
    if (words.isEmpty()) return
    SectionHeading(title)
    FallenCard {
        words.forEach { word ->
            Text("${word.spelling} · ${word.meaning}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
