package com.fallen.data.game

import com.fallen.core.errors.LearningException
import com.fallen.domain.port.ActivityLog
import com.fallen.domain.port.SurvivalRepository
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.SurvivalStatus
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRestChoice
import com.fallen.domain.model.SurvivalIntentRead
import com.fallen.domain.model.SurvivalAction
import com.fallen.domain.model.SurvivalEncounter
import com.fallen.domain.model.SurvivalFight
import com.fallen.domain.model.SurvivalChargePreview
import com.fallen.domain.model.SurvivalSeals
import com.fallen.domain.model.SurvivalUpgrade
import com.fallen.domain.model.SurvivalSynergy
import com.fallen.domain.model.SurvivalDraft
import com.fallen.domain.model.SurvivalRestRewards
import com.fallen.domain.model.SurvivalFeedback
import com.fallen.domain.model.SurvivalTurnEvent
import com.fallen.domain.model.SurvivalRewards
import com.fallen.domain.model.SurvivalEndlessResult
import com.fallen.domain.model.SurvivalSavedMode
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalVocabularyWord
import com.fallen.domain.model.SurvivalChallenge
import com.fallen.domain.model.SurvivalQuestion

/** Survival on the device: [engine] plays the turns, this reads its runs into the domain model. */
internal class LocalSurvivalRepository(
    private val engine: SurvivalEngine,
    private val activity: ActivityLog,
) : SurvivalRepository {
    override fun close() = engine.close()

    override suspend fun vocabulary(runId: String): List<SurvivalVocabularyWord> = engine.vocabulary(runId)

    override suspend fun saved(mode: SurvivalMode): SurvivalSavedMode {
        val run = engine.execute("resume", mode = mode)?.let(::decode)
        return SurvivalSavedMode(run, engine.record.takeIf { mode == SurvivalMode.ENDLESS })
    }

    override suspend fun rewards(runId: String): SurvivalRewards? = engine.rewards(runId)

    override suspend fun start(mode: SurvivalMode): SurvivalRun =
        decode(engine.execute("startSurvival", mode = mode) ?: invalidResponse())

    override suspend fun begin(run: SurvivalRun): SurvivalRun = turn("beginSurvivalEncounter", run)

    override suspend fun upgrade(run: SurvivalRun, id: String): SurvivalRun =
        turn("chooseSurvivalUpgrade", run, mapOf("upgradeId" to id))

    override suspend fun reroll(run: SurvivalRun): SurvivalRun = turn("rerollSurvivalDraft", run)

    override suspend fun rest(run: SurvivalRun, choice: SurvivalRestChoice): SurvivalRun =
        turn("chooseSurvivalRest", run, mapOf("choice" to choice.name))

    override suspend fun action(run: SurvivalRun, action: SurvivalAction, canListen: Boolean): SurvivalRun =
        turn("chooseSurvivalAction", run, mapOf("action" to action.name, "canListen" to canListen))

    override suspend fun fallbackListening(run: SurvivalRun, questionId: String): SurvivalRun =
        turn("fallbackSurvivalListening", run, mapOf("questionId" to questionId))

    override suspend fun answer(run: SurvivalRun, questionId: String, choice: Any): SurvivalRun =
        turn("answerSurvival", run, mapOf("questionId" to questionId, "choice" to choice))
            .also { activity.add(ActivityKind.SURVIVAL, 1) }

    private suspend fun turn(command: String, run: SurvivalRun, input: Map<String, Any?> = emptyMap()): SurvivalRun =
        decode(engine.execute(command, run, input) ?: invalidResponse())

    private fun decode(row: Map<String, Any?>): SurvivalRun {
        val status = SurvivalStatus.entries.find { it.name == row["status"] } ?: invalidResponse()
        val encounter = row["encounter"].asMap()
        val fight = row["combat"]?.asMap()?.let {
            val action = it["action"] as? String
            SurvivalFight(
                it.number("enemyHp"), it.number("enemyMaxHp"), it.number("enemyShieldHp"),
                (it["heroShieldHp"] as? Number)?.toDouble() ?: 0.0, it.text("intent"),
                (it["intentAmount"] as? Number)?.toDouble(), SurvivalAction.entries.firstOrNull { entry -> entry.name == action },
                it.flag("guardAvailable"),
                (it["intentDamage"] as? Number)?.toDouble(), (it["guardedDamage"] as? Number)?.toDouble(),
                it["chargePreview"]?.asMap()?.let { preview ->
                    SurvivalChargePreview(preview.number("damage"), preview.number("guardedDamage"))
                },
                (it["guardCost"] as? Number)?.toInt(),
                it.nonnegativeCount("burnStacks"), it.nonnegativeCount("burnTurns"), it.nonnegativeCount("cloneCopies"),
                SurvivalIntentRead.entries.firstOrNull { state -> state.name == it["intentRead"] },
                it["seals"]?.asMap()?.let { seals ->
                    SurvivalSeals(seals.flag("war"), seals.flag("guard"), seals.flag("wisdom"), seals.flag("used"))
                },
                (it["attackEnergyGain"] as? Number)?.toInt(),
                (it["guardEnergyGain"] as? Number)?.toInt(),
            )
        }
        return SurvivalRun(
            row.text("id"), row.integer("version"), status,
            SurvivalEncounter(encounter.integer("number"), encounter.integer("stage"), encounter.text("enemy"), encounter.text("background")),
            row.number("heroHp"), row.number("heroMaxHp"), row.integer("energy"), row.integer("maxEnergy"),
            row.integer("tokens"), row.integer("wins"), row.integer("answers"), row.integer("correct"), row.flag("rest"),
            row["restRewards"]?.asMap()?.let { rewards ->
                SurvivalRestRewards(rewards.number("healedHp"), rewards.integer("ticketsAfter"), rewards.integer("maxTickets"))
            },
            (row["upgrades"] as? List<*>).orEmpty().map(::upgrade),
            row["draft"]?.asMap()?.let { draft ->
                SurvivalDraft(draft.text("quality") == "HIGH", draft.items("options").map(::upgrade),
                    draft["background"] as? String, draft["canReroll"] as? Boolean ?: true)
            },
            fight, row["question"]?.asMap()?.let(::question), row["question"].asMap()["review"] == true,
            row["feedback"]?.asMap()?.let(::feedback),
            row["openingUltimate"]?.asMap()?.let(::turnEvent),
            if (row["mode"] == "ENDLESS") SurvivalMode.ENDLESS else SurvivalMode.JOURNEY,
            row["endlessResult"]?.asMap()?.let { SurvivalEndlessResult(it.integer("record"), it.flag("newRecord")) },
        )
    }

    private fun upgrade(value: Any?): SurvivalUpgrade {
        val option = value.asMap()
        val id = option.text("id")
        return SurvivalUpgrade(
            id, option["title"] as? String ?: id, option.integer("level"),
            option["rarity"] as? String, option["description"] as? String,
            (option["synergies"] as? List<*>).orEmpty().map { value ->
                val synergy = value.asMap()
                SurvivalSynergy(synergy.text("title"), synergy.text("effect"))
            },
        )
    }

    private fun feedback(row: Map<String, Any?>): SurvivalFeedback {
        val events = (row["events"] as? List<*>).orEmpty().mapNotNull { turnEvent(it.asMap()) }
        return SurvivalFeedback(row.flag("correct"), row.text("solution"), events)
    }

    private fun turnEvent(event: Map<String, Any?>): SurvivalTurnEvent? {
        val type = event["type"] as? String ?: return null
        val amountKey = when (type) {
            "EnemyIntentResolve" -> "change"
            "BlockSuccess" -> "preventedDamage"
            else -> "amount"
        }
        return SurvivalTurnEvent(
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
