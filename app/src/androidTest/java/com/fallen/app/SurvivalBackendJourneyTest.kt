package com.fallen.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.core.errors.LearningException
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.StudyPreferences
import com.fallen.domain.model.StudySource
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.model.Word
import com.fallen.presentation.features.games.GameScreen
import com.fallen.presentation.features.games.SurvivalCommand
import com.fallen.presentation.features.games.SurvivalFeedback
import com.fallen.presentation.features.games.SurvivalIntent
import com.fallen.presentation.features.games.SurvivalScreen
import com.fallen.presentation.features.games.SurvivalSkill
import com.fallen.presentation.features.games.SurvivalStatus
import com.fallen.presentation.features.games.SurvivalStore
import com.fallen.presentation.features.games.SurvivalWrite
import com.fallen.presentation.features.games.SurvivalWriteJournal
import com.fallen.presentation.theme.FallenTheme
import com.google.android.gms.tasks.Tasks
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SurvivalBackendJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var playedWord: String? = null
    private val speech = object : SpeechPlayer {
        override fun configuration(british: Boolean, slow: Boolean) = SpeechConfiguration("en-US", "test", "test", 1f)
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
            playedWord = word.spelling
        }
        override fun stop() {}
        override fun close() {}
    }

    @Test fun newBossMovesFollowTheServerForecastAndEndInVictory() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val deck = store.decks().first { it.id == "travel" }
        val words = store.source(StudySource(deck.id, deck.revisionId)).words
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        val survival = SurvivalStore(store)
        var game = survival.start(UUID.randomUUID().toString(), deck, skill = SurvivalSkill.BASIC, stage = 1)
        suspend fun advance(correct: Boolean, action: SurvivalCommand = SurvivalCommand.ATTACK): SurvivalFeedback {
            val question = requireNotNull(game.question)
            val right = if (question.direction == "MEANING") spellings.getValue(question.prompt) else meanings.getValue(question.prompt)
            val choice = question.options.indexOf(right)
            val result = survival.answer(UUID.randomUUID().toString(), game, question, if (correct) choice else (choice + 1) % 4, action = action)
            game = result.game
            return result.feedback
        }
        repeat(8) { advance(true) }
        assertEquals(5, game.combat?.rulesVersion)
        assertEquals(SurvivalIntent.BREATH, game.combat?.intent)
        assertEquals(0, game.bossBonus?.progress)
        advance(true)
        assertEquals(SurvivalIntent.LEAF, game.combat?.intent)
        advance(true)
        assertEquals(2, game.bossBonus?.progress)
        assertEquals(SurvivalIntent.WARD, game.combat?.intent)
        assertEquals(0, advance(false).healthLost)
        assertTrue(advance(true).bossEnraged)
        assertEquals(SurvivalIntent.FRENZY, game.combat?.intent)
        assertEquals(2, game.combat?.forecasts?.get(SurvivalCommand.ATTACK)?.energyLost)
        assertTrue(advance(false, SurvivalCommand.GUARD).blocked)
        assertEquals(SurvivalIntent.LEAF, game.combat?.intent)
        assertFalse(advance(true).bossEnraged)
        val question = requireNotNull(game.question)
        val right = if (question.direction == "MEANING") spellings.getValue(question.prompt) else meanings.getValue(question.prompt)
        val choice = question.options.indexOf(right)
        val balance = survival.eligibility(deck).leaves
        val commandId = UUID.randomUUID().toString()
        val result = survival.answer(commandId, game, question, choice)
        assertEquals(SurvivalStatus.WON, result.game.status)
        assertEquals(0, result.game.enemyHealth)
        assertEquals(2, result.game.bossBonus?.progress)
        assertEquals(false, result.game.bossBonus?.earned)
        assertEquals(1, result.game.kit?.earnedLeaves)
        assertEquals(0, result.game.combat?.energyThreat)
        assertNull(result.game.question)
        assertEquals(result, SurvivalStore(store).answer(commandId, game, question, choice))
        val rejected = runCatching {
            survival.answer(UUID.randomUUID().toString(), result.game, question, choice)
        }.exceptionOrNull() as? LearningException
        assertEquals("CONFLICT", rejected?.code)
        assertEquals(balance + 1, survival.eligibility(deck).leaves)
        assertEquals(result.game.xp, survival.get(game.id).xp)
    }

    @Test fun startsFromGamesAndCanWinOrLoseWithTheTravelDeck() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val words = runBlocking {
            val deck = store.decks().first { it.id == "travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        assertEquals(12, words.size)
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        var survival by mutableStateOf(false)
        var dark by mutableStateOf(false)
        compose.setContent {
            FallenTheme(darkTheme = dark) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                    if (survival) SurvivalScreen(store, speech) { survival = false }
                    else GameScreen(store, speech, onSurvival = { survival = true }) {}
                }
            }
        }
        click("Sinh tồn từ vựng")
        await("Có 0 từ phù hợp, cần ít nhất 12.")
        compose.onNodeWithText("Vào ải").assertIsNotEnabled()
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Vào ải")

        repeat(17) { index ->
            if (index == 0) {
                awaitTag("survival_explorer")
                compose.onAllNodesWithTag("survival_enemy").assertCountEquals(1)
                compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 60 HP").assertExists()
                await("Còn 18 lượt")
                capture("survival-start")
            }
            if (index == 4) {
                await("Vòng 2 / 3 · Quái Rêu tinh anh")
                compose.onAllNodesWithTag("survival_enemy").assertCountEquals(1)
                compose.onNodeWithContentDescription("Quái Rêu tinh anh còn 80 trên 80 HP").assertExists()
            }
            if (index == 10) {
                await("Boss Rồng Rêu", substring = true)
                compose.onNodeWithText("Boss Rồng Rêu", substring = true).assertIsDisplayed()
                compose.onAllNodesWithTag("survival_enemy").assertCountEquals(1)
                compose.onNodeWithContentDescription("Boss Rồng Rêu còn 100 trên 100 HP").assertExists()
                await("Thưởng Boss 0/3")
                await("Đúng 3 câu liên tiếp khi đấu Boss để nhận 75 XP, thêm 1 Lá hồi sức khi thắng.")
                capture("survival-boss-light")
                compose.runOnIdle { dark = true }
                awaitTag("survival_instruction")
                capture("survival-boss-dark")
                val answerTag = if (textAt("survival_instruction") == "Ghép chữ thành từ") {
                    "survival_letter_0"
                } else "survival_choice_3"
                compose.onNodeWithTag(answerTag).performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("survival_battlefield").assertIsDisplayed()
            }
            val expectedFeedback = when (index) {
                0 -> "Mất 1 tim"
                1 -> "Gây 20 sát thương"
                3 -> "Combo 3 · Thưởng 50 XP"
                9 -> "Sắp gặp Boss Rồng Rêu"
                16 -> "Đòn kết liễu"
                else -> null
            }
            val nextOpponent = when (index) {
                3 -> "Sang vòng 2" to "Quái Rêu còn 0 trên 60 HP"
                9 -> "Đấu Boss Rồng Rêu" to "Quái Rêu tinh anh còn 0 trên 80 HP"
                else -> null
            }
            answer(index !in setOf(0, 5, 10), spellings, meanings, finished = index == 16, expectedFeedback, nextOpponent)
        }
        await("Đã hạ Boss Rồng Rêu")
        capture("survival-victory")
        await("14 / 17 câu đúng", substring = true)
        await("82%")
        await("+2 Lá hồi sức")
        await("Thưởng Boss · +75 XP và 1 Lá hồi sức.")
        compose.onNodeWithText("Chiến lợi phẩm").performScrollTo().assertIsDisplayed()
        capture("survival-loot-result")
        await("Từ cần luyện lại")
        await("Từ đã trả lời đúng")
        click("Xem hoạt động ngày chơi")
        await("Sinh tồn từ vựng: ", substring = true)
        compose.onNodeWithText("Sinh tồn từ vựng: ", substring = true).assertIsDisplayed()
        capture("survival-day-stats", compose.onNodeWithTag("statistics_screen"))
        compose.onNode(
            hasContentDescription("Quay lại") and hasAnyAncestor(hasTestTag("statistics_screen")),
        ).performClick()
        await("Đã hạ Boss Rồng Rêu")
        click("Đổi bộ từ")
        await("12 từ phù hợp")
        compose.onNodeWithTag("survival_stage_2").performScrollTo().assertIsEnabled()
        capture("survival-journey")
        click("Vào ải")
        repeat(3) { index -> answer(false, spellings, meanings, finished = index == 2) }
        await("Đã hết tim")
        capture("survival-defeat")
        await("0 / 3 câu đúng", substring = true)
        await("0%")
        await("Thử lại vòng 1")
        click("Luyện lại từ sai")
        await("Từ 1 / 3")
        repeat(3) { index -> answer(index != 0, spellings, meanings, finished = index == 2) }
        await("Đã luyện lại các từ sai")
        await("2 / 3 câu đúng")
        await("Còn 1 từ cần luyện lại.")
        capture("survival-review-result")
        click("Luyện lại từ sai")
        await("Từ 1 / 1")
        await("journey")
        answer(true, spellings, meanings, finished = true)
        await("Bạn đã luyện đúng tất cả từ sai.")
        click("Chơi tiếp · Ải 2")
        await("Sinh tồn · Ải 2")
        await("Vòng 1 / 3 · Quái Rêu")
        await("station")
    }

    @Test fun equipsShieldAndSpendsBossLootExactlyOnceInAnStage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val survivalStore = SurvivalStore(store)
        val deck = runBlocking { store.decks().first { it.id == "travel" } }
        val words = runBlocking { store.source(StudySource(deck.id, deck.revisionId)).words }
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        val balance = runBlocking {
            var game = survivalStore.start(UUID.randomUUID().toString(), deck, skill = SurvivalSkill.BASIC, stage = 1)
            while (game.question != null) {
                val question = requireNotNull(game.question)
                val right = if (question.direction == "MEANING") spellings.getValue(question.prompt)
                    else meanings.getValue(question.prompt)
                game = survivalStore.answer(
                    UUID.randomUUID().toString(), game, question, question.options.indexOf(right),
                ).game
            }
            requireNotNull(game.kit).leaves
        }
        compose.setContent {
            FallenTheme(darkTheme = true) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                    SurvivalScreen(store, speech) {}
                }
            }
        }
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Kỹ năng · Đòn thường")
        await("Chọn kỹ năng")
        capture("survival-skill-picker", compose.onNode(isDialog()))
        click("Khiên rêu")
        click("Vào ải")
        await("Khiên rêu · Sẵn sàng")
        answer(false, spellings, meanings, finished = false, expectedFeedback = "Khiên rêu đã chặn đòn")
        compose.onNodeWithContentDescription("3 trên 3 tim").assertExists()
        answer(false, spellings, meanings, finished = false, expectedFeedback = "Mất 1 tim")
        compose.onNodeWithContentDescription("2 trên 3 tim").assertExists()
        click("Dùng lá +1 tim ($balance)")
        await("Đã dùng lá")
        compose.onNodeWithContentDescription("3 trên 3 tim").assertExists()
        compose.onNodeWithText("Dùng lá +1 tim", substring = true).assertDoesNotExist()
        assertEquals(balance - 1, runBlocking { survivalStore.eligibility(deck).leaves })

        compose.onNodeWithContentDescription("Quay lại").performClick()
        click("Dừng và xem kết quả", scroll = false)
        click("Kỹ năng ải sau · Khiên rêu")
        click("Hồi sức")
        click("Chơi tiếp · Ải 2")
        await("Hồi sức · Sẵn sàng")
    }

    @Test fun switchesBetweenSixChallengesInTheSameBattle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val words = runBlocking {
            val deck = store.decks().first { it.id == "survival-travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                    SurvivalScreen(store, speech) {}
                }
            }
        }
        click("Kho cá nhân")
        click("Hành trình dài", scroll = false)
        await("31 từ phù hợp")
        click("Vào ải")
        listOf(
            "Chọn nghĩa tiếng Việt",
            "Chọn từ tiếng Anh",
            "Điền từ vào câu",
            "Ghép chữ thành từ",
            "Nghe và chọn từ",
            "Chọn từ đồng nghĩa",
        ).forEachIndexed { index, label ->
            await(label)
            if (index == 0) capture("survival-combat-open")
            if (index == 2) capture("survival-combat-blank")
            if (index == 3) capture("survival-combat-spelling")
            if (index == 5) capture("survival-combat-synonym")
            answer(true, spellings, meanings, finished = false)
        }
        await("Vòng 2 / 3 · Quái Rêu tinh anh")
        compose.onNodeWithTag("survival_battlefield").assertIsDisplayed()
    }

    @Test fun choosesDefenseAndCastsFireUsingServerEnergy() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val words = runBlocking {
            val deck = store.decks().first { it.id == "travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                    SurvivalScreen(store, speech) {}
                }
            }
        }
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Kỹ năng · Đòn thường")
        click("Ấn lửa")
        click("Vào ải")
        await("Năng lượng 0/5")
        await("Đúng · 20 sát thương · +1 năng lượng")
        compose.onNodeWithTag("survival_command_guard").assertIsNotEnabled()
        answer(true, spellings, meanings, finished = false)
        await("Năng lượng 1/5")
        compose.onNodeWithTag("survival_command_guard").performScrollTo().performClick().assertIsSelected()
        await("Đúng · 20 sát thương")
        await("Sai · Chặn phản công")
        answer(false, spellings, meanings, finished = false, expectedFeedback = "Đã đỡ đòn")
        await("Năng lượng 0/5")
        compose.onNodeWithContentDescription("3 trên 3 tim").assertExists()
        repeat(2) { answer(true, spellings, meanings, finished = false) }
        await("Chuẩn bị dựng khiên")
        await("Đúng · 10 sát thương · +2 năng lượng")
        answer(false, spellings, meanings, finished = false, expectedFeedback = "Quái dựng khiên")
        repeat(2) { answer(true, spellings, meanings, finished = false) }
        await("Năng lượng 4/5")
        await("Chuẩn bị dựng khiên")
        compose.onNodeWithTag("survival_command_skill").performScrollTo().performClick().assertIsSelected()
        await("Đúng · 40 sát thương · phá khiên rêu")
        answer(true, spellings, meanings, finished = false, expectedFeedback = "Đã phá khiên rêu")
        await("Năng lượng 1/5")
        await("Ấn lửa · 2 lượt")
        compose.onNodeWithTag("survival_command_skill").assertIsNotEnabled()
        capture("survival-tactics")
    }

    @Test fun pausesAndLoadsTheSameQuestionIntoAFreshScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val words = runBlocking {
            val deck = store.decks().first { it.id == "travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        var opening by mutableStateOf(1)
        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                    if (opening > 0) SurvivalScreen(store, speech, "journey-resume-$opening") { opening = 0 }
                    else TextButton(onClick = { opening = 2 }) { Text("Mở lại trận") }
                }
            }
        }
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Vào ải")
        answer(true, spellings, meanings, finished = false)
        val prompt = textAt("survival_prompt")
        compose.onNodeWithContentDescription("Quay lại").performClick()
        click("Tạm dừng và rời", scroll = false)
        click("Mở lại trận", scroll = false)
        click("Tiếp tục ải 1 · Vòng 1")
        awaitTag("survival_prompt")
        assertEquals(prompt, textAt("survival_prompt"))
        await("40 / 60 HP")
        await("Năng lượng 1/5")
    }

    @Test fun recoversACommittedAnswerFromTheJournalWithoutApplyingDamageAgain() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val survival = SurvivalStore(store)
        val deck = store.decks().first { it.id == "travel" }
        val words = store.source(StudySource(deck.id, deck.revisionId)).words
        val ready = survival.start(UUID.randomUUID().toString(), deck, skill = SurvivalSkill.BASIC, stage = 1)
        val question = requireNotNull(ready.question)
        val choice = question.options.indexOf(words.first { it.spelling == question.prompt }.meanings.first().text)
        val id = UUID.randomUUID().toString()
        val owner = "journal-test-$id"
        val write = SurvivalWrite("answerSurvival", id, mapOf(
            "sessionId" to ready.id, "expectedVersion" to ready.version,
            "questionId" to question.id, "choice" to choice, "action" to "ATTACK", "responseMs" to 1250,
        ))
        SurvivalWriteJournal(context, owner).save(write)
        val accepted = survival.answer(id, ready, question, choice, responseMs = 1250)
        assertEquals(question.prompt, accepted.feedback.castWord)
        val journal = SurvivalWriteJournal(context, owner)
        assertEquals(write, journal.pending())
        val recovered = SurvivalStore(store, journal).recoverPending()
        assertEquals(accepted.game, recovered)
        assertEquals(ready.version + 1, survival.get(ready.id).version)
        assertEquals(40, recovered?.enemyHealth)
        assertNull(journal.pending())
    }

    @Test fun backgroundingDuringACastFreezesTheTurnAndDoubleTapDoesNotWriteAgain() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val survival = SurvivalStore(store)
        val words = runBlocking {
            val deck = store.decks().first { it.id == "travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        compose.setContent {
            FallenTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) { SurvivalScreen(store, speech) {} }
            }
        }
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Vào ải")
        awaitTag("survival_prompt")
        val game = requireNotNull(runBlocking { survival.latest() })
        val meaning = words.first { it.spelling == textAt("survival_prompt") }.meanings.first().text
        val choice = (0..3).single { textAt("survival_choice_$it") == meaning }
        val answer = compose.onNodeWithTag("survival_choice_$choice").performScrollTo()
        val scenario = compose.activityRule.scenario
        compose.mainClock.autoAdvance = false
        try {
            answer.performTouchInput {
                click()
                click()
            }
            compose.waitUntil(12_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithTag("survival_cast_word").fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 60 HP").assertExists()
            scenario.moveToState(Lifecycle.State.CREATED)
            compose.mainClock.advanceTimeBy(2_000)
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 60 HP").assertExists()
            compose.onNodeWithTag("survival_after_turn").assertDoesNotExist()
            compose.mainClock.advanceTimeBy(2_000)
            compose.onNodeWithContentDescription("Quái Rêu còn 40 trên 60 HP").assertExists()
            compose.onNodeWithTag("survival_after_turn").assertIsEnabled()
            val persisted = runBlocking { survival.get(game.id) }
            assertEquals(game.version + 1, persisted.version)
            assertEquals(100, persisted.xp)
            assertEquals(40, persisted.enemyHealth)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun playsPastTheFinalHeartInRelaxedModeAfterReadingTheGuide() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph.get(context)
        Tasks.await(graph.auth().signInWithEmailAndPassword("learner@fallen.local", "Local-demo-2026!"))
        val store = graph.firebase()
        val words = runBlocking {
            val deck = store.decks().first { it.id == "travel" }
            store.source(StudySource(deck.id, deck.revisionId)).words
        }
        val spellings = words.associate { it.spelling to it.meanings.first().text }
        val meanings = spellings.entries.associate { it.value to it.key }
        val owner = "guide-${UUID.randomUUID()}"
        compose.setContent {
            FallenTheme(darkTheme = true) {
                val preferences = StudyPreferences(reduceMotion = true, survivalEffects = false, survivalRelaxed = true)
                CompositionLocalProvider(LocalStudyPreferences provides preferences) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                        SurvivalScreen(store, speech, owner) {}
                    }
                }
            }
        }
        await("Chế độ thư giãn giữ ít nhất 1 tim để bạn luyện tiếp.")
        click("Kho cá nhân")
        click("Đi đây, đi đó", scroll = false)
        await("12 từ phù hợp")
        click("Vào ải")
        await("Chọn đáp án để ra đòn. Đòn thường đúng sẽ nạp năng lượng.")
        click("Đã hiểu")
        repeat(2) { answer(false, spellings, meanings, finished = false) }
        answer(false, spellings, meanings, finished = false, expectedFeedback = "Giữ 1 tim · Chế độ thư giãn")
        compose.onNodeWithContentDescription("1 trên 3 tim").assertExists()
        compose.onNodeWithText("Chọn đáp án để ra đòn. Đòn thường đúng sẽ nạp năng lượng.").assertDoesNotExist()
    }

    private fun answer(
        correct: Boolean,
        spellings: Map<String, String>,
        meanings: Map<String, String>,
        finished: Boolean,
        expectedFeedback: String? = null,
        nextOpponent: Pair<String, String>? = null,
    ) {
        awaitTag("survival_instruction")
        val instruction = textAt("survival_instruction")
        val right = when (instruction) {
            "Nghe và chọn từ" -> {
                click("Nghe từ")
                checkNotNull(playedWord)
            }
            "Điền từ vào câu" -> meanings.getValue(textAt("survival_clue"))
            "Chọn từ đồng nghĩa" -> {
                assertEquals("suitcase", textAt("survival_prompt"))
                "travel case"
            }
            else -> {
                val prompt = textAt("survival_prompt")
                spellings[prompt] ?: meanings.getValue(prompt)
            }
        }
        val answeredTag: String
        if (instruction == "Ghép chữ thành từ") {
            val available = right.indices.toMutableList()
            val answer = if (correct) right else right.reversed()
            for (letter in answer) {
                val index = available.first { textAt("survival_letter_$it").equals(letter.toString(), ignoreCase = true) }
                compose.onNodeWithTag("survival_letter_$index").performScrollTo().performClick()
                available.remove(index)
            }
            click("Ra đòn")
            answeredTag = "survival_spelled"
        } else {
            val choices = (0..3).map { textAt("survival_choice_$it") }
            val index = if (correct) choices.indexOf(right) else choices.indexOfFirst { it != right }
            require(index >= 0)
            answeredTag = "survival_choice_$index"
            compose.onNodeWithTag(answeredTag).performScrollTo().performClick()
        }
        if (!correct) {
            await("Đáp án đúng là $right.")
            if (instruction == "Chọn nghĩa tiếng Việt") await("${meanings.getValue(right)} · $right")
        }
        if (expectedFeedback != null) {
            await(expectedFeedback)
            compose.onNodeWithText(expectedFeedback).performScrollTo().assertIsDisplayed()
        }
        if (expectedFeedback == "Sắp gặp Boss Rồng Rêu") {
            compose.onNodeWithText("Hồi 1 tim khi vào Boss.").performScrollTo().assertIsDisplayed()
            capture("survival-boss-entry")
        }
        awaitTag("survival_after_turn")
        compose.onNodeWithTag(answeredTag).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, if (correct) "Đáp án đúng" else "Đáp án sai"),
        )
        val next = textAt("survival_after_turn")
        if (finished) assertEquals("Xem kết quả", next)
        nextOpponent?.let { (label, defeated) ->
            assertEquals(label, next)
            compose.onAllNodesWithTag("survival_enemy").assertCountEquals(1)
            compose.onNodeWithContentDescription(defeated).assertExists()
        }
        click(next)
    }

    private fun textAt(tag: String): String =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].single().text

    private fun click(label: String, scroll: Boolean = true) {
        val action = hasText(label) and isEnabled() and hasClickAction()
        compose.waitUntil(20_000) { compose.onAllNodes(action).fetchSemanticsNodes().size == 1 }
        val node = compose.onNode(action)
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    private fun await(label: String, substring: Boolean = false) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitTag(tag: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
