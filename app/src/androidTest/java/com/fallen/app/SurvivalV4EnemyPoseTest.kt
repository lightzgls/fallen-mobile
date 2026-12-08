package com.fallen.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.presentation.features.games.SurvivalV4Arena
import com.fallen.presentation.features.games.SurvivalV4Art
import com.fallen.presentation.features.games.V4Encounter
import com.fallen.presentation.features.games.V4EnemyIntent
import com.fallen.presentation.features.games.v4EnemyPose
import org.junit.Rule
import org.junit.Test
import java.io.File

class SurvivalV4EnemyPoseTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun rendersEveryEncounterAndItsIntentPoses() {
        val encounters = listOf(
            "FOREST" to listOf("MUSHROOM", "GOBLIN", "GOBLIN_ELITE"),
            "CAVE" to listOf("BAT", "SKELETON", "SKELETON_ELITE"),
            "BEACH" to listOf("SEA_SLIME", "CRAB", "CRAB_ELITE"),
            "DESERT" to listOf("WALKING_CACTUS", "SCORPION_ELITE", "FIRE_WORM"),
        ).flatMapIndexed { stage, (background, enemies) ->
            enemies.mapIndexed { index, enemy ->
                V4Encounter(stage * 3 + index + 1, stage + 1, enemy, background)
            }
        }
        val encounter = mutableStateOf(encounters.first())
        val intent = mutableStateOf(V4EnemyIntent.ATTACK)
        val capture = InstrumentationRegistry.getArguments().getString("survivalV4Capture") == "true"
        compose.setContent {
            val assets = LocalContext.current.assets
            val art = remember(assets) { SurvivalV4Art(assets) }
            SurvivalV4Arena(
                encounter.value, art,
                modifier = Modifier.height(300.dp), battleLayout = true,
                enemyIntent = intent.value,
            )
        }
        for (enemy in encounters) {
            val supported = when {
                enemy.enemy == "FIRE_WORM" -> V4EnemyIntent.entries
                enemy.enemy.endsWith("_ELITE") -> listOf(V4EnemyIntent.ATTACK, V4EnemyIntent.SHIELD, V4EnemyIntent.DRAIN)
                else -> listOf(V4EnemyIntent.ATTACK, V4EnemyIntent.REST)
            }
            for (move in supported) {
                val pose = checkNotNull(v4EnemyPose(enemy.enemy, move))
                compose.runOnIdle {
                    encounter.value = enemy
                    intent.value = move
                }
                val renderedPose = hasTestTag("v4_arena") and
                    SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, pose.description)
                compose.waitUntil(8_000) { compose.onAllNodes(renderedPose).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(renderedPose).assertIsDisplayed()
                if (capture) {
                    val directory = checkNotNull(compose.activity.getExternalFilesDir(null))
                    val image = compose.onNodeWithTag("v4_arena").captureToImage().asAndroidBitmap()
                    File(directory, "v4_pose_${enemy.enemy}_${move.name}.png").outputStream().use {
                        check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                }
            }
        }
    }
}
