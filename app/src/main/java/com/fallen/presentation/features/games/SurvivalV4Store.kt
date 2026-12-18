package com.fallen.presentation.features.games

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.data.remote.callable.uncertainCallableWrites
import java.util.UUID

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

internal val V4Run.positionLabel: String
    get() = if (mode == V4Mode.ENDLESS) "Ải ${encounter.stage} · Trận ${encounter.number}"
        else "Ải ${encounter.stage} · Trận ${encounter.number}/12"

internal val V4Run.scoreLabel: String
    get() = if (mode == V4Mode.ENDLESS) "${wins} trận đã vượt" else "${wins}/12 trận thắng"

internal class SurvivalV4Store(
    private val callable: LearningCallable,
    private val journal: SurvivalWriteJournal,
    private val offline: OfflineEndless? = null,
) {
    /** True when new runs and saved-run reads go to the device instead of Firebase. */
    var localMode = false
    private val receipts = CommandReceipts(callable)

    suspend fun vocabulary(runId: String): List<V4VocabularyWord> =
        if (runId.startsWith("offline-")) checkNotNull(offline).vocabulary(runId)
        else decodeV4Vocabulary(callable.call("getSurvivalV4Vocabulary", mapOf("runId" to runId)))

    suspend fun prepareVocabulary(runId: String, interests: List<String>, level: String, recentQueries: List<String>) {
        if (runId.startsWith("offline-")) return
        val request = mapOf("runId" to runId, "interestTopicIds" to interests, "cefrLevel" to level)
        val queries = recentQueries.take(12)
        try {
            callable.call(
                "prepareSurvivalV4Vocabulary",
                if (queries.isEmpty()) request else request + ("recentQueries" to queries),
            )
        } catch (failure: LearningException) {
            // Older backend versions reject additional fields in the refill request.
            if (queries.isEmpty() || failure.code != "VALIDATION_FAILED") throw failure
            callable.call("prepareSurvivalV4Vocabulary", request)
        }
    }

    suspend fun latest(mode: V4Mode = V4Mode.JOURNEY): V4Run? = latestMode(mode).run

    suspend fun latestMode(mode: V4Mode): V4SavedMode {
        if (localMode && offline != null) {
            val run = offline.execute("resume", mode = mode)?.let(::decode)
            return V4SavedMode(run, offline.record.takeIf { mode == V4Mode.ENDLESS })
        }
        val response = callable.call("getSurvivalV4", mode.request())
        if ("run" !in response) invalidResponse()
        val run = response["run"]?.let { decode(it.asMap()) }
        val record = (response["endlessRecord"] as? Number)?.toInt()
        return V4SavedMode(run, record)
    }

    suspend fun summary(runId: String): V4Summary {
        if (runId.startsWith("offline-")) return checkNotNull(offline).summary(runId)
        val response = callable.call("getSurvivalV4Summary", mapOf("runId" to runId))
        val words = response.items("words").map { value ->
            val word = value.asMap()
            val incorrect = word.integer("incorrect")
            V4Practice(
                word.text("spelling"), word.text("meaning"), word.integer("correct"), incorrect,
                (word["needsReview"] as? Boolean) ?: (incorrect > 0),
                word["example"] as? String,
            )
        }
        val rewards = response["rewards"]?.asMap()?.let {
            V4Rewards(it.flag("firstBossDefeated"))
        }
        return V4Summary(words, response["bossDefeated"] == true, rewards)
    }

    suspend fun recover(mode: V4Mode): V4SavedMode {
        if (localMode) return latestMode(mode)
        val pending = journal.pending()
        try {
            if (pending != null) resolve(pending, recovering = true)
        } catch (error: LearningException) {
            if (error.code !in setOf("CONFLICT", "COMMAND_REUSED", "EMPTY_SOURCE")) throw error
        }
        return latestMode(mode)
    }

    suspend fun start(mode: V4Mode = V4Mode.JOURNEY): V4Run =
        submit("startSurvivalV4", input = mode.request())

    suspend fun restart(run: V4Run): V4Run = submit("startSurvivalV4", run, run.mode.request())

    private fun V4Mode.request(): Map<String, Any?> =
        if (this == V4Mode.ENDLESS) mapOf("mode" to name) else emptyMap()

    suspend fun begin(run: V4Run): V4Run = submit("beginSurvivalV4Encounter", run)

    suspend fun upgrade(run: V4Run, id: String): V4Run =
        submit("chooseSurvivalV4Upgrade", run, mapOf("upgradeId" to id))

    suspend fun reroll(run: V4Run): V4Run = submit("rerollSurvivalV4Draft", run)

    suspend fun rest(run: V4Run, choice: V4RestChoice): V4Run =
        submit("chooseSurvivalV4Rest", run, mapOf("choice" to choice.name))

    suspend fun action(run: V4Run, action: V4Action, canListen: Boolean, lookedUpWordIds: List<String>): V4Run =
        submit(
            "chooseSurvivalV4Action",
            run,
            mapOf("action" to action.name, "canListen" to canListen, "lookedUpWordIds" to lookedUpWordIds),
        )

    suspend fun fallbackListening(run: V4Run, questionId: String): V4Run =
        submit("fallbackSurvivalV4Listening", run, mapOf("questionId" to questionId))

    suspend fun answer(run: V4Run, questionId: String, choice: Any, responseMs: Int?): V4Run =
        submit("answerSurvivalV4", run, buildMap {
            put("questionId", questionId)
            put("choice", choice)
            if (responseMs != null) put("responseMs", responseMs)
        })

    private suspend fun submit(name: String, run: V4Run? = null, input: Map<String, Any?> = emptyMap()): V4Run {
        if (run?.id?.startsWith("offline-") == true || (localMode && name == "startSurvivalV4")) {
            val result = checkNotNull(offline).execute(name, run, input)
            return decode(result ?: invalidResponse())
        }
        val version = run?.let { mapOf("runId" to it.id, "expectedVersion" to it.version) }.orEmpty()
        val pending = SurvivalWrite(name, UUID.randomUUID().toString(), version + input)
        journal.save(pending, requireEmpty = true)
        return resolve(pending, recovering = false)
    }

    private suspend fun resolve(pending: SurvivalWrite, recovering: Boolean): V4Run {
        try {
            val reply = if (recovering) receipts.recover(pending.name, pending.id, pending.request, "commandId")
                else receipts.submit(pending.name, pending.id, pending.request, "commandId")
            val run = decode(reply)
            journal.clear(pending.id)
            return run
        } catch (error: LearningException) {
            if (error.code !in uncertainCallableWrites) journal.clear(pending.id)
            throw error
        }
    }

    private fun decode(row: Map<String, Any?>): V4Run {
        val status = V4Status.entries.find { it.name == row["status"] } ?: invalidResponse()
        val encounter = row["encounter"].asMap()
        val fight = row["combat"]?.asMap()?.let {
            val action = it["action"] as? String
            V4Fight(
                it.number("enemyHp"), it.number("enemyMaxHp"), it.number("enemyShieldHp"),
                (it["heroShieldHp"] as? Number)?.toDouble() ?: 0.0, it.text("intent"),
                (it["intentAmount"] as? Number)?.toDouble(), V4Action.entries.firstOrNull { entry -> entry.name == action },
                it.flag("guardAvailable"),
                (it["intentDamage"] as? Number)?.toDouble(), (it["guardedDamage"] as? Number)?.toDouble(),
                it["chargePreview"]?.asMap()?.let { preview ->
                    V4ChargePreview(preview.number("damage"), preview.number("guardedDamage"))
                },
                (it["guardCost"] as? Number)?.toInt(),
                it.nonnegativeCount("burnStacks"), it.nonnegativeCount("burnTurns"), it.nonnegativeCount("cloneCopies"),
                V4IntentRead.entries.firstOrNull { state -> state.name == it["intentRead"] },
                it["seals"]?.asMap()?.let { seals ->
                    V4Seals(seals.flag("war"), seals.flag("guard"), seals.flag("wisdom"), seals.flag("used"))
                },
                (it["attackEnergyGain"] as? Number)?.toInt(),
                (it["guardEnergyGain"] as? Number)?.toInt(),
            )
        }
        return V4Run(
            row.text("id"), row.integer("version"), status,
            V4Encounter(encounter.integer("number"), encounter.integer("stage"), encounter.text("enemy"), encounter.text("background")),
            row.number("heroHp"), row.number("heroMaxHp"), row.integer("energy"), row.integer("maxEnergy"),
            row.integer("tokens"), row.integer("wins"), row.integer("answers"), row.integer("correct"), row.flag("rest"),
            row["restRewards"]?.asMap()?.let { rewards ->
                V4RestRewards(rewards.number("healedHp"), rewards.integer("ticketsAfter"), rewards.integer("maxTickets"))
            },
            (row["upgrades"] as? List<*>).orEmpty().map(::upgrade),
            row["draft"]?.asMap()?.let { draft ->
                V4Draft(draft.text("quality") == "HIGH", draft.items("options").map(::upgrade),
                    draft["background"] as? String, draft["canReroll"] as? Boolean ?: true)
            },
            fight, row["question"]?.asMap()?.let(::question), row["question"].asMap()["review"] == true,
            row["feedback"]?.asMap()?.let(::feedback),
            row["openingUltimate"]?.asMap()?.let(::turnEvent),
            if (row["mode"] == "ENDLESS") V4Mode.ENDLESS else V4Mode.JOURNEY,
            row["endlessResult"]?.asMap()?.let { V4EndlessResult(it.integer("record"), it.flag("newRecord")) },
        )
    }

    private fun upgrade(value: Any?): V4Upgrade {
        val option = value.asMap()
        val id = option.text("id")
        return V4Upgrade(
            id, option["title"] as? String ?: id, option.integer("level"),
            option["rarity"] as? String, option["description"] as? String,
            (option["synergies"] as? List<*>).orEmpty().map { value ->
                val synergy = value.asMap()
                V4Synergy(synergy.text("title"), synergy.text("effect"))
            },
        )
    }

    private fun feedback(row: Map<String, Any?>): V4Feedback {
        val events = (row["events"] as? List<*>).orEmpty().mapNotNull { turnEvent(it.asMap()) }
        return V4Feedback(row.flag("correct"), row.text("solution"), events)
    }

    private fun turnEvent(event: Map<String, Any?>): V4TurnEvent? {
        val type = event["type"] as? String ?: return null
        val amountKey = when (type) {
            "EnemyIntentResolve" -> "change"
            "BlockSuccess" -> "preventedDamage"
            else -> "amount"
        }
        return V4TurnEvent(
            type, event["kind"] as? String, event["upgradeId"] as? String,
            (event[amountKey] as? Number)?.toDouble() ?: 0.0,
            (event["damage"] as? Number)?.toDouble() ?: 0.0,
            (event["shieldDamage"] as? Number)?.toDouble() ?: 0.0,
        )
    }

    private fun question(row: Map<String, Any?>): SurvivalQuestion {
        val kind = row.text("kind")
        val challenge = when (kind) {
            "MEANING", "WORD" -> null
            "BLANK" -> SurvivalChallenge.BLANK
            "SPELLING" -> SurvivalChallenge.SPELLING
            "SYNONYM" -> SurvivalChallenge.SYNONYM
            "LISTEN" -> SurvivalChallenge.LISTEN
            else -> invalidResponse()
        }
        return SurvivalQuestion(
            id = row.text("id"),
            direction = if (kind == "MEANING") "MEANING" else "WORD",
            prompt = row.text("prompt"),
            options = row.items("options").map { it as? String ?: invalidResponse() },
            challenge = challenge,
            letters = row.items("letters").map { it as? String ?: invalidResponse() },
            audioText = if (challenge == SurvivalChallenge.LISTEN) row.text("audioText") else null,
            clue = row["clue"] as? String,
        )
    }

    private fun Map<String, Any?>.text(key: String) = this[key] as? String ?: invalidResponse()
    private fun Map<String, Any?>.number(key: String) = (this[key] as? Number)?.toDouble() ?: invalidResponse()
    private fun Map<String, Any?>.integer(key: String) = number(key).toInt()
    private fun Map<String, Any?>.nonnegativeCount(key: String) = ((this[key] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
    private fun Map<String, Any?>.flag(key: String) = this[key] as? Boolean ?: invalidResponse()
    private fun Map<String, Any?>.items(key: String) = this[key] as? List<*> ?: invalidResponse()
    private fun invalidResponse(): Nothing = throw LearningException("INVALID_RESPONSE")
}
