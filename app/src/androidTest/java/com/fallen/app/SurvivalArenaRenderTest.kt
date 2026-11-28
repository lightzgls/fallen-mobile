package com.fallen.app

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.presentation.features.games.SurvivalArena
import com.fallen.presentation.features.games.SurvivalFeedback
import com.fallen.presentation.features.games.SurvivalQuestion
import com.fallen.presentation.features.games.SurvivalSession
import com.fallen.presentation.features.games.SurvivalStatus
import com.fallen.presentation.features.games.SurvivalTurn
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import org.junit.Rule
import org.junit.Test

class SurvivalArenaRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun enemyHpChangesOnTheContactFrame() {
        val before = SurvivalSession(
            id = "arena", version = 1, status = SurvivalStatus.ACTIVE, health = 3, round = 1,
            xp = 0, streak = 0, correct = 0, incorrect = 0, bestStreak = 0, practiced = 0,
            enemyHealth = 80, question = SurvivalQuestion("q1", "MEANING", "journey", emptyList()),
            missed = emptyList(), remainingWords = 12, reviewSize = 0, stage = 1, sourceSize = 12,
            seenCount = 0, activityDay = null,
        )
        val after = before.copy(version = 2, enemyHealth = 60, xp = 100, streak = 1)
        val turn = SurvivalTurn(before, after, SurvivalFeedback(0, true, 0, false, "hành trình", damage = 20))
        var time by mutableFloatStateOf(turn.impactMs - 50f)
        compose.setContent {
            FallenTheme(darkTheme = false) { SurvivalArena(after, turn, time, 300.dp) }
        }
        compose.onNodeWithContentDescription("Quái Rêu còn 80 trên 80 HP").assertExists()
        capture("survival-before-impact")
        compose.runOnIdle { time = turn.impactMs.toFloat() }
        compose.onNodeWithContentDescription("Quái Rêu còn 60 trên 80 HP").assertExists()
        capture("survival-impact")
    }

    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onNodeWithTag("survival_battlefield").captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
