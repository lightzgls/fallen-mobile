package com.fallen.data.game

import com.fallen.core.errors.LearningException
import com.fallen.domain.port.ActivityLog
import com.fallen.domain.port.SurvivalV4Repository
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.V4Status
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4RestChoice
import com.fallen.domain.model.V4IntentRead
import com.fallen.domain.model.V4Action
import com.fallen.domain.model.V4Encounter
import com.fallen.domain.model.V4Fight
import com.fallen.domain.model.V4ChargePreview
import com.fallen.domain.model.V4Seals
import com.fallen.domain.model.V4Upgrade
import com.fallen.domain.model.V4Synergy
import com.fallen.domain.model.V4Draft
import com.fallen.domain.model.V4RestRewards
import com.fallen.domain.model.V4Feedback
import com.fallen.domain.model.V4TurnEvent
import com.fallen.domain.model.V4Rewards
import com.fallen.domain.model.V4EndlessResult
import com.fallen.domain.model.V4SavedMode
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4VocabularyWord
import com.fallen.domain.model.SurvivalChallenge
import com.fallen.domain.model.SurvivalQuestion

/** Survival on the device: [engine] plays the turns, this reads its runs into the domain model. */
internal class LocalSurvivalRepository(
    private val engine: SurvivalEngine,
    private val activity: ActivityLog,
) : SurvivalV4Repository {
    override fun close() = engine.close()

    override suspend fun vocabulary(runId: String): List<V4VocabularyWord> = engine.vocabulary(runId)

    override suspend fun saved(mode: V4Mode): V4SavedMode {
        val run = engine.execute("resume", mode = mode)?.let(::decode)
        return V4SavedMode(run, engine.record.takeIf { mode == V4Mode.ENDLESS })
    }

    override suspend fun rewards(runId: String): V4Rewards? = engine.rewards(runId)

    override suspend fun start(mode: V4Mode): V4Run =
        decode(engine.execute("startSurvivalV4", mode = mode) ?: invalidResponse())

    override suspend fun begin(run: V4Run): V4Run = turn("beginSurvivalV4Encounter", run)

    override suspend fun upgrade(run: V4Run, id: String): V4Run =
        turn("chooseSurvivalV4Upgrade", run, mapOf("upgradeId" to id))

    override suspend fun reroll(run: V4Run): V4Run = turn("rerollSurvivalV4Draft", run)

    override suspend fun rest(run: V4Run, choice: V4RestChoice): V4Run =
        turn("chooseSurvivalV4Rest", run, mapOf("choice" to choice.name))

    override suspend fun action(run: V4Run, action: V4Action, canListen: Boolean): V4Run =
        turn("chooseSurvivalV4Action", run, mapOf("action" to action.name, "canListen" to canListen))

    override suspend fun fallbackListening(run: V4Run, questionId: String): V4Run =
        turn("fallbackSurvivalV4Listening", run, mapOf("questionId" to questionId))

    override suspend fun answer(run: V4Run, questionId: String, choice: Any): V4Run =
        turn("answerSurvivalV4", run, mapOf("questionId" to questionId, "choice" to choice))
            .also { activity.add(ActivityKind.SURVIVAL, 1) }

    private suspend fun turn(command: String, run: V4Run, input: Map<String, Any?> = emptyMap()): V4Run =
        decode(engine.execute(command, run, input) ?: invalidResponse())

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
