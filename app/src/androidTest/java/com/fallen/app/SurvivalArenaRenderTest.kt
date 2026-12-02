package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.data.local.StudyPreferences
import com.fallen.data.local.SurvivalMotion
import com.fallen.presentation.features.games.SurvivalAnswerState
import com.fallen.presentation.features.games.SurvivalArena
import com.fallen.presentation.features.games.SurvivalBattleSound
import com.fallen.presentation.features.games.SurvivalBossBonus
import com.fallen.presentation.features.games.SurvivalBossPhase
import com.fallen.presentation.features.games.SurvivalCombat
import com.fallen.presentation.features.games.SurvivalChallenge
import com.fallen.presentation.features.games.SurvivalCue
import com.fallen.presentation.features.games.SurvivalFeedback
import com.fallen.presentation.features.games.SurvivalFighter
import com.fallen.presentation.features.games.SurvivalIntent
import com.fallen.presentation.features.games.SurvivalPhase
import com.fallen.presentation.features.games.SurvivalQuestion
import com.fallen.presentation.features.games.SurvivalSession
import com.fallen.presentation.features.games.SurvivalStatus
import com.fallen.presentation.features.games.SurvivalSprite
import com.fallen.presentation.features.games.SurvivalTurn
import com.fallen.presentation.features.games.SurvivalWordGather
import com.fallen.presentation.features.games.loadAtlas
import com.fallen.presentation.features.games.survivalGlyphs
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SurvivalArenaRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun enemyHpChangesOnTheContactFrame() {
        val before = session()
        val after = before.copy(version = 2, enemyHealth = 60, xp = 100, streak = 1)
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20))
        var time by mutableFloatStateOf(turn.impactMs - 50f)
        compose.setContent {
            FallenTheme(darkTheme = false) { SurvivalArena(after, turn, { time }, 300.dp) }
        }
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
        capture("survival-before-impact")
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 80 HP").assertExists()
        capture("survival-impact")
    }

    @Test fun mossCounterChangesOnlyHeroHealthAtContact() {
        val before = session().copy(xp = 100, streak = 1)
        val after = before.copy(version = 2, health = 2, streak = 0)
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, false, 1, false, "hành trình", healthLost = 1))
        var time by mutableFloatStateOf(turn.impactMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = false) { SurvivalArena(after, turn, { time }, 300.dp) }
        }
        compose.onNodeWithContentDescription("3 trên 3 tim").assertExists()
        capture("survival-counter-windup")
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithContentDescription("2 trên 3 tim").assertExists()
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
        compose.onNodeWithContentDescription("100 XP, combo 0").assertExists()
        capture("survival-counter-impact")
    }

    @Test fun guardShieldAppearsAtImpactAndRemainsForTheNextQuestion() {
        val combat = SurvivalCombat(1, 5, 0, 1, 3, SurvivalIntent.CHARGE, 0, rulesVersion = 2)
        val before = session().copy(combat = combat)
        val after = before.copy(version = 2, enemyHealth = 60, combat = combat.copy(energy = 0, shieldTurns = 1))
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20, shieldRaised = true))
        var time by mutableFloatStateOf(turn.impactMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = false) { SurvivalArena(after, turn, { time }, 300.dp) }
        }
        compose.onNodeWithText("Khiên · 1 lượt").assertDoesNotExist()
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithText("Khiên · 1 lượt").assertExists()
        compose.runOnIdle { time = turn.durationMs.toFloat() }
        compose.onNodeWithText("Khiên · 1 lượt").assertExists()
    }

    @Test fun dragonEnrageAppearsOnlyAfterItsHealthCrossesHalf() {
        val before = session().copy(round = 3, enemyHealth = 60, bossPhase = SurvivalBossPhase.NORMAL)
        val after = before.copy(version = 2, enemyHealth = 40, bossPhase = SurvivalBossPhase.ENRAGED)
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20, bossEnraged = true))
        var time by mutableFloatStateOf(turn.impactMs.toFloat())
        compose.setContent {
            FallenTheme(darkTheme = true) { SurvivalArena(after, turn, { time }, 300.dp, introduced = true) }
        }
        compose.onNodeWithContentDescription("Boss Rồng Rêu còn 40 trên 80 HP").assertExists()
        compose.onNodeWithText("CUỒNG NỘ").assertDoesNotExist()
        compose.runOnIdle { time = turn.settleMs + 350f }
        compose.onNodeWithText("CUỒNG NỘ").assertExists()
        capture("survival-dragon-enrage")
        compose.runOnIdle { time = turn.durationMs.toFloat() }
        compose.onNodeWithText("CUỒNG NỘ").assertDoesNotExist()
        compose.onNodeWithText("40 / 80 HP · Cuồng nộ").assertExists()
    }

    @Test fun canonicalWordIsVisibleBeforeLaunchAndHpChangesOnlyOnContact() {
        val before = session()
        val after = before.copy(version = 2, enemyHealth = 60)
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20, castWord = "journey"))
        var time by mutableFloatStateOf(145f)
        var book by mutableStateOf<Offset?>(null)
        compose.setContent {
            FallenTheme(darkTheme = false) {
                Box(Modifier.fillMaxWidth().height(420.dp)) {
                    SurvivalArena(after, turn, { time }, 300.dp, introduced = true, onBookPosition = { book = it })
                    val target = book
                    if (target != null && turn.phase(time) < SurvivalPhase.STRIKE) {
                        SurvivalWordGather(turn, { time }, null, target, Modifier.matchParentSize())
                    }
                }
            }
        }
        compose.onNodeWithTag("survival_cast_word").assertExists()
        compose.onNodeWithText("journey").assertExists()
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
        capture("survival-word-gather")
        compose.runOnIdle { time = turn.releaseMs }
        compose.onNodeWithTag("survival_cast_word").assertDoesNotExist()
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 80 HP").assertExists()
    }

    @Test fun wordMagicPreservesCombiningMarksAndMultiCodePointGlyphs() {
        val composed = "a\u0301"
        val scientist = "👩‍🔬"
        assertEquals(listOf(composed, " ", scientist, "s"), survivalGlyphs("$composed ${scientist}s"))
    }

    @Test fun spellingLaunchesLettersBeforeTheContactFrame() {
        val initial = session()
        val before = initial.copy(question = requireNotNull(initial.question).copy(challenge = SurvivalChallenge.SPELLING))
        val after = before.copy(version = 2, enemyHealth = 60)
        val feedback = SurvivalFeedback(-1, true, -1, false, "journey", damage = 20, castWord = "journey")
        val turn = SurvivalTurn(before, after, feedback)
        var time by mutableFloatStateOf(turn.releaseMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = false) { SurvivalArena(after, turn, { time }, 300.dp, introduced = true) }
        }
        compose.onNodeWithTag("survival_letter_burst").assertDoesNotExist()
        compose.runOnIdle { time = (turn.releaseMs + turn.impactMs) / 2 }
        compose.onNodeWithTag("survival_letter_burst").assertExists()
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
        capture("survival-letter-burst")
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithTag("survival_letter_burst").assertDoesNotExist()
        compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 80 HP").assertExists()
    }

    @Test fun reducedMotionStillSchedulesAnswerAndEnergyFeedback() {
        val combat = SurvivalCombat(0, 5, 0, 1, 3, SurvivalIntent.CHARGE, 0, rulesVersion = 2)
        val before = session().copy(combat = combat)
        val after = before.copy(enemyHealth = 60, combat = combat.copy(energy = 1))
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20))
        val preferences = StudyPreferences(reduceMotion = true, survivalSounds = false)
        compose.setContent {
            CompositionLocalProvider(LocalStudyPreferences provides preferences) {
                SurvivalBattleSound(after, SurvivalAnswerState.Playing(turn), { turn.durationMs.toFloat() }, introduced = true)
            }
        }
        compose.runOnIdle {
            assertFalse(turn.takeCue(SurvivalCue.ANSWER))
            assertFalse(turn.takeCue(SurvivalCue.CHARGE))
            assertTrue(turn.takeCue(SurvivalCue.RELEASE))
        }
    }

    @Test fun dragonIntroFinishesBeforeOpeningTheEncounter() {
        val boss = session().copy(round = 3)
        var introduced by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FallenTheme(darkTheme = false) {
                SurvivalArena(boss, null, { 0f }, 300.dp, introduced, onIntroduced = { _, _ -> introduced = true })
            }
        }
        compose.mainClock.advanceTimeBy(280)
        compose.onNodeWithText("RỒNG RÊU XUẤT HIỆN").assertExists()
        compose.runOnIdle { assertFalse(introduced) }
        capture("survival-boss-intro")
        compose.mainClock.advanceTimeBy(1100)
        compose.onNodeWithText("RỒNG RÊU XUẤT HIỆN").assertDoesNotExist()
        compose.onNodeWithContentDescription("Boss Rồng Rêu còn 80 trên 80 HP").assertExists()
    }

    @Test fun fastMotionCompletesTheIntroEarlierAndKeepsBossHealth() {
        val boss = session().copy(round = 3)
        var introduced by mutableStateOf(false)
        val prefs = StudyPreferences(survivalMotion = SurvivalMotion.FAST)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalStudyPreferences provides prefs) {
                FallenTheme(darkTheme = false) {
                    SurvivalArena(boss, null, { 0f }, 300.dp, introduced, onIntroduced = { _, _ -> introduced = true })
                }
            }
        }
        compose.mainClock.advanceTimeBy(250)
        compose.onNodeWithText("RỒNG RÊU XUẤT HIỆN").assertExists()
        compose.mainClock.advanceTimeBy(660)
        compose.runOnIdle { assertTrue(introduced) }
        compose.onNodeWithText("RỒNG RÊU XUẤT HIỆN").assertDoesNotExist()
        compose.onNodeWithContentDescription("Boss Rồng Rêu còn 80 trên 80 HP").assertExists()
    }

    @Test fun dragonEnergyDrainUpdatesTheMeterAtImpact() {
        val combat = SurvivalCombat(4, 5, 0, 1, 3, SurvivalIntent.FRENZY, 2, rulesVersion = 2)
        val before = session().copy(round = 3, enemyHealth = 40, combat = combat, bossPhase = SurvivalBossPhase.ENRAGED)
        val after = before.copy(version = 2, health = 2, combat = combat.copy(energy = 2))
        val feedback = SurvivalFeedback(1, false, 0, false, "hành trình", intent = SurvivalIntent.FRENZY, healthLost = 1, energyLost = 2)
        val turn = SurvivalTurn(before, after, feedback)
        var time by mutableFloatStateOf(turn.impactMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = true) { SurvivalArena(after, turn, { time }, 300.dp, introduced = true) }
        }
        compose.onNodeWithText("Năng lượng 4/5").assertExists()
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithText("Năng lượng 2/5").assertExists()
        compose.onNodeWithContentDescription("2 trên 3 tim").assertExists()
        compose.runOnIdle { time = turn.impactMs + 125f }
        capture("survival-energy-drain")
        compose.runOnIdle { time = turn.durationMs.toFloat() }
        compose.onNodeWithText("Năng lượng 2/5").assertExists()
    }

    @Test fun finalHitEndsTheBossFightBeforeShowingVictory() {
        val before = session().copy(
            round = 3, enemyHealth = 20, bossPhase = SurvivalBossPhase.ENRAGED,
            bossBonus = SurvivalBossBonus(1, 3, false, 75, 1),
            combat = SurvivalCombat(4, 5, 0, 1, 3, SurvivalIntent.FRENZY, 2),
        )
        val after = before.copy(
            version = 2, enemyHealth = 0, status = SurvivalStatus.WON, question = null,
            bossBonus = before.bossBonus?.copy(progress = 2),
        )
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20))
        var time by mutableFloatStateOf(turn.impactMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = true) { SurvivalArena(after, turn, { time }, 300.dp, introduced = true) }
        }
        compose.onNodeWithText("Thưởng Boss 1/3").assertExists()
        compose.onNodeWithText("Cuồng nộ · Hút năng lượng").assertExists()
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithText("BOSS DEFEATED").assertDoesNotExist()
        compose.onNodeWithText("Thưởng Boss · Chưa đạt").assertExists()
        compose.onNodeWithText("Cuồng nộ · Hút năng lượng").assertDoesNotExist()
        compose.onNodeWithContentDescription("Boss Rồng Rêu còn 0 trên 80 HP").assertExists()
        compose.runOnIdle { time = turn.settleMs + 120f }
        compose.onNodeWithText("BOSS DEFEATED").assertExists()
        compose.onNodeWithContentDescription("3 trên 3 tim").assertExists()
        capture("survival-boss-defeated")
    }

    @Test fun runningOutOfQuestionsEndsTheRoundWithTheRemainingHeartAndEnemyHp() {
        val before = session().copy(health = 1, questionsLeft = 1)
        val after = before.copy(
            version = 2, status = SurvivalStatus.LOST, questionsLeft = 0, questionLimitReached = true,
        )
        val feedback = SurvivalFeedback(1, false, 0, false, "hành trình", healthLost = 0, relaxedSave = true)
        val turn = SurvivalTurn(before, after, feedback)
        var time by mutableFloatStateOf(turn.impactMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = true) { SurvivalArena(after, turn, { time }, 300.dp, introduced = true) }
        }
        compose.onNodeWithText("Còn 1 lượt").assertExists()
        compose.runOnIdle { time = turn.settleMs.toFloat() }
        compose.onNodeWithText("HẾT LƯỢT").assertExists()
        compose.onNodeWithText("Đã hết tim").assertDoesNotExist()
        compose.onNodeWithContentDescription("1 trên 3 tim").assertExists()
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
    }

    @Test fun idleMovesTheClothAndHairWhileTheFeetStayPlanted() {
        val breath = mutableFloatStateOf(0f)
        compose.setContent {
            val explorer = SurvivalFighter.EXPLORER
            SurvivalSprite(
                explorer, explorer.loadAtlas(), 0, Modifier.size(220.dp).testTag("idle_test_sprite"),
                colorFilter = null, breath = breath,
            )
        }
        val sprite = compose.onNodeWithTag("idle_test_sprite")
        val before = sprite.captureToImage().asAndroidBitmap()
        compose.runOnIdle { breath.floatValue = 1f }
        val after = sprite.captureToImage().asAndroidBitmap()
        var upperChanges = 0
        var feetChanges = 0
        for (y in 0 until before.height step 4) {
            for (x in 0 until before.width step 4) {
                if (before.getPixel(x, y) != after.getPixel(x, y)) {
                    if (y < before.height * .7f) upperChanges++
                    if (y >= before.height * .88f) feetChanges++
                }
            }
        }
        assertTrue(upperChanges > 30)
        assertEquals(0, feetChanges)
    }

    @Test fun comboAndGainedEnergyAppearOnlyAtImpact() {
        val combat = SurvivalCombat(2, 5, 0, 1, 3, SurvivalIntent.CHARGE, 0, rulesVersion = 2)
        val before = session().copy(streak = 2, combat = combat)
        val after = before.copy(streak = 3, enemyHealth = 60, combat = combat.copy(energy = 4))
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20))
        var time by mutableFloatStateOf(turn.impactMs - 1f)
        compose.setContent {
            FallenTheme(darkTheme = false) { SurvivalArena(after, turn, { time }, 300.dp, introduced = true) }
        }
        compose.onNodeWithText("Combo ×3 · +50 XP · +2 NL").assertDoesNotExist()
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithText("Combo ×3 · +50 XP · +2 NL").assertExists()
        compose.onNodeWithText("Năng lượng 4/5").assertExists()
        compose.runOnIdle { time = turn.durationMs.toFloat() }
        compose.onNodeWithText("Combo ×3 · +50 XP · +2 NL").assertDoesNotExist()
    }

    private fun session() = SurvivalSession(
        id = "arena", version = 1, status = SurvivalStatus.ACTIVE, health = 3, round = 1,
        xp = 0, streak = 0, correct = 0, incorrect = 0, bestStreak = 0, practiced = 0,
        enemyHealth = 80, question = SurvivalQuestion("q1", "MEANING", "journey", emptyList()),
        missed = emptyList(), remainingWords = 12, reviewSize = 0, stage = 1, sourceSize = 12,
        seenCount = 0, activityDay = null,
    )

    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onNodeWithTag("survival_battlefield").captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
