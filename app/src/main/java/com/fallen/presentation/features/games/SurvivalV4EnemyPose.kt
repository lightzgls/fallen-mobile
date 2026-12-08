package com.fallen.presentation.features.games

import com.fallen.presentation.features.games.V4EnemyIntent.ATTACK
import com.fallen.presentation.features.games.V4EnemyIntent.CHARGE
import com.fallen.presentation.features.games.V4EnemyIntent.DRAIN
import com.fallen.presentation.features.games.V4EnemyIntent.REST
import com.fallen.presentation.features.games.V4EnemyIntent.SHIELD
import com.fallen.presentation.features.games.V4PoseClip.Idle
import com.fallen.presentation.features.games.V4PoseClip.Intent
import com.fallen.presentation.features.games.V4PoseClip.Windup

internal enum class V4PoseClip { Idle, Intent, Windup }

internal data class V4EnemyPose(
    val description: String,
    val clip: V4PoseClip,
    val frame: Int,
    val advance: Float = 0f,
    val lift: Float = 0f,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
)

private val enemyPoses = mapOf(
    "MUSHROOM" to mapOf(
        ATTACK to V4EnemyPose("Quái Nấm lấy đà", Windup, 2, advance = 4f, heightScale = .91f),
        REST to V4EnemyPose("Quái Nấm thu mình", Idle, 2, heightScale = .78f),
    ),
    "GOBLIN" to mapOf(
        ATTACK to V4EnemyPose("Goblin kéo kiếm ra sau", Windup, 3, advance = 4f, widthScale = 1.16f, heightScale = .87f),
        REST to V4EnemyPose("Goblin hạ kiếm", Idle, 0, advance = -3f, heightScale = .87f),
    ),
    "GOBLIN_ELITE" to mapOf(
        ATTACK to V4EnemyPose("Goblin tinh anh xoay vai lấy đà", Windup, 9, advance = 7f, widthScale = 1.19f),
        SHIELD to V4EnemyPose("Goblin tinh anh gồng vai thủ thế", Windup, 3, advance = -3f, widthScale = 1.16f, heightScale = .83f),
        DRAIN to V4EnemyPose("Goblin tinh anh chúi người hút năng lượng", Windup, 4, advance = 8f, heightScale = .94f),
    ),
    "BAT" to mapOf(
        ATTACK to V4EnemyPose("Dơi khép cánh chuẩn bị bổ nhào", Windup, 4, advance = 5f, lift = 5f, heightScale = 1.13f),
        REST to V4EnemyPose("Dơi dang cánh lượn thấp", Idle, 2, lift = -5f, widthScale = 1.11f),
    ),
    "SKELETON" to mapOf(
        ATTACK to V4EnemyPose("Bộ Xương giơ kiếm qua đầu", Windup, 3, lift = 1f, heightScale = 1.11f),
        REST to V4EnemyPose("Bộ Xương hạ kiếm và chùng gối", Idle, 2, advance = -4f, heightScale = .85f),
    ),
    "SKELETON_ELITE" to mapOf(
        ATTACK to V4EnemyPose("Bộ Xương tinh anh chĩa kiếm về phía trước", Windup, 1, advance = 5f, widthScale = 1.1f),
        SHIELD to V4EnemyPose("Bộ Xương tinh anh nâng khiên che thân", Intent, 2, advance = -1f),
        DRAIN to V4EnemyPose("Bộ Xương tinh anh nhoài người hút năng lượng", Windup, 4, advance = 7f, heightScale = .91f),
    ),
    "SEA_SLIME" to mapOf(
        ATTACK to V4EnemyPose("Slime Biển dồn thân lên cao", Windup, 8, advance = 2f, widthScale = .85f, heightScale = 1.15f),
        REST to V4EnemyPose("Slime Biển xẹp sát mặt đất", Idle, 2, widthScale = 1.16f, heightScale = .76f),
    ),
    "CRAB" to mapOf(
        ATTACK to V4EnemyPose("Cua Biển giơ càng", Windup, 1, advance = 2f, heightScale = 1.1f),
        REST to V4EnemyPose("Cua Biển thu càng xuống thấp", Idle, 2, advance = -1f, widthScale = .94f, heightScale = .78f),
    ),
    "CRAB_ELITE" to mapOf(
        ATTACK to V4EnemyPose("Cua Biển tinh anh mở rộng hai càng", Windup, 2, advance = 2f, widthScale = 1.08f, heightScale = 1.12f),
        SHIELD to V4EnemyPose("Cua Biển tinh anh hạ thấp mai", Idle, 0, widthScale = 1.1f, heightScale = .76f),
        DRAIN to V4EnemyPose("Cua Biển tinh anh vươn càng hút năng lượng", Windup, 3, advance = 3f, widthScale = 1.09f),
    ),
    "WALKING_CACTUS" to mapOf(
        ATTACK to V4EnemyPose("Xương Rồng vươn thân dựng gai", Windup, 2, heightScale = 1.16f),
        REST to V4EnemyPose("Xương Rồng hạ hai nhánh", Idle, 1, widthScale = 1.1f, heightScale = .83f),
    ),
    "SCORPION_ELITE" to mapOf(
        ATTACK to V4EnemyPose("Bọ Cạp tinh anh nhấc ngòi", Windup, 2, advance = 1f, heightScale = 1.18f),
        SHIELD to V4EnemyPose("Bọ Cạp tinh anh cuộn đuôi che lưng", Idle, 4, advance = -1f, widthScale = .88f, heightScale = .88f),
        DRAIN to V4EnemyPose("Bọ Cạp tinh anh vươn đuôi hút năng lượng", Windup, 3, advance = 3f, widthScale = 1.12f, heightScale = .83f),
    ),
    "FIRE_WORM" to mapOf(
        ATTACK to V4EnemyPose("Fire Worm ngửa đầu chuẩn bị phun lửa", Windup, 6, heightScale = 1.08f),
        CHARGE to V4EnemyPose("Fire Worm dựng thân tích lửa", Intent, 3, heightScale = 1.14f),
        SHIELD to V4EnemyPose("Fire Worm ép thân xuống dựng khiên", Intent, 3, widthScale = 1.08f),
        DRAIN to V4EnemyPose("Fire Worm vươn hàm hút năng lượng", Intent, 4, advance = 3f, widthScale = 1.07f),
        REST to V4EnemyPose("Fire Worm rúc đầu nghỉ nhịp", Intent, 4, heightScale = .91f),
    ),
)

internal fun v4EnemyPose(enemy: String, intent: V4EnemyIntent?) = enemyPoses[enemy]?.get(intent)
