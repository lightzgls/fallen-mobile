package com.fallen.domain.model

internal enum class SurvivalStatus { CHECKPOINT, BATTLE, WON, LOST }
internal enum class SurvivalMode { JOURNEY, ENDLESS }
internal enum class SurvivalRestChoice { HEAL, TOKEN, PASS }
internal enum class SurvivalIntentRead { WAITING, READY, SPENT }
internal enum class SurvivalAction(val label: String) {
    ATTACK("Tấn Công"), GUARD("Đỡ Đòn"),
}

internal data class SurvivalEncounter(
    val number: Int,
    val stage: Int,
    val enemy: String,
    val background: String,
)

internal data class SurvivalFight(
    val enemyHp: Double,
    val enemyMaxHp: Double,
    val shield: Double,
    val heroShield: Double,
    val intent: String,
    val intentAmount: Double?,
    val pendingAction: SurvivalAction?,
    val guardAvailable: Boolean,
    val intentDamage: Double?,
    val guardedDamage: Double?,
    val chargePreview: SurvivalChargePreview?,
    val guardCost: Int?,
    val burnStacks: Int,
    val burnTurns: Int,
    val cloneCopies: Int,
    val intentRead: SurvivalIntentRead?,
    val seals: SurvivalSeals?,
    val attackEnergyGain: Int? = null,
    val guardEnergyGain: Int? = null,
)

internal data class SurvivalChargePreview(val damage: Double, val guardedDamage: Double)
internal data class SurvivalSeals(val war: Boolean, val guard: Boolean, val wisdom: Boolean, val used: Boolean)
internal data class SurvivalUpgrade(
    val id: String,
    val title: String,
    val level: Int,
    val rarity: String?,
    val description: String?,
    val synergies: List<SurvivalSynergy>,
)
internal data class SurvivalSynergy(val title: String, val effect: String)
internal data class SurvivalDraft(
    val highQuality: Boolean,
    val options: List<SurvivalUpgrade>,
    val background: String? = null,
    val canReroll: Boolean = true,
)
internal data class SurvivalRestRewards(val healedHp: Double, val ticketsAfter: Int, val maxTickets: Int)
internal data class SurvivalFeedback(
    val correct: Boolean,
    val solution: String,
    val events: List<SurvivalTurnEvent>,
)
internal data class SurvivalTurnEvent(
    val type: String,
    val kind: String?,
    val upgradeId: String?,
    val amount: Double,
    val damage: Double,
    val shieldDamage: Double,
)
internal data class SurvivalRewards(val firstBossDefeated: Boolean)
internal data class SurvivalEndlessResult(val record: Int, val newRecord: Boolean)
internal data class SurvivalSavedMode(val run: SurvivalRun?, val endlessRecord: Int?)

internal data class SurvivalRun(
    val id: String,
    val version: Int,
    val status: SurvivalStatus,
    val encounter: SurvivalEncounter,
    val heroHp: Double,
    val heroMaxHp: Double,
    val energy: Int,
    val maxEnergy: Int,
    val tokens: Int,
    val wins: Int,
    val answers: Int,
    val correct: Int,
    val rest: Boolean,
    val restRewards: SurvivalRestRewards?,
    val upgrades: List<SurvivalUpgrade>,
    val draft: SurvivalDraft?,
    val combat: SurvivalFight?,
    val question: SurvivalQuestion?,
    val reviewQuestion: Boolean,
    val feedback: SurvivalFeedback?,
    val openingUltimate: SurvivalTurnEvent? = null,
    val mode: SurvivalMode = SurvivalMode.JOURNEY,
    val endlessResult: SurvivalEndlessResult? = null,
)

internal data class SurvivalVocabularyWord(val word: Word, val senseId: String, val primary: Boolean, val saved: Boolean) {
    val key get() = "${word.id}/$senseId"
}
