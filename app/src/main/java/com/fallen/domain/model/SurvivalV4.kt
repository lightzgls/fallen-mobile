package com.fallen.domain.model

internal enum class V4Status { CHECKPOINT, BATTLE, WON, LOST }
internal enum class V4Mode { JOURNEY, ENDLESS }
internal enum class V4RestChoice { HEAL, TOKEN, PASS }
internal enum class V4IntentRead { WAITING, READY, SPENT }
internal enum class V4Action(val label: String) {
    ATTACK("Tấn Công"), GUARD("Đỡ Đòn"),
}

internal data class V4Encounter(
    val number: Int,
    val stage: Int,
    val enemy: String,
    val background: String,
)

internal data class V4Fight(
    val enemyHp: Double,
    val enemyMaxHp: Double,
    val shield: Double,
    val heroShield: Double,
    val intent: String,
    val intentAmount: Double?,
    val pendingAction: V4Action?,
    val guardAvailable: Boolean,
    val intentDamage: Double?,
    val guardedDamage: Double?,
    val chargePreview: V4ChargePreview?,
    val guardCost: Int?,
    val burnStacks: Int,
    val burnTurns: Int,
    val cloneCopies: Int,
    val intentRead: V4IntentRead?,
    val seals: V4Seals?,
    val attackEnergyGain: Int? = null,
    val guardEnergyGain: Int? = null,
)

internal data class V4ChargePreview(val damage: Double, val guardedDamage: Double)
internal data class V4Seals(val war: Boolean, val guard: Boolean, val wisdom: Boolean, val used: Boolean)
internal data class V4Upgrade(
    val id: String,
    val title: String,
    val level: Int,
    val rarity: String?,
    val description: String?,
    val synergies: List<V4Synergy>,
)
internal data class V4Synergy(val title: String, val effect: String)
internal data class V4Draft(
    val highQuality: Boolean,
    val options: List<V4Upgrade>,
    val background: String? = null,
    val canReroll: Boolean = true,
)
internal data class V4RestRewards(val healedHp: Double, val ticketsAfter: Int, val maxTickets: Int)
internal data class V4Feedback(
    val correct: Boolean,
    val solution: String,
    val events: List<V4TurnEvent>,
)
internal data class V4TurnEvent(
    val type: String,
    val kind: String?,
    val upgradeId: String?,
    val amount: Double,
    val damage: Double,
    val shieldDamage: Double,
)
internal data class V4Practice(
    val spelling: String,
    val meaning: String,
    val correct: Int,
    val incorrect: Int,
    val needsReview: Boolean,
    val example: String?,
)

internal data class V4Rewards(val firstBossDefeated: Boolean)
internal data class V4Summary(val words: List<V4Practice>, val bossDefeated: Boolean, val rewards: V4Rewards?)
internal data class V4EndlessResult(val record: Int, val newRecord: Boolean)
internal data class V4SavedMode(val run: V4Run?, val endlessRecord: Int?)

internal data class V4Run(
    val id: String,
    val version: Int,
    val status: V4Status,
    val encounter: V4Encounter,
    val heroHp: Double,
    val heroMaxHp: Double,
    val energy: Int,
    val maxEnergy: Int,
    val tokens: Int,
    val wins: Int,
    val answers: Int,
    val correct: Int,
    val rest: Boolean,
    val restRewards: V4RestRewards?,
    val upgrades: List<V4Upgrade>,
    val draft: V4Draft?,
    val combat: V4Fight?,
    val question: SurvivalQuestion?,
    val reviewQuestion: Boolean,
    val feedback: V4Feedback?,
    val openingUltimate: V4TurnEvent? = null,
    val mode: V4Mode = V4Mode.JOURNEY,
    val endlessResult: V4EndlessResult? = null,
)

internal data class V4VocabularyWord(val word: Word, val senseId: String, val primary: Boolean, val saved: Boolean) {
    val key get() = "${word.id}/$senseId"
}
