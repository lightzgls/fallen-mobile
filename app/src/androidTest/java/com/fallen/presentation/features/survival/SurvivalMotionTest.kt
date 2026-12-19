package com.fallen.presentation.features.survival

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.domain.model.SurvivalEncounter
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalStatus
import com.fallen.presentation.features.survival.SurvivalArena
import com.fallen.presentation.features.survival.SurvivalArt
import com.fallen.presentation.features.survival.SurvivalBeat
import com.fallen.presentation.features.survival.SurvivalBeatKind
import com.fallen.presentation.features.survival.SurvivalPlayback
import com.fallen.presentation.features.survival.SurvivalUltimateAnimation
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SurvivalMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun showsDistinctWizardPosesAndFireWormIntents() {
        val encounter = SurvivalEncounter(12, 4, "FIRE_WORM", "DESERT")
        val run = SurvivalRun(
            id = "motion", version = 1, status = SurvivalStatus.BATTLE, encounter = encounter, heroHp = 90.0, heroMaxHp = 100.0,
            energy = 5, maxEnergy = 5, tokens = 0, wins = 11, answers = 20, correct = 20, rest = false, restRewards = null,
            upgrades = emptyList(), draft = null, combat = null, question = null, reviewQuestion = false, feedback = null,
        )
        val art = SurvivalArt(compose.activity.assets)
        val playback = mutableStateOf<SurvivalPlayback?>(null)
        val elapsed = mutableStateOf(0f)
        compose.setContent {
            FallenTheme { SurvivalArena(encounter, art, playback = playback.value, elapsed = elapsed) }
        }
        waitForArena()
        val idle = compose.onNodeWithTag("survival_arena").captureToImage().asAndroidBitmap()
        val ultimate = SurvivalBeat(SurvivalBeatKind.ULTIMATE, 0, SurvivalUltimateAnimation.duration, SurvivalUltimateAnimation.impact)
        val motions = listOf(
            Motion("guard", "Pháp sư đỡ đòn", SurvivalBeat(SurvivalBeatKind.GUARD, 0, 230, 130, guarded = true), 131),
            Motion("ultimate-charge", "Pháp sư tung Bão Từ", ultimate, ultimate.impact - 100),
            Motion("ultimate-blast", "Pháp sư tung Bão Từ", ultimate, ultimate.impact + 40),
            Motion("ultimate-embers", "Pháp sư tung Bão Từ", ultimate, ultimate.duration - 110),
            Motion("celebration", "Pháp sư ăn mừng", SurvivalBeat(SurvivalBeatKind.VICTORY, 0, 680, 0), 260),
            Motion("worm-charge", "Quái tích lực", intent("CHARGE"), 115),
            Motion("worm-shield", "Quái dựng khiên", intent("SHIELD"), 120),
            Motion("worm-drain", "Quái hút năng lượng", intent("DRAIN"), 125),
            Motion("worm-rest", "Quái hồi máu", intent("REST"), 120),
        )
        var last = idle
        for ((name, description, beat, time) in motions) {
            compose.runOnIdle {
                playback.value = SurvivalPlayback(run, run, listOf(beat))
                elapsed.value = time.toFloat()
            }
            val pose = hasTestTag("survival_arena") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)
            val capture = compose.onNode(pose).assertIsDisplayed().captureToImage().asAndroidBitmap()
            assertFalse(name, capture.sameAs(idle))
            assertFalse(name, capture.sameAs(last))
            last = capture
            capture.save(name)
        }
    }

    @Test fun rendersEachEliteWithItsOwnNativeSprite() {
        val encounter = mutableStateOf(SurvivalEncounter(3, 1, "GOBLIN", "FOREST"))
        val art = SurvivalArt(compose.activity.assets)
        compose.setContent {
            FallenTheme {
                key(encounter.value) { SurvivalArena(encounter.value, art) }
            }
        }
        val pairs = listOf(
            SurvivalEncounter(3, 1, "GOBLIN", "FOREST"),
            SurvivalEncounter(6, 2, "SKELETON", "CAVE"),
            SurvivalEncounter(9, 3, "CRAB", "BEACH"),
        )
        for (normal in pairs) {
            compose.runOnIdle { encounter.value = normal }
            waitForArena()
            val base = compose.onNodeWithTag("survival_arena").captureToImage().asAndroidBitmap()
            val elite = normal.copy(enemy = "${normal.enemy}_ELITE")
            compose.runOnIdle { encounter.value = elite }
            waitForArena()
            val capture = compose.onNodeWithTag("survival_arena").captureToImage().asAndroidBitmap()
            assertFalse(elite.enemy, capture.sameAs(base))
            capture.save(elite.enemy.lowercase())
        }
        compose.runOnIdle { encounter.value = SurvivalEncounter(11, 4, "SCORPION_ELITE", "DESERT") }
        waitForArena()
        compose.onNodeWithTag("survival_arena").captureToImage().asAndroidBitmap().save("scorpion_elite")
    }

    private fun waitForArena() {
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("survival_arena")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun Bitmap.save(name: String) {
        if (InstrumentationRegistry.getArguments().getString("survivalCapture") != "true") return
        val directory = checkNotNull(compose.activity.getExternalFilesDir(null))
        File(directory, "survival_motion_$name.png").outputStream().use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun intent(intent: String) = SurvivalBeat(SurvivalBeatKind.ENEMY_INTENT, 0, 240, 150, intent = intent)

    private data class Motion(val name: String, val description: String, val beat: SurvivalBeat, val time: Int)
}
