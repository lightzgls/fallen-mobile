package com.fallen.app

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.core.errors.LearningException
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.StudyPreferences
import com.fallen.domain.model.SurvivalMotion
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.BuildConfig
import com.fallen.app.di.LearningGraph
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.HistoryStore
import com.fallen.presentation.features.games.SurvivalChallenge
import com.fallen.presentation.features.games.SurvivalQuestion
import com.fallen.presentation.features.games.SurvivalV4Screen
import com.fallen.presentation.features.games.SurvivalV4Store
import com.fallen.presentation.features.games.SurvivalWrite
import com.fallen.presentation.features.games.SurvivalWriteJournal
import com.fallen.presentation.features.games.V4Run
import com.fallen.presentation.features.games.V4Status
import com.fallen.presentation.features.games.V4UltimateAnimation
import com.fallen.presentation.features.games.survivalV4BattleDuration
import com.fallen.presentation.features.games.survivalV4Points
import com.fallen.presentation.theme.FallenTheme
import com.fallen.platform.tts.TtsSpeechPlayer
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class SurvivalV4ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun castsTheCarriedUltimateBeforeOfferingTheNextAction() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val checkpoint = mapOf(
            "id" to "ultimate-test", "version" to 4, "status" to "CHECKPOINT",
            "encounter" to mapOf("number" to 2, "stage" to 1, "enemy" to "GOBLIN", "background" to "FOREST"),
            "heroHp" to 100, "heroMaxHp" to 100, "energy" to 5, "maxEnergy" to 5,
            "wins" to 1, "answers" to 2, "correct" to 2, "tokens" to 0, "rest" to false,
        )
        val battle = checkpoint + mapOf(
            "version" to 5, "status" to "BATTLE", "energy" to 0,
            "openingUltimate" to mapOf("type" to "UltimateCast", "amount" to 5, "damage" to 30, "shieldDamage" to 0),
            "combat" to mapOf(
                "enemyHp" to 2, "enemyMaxHp" to 32, "enemyShieldHp" to 0, "intent" to "ATTACK",
                "guardAvailable" to true, "guardEnergyGain" to 1, "attackEnergyGain" to 1,
            ),
        )
        val allowBegin = CompletableDeferred<Unit>()
        val beginCalls = AtomicInteger()
        val callable = LearningCallable { name, payload ->
            when (name) {
                "getSurvivalV4" -> mapOf("run" to checkpoint)
                "beginSurvivalV4Encounter" -> {
                    assertEquals(4, payload["expectedVersion"])
                    beginCalls.incrementAndGet()
                    allowBegin.await()
                    battle
                }
                else -> error("Unexpected callable $name")
            }
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent { FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} } }
        waitFor("v4_advancing")
        compose.onNodeWithText("Đang sang trận tiếp theo").assertDoesNotExist()
        compose.onNodeWithText("Vào trận").assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            allowBegin.complete(Unit)
            val casting = hasTestTag("v4_arena") and
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Pháp sư tung Bão Từ")
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodes(casting).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(casting).assertIsDisplayed()
            compose.onNodeWithText("Ultimate · Bão Từ").assertDoesNotExist()
            compose.onNodeWithText("32/32 HP").assertIsDisplayed()
            compose.onNodeWithTag("v4_guard").assertDoesNotExist()
            advanceBattleTime(V4UltimateAnimation.impact - 64)
            compose.onNodeWithText("32/32 HP").assertIsDisplayed()
            advanceBattleTime(125)
            compose.onNodeWithText("2/32 HP").assertIsDisplayed()
            compose.onNodeWithTag("v4_guard").assertDoesNotExist()
            advanceBattleTime(V4UltimateAnimation.duration - V4UltimateAnimation.impact)
            compose.onNodeWithText("2/32 HP").assertIsDisplayed()
            compose.onNodeWithTag("v4_guard").assertDoesNotExist()
            advanceBattleTime(120)
            compose.onNodeWithText("Đỡ Đòn").assertIsDisplayed()
            compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
            assertEquals(1, beginCalls.get())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun showsContactBeforeAdvancingToTheNextOpponent() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val backend = TestV4Callable(animatedVictory = true)
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        val haptic = CountingHapticFeedback()
        compose.setContent {
            FallenTheme {
                CompositionLocalProvider(LocalHapticFeedback provides haptic) {
                    SurvivalV4Screen(learning, silentSpeech, owner) {}
                }
            }
        }
        waitFor("survival_choice_0")
        waitFor("v4_arena")
        compose.onNodeWithTag("v4_arena").performScrollTo()
        compose.onNodeWithContentDescription("Đòn đã chọn: Tấn Công").assertIsDisplayed()
        compose.onNodeWithText("Tấn Công").assertDoesNotExist()
        captureNode(null, "hero-attack-question")
        val wordMagic = hasTestTag("v4_arena") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Tấn Công · Chuyến đi")
        val travel = hasTestTag("v4_arena") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Tiến sang trận tiếp theo")
        val windup = hasTestTag("v4_arena") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Quái Nấm lấy đà")
        compose.onNode(wordMagic).assertDoesNotExist()
        compose.onNode(windup).assertDoesNotExist()
        captureNode("v4_arena", "ready")
        captureNode(null, "mushroom-intent-attack")
        val originalChoiceBounds = (0..3).map { index ->
            compose.onNodeWithTag("survival_choice_$index").fetchSemanticsNode().boundsInRoot
        }
        val choice = compose.onNodeWithTag("survival_choice_0").performScrollTo()
        compose.mainClock.autoAdvance = false
        try {
            choice.performClick()
            val playing = hasTestTag("v4_playback")
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodes(playing).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() &&
                    compose.onAllNodesWithTag("v4_arena").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("v4_answer_to_book").assertIsDisplayed()
            originalChoiceBounds.forEachIndexed { index, bounds ->
                val choiceTile = compose.onNodeWithTag("survival_choice_$index").assertIsNotEnabled()
                assertEquals(bounds, choiceTile.fetchSemanticsNode().boundsInRoot)
            }
            compose.onNodeWithTag("v4_selected_action").assertDoesNotExist()
            compose.onNodeWithTag("v4_begin").assertDoesNotExist()
            compose.onNodeWithText("Đang diễn ra lượt đánh").assertDoesNotExist()
            compose.onNodeWithText("0,2/26 HP").assertIsDisplayed()
            compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Năng lượng 2/5"))
                .assertIsDisplayed()
            compose.onNodeWithContentDescription("Khiên quái 8").assertIsDisplayed()
            val arena = compose.onNodeWithTag("v4_arena")
            val arenaBounds = arena.fetchSemanticsNode().boundsInRoot
            val damage = compose.onNodeWithContentDescription("Quái −0,2 HP · Khiên −8")
            damage.assertDoesNotExist()
            compose.onNode(wordMagic).assertIsDisplayed()
            advanceBattleTime(112)
            compose.onNodeWithTag("v4_answer_to_book").assertIsDisplayed()
            captureNode(null, "mushroom-answer-flight")
            advanceBattleTime(108)
            compose.onNodeWithTag("v4_answer_to_book").assertDoesNotExist()
            compose.onNodeWithTag("survival_choice_0").assertDoesNotExist()
            compose.onNode(wordMagic).assertIsDisplayed()
            compose.onNodeWithText("0,2/26 HP").assertIsDisplayed()
            advanceBattleTime(40)
            captureNode(null, "mushroom-spell-shot")
            assertEquals(0, haptic.count.get())
            advanceBattleTime(110)
            compose.onNodeWithText("0/26 HP").assertIsDisplayed()
            assertHealthTrack("v4_enemy_hp", 0f)
            damage.assertIsDisplayed()
            assertEquals(arenaBounds, arena.fetchSemanticsNode().boundsInRoot)
            compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Năng lượng 3/5"))
                .assertIsDisplayed()
            compose.onNodeWithContentDescription("Khiên quái 8").assertDoesNotExist()
            compose.onNode(wordMagic).assertDoesNotExist()
            assertEquals(1, haptic.count.get())
            captureNode("v4_arena", "impact")
            captureNode(null, "mushroom-spell-impact")
            advanceBattleTime(200)
            captureNode("v4_arena", "lingering-damage")
            advanceBattleTime(280)
            compose.onNodeWithTag("v4_begin").assertDoesNotExist()
            compose.onNode(travel).assertDoesNotExist()
            captureNode("v4_arena", "defeat")
            advanceBattleTime(220)
            compose.onNode(travel).assertIsDisplayed()
            compose.onNodeWithTag("v4_begin").assertDoesNotExist()
            captureNode("v4_arena", "journey-travel")
            advanceBattleTime(230)
            compose.onNode(travel).assertIsDisplayed()
            advanceBattleTime(160)
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithTag("v4_guard").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Goblin").assertIsDisplayed()
            compose.onNodeWithText("Vào trận").assertDoesNotExist()
            compose.onNode(travel).assertDoesNotExist()
            assertEquals(1, haptic.count.get())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun goblinGuardGathersTheAnswerBeforeBlockingAndSettling() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val learning = FirebaseLearningStore(TestV4Callable(successfulGuard = true), null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner, lookupHistory) {} }
        }
        click("v4_start")
        click("v4_upgrade_C03")
        click("v4_guard")
        waitFor("survival_choice_1")
        val answer = compose.onNodeWithTag("survival_choice_1").performScrollTo()
        val windup = hasTestTag("v4_arena") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Goblin kéo kiếm ra sau")
        val resting = hasTestTag("v4_arena") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Goblin hạ kiếm")
        compose.onNode(windup).assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            answer.performClick()
            waitForAnimatedPhase("v4_answer_to_book")
            advanceBattleTime(92)
            compose.onNodeWithTag("v4_answer_to_book").assertIsDisplayed()
            captureNode(null, "goblin-guard-flight")
            advanceBattleTime(138)
            compose.onNodeWithTag("v4_answer_to_book").assertDoesNotExist()
            compose.onNodeWithText("100/100 HP").assertIsDisplayed()
            captureNode(null, "goblin-pixel-shield")
            advanceBattleTime(100)
            compose.onNodeWithText("98/100 HP").assertIsDisplayed()
            captureNode(null, "goblin-shield-impact")
        } finally {
            compose.mainClock.autoAdvance = true
        }
        waitFor("v4_guard")
        compose.onNode(resting).assertDoesNotExist()
        captureNode(null, "goblin-intent-rest")
    }

    @Test fun restoresHealthDuringVictoryBeforeShowingTheRestChoices() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val learning = FirebaseLearningStore(restVictoryCallable(), null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} }
        }
        waitFor("v4_arena")
        val choice = compose.onNodeWithTag("survival_choice_0").performScrollTo()
        compose.mainClock.autoAdvance = false
        try {
            choice.performClick()
            waitForAnimatedPhase("v4_playback")
            advanceBattleTime(420)
            compose.onNodeWithText("0/26 HP").assertIsDisplayed()
            compose.onNodeWithText("50/100 HP").assertIsDisplayed()
            advanceBattleTime(180)
            compose.onNodeWithText("70/100 HP").assertIsDisplayed()
            compose.onNodeWithText("Điểm nghỉ").assertDoesNotExist()
            captureNode("v4_arena", "rest-health-restored")
            waitForAnimatedPhase("v4_rest_arrival_0")
            advanceBattleTime(240)
            assertRestArrival(0, "rest-arrival-run")
            advanceBattleTime(545)
            assertRestArrival(2, "rest-arrival-ignition")
            advanceBattleTime(444)
            assertRestArrival(5, "rest-arrival-seated")
            advanceBattleTime(320)
            compose.onNodeWithText("Điểm nghỉ").assertExists()
            compose.onNodeWithTag("v4_rest_backdrop_CAMPFIRE").assertExists()
            compose.onNodeWithText("70/100 HP").assertExists()
            compose.onNodeWithText("Sau khi hồi · 70 → 90 HP").assertExists()
            captureNode(null, "rest-arrival-choices")
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun showsRestChoicesImmediatelyWithReducedMotion() {
        val learning = FirebaseLearningStore(restVictoryCallable(), null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme {
                CompositionLocalProvider(LocalStudyPreferences provides StudyPreferences(reduceMotion = true)) {
                    SurvivalV4Screen(learning, silentSpeech, owner) {}
                }
            }
        }
        click("survival_choice_0")
        waitFor("v4_rest_backdrop_CAMPFIRE")
        compose.onNodeWithTag("v4_rest_arrival_6").assertExists()
        compose.onNodeWithText("Hồi phục").assertIsDisplayed()
        compose.onNodeWithText("Nhận Vé Đổi").assertIsDisplayed()
        compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
        compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
    }

    @Test fun arrivesAtCampAfterChoosingTheUpgradeAtTheSameCheckpoint() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val backend = TestV4Callable(draftWithSynergy = true)
        val checkpoint = mapOf(
            "rest" to true, "wins" to 6, "heroHp" to 68, "tokens" to 0, "energy" to 5,
            "encounter" to mapOf("number" to 7, "stage" to 3, "enemy" to "SEA_SLIME", "background" to "BEACH"),
            "restRewards" to mapOf("healedHp" to 88, "ticketsAfter" to 1, "maxTickets" to 2),
        )
        val callable = LearningCallable { name, payload ->
            val response = backend.call(name, payload)
            if (name == "getSurvivalV4") {
                mapOf("run" to (checkNotNull(response["run"] as? Map<*, *>) + checkpoint))
            } else {
                response + checkpoint
            }
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} }
        }
        waitFor("v4_draft_backdrop_CAVE")
        compose.onNodeWithTag("v4_checkpoint_energy", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Bão Từ sẵn sàng", useUnmergedTree = true).assertIsDisplayed()
        captureNode(null, "ultimate-ready")
        compose.onNodeWithText("Điểm nghỉ").assertDoesNotExist()
        repeat(2) { clickEnabled(hasTestTag("v4_draft_next")) }
        val upgrade = compose.onNodeWithTag("v4_upgrade_R05").performScrollTo()
        compose.mainClock.autoAdvance = false
        try {
            upgrade.performClick()
            waitForAnimatedPhase("v4_rest_arrival_0")
            compose.onNodeWithTag("v4_rest_backdrop_CAMPFIRE_CAVE").assertExists()
            compose.onNodeWithText("Điểm nghỉ").assertDoesNotExist()
            advanceBattleTime(1550)
            compose.onNodeWithText("Sau khi hồi · 68 → 88 HP").assertExists()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun crossesFromForestIntoTheCave() = assertStageDeparture(3, "CAVE", "BAT")

    @Test fun crossesFromTheCaveToTheBeachBeforeTheCarriedUltimate() =
        assertStageDeparture(6, "BEACH", "SEA_SLIME", carryUltimate = true)

    @Test fun crossesFromTheBeachIntoTheDesert() = assertStageDeparture(9, "DESERT", "WALKING_CACTUS")

    @Test fun reducedMotionOpensTheNextStageImmediately() = assertStageDeparture(3, "CAVE", "BAT", reducedMotion = true)

    private fun assertStageDeparture(
        wins: Int,
        background: String,
        enemy: String,
        carryUltimate: Boolean = false,
        reducedMotion: Boolean = false,
    ) {
        if (!reducedMotion) assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val stage = wins / 3 + 1
        val resting = mapOf(
            "id" to "stage-$background", "version" to 1, "status" to "CHECKPOINT",
            "wins" to wins, "heroHp" to 68, "heroMaxHp" to 100, "energy" to if (carryUltimate) 5 else 2,
            "maxEnergy" to 5, "tokens" to 0, "answers" to wins * 3, "correct" to wins * 3, "rest" to true,
            "encounter" to mapOf("number" to wins + 1, "stage" to stage, "enemy" to enemy, "background" to background),
            "restRewards" to mapOf("healedHp" to 88, "ticketsAfter" to 1, "maxTickets" to 2),
        )
        val departing = resting + mapOf("version" to 2, "rest" to false, "heroHp" to 88)
        val fight = departing + mapOf(
            "version" to 3, "status" to "BATTLE", "energy" to if (carryUltimate) 0 else 2,
            "combat" to mapOf(
                "enemyHp" to if (carryUltimate) 10 else 40, "enemyMaxHp" to 40, "enemyShieldHp" to 0, "intent" to "ATTACK",
                "guardAvailable" to true,
            ),
            "openingUltimate" to if (carryUltimate) mapOf("type" to "UltimateCast", "amount" to 5, "damage" to 30) else null,
        )
        val allowBegin = CompletableDeferred<Unit>()
        val beginCalls = AtomicInteger()
        var state: Map<String, Any?> = resting
        val callable = LearningCallable { name, payload ->
            when (name) {
                "getSurvivalV4" -> mapOf("run" to state)
                "chooseSurvivalV4Rest" -> {
                    assertEquals("HEAL", payload["choice"])
                    assertEquals(1, payload["expectedVersion"])
                    departing.also { state = it }
                }
                "beginSurvivalV4Encounter" -> {
                    assertEquals(2, payload["expectedVersion"])
                    beginCalls.incrementAndGet()
                    allowBegin.await()
                    fight.also { state = it }
                }
                else -> error("Unexpected callable $name")
            }
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme {
                CompositionLocalProvider(LocalStudyPreferences provides StudyPreferences(reduceMotion = reducedMotion)) {
                    SurvivalV4Screen(learning, silentSpeech, owner) {}
                }
            }
        }
        val travel = hasTestTag("v4_arena") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đang sang ải $stage")
        val heal = compose.onNodeWithText("Hồi phục")
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("Hồi phục")).fetchSemanticsNodes().isNotEmpty() }
        heal.performScrollTo().assertIsDisplayed()
        val capture = "stage-${background.lowercase()}"
        compose.mainClock.autoAdvance = false
        try {
            heal.performClick()
            waitForAnimatedPhase("v4_advancing")
            compose.onNodeWithTag("v4_attack").assertDoesNotExist()
            allowBegin.complete(Unit)
            if (!reducedMotion) {
                compose.waitUntil(10_000) {
                    compose.mainClock.advanceTimeByFrame()
                    compose.onAllNodes(travel).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNode(travel).assertIsDisplayed()
                compose.onNodeWithTag("v4_enemy_hp").assertDoesNotExist()
                captureNode("v4_arena", "$capture-start")
                advanceBattleTime(460)
                compose.onNode(travel).assertIsDisplayed()
                captureNode("v4_arena", "$capture-middle")
                advanceBattleTime(450)
                compose.onNode(travel).assertIsDisplayed()
                compose.onNodeWithTag("v4_attack").assertDoesNotExist()
                captureNode("v4_arena", "$capture-arriving")
                advanceBattleTime(400)
                captureNode("v4_arena", "$capture-portal-exit")
                advanceBattleTime(550)
                compose.onNode(travel).assertDoesNotExist()
                if (carryUltimate) {
                    compose.onNodeWithText("40/40 HP").assertIsDisplayed()
                    compose.onNodeWithTag("v4_attack").assertDoesNotExist()
                    advanceBattleTime(570)
                    compose.onNodeWithText("10/40 HP").assertIsDisplayed()
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        waitFor("v4_attack")
        compose.onNodeWithTag("v4_attack").assertIsEnabled()
        compose.onNode(travel).assertDoesNotExist()
        compose.onNodeWithText("88/100 HP").assertIsDisplayed()
        assertEquals(1, beginCalls.get())
    }

    private fun waitForAnimatedPhase(tag: String) = compose.waitUntil(10_000) {
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }

    private fun assertRestArrival(phase: Int, screenshot: String) {
        compose.onNodeWithTag("v4_rest_arrival_$phase").assertExists()
        compose.onNodeWithText("Hồi phục").assertDoesNotExist()
        compose.onNodeWithText("Nhận Vé Đổi").assertDoesNotExist()
        captureNode(null, screenshot)
    }

    private fun restVictoryCallable(): LearningCallable {
        val backend = TestV4Callable(animatedVictory = true)
        val clearingElite = mapOf(
            "wins" to 2, "heroHp" to 50,
            "encounter" to mapOf("number" to 3, "stage" to 1, "enemy" to "GOBLIN_ELITE", "background" to "FOREST"),
        )
        return LearningCallable { name, payload ->
            val response = backend.call(name, payload)
            if (name == "getSurvivalV4") {
                mapOf("run" to (checkNotNull(response["run"] as? Map<*, *>) + clearingElite))
            } else {
                val feedback = checkNotNull(response["feedback"] as? Map<*, *>)
                val events = checkNotNull(feedback["events"] as? List<*>)
                response + mapOf(
                    "wins" to 3, "heroHp" to 70, "rest" to true,
                    "encounter" to mapOf("number" to 4, "stage" to 2, "enemy" to "BAT", "background" to "CAVE"),
                    "restRewards" to mapOf("healedHp" to 90, "ticketsAfter" to 1, "maxTickets" to 2),
                    "feedback" to feedback + ("events" to (events + mapOf(
                        "type" to "HpRestored", "upgradeId" to "R08", "amount" to 20,
                    ))),
                )
            }
        }
    }

    @Test fun rendersFireBallFlightAndExplosionAroundTheDamageFrame() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val combat = mapOf(
            "enemyHp" to 92, "enemyMaxHp" to 92, "enemyShieldHp" to 0,
            "intent" to "ATTACK", "intentDamage" to 30, "guardedDamage" to 10,
            "guardAvailable" to true, "guardCost" to 1, "action" to "ATTACK",
        )
        var state: Map<String, Any?> = mapOf(
            "id" to "boss-fireball", "version" to 1, "status" to "BATTLE", "wins" to 11,
            "encounter" to mapOf("number" to 12, "stage" to 4, "enemy" to "FIRE_WORM", "background" to "DESERT"),
            "heroHp" to 100, "heroMaxHp" to 100, "energy" to 2, "maxEnergy" to 5,
            "tokens" to 0, "answers" to 0, "correct" to 0, "rest" to false,
            "combat" to combat,
            "question" to mapOf("id" to "q1", "kind" to "MEANING", "prompt" to "Journey",
                "options" to listOf("Hành khách", "Chuyến đi", "Sân ga", "Lịch trình"), "letters" to emptyList<String>()),
        )
        val callable = LearningCallable { name, payload ->
            when (name) {
                "getSurvivalV4" -> mapOf("run" to state)
                "answerSurvivalV4" -> {
                    assertEquals("q1", payload["questionId"])
                    assertEquals(0, payload["choice"])
                    state = state + mapOf(
                        "version" to 2, "heroHp" to 70, "answers" to 1, "question" to null,
                        "combat" to combat + mapOf("intent" to "SHIELD", "intentAmount" to 12, "action" to null),
                        "feedback" to mapOf("correct" to false, "solution" to "Chuyến đi", "meaning" to "Chuyến đi",
                            "events" to listOf(mapOf("type" to "EnemyIntentResolve", "kind" to "ATTACK", "change" to 30))),
                    )
                    state
                }
                else -> error("Unexpected callable $name")
            }
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} }
        }
        waitFor("v4_arena")
        val option = compose.onNodeWithTag("survival_choice_0").performScrollTo()
        compose.mainClock.autoAdvance = false
        try {
            option.performClick()
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithTag("v4_playback").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() &&
                    compose.onAllNodesWithTag("v4_arena").fetchSemanticsNodes().isNotEmpty()
            }
            advanceBattleTime(210)
            compose.onNodeWithText("100/100 HP").assertIsDisplayed()
            assertHealthTrack("v4_hero_hp", 1f)
            val damage = compose.onNodeWithContentDescription("Pháp sư −30 HP")
            damage.assertDoesNotExist()
            captureNode("v4_arena", "fire-ball-flight")
            captureNode(null, "hud-before-impact")
            advanceBattleTime(104)
            compose.onNodeWithText("70/100 HP").assertIsDisplayed()
            assertHealthTrack("v4_hero_hp", .7f)
            damage.assertIsDisplayed()
            compose.onNodeWithTag("v4_playback").assertExists()
            captureNode("v4_arena", "fire-ball-impact")
            captureNode(null, "hud-at-impact")
            advanceBattleTime(300)
            damage.assertDoesNotExist()
            compose.onNodeWithTag("survival_choice_0").assertIsDisplayed().assertIsNotEnabled()
            compose.mainClock.advanceTimeBy(650)
            compose.onNodeWithTag("v4_playback").assertDoesNotExist()
            compose.onNodeWithContentDescription("Ý định của quái: Dựng khiên").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun captureNode(tag: String?, name: String) {
        if (InstrumentationRegistry.getArguments().getString("survivalV4Capture") != "true") return
        val folder = checkNotNull(compose.activity.getExternalFilesDir(null))
        val node = if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)
        val image = node.captureToImage().asAndroidBitmap()
        File(folder, "v4_$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun keepsTheFireWormArenaForTheVictoryBanner() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val allowBegin = CompletableDeferred<Unit>()
        val allowSummary = CompletableDeferred<Unit>()
        val summaryCalls = AtomicInteger()
        val encounter = mapOf("number" to 12, "stage" to 4, "enemy" to "FIRE_WORM", "background" to "DESERT")
        val fight = mapOf(
            "enemyHp" to 92, "enemyMaxHp" to 92, "enemyShieldHp" to 0, "intent" to "ATTACK",
            "guardAvailable" to true, "guardEnergyGain" to 1, "attackEnergyGain" to 1,
        )
        var state: Map<String, Any?> = mapOf(
            "id" to "boss-finale", "version" to 11, "status" to "CHECKPOINT", "wins" to 11,
            "encounter" to encounter, "heroHp" to 84, "heroMaxHp" to 100, "energy" to 5, "maxEnergy" to 5,
            "answers" to 35, "correct" to 31, "tokens" to 0, "rest" to false,
        )
        val learning = FirebaseLearningStore(LearningCallable { name, payload ->
            when (name) {
                "getSurvivalV4" -> mapOf("run" to state)
                "beginSurvivalV4Encounter" -> {
                    assertEquals(11, payload["expectedVersion"])
                    allowBegin.await()
                    state = state + mapOf(
                        "version" to 12, "status" to "BATTLE", "energy" to 0,
                        "combat" to fight + ("enemyHp" to 62),
                        "openingUltimate" to mapOf("type" to "UltimateCast", "amount" to 5, "damage" to 30),
                    )
                    state
                }
                "chooseSurvivalV4Action" -> {
                    assertEquals(12, payload["expectedVersion"])
                    state = state + mapOf(
                        "version" to 13, "combat" to fight + mapOf("enemyHp" to 62, "action" to "ATTACK"),
                        "openingUltimate" to null,
                        "question" to mapOf(
                            "id" to "boss-word", "kind" to "MEANING", "prompt" to "Journey",
                            "options" to listOf("Chuyến đi", "Nhà ga", "Vé", "Lịch trình"),
                            "letters" to emptyList<String>(),
                        ),
                    )
                    state
                }
                "answerSurvivalV4" -> {
                    assertEquals(13, payload["expectedVersion"])
                    assertEquals(0, payload["choice"])
                    state = state + mapOf(
                        "version" to 14, "status" to "WON", "wins" to 12, "answers" to 36, "correct" to 32,
                        "combat" to null, "question" to null, "energy" to 1,
                        "feedback" to mapOf(
                            "correct" to true, "solution" to "Chuyến đi", "meaning" to "Chuyến đi",
                            "events" to listOf(mapOf("type" to "MainAttackSuccess", "damage" to 62)),
                        ),
                    )
                    state
                }
                "getSurvivalV4Summary" -> {
                    summaryCalls.incrementAndGet()
                    allowSummary.await()
                    mapOf(
                        "words" to emptyList<Any>(),
                        "bossDefeated" to true,
                        "rewards" to mapOf("firstBossDefeated" to true),
                    )
                }
                else -> error("Unexpected callable $name")
            }
        }, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent { FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} } }

        fun waitForArenaPhase(description: String) {
            val phase = hasTestTag("v4_arena") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)
            compose.waitUntil(8_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodes(phase).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
        }

        waitFor("v4_advancing")
        compose.mainClock.autoAdvance = false
        try {
            allowBegin.complete(Unit)
            waitForArenaPhase("Fire Worm trồi lên từ cát")
            advanceBattleTime(520)
            compose.onNodeWithTag("v4_boss_entrance").assertIsDisplayed()
            compose.onNodeWithText("92/92 HP").assertIsDisplayed()
            compose.onNodeWithTag("v4_attack").assertDoesNotExist()
            captureNode(null, "fire-worm-arrival")

            waitForArenaPhase("Pháp sư tung Bão Từ")
            compose.onNodeWithText("92/92 HP").assertIsDisplayed()
            compose.onNodeWithTag("v4_boss_entrance").assertDoesNotExist()
            advanceBattleTime(V4UltimateAnimation.impact + 40)
            compose.onNodeWithText("62/92 HP").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        click("v4_attack")
        waitFor("survival_choice_0")
        val arena = compose.onNodeWithTag("v4_arena")
        val arenaBounds = arena.fetchSemanticsNode().boundsInRoot
        val victory = compose.onNodeWithTag("v4_victory_scene")

        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("survival_choice_0").performClick()
            waitForArenaPhase("Fire Worm gục xuống")
            advanceBattleTime(700)
            compose.onNodeWithText("0/92 HP").assertIsDisplayed()
            victory.assertDoesNotExist()
            assertEquals(arenaBounds, arena.fetchSemanticsNode().boundsInRoot)
            captureNode(null, "fire-worm-outro-fall")
            waitForArenaPhase("Bụi đang lắng sau khi Fire Worm gục")
            advanceBattleTime(100)
            victory.assertDoesNotExist()
            compose.onNodeWithText("Chiến thắng").assertDoesNotExist()
            captureNode(null, "fire-worm-outro-dust")
            waitForArenaPhase("Pháp sư ăn mừng")
            advanceBattleTime(260)
            victory.assertIsDisplayed()
            assertEquals(arenaBounds, victory.fetchSemanticsNode().boundsInRoot)
            compose.onNodeWithText("Chiến thắng").assertIsDisplayed()
            compose.onNodeWithContentDescription("Huy hiệu chiến thắng").assertIsDisplayed()
            compose.onNodeWithText("+1.000 XP").assertDoesNotExist()
            compose.onNodeWithTag("v4_result_overview").assertDoesNotExist()
            captureNode(null, "fire-worm-outro-banner")
        } finally {
            compose.mainClock.autoAdvance = true
            allowSummary.complete(Unit)
        }
        waitFor("v4_result_restart")
        compose.waitUntil(8_000) { compose.onNodeWithText("Thành tích · Lần đầu hạ Fire Worm").isDisplayed() }
        compose.onNodeWithText("+1.000 XP").assertDoesNotExist()
        compose.onNodeWithText("Chiến thắng").assertIsDisplayed()
        compose.onNodeWithText("Thành tích · Lần đầu hạ Fire Worm").assertIsDisplayed()
        assertEquals(arenaBounds, arena.fetchSemanticsNode().boundsInRoot)
        assertEquals(1, summaryCalls.get())
        captureNode(null, "fire-worm-outro-victory")
    }

    @Test fun reducedMotionShowsTheCommittedResultWithoutPlayback() {
        val learning = FirebaseLearningStore(TestV4Callable(animatedVictory = true), null)
        val owner = UUID.randomUUID().toString()
        val haptic = CountingHapticFeedback()
        compose.setContent {
            FallenTheme {
                CompositionLocalProvider(
                    LocalStudyPreferences provides StudyPreferences(reduceMotion = true, survivalHaptics = false),
                    LocalHapticFeedback provides haptic,
                ) {
                    SurvivalV4Screen(learning, silentSpeech, owner) {}
                }
            }
        }
        waitFor("survival_choice_0")
        val choice = compose.onNodeWithTag("survival_choice_0").performScrollTo()
        compose.mainClock.autoAdvance = false
        try {
            choice.performClick()
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onNodeWithTag("v4_playback").assertDoesNotExist()
                compose.onAllNodesWithTag("v4_guard").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            compose.onNodeWithText("Goblin").assertIsDisplayed()
            assertEquals(0, haptic.count.get())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private class CountingHapticFeedback : HapticFeedback {
        val count = AtomicInteger()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            count.incrementAndGet()
        }
    }

    @Test fun restoresTheLockedQuestionAndDisplaysAHealthBarAfterAnswering() {
        val backend = TestV4Callable()
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        val showing = mutableStateOf(true)
        var spoken: String? = null
        val speech = object : SpeechPlayer by silentSpeech {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
                spoken = word.speechText
            }
        }
        compose.setContent {
            FallenTheme {
                if (showing.value) {
                    SurvivalV4Screen(learning, speech, owner, lookupHistory) {
                        showing.value = false
                    }
                }
            }
        }
        click("v4_start")
        waitFor("v4_upgrade_C03")
        compose.onNodeWithText("Thường · Cấp 1").assertIsDisplayed()
        compose.onNodeWithText("Tích lũy câu đúng để hồi 1 Energy.").assertIsDisplayed()
        click("v4_upgrade_C03")
        waitFor("v4_guard")
        compose.onNodeWithText("Chọn đòn").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ý định của quái: Tấn công").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ý định ·", substring = true).assertDoesNotExist()
        compose.onNodeWithText("sát thương trước khiên", substring = true).assertDoesNotExist()
        compose.onNodeWithText(" EN", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Đỡ Đòn").performScrollTo().assertIsDisplayed()
        val battlefield = compose.onNodeWithTag("v4_battlefield").assertIsDisplayed()
        val commandBoard = compose.onNodeWithTag("v4_command_board").assertIsDisplayed()
        val fieldBounds = battlefield.fetchSemanticsNode().boundsInRoot
        val boardBounds = commandBoard.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("v4_selected_action").assertDoesNotExist()
        val attack = compose.onNodeWithTag("v4_attack").assertIsDisplayed()
        val guard = compose.onNodeWithTag("v4_guard").assertIsDisplayed()
        val attackBounds = attack.fetchSemanticsNode().boundsInRoot
        val guardBounds = guard.fetchSemanticsNode().boundsInRoot
        captureNode(null, "fixed-dock-commands")
        click("v4_guard")
        waitFor("survival_prompt")
        waitFor("v4_arena")
        compose.onNodeWithTag("v4_journey_progress").assertIsDisplayed()
        compose.onNodeWithTag("v4_arena").assertIsDisplayed()
        assertEquals(fieldBounds, battlefield.fetchSemanticsNode().boundsInRoot)
        assertEquals(boardBounds, commandBoard.fetchSemanticsNode().boundsInRoot)
        val options = (0..3).map { index ->
            compose.onNodeWithTag("survival_choice_$index").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertEquals(options[0].top, options[1].top, 1f)
        assertEquals(options[2].top, options[3].top, 1f)
        assertEquals(options[0].left, options[2].left, 1f)
        assertEquals(options[1].left, options[3].left, 1f)
        assertEquals(options[0].width, options[1].width, 1f)
        assertEquals(options[0].height, options[1].height, 1f)
        assertEquals(options[2].height, options[3].height, 1f)
        assertTrue(options[0].left < options[1].left && options[0].top < options[2].top)
        val speaker = compose.onNodeWithContentDescription("Nghe phát âm").assertIsDisplayed().assertIsEnabled()
        val speakerBounds = speaker.fetchSemanticsNode().boundsInRoot
        assertTrue(speakerBounds.height >= 48f * compose.density.density && speakerBounds.width >= 48f * compose.density.density)
        speaker.performClick()
        compose.runOnIdle { assertEquals("Journey", spoken) }
        captureNode(null, "fixed-dock-answers")
        compose.onNodeWithContentDescription("Cài đặt").assertDoesNotExist()
        compose.onNodeWithContentDescription("Quay lại").assertIsDisplayed()
        compose.onNodeWithContentDescription("Đòn đã chọn: Đỡ Đòn").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Đỡ Đòn").assertDoesNotExist()
        captureNode(null, "hero-guard-question")
        compose.onNodeWithTag("v4_guard").assertDoesNotExist()
        compose.onNodeWithTag("v4_attack").assertDoesNotExist()
        compose.onNodeWithText(" EN", substring = true).assertDoesNotExist()

        compose.runOnIdle { showing.value = false }
        compose.waitForIdle()
        compose.runOnIdle { showing.value = true }
        waitFor("survival_prompt")
        compose.onNodeWithTag("survival_prompt").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("v4_explanation").assertDoesNotExist()
        compose.onNodeWithTag("survival_clue").assertIsDisplayed()
        compose.onNodeWithText("The journey lasted all day.").assertIsDisplayed()
        compose.onNodeWithText("Ôn từ đã sai").assertDoesNotExist()
        if (ValueAnimator.areAnimatorsEnabled()) {
            val wrongChoice = compose.onNodeWithTag("survival_choice_0").performScrollTo()
            val revealedWrong = hasTestTag("survival_choice_0") and
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đáp án sai")
            val revealedCorrect = hasTestTag("survival_choice_1") and
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đáp án đúng")
            compose.mainClock.autoAdvance = false
            try {
                wrongChoice.performClick()
                waitForAnimatedPhase("v4_playback")
                compose.onNode(revealedWrong).assertIsDisplayed().assertIsNotEnabled()
                compose.onNode(revealedCorrect).assertIsDisplayed().assertIsNotEnabled()
                options.forEachIndexed { index, bounds ->
                    val choice = compose.onNodeWithTag("survival_choice_$index").assertIsNotEnabled()
                    assertEquals(bounds, choice.fetchSemanticsNode().boundsInRoot)
                }
                compose.onNodeWithTag("v4_selected_action").assertDoesNotExist()
                compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
                advanceBattleTime(320)
                compose.onNodeWithText("94/100 HP").assertIsDisplayed()
                compose.onNode(revealedCorrect).assertIsDisplayed()
                captureNode(null, "wrong-answer-counter")
                advanceBattleTime(680)
                compose.onNode(revealedWrong).assertIsDisplayed().assertIsNotEnabled()
                compose.onNode(revealedCorrect).assertIsDisplayed().assertIsNotEnabled()
                compose.onNodeWithTag("v4_attack").assertDoesNotExist()
                captureNode(null, "wrong-answer-hold")
            } finally {
                compose.mainClock.autoAdvance = true
            }
        } else {
            click("survival_choice_0")
        }
        waitFor("v4_attack")
        compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
        compose.onNodeWithTag("survival_prompt").assertDoesNotExist()
        compose.onNodeWithText("Chuyến đi").assertDoesNotExist()
        compose.onNodeWithText("Đáp án ·", substring = true).assertDoesNotExist()
        assertEquals(attackBounds, attack.fetchSemanticsNode().boundsInRoot)
        assertEquals(guardBounds, guard.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("94/100 HP").assertIsDisplayed()
        compose.onNodeWithText("Thiêu Đốt ·", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Phân Thân ·", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Tam Ấn ·", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Bạn mất", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Đã thi triển Đỡ Đòn", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Their journey took three days.").assertDoesNotExist()
        compose.onNodeWithContentDescription("Xem giải thích").assertDoesNotExist()
        captureNode(null, "after-wrong-answer")
    }

    @Test fun draftShowsUpgradeLevelsAndAnInteractionWithTheOwnedBuild() {
        val backend = TestV4Callable(draftWithSynergy = true)
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} }
        }
        waitFor("v4_upgrade_R01")
        compose.onNodeWithTag("v4_draft_backdrop_CAVE").assertIsDisplayed()
        compose.onNodeWithText("Chọn nâng cấp").assertIsDisplayed()
        compose.onNodeWithText("Hiếm · Cấp 1 → 2").performScrollTo().assertIsDisplayed()
        val primaryEffect = compose.onNode(hasTestTag("v4_upgrade_effect") and hasText("Vọng Âm gây 60% sát thương gốc."))
        primaryEffect.performScrollTo().assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        primaryEffect.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val effect = layouts.single().layoutInput.text
        assertTrue(effect.spanStyles.any { effect.text.substring(it.start, it.end) == "60%" })
        compose.onNodeWithText("Hiện tại · Vọng Âm gây 45% sát thương gốc.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Phân Thân Ma Thuật").assertDoesNotExist()
        compose.onNodeWithText("Phản Văn").assertDoesNotExist()
        compose.onNodeWithText("Đổi bảng · 1 vé").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Đã xem hết nâng cấp cùng độ hiếm.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("v4_draft_pager").performScrollTo()
        captureNode(null, "draft-pager-first")
        val pager = compose.onNodeWithTag("v4_draft_pager").performScrollTo()
        pager.performTouchInput { swipeLeft() }
        waitFor("v4_upgrade_R02")
        compose.onNodeWithText("Phân Thân Ma Thuật").assertIsDisplayed()
        val cloneCard = hasAnyAncestor(hasTestTag("v4_upgrade_card_R02"))
        compose.onNode(cloneCard and hasText("Hiếm · Cấp 1")).assertIsDisplayed()
        compose.onNode(cloneCard and hasTestTag("v4_upgrade_effect")).assertIsDisplayed()
        assertTrue(!compose.onNodeWithTag("v4_upgrade_card_R01").isDisplayed())
        pager.performTouchInput { swipeRight() }
        waitFor("v4_upgrade_R01")
        compose.onNodeWithText("Vọng Âm").assertIsDisplayed()
        click("v4_draft_next")
        waitFor("v4_upgrade_R02")
        click("v4_draft_next")
        waitFor("v4_upgrade_R05")
        val counterCard = hasAnyAncestor(hasTestTag("v4_upgrade_card_R05"))
        compose.onNode(counterCard and hasText("Hiếm · Cấp 1")).assertIsDisplayed()
        compose.onNode(counterCard and hasTestTag("v4_upgrade_effect")).assertIsDisplayed()
        assertTrue(!compose.onNodeWithTag("v4_upgrade_card_R02").isDisplayed())
        compose.onNodeWithText("Hợp với Phòng Thủ Tỉnh Táo · Chặn đòn có thể vừa hồi năng lượng vừa phản kích")
            .performScrollTo().assertIsDisplayed()
        captureNode(null, "draft-pager-third")
        click("v4_upgrade_R05")
        waitFor("v4_guard")
        compose.onNodeWithTag("v4_upgrade_R05").assertDoesNotExist()
    }

    @Test fun showsACompactResultWithoutVocabularyLists() {
        val learning = FirebaseLearningStore(TestV4Callable(result = V4Status.LOST), null)
        val owner = UUID.randomUUID().toString()
        val exitCalls = AtomicInteger()
        val restorer = StateRestorationTester(compose)
        restorer.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) { exitCalls.incrementAndGet() } }
        }
        waitFor("v4_result_restart")
        compose.onNodeWithTag("v4_result_overview").assertIsDisplayed()
        compose.onNodeWithTag("v4_result_defeat").assertIsDisplayed()
        compose.onNodeWithTag("v4_result_victory").assertDoesNotExist()
        compose.onNodeWithText("Dừng tại Fire Worm").assertIsDisplayed()
        compose.onNodeWithText("35/42 câu trả lời đúng · 83% chính xác").assertIsDisplayed()
        assertJourneyProgress("11/12 trận thắng", "Kết thúc tại Ải 4 · Trận 12/12")
        compose.onNodeWithText("Từ cần ôn", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Từ đã luyện", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Câu trả lời cuối").assertDoesNotExist()
        compose.onNodeWithText("Ôn lại từ sai").assertDoesNotExist()
        compose.onNodeWithTag("v4_result_restart").performScrollTo().assertIsDisplayed()
        captureNode(null, "journey-defeat-screen")

        restorer.emulateSavedInstanceStateRestore()
        waitFor("v4_result_restart")
        compose.onNodeWithContentDescription("Quay lại").performClick()
        assertEquals(1, exitCalls.get())
    }

    @Test fun resumesSeparateEndlessRunAndShowsItsRecordAfterDefeat() {
        val battle = mapOf(
            "id" to "endless-run", "mode" to "ENDLESS", "version" to 5, "status" to "BATTLE",
            "encounter" to mapOf("number" to 13, "stage" to 5, "enemy" to "GOBLIN", "background" to "FOREST"),
            "heroHp" to 1, "heroMaxHp" to 100, "energy" to 0, "maxEnergy" to 5,
            "tokens" to 0, "wins" to 12, "answers" to 35, "correct" to 30, "rest" to false,
            "combat" to mapOf("enemyHp" to 50, "enemyMaxHp" to 50, "enemyShieldHp" to 0,
                "intent" to "ATTACK", "guardAvailable" to true, "action" to "ATTACK"),
            "question" to mapOf("id" to "endless-question", "kind" to "MEANING", "prompt" to "book",
                "options" to listOf("sách", "nhà ga", "vé", "chuyến đi"), "letters" to emptyList<String>()),
        )
        val journey = battle - setOf("mode") + mapOf(
            "id" to "journey-run", "wins" to 11,
            "encounter" to mapOf("number" to 12, "stage" to 4, "enemy" to "FIRE_WORM", "background" to "DESERT"),
        )
        var endless = battle
        val callable = object : LearningCallable {
            override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> = when (name) {
                "getSurvivalV4" -> if (payload["mode"] == "ENDLESS") {
                    mapOf("run" to endless, "endlessRecord" to 8)
                } else {
                    mapOf("run" to journey)
                }
                "answerSurvivalV4" -> {
                    assertEquals("endless-run", payload["runId"])
                    assertEquals(5, payload["expectedVersion"])
                    endless = battle - setOf("combat", "question") + mapOf(
                        "status" to "LOST", "version" to 6, "heroHp" to 0, "answers" to 36,
                        "endlessResult" to mapOf("record" to 12, "newRecord" to true),
                    )
                    endless
                }
                else -> error("Unexpected callable $name")
            }
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent { FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner, showEntry = true) {} } }
        waitFor("v4_mode_journey")
        compose.onNodeWithTag("v4_mode_endless").assertIsDisplayed()
        compose.onNodeWithTag("v4_entry_guide").assertIsDisplayed()
        compose.onNodeWithText("Tiếp tục").assertDoesNotExist()
        compose.onNodeWithText("Chơi mới").assertDoesNotExist()
        captureNode(null, "mode-selection")
        click("v4_mode_journey")
        click("v4_close_mode")
        compose.onNodeWithTag("v4_mode_dialog").assertDoesNotExist()
        click("v4_mode_journey")
        click("v4_entry_resume")
        compose.onNodeWithText("Ải 4 · Trận 12/12").assertIsDisplayed()
        compose.onNodeWithContentDescription("Quay lại").performClick()
        click("v4_mode_endless")
        waitFor("v4_endless_record")
        compose.onNodeWithText("Kỷ lục cao nhất").assertIsDisplayed()
        compose.onNodeWithText("8 trận đã vượt").assertIsDisplayed()
        click("v4_start")
        waitFor("v4_restart_dialog")
        click("v4_cancel_restart")
        captureNode("v4_mode_dialog", "mode-dialog")
        click("v4_entry_resume")
        compose.onNodeWithText("Ải 5 · Trận 13").assertIsDisplayed()
        compose.onNodeWithText("Kỷ lục cá nhân", substring = true).assertDoesNotExist()
        compose.onNodeWithText("nhà ga").performScrollTo().performClick()
        waitFor("v4_result_restart")
        compose.onNodeWithText("12 trận đã vượt").assertIsDisplayed()
        compose.onNodeWithText("Kỷ lục mới").assertIsDisplayed()
        compose.onNodeWithText("Kỷ lục cá nhân · 12 trận").assertIsDisplayed()
        captureNode(null, "endless-record")
    }

    @Test fun showsVictoryAndTheAwardFromTheServer() {
        val learning = FirebaseLearningStore(TestV4Callable(result = V4Status.WON), null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} }
        }
        waitFor("v4_result_restart")
        compose.waitUntil(8_000) { compose.onNodeWithText("Thành tích · Lần đầu hạ Fire Worm").isDisplayed() }
        compose.onNodeWithText("+1.000 XP").assertDoesNotExist()
        compose.onNodeWithTag("v4_result_victory").assertIsDisplayed()
        compose.onNodeWithText("Đã hạ Fire Worm").assertIsDisplayed()
        compose.onNodeWithText("Thành tích · Lần đầu hạ Fire Worm").assertIsDisplayed()
        compose.onNodeWithText("Từ đã luyện", substring = true).assertDoesNotExist()
        captureNode(null, "journey-victory-screen")
    }

    @Test fun refreshesVoiceAvailabilityOnResumeAndPreservesTheLockedAction() {
        val backend = TestV4Callable(listening = true)
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        val scenario = compose.activityRule.scenario
        var voice = true
        val starting = MutableStateFlow(false)
        val changingVoice = object : SpeechPlayer by silentSpeech {
            override val initializing = starting
            override fun configuration(british: Boolean, slow: Boolean): SpeechConfiguration? =
                if (voice) silentSpeech.configuration(british, slow) else null
        }
        compose.setContent {
            FallenTheme {
                Column { SurvivalV4Screen(learning, changingVoice, owner, lookupHistory) {} }
            }
        }
        click("v4_start")
        click("v4_upgrade_C03")
        click("v4_guard")
        compose.waitUntil(8_000) { compose.onNodeWithText("Nghe từ").isDisplayed() }
        val listeningKey = compose.onNodeWithTag("v4_listen_audio").assertIsDisplayed().assertIsEnabled()
        assertTrue(listeningKey.fetchSemanticsNode().boundsInRoot.height >= 48f * compose.density.density)
        repeat(4) { index -> compose.onNodeWithTag("survival_choice_$index").assertIsDisplayed() }
        captureNode(null, "question-listen-pixel")

        compose.runOnIdle {
            voice = false
            starting.value = true
        }
        val preparing = compose.onNodeWithText("Đang chuẩn bị giọng đọc tiếng Anh.")
        compose.waitUntil(8_000) { preparing.isDisplayed() }
        compose.onNodeWithText("Thiết bị chưa có giọng đọc tiếng Anh phù hợp.").assertDoesNotExist()
        compose.runOnIdle {
            voice = true
            starting.value = false
        }
        compose.waitUntil(8_000) { compose.onNodeWithText("Nghe từ").isDisplayed() }

        fun resumeWithVoice(available: Boolean) {
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.onActivity { voice = available }
            scenario.moveToState(Lifecycle.State.RESUMED)
        }

        resumeWithVoice(false)
        compose.waitUntil(8_000) { compose.onNodeWithText("Đổi sang chọn từ").isDisplayed() }
        compose.onNodeWithText("Nghe từ").assertDoesNotExist()

        resumeWithVoice(true)
        compose.waitUntil(8_000) { compose.onNodeWithText("Nghe từ").isDisplayed() }
        compose.onNodeWithText("Đổi sang chọn từ").assertDoesNotExist()

        resumeWithVoice(false)
        compose.waitUntil(8_000) { compose.onNodeWithText("Đổi sang chọn từ").isDisplayed() }
        compose.onNodeWithText("Đổi sang chọn từ").performScrollTo().performClick()
        waitFor("survival_prompt")
        compose.onNodeWithText("Chuyến đi").assertIsDisplayed()
        compose.onNodeWithContentDescription("Đòn đã chọn: Đỡ Đòn").performScrollTo().assertIsDisplayed()
    }

    @Test fun refreshesTheLatestSnapshotWhenResumingDuringAnEarlierRead() {
        val backend = TestV4Callable(guardFeedback = true)
        val pausedRead = CompletableDeferred<Unit>()
        val releaseRead = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        val callable = LearningCallable { name, payload ->
            val response = backend.call(name, payload)
            check(name == "getSurvivalV4")
            when (reads.incrementAndGet()) {
                2 -> {
                    pausedRead.complete(Unit)
                    releaseRead.await()
                    response
                }
                3 -> {
                    val saved = checkNotNull(response["run"] as? Map<*, *>)
                    mapOf("run" to (saved + mapOf("version" to 2, "heroHp" to 94, "energy" to 1)))
                }
                else -> response
            }
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        val scenario = compose.activityRule.scenario
        compose.setContent {
            FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner) {} }
        }
        waitFor("v4_guard")
        compose.onNodeWithText("100/100 HP").performScrollTo().assertIsDisplayed()

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(8_000) { pausedRead.isCompleted }
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        releaseRead.complete(Unit)

        val hp = hasText("94/100 HP")
        compose.waitUntil(8_000) { compose.onAllNodes(hp).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hp).performScrollTo().assertIsDisplayed()
        val energy = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Năng lượng 1/5")
        compose.onNode(energy).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("v4_playback").assertDoesNotExist()
        assertEquals(3, reads.get())
    }

    @Test fun playsTheLockedListeningQuestionWithAndroidSpeech() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("survivalV4RealSpeech") == "true")
        val backend = TestV4Callable(listening = true)
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        val playback = CountDownLatch(1)
        val speech = TtsSpeechPlayer(compose.activity) { playback.countDown() }
        try {
            compose.setContent {
                FallenTheme {
                    Column { SurvivalV4Screen(learning, speech, owner, lookupHistory) {} }
                }
            }
            click("v4_start")
            click("v4_upgrade_C03")
            click("v4_guard")
            clickEnabled(hasText("Nghe từ"))
            assertTrue("Android TTS did not complete playback", playback.await(12, TimeUnit.SECONDS))
            compose.onNodeWithText("Không phát được âm thanh. Bạn có thể thử nghe lại.").assertDoesNotExist()
            compose.onNodeWithContentDescription("Đòn đã chọn: Đỡ Đòn").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("survival_prompt").assertDoesNotExist()
        } finally {
            compose.runOnIdle { speech.close() }
        }
    }

    @Test fun journalRoundTripsListsForAnUncertainLookupCommand() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val journal = SurvivalWriteJournal(context, UUID.randomUUID().toString())
        val write = SurvivalWrite("chooseSurvivalV4Action", "id", mapOf(
            "action" to "ATTACK", "canListen" to false, "lookedUpWordIds" to listOf("book", "journey"),
        ))
        journal.save(write)
        try {
            assertEquals(write, journal.pending())
        } finally {
            journal.clear(write.id)
        }
    }

    @Test fun missingRunFieldShowsRetryInsteadOfStartingAnotherJourney() {
        val backend = TestV4Callable()
        var firstRead = true
        val transport = LearningCallable { name, payload ->
            if (name == "getSurvivalV4" && firstRead) {
                firstRead = false
                mapOf("unexpected" to true)
            } else {
                backend.call(name, payload)
            }
        }
        val learning = FirebaseLearningStore(transport, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            FallenTheme {
                Column { SurvivalV4Screen(learning, silentSpeech, owner) {} }
            }
        }
        waitForRecoveryError()
        compose.onNodeWithTag("v4_start").assertDoesNotExist()
        clickEnabled(hasText("Thử lại"))
        waitFor("v4_start")
    }

    @Test fun recoversInterruptedAnswersAndRestartsAfterDefeatOnFirebaseEmulator() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("survivalV4Firebase") == "true")
        check(BuildConfig.USE_FIREBASE_EMULATORS && BuildConfig.FIREBASE_PROJECT_ID == "demo-fallen")
        val context = instrumentation.targetContext
        val graph = LearningGraph(context)
        val transport = InterruptedAnswerCallable(graph.callable())
        val learning = FirebaseLearningStore(transport, null)
        val words = listOf("book", "journey", "reservation", "station", "ticket")
        val owner = firebase {
            graph.account.register("survival-v4-${UUID.randomUUID()}@example.test", UUID.randomUUID().toString())
            graph.account.ensureProfile("Survival V4 kiểm thử")
            checkNotNull(graph.account.uid)
        }
        try {
            val dictionary = firebase {
                words.map { id ->
                    learning.search(id).items.first { it.id == id }.also { graph.history.record(owner, it) }
                }
            }
            firebase {
                repeat(31) { index ->
                    graph.history.record(owner, Word("unpublished-$index", 1, "sample $index", releaseId = "test-release"))
                }
                assertTrue(graph.history.list(owner).none { it.id in words })
                assertTrue(graph.history.vocabularyLookupIds(owner).containsAll(words))
            }
            val journal = SurvivalWriteJournal(context, "v4:$owner")
            val store = SurvivalV4Store(graph.callable(), journal)
            val showing = mutableStateOf(true)
            compose.setContent {
                FallenTheme {
                    if (showing.value) SurvivalV4Screen(learning, silentSpeech, owner, graph.history) {}
                }
            }
            click("v4_start")
            compose.waitUntil(15_000) { compose.onNodeWithText("Chọn nâng cấp").isDisplayed() }
            val option = firebase { checkNotNull(store.latest()?.draft).options.first().id }
            click("v4_upgrade_$option")
            click("v4_attack")
            waitFor("survival_instruction")

            val locked = firebase { checkNotNull(store.latest()) }
            val question = checkNotNull(locked.question)
            compose.runOnIdle { showing.value = false }
            compose.waitForIdle()
            compose.runOnIdle { showing.value = true }
            waitFor("survival_instruction")
            assertEquals(locked, firebase { store.latest() })
            compose.onNodeWithContentDescription("Đòn đã chọn: Tấn Công").performScrollTo().assertIsDisplayed()
            compose.runOnIdle { transport.interruptNextAnswer(afterCommit = true) }
            answer(question, dictionary, correct = false)
            waitForRecoveryError()
            val pending = firebase { checkNotNull(journal.pending()) }
            assertTrue(pending.request["responseMs"] is Int)
            val savedWrong = firebase { checkNotNull(store.latest()) }
            assertEquals(locked.version + 1, savedWrong.version)
            assertEquals(1, savedWrong.answers)
            compose.runOnIdle { showing.value = false }
            compose.waitForIdle()
            compose.runOnIdle {
                transport.reconnect()
                showing.value = true
            }
            waitFor("v4_attack")
            compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
            val afterWrong = firebase { checkNotNull(store.latest()) }
            assertEquals(savedWrong, afterWrong)
            assertEquals(listOf(pending.request + ("commandId" to pending.id)), transport.answers)
            assertEquals(listOf("SUCCEEDED"), transport.recoveryStatuses)
            assertEquals(null, firebase { journal.pending() })
            assertEquals(locked.version + 1, afterWrong.version)
            assertEquals(1, afterWrong.answers)
            assertEquals(0, afterWrong.correct)
            assertTrue(afterWrong.heroHp < locked.heroHp)
            compose.onNodeWithTag("v4_selected_action").assertDoesNotExist()
            compose.onNodeWithContentDescription("Ý định của quái: Nghỉ nhịp").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("94/100 HP").assertIsDisplayed()
            compose.onNodeWithText("Bạn mất", substring = true).assertDoesNotExist()

            click("v4_attack")
            waitFor("survival_instruction")
            val next = firebase { checkNotNull(store.latest()) }
            val nextQuestion = checkNotNull(next.question)
            compose.runOnIdle { transport.interruptNextAnswer(afterCommit = false) }
            answer(nextQuestion, dictionary)
            waitForRecoveryError()
            val unsent = firebase { checkNotNull(journal.pending()) }
            assertTrue(unsent.request["responseMs"] is Int)
            val overlapping = firebase {
                runCatching {
                    store.answer(next, nextQuestion.id, checkNotNull(unsent.request["choice"]), responseMs = null)
                }.exceptionOrNull()
            }
            assertEquals("COMMAND_PENDING", (overlapping as? LearningException)?.code)
            assertEquals(unsent, firebase { journal.pending() })
            assertEquals(next, firebase { store.latest() })
            compose.runOnIdle {
                transport.reconnect()
                transport.interruptNextStatusRead("RESOURCE_EXHAUSTED")
            }
            clickEnabled(hasText("Thử lại"))
            val pendingMessage = "Lượt trước đang chờ xác nhận. Hãy thử lại để khôi phục hành trình."
            compose.waitUntil(10_000) { compose.onAllNodes(hasText(pendingMessage)).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(unsent, firebase { journal.pending() })
            assertEquals(next, firebase { store.latest() })
            assertEquals(2, transport.answers.size)
            clickEnabled(hasText("Thử lại"))
            val attackReady = hasTestTag("v4_attack") and isEnabled()
            compose.waitUntil(15_000) { compose.onAllNodes(attackReady).fetchSemanticsNodes().isNotEmpty() }
            val afterCorrect = firebase { checkNotNull(store.latest()) }
            val request = unsent.request + ("commandId" to unsent.id)
            assertEquals(listOf(request, request), transport.answers.takeLast(2))
            assertEquals(listOf("SUCCEEDED", "ABSENT"), transport.recoveryStatuses)
            assertEquals(null, firebase { journal.pending() })
            assertEquals(next.version + 1, afterCorrect.version)
            assertEquals(2, afterCorrect.answers)
            assertEquals(1, afterCorrect.correct)
            assertTrue(checkNotNull(afterCorrect.combat).enemyHp < checkNotNull(next.combat).enemyHp)
            val enemy = checkNotNull(afterCorrect.combat)
            val enemyHp = "${survivalV4Points(enemy.enemyHp)}/${survivalV4Points(enemy.enemyMaxHp)} HP"
            compose.onNodeWithText(enemyHp).assertIsDisplayed()
            compose.onNodeWithText("Chính xác").assertDoesNotExist()
            compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
            assertTrue(afterCorrect.feedback?.events.orEmpty().any {
                it.type == "EnemyIntentResolve" && it.kind == "REST" && it.amount > 0
            })
            compose.onNodeWithText("Quái hồi", substring = true).assertDoesNotExist()

            var run = afterCorrect
            for (attempt in 0 until 32) {
                if (run.status == V4Status.LOST) break
                assertEquals(V4Status.BATTLE, run.status)
                clickEnabled(hasTestTag("v4_attack"))
                val awaiting = latestAfter(store, run)
                answer(checkNotNull(awaiting.question), dictionary, correct = false)
                run = latestAfter(store, awaiting)
            }
            assertEquals(V4Status.LOST, run.status)
            assertEquals(0.0, run.heroHp, 0.0)
            assertEquals(0, run.wins)
            assertTrue(run.upgrades.isNotEmpty())
            compose.waitUntil(10_000) { compose.onNodeWithText("Thất bại").isDisplayed() }
            compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
            compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
            compose.onNodeWithTag("v4_attack").assertDoesNotExist()
            val previous = firebase { graph.callable().call("getSurvivalV4", mapOf("runId" to run.id)) }
            val summary = firebase { store.summary(run.id) }
            assertTrue(!summary.bossDefeated)
            val practiced = summary.words
            assertTrue(practiced.any { it.needsReview })
            compose.onNodeWithText("Từ cần ôn", substring = true).assertDoesNotExist()
            val day = firebase { graph.callable().call("getStats", emptyMap()).getValue("lastStudyDayKey") }
            val activityBefore = firebase { graph.callable().call("getDayActivity", mapOf("dayKey" to day)) }
            assertEquals(run.answers, (activityBefore["survivalCount"] as Number).toInt())
            val lookupBefore = firebase { graph.history.vocabularyLookupIds(owner) }

            compose.onNodeWithText("Ôn lại từ sai").assertDoesNotExist()
            assertEquals(run, firebase { store.latest() })
            assertEquals(activityBefore, firebase { graph.callable().call("getDayActivity", mapOf("dayKey" to day)) })

            clickEnabled(hasTestTag("v4_result_restart"))
            compose.waitUntil(15_000) { compose.onNodeWithText("Chọn nâng cấp").isDisplayed() }
            val restarted = firebase { checkNotNull(store.latest()) }
            assertTrue(restarted.id != run.id)
            assertEquals(V4Status.CHECKPOINT, restarted.status)
            assertEquals(100.0, restarted.heroHp, 0.0)
            assertEquals(2, restarted.energy)
            assertEquals(0, restarted.tokens)
            assertEquals(0, restarted.answers)
            assertEquals(1, restarted.encounter.number)
            assertTrue(restarted.upgrades.isEmpty())
            val offered = checkNotNull(restarted.draft).options
            assertEquals(3, offered.size)
            assertEquals(previous, firebase { graph.callable().call("getSurvivalV4", mapOf("runId" to run.id)) })
            assertEquals(summary, firebase { store.summary(run.id) })
            assertEquals(activityBefore, firebase { graph.callable().call("getDayActivity", mapOf("dayKey" to day)) })
            assertEquals(lookupBefore, firebase { graph.history.vocabularyLookupIds(owner) })

            clickEnabled(hasTestTag("v4_upgrade_${offered.first().id}"))
            clickEnabled(hasTestTag("v4_attack"))
            waitFor("survival_instruction")
            compose.onNodeWithText("Ôn từ đã sai").assertDoesNotExist()
            assertTrue(firebase { checkNotNull(store.latest()).reviewQuestion })
        } finally {
            firebase { graph.history.clear(owner) }
            graph.auth().signOut()
        }
    }

    @Test fun continuesWhenRestHpAndTicketsAreFull() {
        val backend = TestV4Callable(fullRest = true)
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent { FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner, lookupHistory) {} } }
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("Điểm nghỉ")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithText("Điểm nghỉ").assertIsDisplayed()
        compose.onNodeWithText("100/100 HP").assertIsDisplayed()
        compose.onNodeWithText("Vé Đổi 2/2").assertIsDisplayed()
        compose.onNodeWithText("Hồi phục").assertIsNotEnabled()
        compose.onNodeWithText("Nhận Vé Đổi").assertIsNotEnabled()
        compose.onNodeWithText("HP đã đầy").assertIsDisplayed()
        compose.onNodeWithText("Đã mang tối đa 2 vé").performScrollTo().assertIsDisplayed()
        clickEnabled(hasText("Tiếp tục"))
        waitFor("v4_guard")
        compose.onNodeWithText("Điểm nghỉ").assertDoesNotExist()
    }

    @Test fun showsTheCampFromTheMapJustCleared() {
        val map = mutableStateOf(0)
        val checkpoints = listOf(
            Triple("CAVE", "BAT", "CAMPFIRE"),
            Triple("BEACH", "SEA_SLIME", "CAMPFIRE_CAVE"),
            Triple("DESERT", "WALKING_CACTUS", "CAMPFIRE_BEACH"),
        )
        val owners = checkpoints.map { UUID.randomUUID().toString() }
        val stores = checkpoints.mapIndexed { index, (nextMap, nextEnemy) ->
            FirebaseLearningStore(LearningCallable { name, _ ->
                check(name == "getSurvivalV4")
                val wins = (index + 1) * 3
                mapOf("run" to mapOf(
                    "id" to "rest-$wins", "version" to 1, "status" to "CHECKPOINT", "wins" to wins,
                    "encounter" to mapOf("number" to wins + 1, "stage" to index + 2,
                        "enemy" to nextEnemy, "background" to nextMap),
                    "heroHp" to 68, "heroMaxHp" to 100, "energy" to 0, "maxEnergy" to 5,
                    "answers" to 8, "correct" to 7, "tokens" to 0, "rest" to true,
                    "restRewards" to mapOf("healedHp" to 88, "ticketsAfter" to 1, "maxTickets" to 2),
                ))
            }, null)
        }
        compose.setContent {
            FallenTheme {
                val index = map.value
                key(index) { SurvivalV4Screen(stores[index], silentSpeech, owners[index]) {} }
            }
        }
        checkpoints.forEachIndexed { index, (_, _, camp) ->
            compose.runOnIdle { map.value = index }
            waitFor("v4_rest_backdrop_$camp")
            compose.onNodeWithTag("v4_rest_arrival_6").assertExists()
            compose.onNodeWithText("Sau khi hồi · 68 → 88 HP").assertIsDisplayed()
            compose.onNodeWithText("Sau khi nhận · 0 → 1 vé").assertIsDisplayed()
            captureNode(null, "rest-${camp.lowercase()}")
        }
    }

    @Test fun restoresBattleWithoutRepeatingThePreviousTurn() {
        val backend = TestV4Callable(guardFeedback = true)
        val learning = FirebaseLearningStore(backend, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent { FallenTheme { SurvivalV4Screen(learning, silentSpeech, owner, lookupHistory) {} } }
        waitFor("v4_attack")
        compose.onNodeWithText("Bắt Bài ·", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Chính xác").assertDoesNotExist()
        compose.onNodeWithText("Quái mất", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Phản Văn").assertDoesNotExist()
        val attack = compose.onNodeWithTag("v4_attack").performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val guard = compose.onNodeWithTag("v4_guard").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(attack.top, guard.top, 1f)
        assertEquals(attack.width, guard.width, 1f)
        assertTrue(attack.right < guard.left && guard.height >= 48f * compose.density.density)
    }

    @Test fun keepsBattleCommandsAndAnswersUsableOnANarrowScreenWithLargeText() {
        val learning = FirebaseLearningStore(TestV4Callable(guardFeedback = true), null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, 1.5f),
                LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
            ) {
                FallenTheme(darkTheme = true) {
                    Column(Modifier.width(320.dp).height(430.dp)) {
                        SurvivalV4Screen(learning, silentSpeech, owner, lookupHistory) {}
                    }
                }
            }
        }
        val attack = compose.onNodeWithTag("v4_attack")
        val guard = compose.onNodeWithTag("v4_guard")
        waitFor("v4_guard")
        attack.performScrollTo().assertIsDisplayed()
        val attackBounds = attack.fetchSemanticsNode().boundsInRoot
        guard.performScrollTo().assertIsDisplayed()
        val guardBounds = guard.fetchSemanticsNode().boundsInRoot
        assertTrue(guardBounds.height >= 48f * compose.density.density)
        assertEquals(attackBounds.width, guardBounds.width, 1f)
        assertEquals(attackBounds.left, guardBounds.left, 1f)
        val textLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Đỡ Đòn", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textLayouts) }
        val guardLayout = textLayouts.single()
        assertEquals(1, guardLayout.lineCount)
        assertTrue(!guardLayout.isLineEllipsized(0))
        assertTrue(!guardLayout.didOverflowHeight)
        val lastCharacter = guardLayout.layoutInput.text.length - 1
        val rightEdge = guardLayout.getBoundingBox(lastCharacter).right
        assertTrue("Guard label ends at $rightEdge px in a ${guardLayout.size.width} px field",
            rightEdge <= guardLayout.size.width + 1f)
        guard.performClick()
        waitFor("survival_choice_0")
        compose.onNodeWithText("Đỡ Đòn").assertDoesNotExist()
        compose.onNodeWithTag("survival_prompt").assertIsDisplayed()
        compose.onNodeWithTag("survival_choice_0").assertIsDisplayed()
        repeat(4) { index ->
            val choice = compose.onNodeWithTag("survival_choice_$index").assertIsDisplayed()
            assertTrue(choice.fetchSemanticsNode().boundsInRoot.height >= 48f * compose.density.density)
        }
        val wrongChoice = compose.onNodeWithTag("survival_choice_0")
        val revealedCorrect = hasTestTag("survival_choice_1") and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đáp án đúng")
        compose.mainClock.autoAdvance = false
        try {
            wrongChoice.performClick()
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodes(revealedCorrect).fetchSemanticsNodes().isNotEmpty()
            }
            compose.mainClock.advanceTimeBy(950)
            compose.onNode(revealedCorrect).assertIsDisplayed()
            compose.onNodeWithTag("v4_attack").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        waitFor("v4_attack")
        compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
        compose.onNodeWithText("94/100 HP").performScrollTo().assertIsDisplayed()
    }

    @Test fun longPromptsAndAnswersFitWithoutScrolling() = assertCompactQuestion(
        "MEANING", "environmentally sustainable transportation",
        listOf("phương tiện giao thông bền vững", "hệ thống xử lý chất thải sinh hoạt",
            "các nguồn năng lượng tái tạo", "tuyến đường vành đai dành cho xe tải"),
        clue = "The city is investing in environmentally sustainable transportation to improve air quality.",
    )

    @Test fun longFillInTheBlankFitsWithoutScrolling() = assertCompactQuestion(
        "BLANK", "Even though the station was crowded and the train was running late, we managed to find the right ____ just before departure.",
        listOf("platform", "ticket office", "waiting room", "departure gate"),
    )

    @Test fun spellingTwelveLettersFitsWithoutScrolling() = assertCompactQuestion(
        "SPELLING", "sự cải thiện rõ rệt về chất lượng sau một thời gian dài",
        emptyList(), letters = "improvements".map(Char::toString),
    )

    private fun assertCompactQuestion(
        kind: String, prompt: String, options: List<String>, clue: String? = null,
        letters: List<String> = emptyList(),
    ) {
        val backend = TestV4Callable(guardFeedback = true)
        val callable = LearningCallable { name, payload ->
            val response = backend.call(name, payload)
            (response["run"] as? Map<*, *>)?.let { run ->
                mapOf("run" to (run + ("question" to mapOf(
                    "id" to "compact", "kind" to kind, "prompt" to prompt,
                    "clue" to clue, "options" to options, "letters" to letters,
                ))))
            } ?: response
        }
        val learning = FirebaseLearningStore(callable, null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                FallenTheme {
                    Column(Modifier.width(320.dp).height(430.dp)) {
                        SurvivalV4Screen(learning, silentSpeech, owner) {}
                    }
                }
            }
        }
        waitFor("survival_prompt")
        captureNode(null, "question-${kind.lowercase()}-compact")
        compose.onNodeWithText(prompt).assertIsDisplayed()
        clue?.let {
            compose.onNodeWithText("Ví dụ").assertIsDisplayed().performClick()
            compose.onNodeWithText(it).assertIsDisplayed()
            compose.onNodeWithText("Đóng").performClick()
        }
        options.indices.forEach {
            val answer = compose.onNodeWithTag("survival_choice_$it").assertIsDisplayed()
            val height = answer.fetchSemanticsNode().boundsInRoot.height
            assertTrue("Answer $it is clipped to $height pixels", height >= 48 * compose.density.density - 1f)
        }
        letters.indices.forEach { compose.onNodeWithTag("survival_letter_$it").assertIsDisplayed() }
        if (letters.isNotEmpty()) {
            val firstKey = compose.onNodeWithTag("survival_letter_0")
            compose.onNodeWithText("Ra đòn").assertIsNotEnabled()
            firstKey.performClick().assertIsNotEnabled()
            compose.onNodeWithText("Xóa chữ").performClick()
            firstKey.assertIsEnabled()
            letters.indices.forEach { compose.onNodeWithTag("survival_letter_$it").performClick() }
            compose.onNodeWithText("Ra đòn").assertIsDisplayed().assertIsEnabled()
            captureNode("v4_command_board", "question-spelling-pixel")
        }
    }

    @Test fun keepsTheResultUsableOnANarrowScreenWithLargeText() {
        val learning = FirebaseLearningStore(TestV4Callable(result = V4Status.LOST), null)
        val owner = UUID.randomUUID().toString()
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, 1.5f),
                LocalStudyPreferences provides StudyPreferences(reduceMotion = true),
            ) {
                FallenTheme(darkTheme = true) {
                    Column(Modifier.width(320.dp).height(430.dp).background(MaterialTheme.colorScheme.background)) {
                        SurvivalV4Screen(learning, silentSpeech, owner) {}
                    }
                }
            }
        }
        waitFor("v4_result_restart")
        val heading = hasText("Thất bại") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val title = compose.onNode(heading).performScrollTo().assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.isNotEmpty() && layouts.none { it.hasVisualOverflow })
        captureNode(null, "journey-defeat-large-text")
        compose.onNodeWithTag("v4_result_restart").performScrollTo().assertIsDisplayed()
    }

    @Test fun usesARestTicketAndClearsAllTwelveEncounters() {
        val arguments = InstrumentationRegistry.getArguments()
        val email = arguments.getString("survivalV4JourneyEmail")
        val password = arguments.getString("survivalV4JourneyPassword")
        assumeTrue(email != null && password != null)
        check(BuildConfig.USE_FIREBASE_EMULATORS && BuildConfig.FIREBASE_PROJECT_ID == "demo-fallen")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = LearningGraph(context)
        val learning = graph.firebase()
        val owner = firebase {
            graph.account.signIn(checkNotNull(email), checkNotNull(password))
            checkNotNull(graph.account.uid)
        }
        try {
            val (dictionary, synonym) = firebase {
                listOf("book", "journey", "reservation", "available", "station", "ticket", "arrival").map { id ->
                    learning.search(id).items.first { it.id == id }.also { graph.history.record(owner, it) }
                }.let { words ->
                    val journey = words.single { it.id == "journey" }
                    val trip = learning.connections(journey, ConnectionType.SYNONYM).single().word
                    assertEquals("trip", trip.id)
                    (words + trip) to mapOf(journey.spelling to trip.spelling)
                }
            }
            val spokenWords = mutableListOf<String>()
            val speech = object : SpeechPlayer by silentSpeech {
                override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
                    spokenWords += word.spelling
                }
            }
            val store = SurvivalV4Store(graph.callable(), SurvivalWriteJournal(context, "v4:$owner"))
            val showing = mutableStateOf(true)
            compose.setContent {
                FallenTheme {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                        if (showing.value) SurvivalV4Screen(learning, speech, owner, graph.history) {}
                    }
                }
            }
            val drafts = mutableListOf<Int>()
            val rests = mutableListOf<Int>()
            val fights = mutableListOf<Int>()
            val answeredKinds = mutableSetOf<String>()
            val priority = listOf("R08", "C04", "E03", "R01", "C02", "E05", "C06", "R05")
            var run = firebase { checkNotNull(store.latest()) }
            var rerolled = false
            assertEquals(0, run.wins)
            assertJourneyProgress("Ải 1 · Trận 1/12", "0/12 trận thắng")
            assertCheckpointVitals(run)
            for (step in 0 until 160) {
                if (run.status == V4Status.WON) break
                check(run.status != V4Status.LOST) { "Lost after ${run.wins} fights" }
                val draft = run.draft
                val question = run.question
                if (draft?.canReroll == true && run.wins >= 4 && run.tokens == 1 && !rerolled) {
                    assertEquals(1, run.tokens)
                    clickEnabled(hasText("Đổi bảng · 1 vé"))
                    val changed = latestAfter(store, run)
                    val options = checkNotNull(changed.draft).options
                    assertEquals(0, changed.tokens)
                    assertEquals(run.heroHp, changed.heroHp, 0.0)
                    assertEquals(run.energy, changed.energy)
                    assertEquals(run.upgrades, changed.upgrades)
                    assertEquals(3, options.map { it.id }.distinct().size)
                    assertTrue(options.any { option -> draft.options.none { it.id == option.id } })
                    assertEquals(draft.options.first().rarity, options.first().rarity)
                    assertTrue(options.all { it.rarity == draft.options.first().rarity })
                    compose.runOnIdle { showing.value = false }
                    compose.waitForIdle()
                    compose.runOnIdle { showing.value = true }
                    waitFor("v4_upgrade_${options.first().id}")
                    val position = "Ải ${run.encounter.stage} · Trận ${run.encounter.number}/12"
                    assertJourneyProgress(if (run.rest) "Tiếp theo · $position" else position, "${run.wins}/12 trận thắng")
                    assertCheckpointVitals(changed)
                    compose.onNodeWithText("Đổi bảng · 1 vé").assertDoesNotExist()
                    assertEquals(changed, firebase { store.latest() })
                    run = changed
                    rerolled = true
                    continue
                }
                when {
                    draft != null -> {
                        drafts += run.wins
                        assertEquals(run.wins == 6, draft.highQuality)
                        val offered = draft.options.map { it.id }
                        val id = priority.firstOrNull { it in offered } ?: offered.first()
                        repeat(offered.indexOf(id)) { clickEnabled(hasTestTag("v4_draft_next")) }
                        clickEnabled(hasTestTag("v4_upgrade_$id"))
                    }
                    run.rest -> {
                        rests += run.wins
                        val restMap = when (run.wins) {
                            3 -> "CAMPFIRE"
                            6 -> "CAMPFIRE_CAVE"
                            9 -> "CAMPFIRE_BEACH"
                            else -> error("Unexpected rest checkpoint at ${run.wins} wins")
                        }
                        waitFor("v4_rest_backdrop_$restMap")
                        captureNode(null, "rest-${restMap.lowercase()}")
                        if (run.wins == 3) {
                            assertJourneyProgress("Tiếp theo · Ải 2 · Trận 4/12", "3/12 trận thắng")
                            assertCheckpointVitals(run)
                            captureNode("v4_journey_progress", "journey-rest")
                        }
                        val rewards = checkNotNull(run.restRewards)
                        val choice = when {
                            run.wins == 3 -> "Nhận Vé Đổi"
                            run.heroHp < run.heroMaxHp -> "Hồi phục"
                            run.tokens < 2 -> "Nhận Vé Đổi"
                            else -> "Tiếp tục"
                        }
                        val preview = if (choice == "Nhận Vé Đổi") {
                            "Sau khi nhận · ${run.tokens} → ${rewards.ticketsAfter} vé"
                        } else "Sau khi hồi ·"
                        compose.waitUntil(10_000) { compose.onAllNodes(hasText(preview, substring = true)).fetchSemanticsNodes().isNotEmpty() }
                        compose.onNodeWithText(preview, substring = true).performScrollTo().assertIsDisplayed()
                        clickEnabled(hasText(choice))
                    }
                    run.status == V4Status.CHECKPOINT -> Unit
                    question != null -> {
                        val instruction = when (question.challenge) {
                            SurvivalChallenge.BLANK -> "Điền từ vào câu"
                            SurvivalChallenge.LISTEN -> "Nghe và chọn từ"
                            SurvivalChallenge.SPELLING -> "Ghép chữ thành từ"
                            SurvivalChallenge.SYNONYM -> "Chọn từ đồng nghĩa"
                            null -> if (question.direction == "MEANING") "Chọn nghĩa tiếng Việt" else "Chọn từ tiếng Anh"
                        }
                        if (instruction !in answeredKinds) {
                            val label = hasTestTag("survival_instruction") and hasText(instruction)
                            compose.waitUntil(10_000) { compose.onAllNodes(label).fetchSemanticsNodes().isNotEmpty() }
                            compose.onNode(label).performScrollTo().assertIsDisplayed()
                        }
                        if (question.challenge == SurvivalChallenge.LISTEN) {
                            compose.onNodeWithTag("survival_prompt").assertDoesNotExist()
                            clickEnabled(hasText("Nghe từ"))
                            compose.runOnIdle { assertEquals(question.audioText, spokenWords.last()) }
                        }
                        answer(question, dictionary, synonyms = synonym)
                        answeredKinds += instruction
                    }
                    else -> {
                        if (run.encounter.number !in fights) {
                            fights += run.encounter.number
                            waitFor("v4_guard")
                            if (run.encounter.number == 12) {
                                compose.onNodeWithText("Fire Worm").performScrollTo().assertIsDisplayed()
                                assertJourneyProgress("Ải 4 · Trận 12/12", "11/12 trận thắng")
                                captureNode("v4_journey_progress", "journey-boss")
                            }
                            if (run.encounter.number in setOf(2, 3, 6, 7, 9, 11) &&
                                arguments.getString("survivalV4Capture") == "true"
                            ) {
                                waitFor("v4_arena")
                                captureNode("v4_arena", "encounter-${run.encounter.number}")
                            }
                        }
                        if (run.encounter.number == 12 && run.combat?.intent == "CHARGE") {
                            waitFor("v4_charge_warning")
                            compose.onNodeWithTag("v4_charge_warning").performScrollTo().assertIsDisplayed()
                            if (arguments.getString("survivalV4Capture") == "true") {
                                waitFor("v4_arena")
                                compose.onNodeWithTag("v4_battlefield").performScrollTo()
                                captureNode("v4_battlefield", "boss-charge")
                            }
                            compose.onNodeWithContentDescription("Ý định của quái: Tích lực").performScrollTo().assertIsDisplayed()
                            captureNode(null, "boss-charge-screen")
                        } else if (run.encounter.number == 12 && run.combat?.intentDamage == 30.0) {
                            waitFor("v4_attack")
                            compose.onNodeWithContentDescription("Ý định của quái: Tấn công").performScrollTo().assertIsDisplayed()
                            compose.onNodeWithTag("v4_charge_warning").assertDoesNotExist()
                        }
                        clickEnabled(hasTestTag("v4_attack"))
                    }
                }
                val next = latestAfter(store, run, allowAutoAdvance = true)
                if (question != null) {
                    assertEquals(run.answers + 1, next.answers)
                    assertEquals(run.correct + 1, next.correct)
                }
                if (run.status == V4Status.CHECKPOINT && !run.rest) {
                    assertEquals(run.heroHp, next.heroHp, 0.0)
                    assertEquals(if (next.openingUltimate == null) run.energy else 0, next.energy)
                }
                if (run.draft == null && run.rest) {
                    if (run.wins == 3) {
                        assertEquals(run.tokens + 1, next.tokens)
                        assertEquals(run.heroHp, next.heroHp, 0.0)
                    } else {
                        assertTrue(run.heroHp < run.heroMaxHp)
                        assertEquals(minOf(run.heroMaxHp, run.heroHp + 20), next.heroHp, 0.0)
                        assertEquals(checkNotNull(run.restRewards).healedHp, next.heroHp, 0.0)
                        assertEquals(run.tokens, next.tokens)
                    }
                    assertTrue(!next.rest)
                }
                if (next.wins > run.wins) Log.i("SurvivalV4QA", "Won fight ${next.wins}/12")
                run = next
            }

            assertEquals(V4Status.WON, run.status)
            assertEquals(12, run.wins)
            assertTrue(rerolled)
            assertEquals(run.answers, run.correct)
            assertEquals(6, run.upgrades.sumOf { it.level })
            assertEquals((1..12).toList(), fights)
            assertEquals(listOf(0, 2, 4, 6, 8, 10), drafts)
            assertEquals(listOf(3, 6, 9), rests)
            assertEquals(setOf("Chọn nghĩa tiếng Việt", "Chọn từ tiếng Anh", "Chọn từ đồng nghĩa",
                "Điền từ vào câu", "Nghe và chọn từ", "Ghép chữ thành từ"), answeredKinds)
            compose.waitUntil(10_000) { compose.onNodeWithText("Chiến thắng").isDisplayed() }
            compose.onNodeWithTag("v4_result_victory").assertIsDisplayed()
            compose.onNodeWithTag("v4_result_defeat").assertDoesNotExist()
            assertJourneyProgress("12/12 trận thắng", "Kết thúc tại Ải 4 · Trận 12/12")
            captureNode("v4_journey_progress", "journey-won")
            val summary = firebase { store.summary(run.id) }
            assertTrue(summary.bossDefeated)
            assertEquals(true, summary.rewards?.firstBossDefeated)
            val achievement = hasText("Thành tích · Lần đầu hạ Fire Worm")
            compose.waitUntil(10_000) { compose.onAllNodes(achievement).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("+1.000 XP").assertDoesNotExist()
            compose.onNode(achievement).performScrollTo().assertIsDisplayed()
            val practiced = summary.words
            assertTrue(practiced.isNotEmpty())
            assertTrue(practiced.none { it.needsReview })
            compose.onNodeWithText("Từ đã luyện", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Đã hạ Fire Worm").assertIsDisplayed()
            compose.onNodeWithTag("v4_feedback").assertDoesNotExist()
            captureNode(null, "journey-won-screen")
            compose.onNodeWithText("Nâng cấp đã chọn").performScrollTo().assertIsDisplayed()
            compose.runOnIdle { showing.value = false }
            compose.waitForIdle()
            compose.runOnIdle { showing.value = true }
            assertJourneyProgress("12/12 trận thắng", "Kết thúc tại Ải 4 · Trận 12/12")
            assertEquals(run, firebase { store.latest() })
        } finally {
            firebase { graph.history.clear(owner) }
            graph.auth().signOut()
        }
    }

    private fun assertJourneyProgress(label: String, description: String) {
        val progress = hasTestTag("v4_journey_progress") and hasText(label) and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)
        compose.waitUntil(10_000) {
            compose.onAllNodes(progress).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        val node = compose.onNode(progress).performScrollTo().assertIsDisplayed()
        val header = compose.onNodeWithText("Sinh tồn từ vựng")
        assertTrue(node.fetchSemanticsNode().boundsInRoot.top >= header.fetchSemanticsNode().boundsInRoot.bottom)
    }

    private fun assertCheckpointVitals(run: V4Run) {
        val hp = "${survivalV4Points(run.heroHp)}/${survivalV4Points(run.heroMaxHp)} HP"
        val energy = "Năng lượng ${run.energy}/${run.maxEnergy}"
        val vitals = hasTestTag("v4_checkpoint_vitals") and hasText(hp) and hasText(energy)
        compose.waitUntil(10_000) {
            compose.onAllNodes(vitals).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNode(vitals).performScrollTo().assertIsDisplayed()
    }

    private fun answer(
        question: SurvivalQuestion,
        dictionary: List<Word>,
        correct: Boolean = true,
        synonyms: Map<String, String> = emptyMap(),
    ) {
        val solution = when (question.challenge) {
            SurvivalChallenge.LISTEN -> checkNotNull(question.audioText)
            SurvivalChallenge.BLANK -> dictionary.single { word ->
                word.meanings.first().example.replace(word.spelling, "___", ignoreCase = true) == question.prompt
            }.spelling
            SurvivalChallenge.SPELLING -> dictionary.single { it.meanings.first().text == question.prompt }.spelling
            SurvivalChallenge.SYNONYM -> synonyms.getValue(question.prompt.substringBefore(" · "))
            null -> if (question.direction == "MEANING") {
                dictionary.single { it.spelling == question.prompt }.meanings.first().text
            } else {
                dictionary.single { it.meanings.first().text == question.prompt }.spelling
            }
        }
        if (question.challenge == SurvivalChallenge.SPELLING) {
            val available = question.letters.indices.toMutableList()
            val response = if (correct) solution else {
                val letters = solution.toCharArray()
                val other = letters.indexOfFirst { it != letters[0] }
                val first = letters[0]
                letters[0] = letters[other]
                letters[other] = first
                letters.concatToString()
            }
            for (letter in response) {
                val index = available.first { question.letters[it].equals(letter.toString(), ignoreCase = true) }
                clickEnabled(hasTestTag("survival_letter_$index"))
                available.remove(index)
            }
            clickEnabled(hasText("Ra đòn"))
        } else {
            val index = question.options.indexOf(solution)
            check(index >= 0) { "Missing answer for ${question.id}" }
            val selected = if (correct) index else (index + 1) % question.options.size
            clickEnabled(hasTestTag("survival_choice_$selected"))
        }
    }

    private fun latestAfter(store: SurvivalV4Store, previous: V4Run, allowAutoAdvance: Boolean = false): V4Run {
        var latest = previous
        compose.waitUntil(20_000) {
            latest = firebase { checkNotNull(store.latest()) }
            latest.version != previous.version
        }
        assertEquals(previous.id, latest.id)
        val advanced = allowAutoAdvance && latest.status == V4Status.BATTLE && latest.question == null &&
            (latest.wins > previous.wins || previous.status == V4Status.CHECKPOINT)
        val expectedVersions = if (advanced) 1..2 else 1..1
        assertTrue(latest.version - previous.version in expectedVersions)
        return latest
    }

    private fun clickEnabled(matcher: SemanticsMatcher) {
        val enabled = matcher and isEnabled()
        compose.waitUntil(15_000) { compose.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(enabled).performScrollTo().performClick()
    }

    private fun waitForRecoveryError() {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Thử lại")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Chưa tải được hành trình. Hãy thử lại.").performScrollTo().assertIsDisplayed()
    }

    private fun <T> firebase(operation: suspend () -> T): T = runBlocking {
        withTimeout(20_000) { operation() }
    }

    private fun assertHealthTrack(tag: String, progress: Float) {
        val track = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
        assertEquals(progress, track.config[SemanticsProperties.ProgressBarRangeInfo].current, .0001f)
    }

    private fun advanceBattleTime(timelineMs: Int) {
        val playbackMs = SurvivalMotion.NORMAL.survivalV4BattleDuration(timelineMs)
        compose.mainClock.advanceTimeBy(playbackMs.toLong())
    }

    private fun waitFor(tag: String) = compose.waitUntil(8_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(tag: String) {
        waitFor(tag)
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }
}

private class InterruptedAnswerCallable(private val server: LearningCallable) : LearningCallable {
    private var nextAfterCommit: Boolean? = null
    private var nextStatusFailure: String? = null
    private var offline = false
    val answers = mutableListOf<Map<String, Any?>>()
    val recoveryStatuses = mutableListOf<String>()

    fun interruptNextAnswer(afterCommit: Boolean) {
        nextAfterCommit = afterCommit
    }

    fun reconnect() {
        offline = false
    }

    fun interruptNextStatusRead(code: String) {
        nextStatusFailure = code
    }

    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> {
        if (offline) throw LearningException("UNAVAILABLE")
        if (name == "getCommandStatus") {
            nextStatusFailure?.let { code ->
                nextStatusFailure = null
                throw LearningException(code)
            }
        }
        if (name == "answerSurvivalV4") {
            answers += payload
            val afterCommit = nextAfterCommit
            if (afterCommit != null) {
                nextAfterCommit = null
                if (afterCommit) server.call(name, payload)
                offline = true
                throw LearningException("UNAVAILABLE")
            }
        }
        val reply = server.call(name, payload)
        if (name == "getCommandStatus") recoveryStatuses += reply.getValue("status") as String
        return reply
    }
}

private val lookupHistory = object : HistoryStore {
    override suspend fun list(owner: String) = listOf(
        Word("journey", 1, "journey", releaseId = "test-release"),
        Word("private-offline-entry", 0, "local"),
    )
    override suspend fun record(owner: String, word: Word) = Unit
    override suspend fun clear(owner: String) = Unit
}

internal val silentSpeech = object : SpeechPlayer {
    override fun configuration(british: Boolean, slow: Boolean) = SpeechConfiguration("en-US", "test", "test", 1f)
    override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
    override fun stop() = Unit
    override fun close() = Unit
}

private class TestV4Callable(
    private val listening: Boolean = false,
    fullRest: Boolean = false,
    guardFeedback: Boolean = false,
    private val draftWithSynergy: Boolean = false,
    private val result: V4Status? = null,
    private val animatedVictory: Boolean = false,
    private val successfulGuard: Boolean = false,
) : LearningCallable {
    private var version = if (fullRest || guardFeedback || draftWithSynergy || result != null || animatedVictory) 1 else 0
    private var state: Map<String, Any?>? = when {
        animatedVictory -> baseState(version) + mapOf(
            "status" to "BATTLE", "combat" to combatState() + mapOf("action" to "ATTACK", "enemyHp" to 0.2, "enemyShieldHp" to 8),
            "question" to mapOf(
                "id" to "q1", "kind" to "MEANING", "prompt" to "Journey", "letters" to emptyList<String>(),
                "options" to listOf("Chuyến đi", "Sân ga", "Hành khách", "Lịch trình"),
            ),
        )
        result != null -> baseState(version) + mapOf(
            "status" to result.name, "heroHp" to if (result == V4Status.WON) 32 else 0,
            "answers" to 42, "correct" to 35, "wins" to if (result == V4Status.WON) 12 else 11,
            "encounter" to mapOf("number" to 12, "stage" to 4, "enemy" to "FIRE_WORM", "background" to "DESERT"),
        )
        draftWithSynergy -> baseState(version) + mapOf(
            "wins" to 6, "tokens" to 1,
            "encounter" to mapOf("number" to 7, "stage" to 3, "enemy" to "SEA_SLIME", "background" to "BEACH"),
            "upgrades" to listOf(
                mapOf("id" to "C07", "title" to "Phòng Thủ Tỉnh Táo", "level" to 1,
                    "description" to "Hồi năng lượng một lần mỗi 2 hành động quái."),
                mapOf("id" to "R01", "title" to "Vọng Âm", "level" to 1,
                    "description" to "Vọng Âm gây 45% sát thương gốc."),
            ),
            "draft" to mapOf(
                "quality" to "HIGH", "canReroll" to false,
                "options" to listOf(
                    mapOf("id" to "R01", "title" to "Vọng Âm", "level" to 2, "rarity" to "RARE",
                        "description" to "Vọng Âm gây 60% sát thương gốc."),
                    mapOf(
                        "id" to "R02", "title" to "Phân Thân Ma Thuật", "level" to 1, "rarity" to "RARE",
                        "description" to "Mỗi 3 câu đúng triệu hồi phân thân sao chép 2 đòn. Mỗi bản sao gây 30% sát thương gốc.",
                    ),
                    mapOf(
                        "id" to "R05", "title" to "Phản Văn", "level" to 1, "rarity" to "RARE",
                        "description" to "Chặn được đòn quái thì phản kích bằng 35% sát thương gốc.",
                        "synergies" to listOf(mapOf(
                            "title" to "Phòng Thủ Tỉnh Táo",
                            "effect" to "Chặn đòn có thể vừa hồi năng lượng vừa phản kích",
                        )),
                    ),
                ),
            ),
        )
        fullRest -> baseState(version) + mapOf(
            "rest" to true, "tokens" to 2,
            "restRewards" to mapOf("healedHp" to 100, "ticketsAfter" to 2, "maxTickets" to 2),
        )
        guardFeedback -> baseState(version) + mapOf(
            "status" to "BATTLE", "combat" to combatState() + mapOf("intentRead" to "READY", "guardedDamage" to 1.8),
            "upgrades" to listOf(mapOf("id" to "R05", "title" to "Phản Văn", "level" to 1)),
            "feedback" to mapOf(
                "correct" to true, "solution" to "Chuyến đi", "meaning" to "Chuyến đi",
                "events" to listOf(
                    mapOf("type" to "GuardCastSuccess"),
                    mapOf("type" to "EnemyIntentResolve", "kind" to "ATTACK", "change" to 0),
                    mapOf("type" to "BlockSuccess", "preventedDamage" to 6),
                    mapOf("type" to "EnergyGained", "amount" to 1),
                    mapOf("type" to "CounterHit", "upgradeId" to "R05", "damage" to 3, "shieldDamage" to 4),
                ),
            ),
        )
        else -> null
    }

    override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> {
        if (name == "getSurvivalV4") return mapOf("run" to state)
        if (name == "getSurvivalV4Summary" && result == V4Status.WON) return mapOf(
            "rewards" to mapOf("firstBossDefeated" to true),
            "words" to listOf(
                mapOf("spelling" to "book", "meaning" to "Sách", "correct" to 1, "incorrect" to 1, "needsReview" to false),
                mapOf(
                    "spelling" to "journey", "meaning" to "Chuyến đi", "example" to "We booked the journey.",
                    "correct" to 0, "incorrect" to 1, "needsReview" to true,
                ),
                mapOf("spelling" to "station", "meaning" to "Nhà ga", "correct" to 0, "incorrect" to 2, "needsReview" to true),
            ),
        )
        if (version > 0) assertEquals(version, payload["expectedVersion"])
        val next = when (name) {
            "startSurvivalV4" -> mapOf(
                "draft" to mapOf(
                    "quality" to "STANDARD",
                    "options" to listOf(mapOf(
                        "id" to "C03", "title" to "Tích Năng", "level" to 1,
                        "rarity" to "COMMON", "description" to "Tích lũy câu đúng để hồi 1 Energy.",
                    )),
                ),
            )
            "chooseSurvivalV4Upgrade" -> {
                if (draftWithSynergy) assertEquals("R05", payload["upgradeId"])
                emptyMap()
            }
            "chooseSurvivalV4Rest" -> {
                assertEquals("PASS", payload["choice"])
                mapOf("tokens" to 2)
            }
            "beginSurvivalV4Encounter" -> state.orEmpty() + mapOf("status" to "BATTLE", "combat" to combat, "feedback" to null)
            "chooseSurvivalV4Action" -> {
                assertEquals("GUARD", payload["action"])
                assertEquals(listOf("journey"), payload["lookedUpWordIds"])
                mapOf("status" to "BATTLE", "combat" to combat + ("action" to "GUARD"), "question" to mapOf(
                    "id" to "q1", "kind" to if (listening) "LISTEN" else "MEANING", "prompt" to "Journey",
                    "options" to listOf("Sân ga", "Chuyến đi", "Hành khách", "Lịch trình"), "letters" to emptyList<String>(),
                    "audioText" to if (listening) "journey" else null,
                    "clue" to if (listening) null else "The journey lasted all day.",
                    "review" to true,
                ))
            }
            "fallbackSurvivalV4Listening" -> {
                assertEquals("q1", payload["questionId"])
                mapOf("status" to "BATTLE", "combat" to combat + ("action" to "GUARD"), "question" to mapOf(
                    "id" to "q1", "kind" to "WORD", "prompt" to "Chuyến đi",
                    "options" to listOf("station", "journey", "passenger", "schedule"), "letters" to emptyList<String>(),
                ))
            }
            "answerSurvivalV4" -> {
                assertEquals("q1", payload["questionId"])
                assertEquals(if (successfulGuard) 1 else 0, payload["choice"])
                if (successfulGuard) mapOf(
                    "status" to "BATTLE", "heroHp" to 98, "answers" to 1, "correct" to 1, "energy" to 3,
                    "combat" to combat + ("intent" to "REST"),
                    "feedback" to mapOf(
                        "correct" to true, "solution" to "Chuyến đi",
                        "events" to listOf(
                            mapOf("type" to "GuardCastSuccess"),
                            mapOf("type" to "EnemyIntentResolve", "kind" to "ATTACK", "change" to 2),
                            mapOf("type" to "BlockSuccess", "preventedDamage" to 4),
                            mapOf("type" to "EnergyGained", "amount" to 1),
                        ),
                    ),
                ) else if (animatedVictory) mapOf(
                    "wins" to 1, "answers" to 1, "correct" to 1, "energy" to 3,
                    "encounter" to mapOf("number" to 2, "stage" to 1, "enemy" to "GOBLIN", "background" to "FOREST"),
                    "feedback" to mapOf(
                        "correct" to true, "solution" to "Chuyến đi", "meaning" to "Chuyến đi",
                        "events" to listOf(
                            mapOf("type" to "MainAttackSuccess", "damage" to 0.02, "shieldDamage" to 8),
                            mapOf("type" to "BonusHit", "damage" to 0.045),
                            mapOf("type" to "BonusHit", "damage" to 0.135),
                        ),
                    ),
                ) else mapOf(
                    "status" to "BATTLE", "heroHp" to 94, "combat" to combat + mapOf(
                        "burnStacks" to 2, "burnTurns" to 1, "cloneCopies" to 2,
                        "seals" to mapOf("war" to true, "guard" to true, "wisdom" to false, "used" to false),
                    ), "answers" to 1,
                    "feedback" to mapOf(
                        "correct" to false, "solution" to "Chuyến đi", "meaning" to "Chuyến đi",
                        "explanation" to mapOf(
                            "spelling" to "journey", "phonetic" to "/ˈdʒɜːni/",
                            "example" to "Their journey took three days.",
                            "exampleTranslation" to "Chuyến đi của họ kéo dài ba ngày.",
                        ),
                        "events" to listOf(
                            mapOf("type" to "EnemyIntentResolve", "kind" to "ATTACK", "change" to 6),
                            mapOf("type" to "StatusTick", "status" to "BURN", "damage" to 3, "shieldDamage" to 0),
                            mapOf("type" to "TurnEnd"),
                        ),
                    ),
                )
            }
            else -> error("Unexpected callable $name")
        }
        return (baseState(++version) + next + ("version" to version)).also { state = it }
    }

    private fun baseState(version: Int): Map<String, Any?> = mapOf(
        "id" to "test-run", "version" to version, "status" to "CHECKPOINT",
        "encounter" to mapOf(
            "number" to 1, "stage" to 1, "enemy" to if (successfulGuard) "GOBLIN" else "MUSHROOM", "background" to "FOREST",
        ),
        "heroHp" to 100, "heroMaxHp" to 100, "energy" to 2, "maxEnergy" to 5,
        "tokens" to 0, "wins" to 0, "answers" to 0, "correct" to 0, "rest" to false,
    )

    private val combat = combatState()

    private fun combatState() = mapOf(
        "enemyHp" to 26, "enemyMaxHp" to 26, "enemyShieldHp" to 0,
        "intent" to "ATTACK", "guardAvailable" to true,
        "intentDamage" to 6, "guardedDamage" to 2, "guardCost" to 1,
    )
}
