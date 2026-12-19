package com.fallen.presentation.features.survival

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.presentation.features.survival.SurvivalV4Arena
import com.fallen.presentation.features.survival.SurvivalV4Art
import com.fallen.presentation.features.survival.V4Beat
import com.fallen.presentation.features.survival.V4BeatKind
import com.fallen.domain.model.V4Encounter
import com.fallen.presentation.features.survival.V4Playback
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4Status
import com.fallen.presentation.features.survival.V4UltimateAnimation
import com.fallen.presentation.theme.FallenTheme
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SurvivalV4MotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun showsDistinctWizardPosesAndFireWormIntents() {
        val encounter = V4Encounter(12, 4, "FIRE_WORM", "DESERT")
        val run = V4Run(
            id = "motion", version = 1, status = V4Status.BATTLE, encounter = encounter, heroHp = 90.0, heroMaxHp = 100.0,
            energy = 5, maxEnergy = 5, tokens = 0, wins = 11, answers = 20, correct = 20, rest = false, restRewards = null,
            upgrades = emptyList(), draft = null, combat = null, question = null, reviewQuestion = false, feedback = null,
        )
        val art = SurvivalV4Art(compose.activity.assets)
        val playback = mutableStateOf<V4Playback?>(null)
        val elapsed = mutableStateOf(0f)
        compose.setContent {
            FallenTheme { SurvivalV4Arena(encounter, art, playback = playback.value, elapsed = elapsed) }
        }
        waitForArena()
        val idle = compose.onNodeWithTag("v4_arena").captureToImage().asAndroidBitmap()
        val ultimate = V4Beat(V4BeatKind.ULTIMATE, 0, V4UltimateAnimation.duration, V4UltimateAnimation.impact)
        val motions = listOf(
            Motion("guard", "Pháp sư đỡ đòn", V4Beat(V4BeatKind.GUARD, 0, 230, 130, guarded = true), 131),
            Motion("ultimate-charge", "Pháp sư tung Bão Từ", ultimate, ultimate.impact - 100),
            Motion("ultimate-blast", "Pháp sư tung Bão Từ", ultimate, ultimate.impact + 40),
            Motion("ultimate-embers", "Pháp sư tung Bão Từ", ultimate, ultimate.duration - 110),
            Motion("celebration", "Pháp sư ăn mừng", V4Beat(V4BeatKind.VICTORY, 0, 680, 0), 260),
            Motion("worm-charge", "Quái tích lực", intent("CHARGE"), 115),
            Motion("worm-shield", "Quái dựng khiên", intent("SHIELD"), 120),
            Motion("worm-drain", "Quái hút năng lượng", intent("DRAIN"), 125),
            Motion("worm-rest", "Quái hồi máu", intent("REST"), 120),
        )
        var last = idle
        for ((name, description, beat, time) in motions) {
            compose.runOnIdle {
                playback.value = V4Playback(run, run, listOf(beat))
                elapsed.value = time.toFloat()
            }
            val pose = hasTestTag("v4_arena") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)
            val capture = compose.onNode(pose).assertIsDisplayed().captureToImage().asAndroidBitmap()
            assertFalse(name, capture.sameAs(idle))
            assertFalse(name, capture.sameAs(last))
            last = capture
            capture.save(name)
        }
    }

    @Test fun rendersEachEliteWithItsOwnNativeSprite() {
        val encounter = mutableStateOf(V4Encounter(3, 1, "GOBLIN", "FOREST"))
        val art = SurvivalV4Art(compose.activity.assets)
        compose.setContent {
            FallenTheme {
                key(encounter.value) { SurvivalV4Arena(encounter.value, art) }
            }
        }
        val pairs = listOf(
            V4Encounter(3, 1, "GOBLIN", "FOREST"),
            V4Encounter(6, 2, "SKELETON", "CAVE"),
            V4Encounter(9, 3, "CRAB", "BEACH"),
        )
        for (normal in pairs) {
            compose.runOnIdle { encounter.value = normal }
            waitForArena()
            val base = compose.onNodeWithTag("v4_arena").captureToImage().asAndroidBitmap()
            val elite = normal.copy(enemy = "${normal.enemy}_ELITE")
            compose.runOnIdle { encounter.value = elite }
            waitForArena()
            val capture = compose.onNodeWithTag("v4_arena").captureToImage().asAndroidBitmap()
            assertFalse(elite.enemy, capture.sameAs(base))
            capture.save(elite.enemy.lowercase())
        }
        compose.runOnIdle { encounter.value = V4Encounter(11, 4, "SCORPION_ELITE", "DESERT") }
        waitForArena()
        compose.onNodeWithTag("v4_arena").captureToImage().asAndroidBitmap().save("scorpion_elite")
    }

    private fun waitForArena() {
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("v4_arena")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun Bitmap.save(name: String) {
        if (InstrumentationRegistry.getArguments().getString("survivalV4Capture") != "true") return
        val directory = checkNotNull(compose.activity.getExternalFilesDir(null))
        File(directory, "v4_motion_$name.png").outputStream().use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun intent(intent: String) = V4Beat(V4BeatKind.ENEMY_INTENT, 0, 240, 150, intent = intent)

    private data class Motion(val name: String, val description: String, val beat: V4Beat, val time: Int)
}
