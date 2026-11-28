package com.fallen.presentation.features.games

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.asMap
import com.fallen.data.remote.callable.uncertainCallableWrites
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.model.Deck
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal data class SurvivalEligibility(val count: Int, val required: Int, val leaves: Int, val journey: SurvivalJourney?)
internal enum class SurvivalReplay { WAVE, STAGE }
internal data class SurvivalJourney(
    val unlocked: Int,
    val stages: Int,
    val retryWave: Int? = null,
    val objective: String? = null,
    val goalMet: Boolean = false,
)
internal enum class SurvivalChallenge { BLANK, LISTEN, SPELLING, SYNONYM }
internal enum class SurvivalSkill { BASIC, FIRE, GUARD, MEND }
internal enum class SurvivalCommand { ATTACK, GUARD, SKILL }
internal enum class SurvivalIntent { CHARGE, LEAF, WARD, BREATH, FRENZY }
internal data class SurvivalCombat(
    val energy: Int,
    val maxEnergy: Int,
    val cooldown: Int,
    val guardCost: Int,
    val skillCost: Int,
    val intent: SurvivalIntent,
    val skillUses: Int,
) {
    fun allows(command: SurvivalCommand, kit: SurvivalKit?) = when (command) {
        SurvivalCommand.ATTACK -> true
        SurvivalCommand.GUARD -> energy >= guardCost
        SurvivalCommand.SKILL -> kit != null && kit.skill != SurvivalSkill.BASIC && cooldown == 0 && energy >= skillCost
    }
}
internal data class SurvivalKit(
    val skill: SurvivalSkill,
    val skillUsed: Boolean,
    val leafUsed: Boolean,
    val leaves: Int,
    val earnedLeaves: Int,
)
internal data class SurvivalQuestion(
    val id: String,
    val direction: String,
    val prompt: String,
    val options: List<String>,
    val challenge: SurvivalChallenge? = null,
    val letters: List<String> = emptyList(),
    val audioText: String? = null,
    val clue: String? = null,
)
internal data class SurvivalWord(val id: String, val spelling: String, val meaning: String, val example: String? = null)
internal enum class SurvivalStatus { ACTIVE, WON, LOST, STOPPED, REVIEWED }
internal data class SurvivalSession(
    val id: String,
    val version: Int,
    val status: SurvivalStatus,
    val health: Int,
    val round: Int,
    val xp: Int,
    val streak: Int,
    val correct: Int,
    val incorrect: Int,
    val bestStreak: Int,
    val practiced: Int,
    val enemyHealth: Int,
    val question: SurvivalQuestion?,
    val missed: List<SurvivalWord>,
    val remainingWords: Int,
    val reviewSize: Int,
    val stage: Int,
    val sourceSize: Int,
    val seenCount: Int,
    val activityDay: LocalDate?,
    val bossCombo: Int? = null,
    val kit: SurvivalKit? = null,
    val combat: SurvivalCombat? = null,
    val correctWords: List<SurvivalWord> = emptyList(),
    val journey: SurvivalJourney? = null,
)
internal data class SurvivalFeedback(
    val selected: Int,
    val correct: Boolean,
    val correctIndex: Int,
    val healed: Boolean,
    val answer: String,
    val bossBonus: Int = 0,
    val damage: Int = 0,
    val skillTriggered: SurvivalSkill? = null,
    val intent: SurvivalIntent? = null,
    val blocked: Boolean = false,
    val healthLost: Int? = null,
    val energyLost: Int = 0,
    val explanation: SurvivalWord? = null,
    val relaxedSave: Boolean = false,
)
internal data class SurvivalAnswer(val game: SurvivalSession, val feedback: SurvivalFeedback)

internal class SurvivalStore(private val learning: FirebaseLearningStore, private val journal: SurvivalWriteJournal? = null) {
    private val callable = learning.callable
    private val receipts = CommandReceipts(callable)

    suspend fun decks(): List<Deck> = learning.decks()

    suspend fun eligibility(deck: Deck?): SurvivalEligibility {
        val request = source(deck) + mapOf("includeLoot" to true, "includeJourney" to true)
        val data = callable.call("getEligibleSurvivalSource", request)
        return SurvivalEligibility(data.number("count"), data.number("required"), (data["leaves"] as? Number)?.toInt() ?: 0, data["journey"]?.let(::journey))
    }

    suspend fun start(
        id: String,
        deck: Deck?,
        challengeMode: String? = null,
        skill: SurvivalSkill? = null,
        stage: Int? = null,
        relaxed: Boolean = false,
    ): SurvivalSession {
        val request = source(deck).toMutableMap()
        if (challengeMode != null) request["challengeMode"] = challengeMode
        if (skill != null) request["skill"] = skill.name
        if (stage != null) request["stage"] = stage
        if (relaxed) request["relaxed"] = true
        request["tactical"] = true
        return write("startSurvival", id, request, ::session)
    }

    suspend fun get(id: String): SurvivalSession =
        session(callable.call("getSurvival", mapOf("sessionId" to id)))

    suspend fun latest(): SurvivalSession? = callable.call("getLatestSurvival", emptyMap())["game"]
        ?.let { session(it.asMap()) }

    suspend fun recoverPending(): SurvivalSession? {
        val pending = journal?.pending() ?: return null
        return try {
            write(pending.name, pending.id, pending.request) { data ->
                session(if (pending.name == "answerSurvival") data["game"].asMap() else data)
            }
        } catch (failure: LearningException) {
            if (failure.code in setOf("CONFLICT", "LEAF_UNAVAILABLE", "COMMAND_REUSED")) latest()
            else throw failure
        }
    }

    suspend fun answer(
        id: String,
        game: SurvivalSession,
        question: SurvivalQuestion,
        choice: Int? = null,
        spelled: String? = null,
        action: SurvivalCommand = SurvivalCommand.ATTACK,
    ): SurvivalAnswer {
        val answer = if (choice == null) mapOf("typedAnswer" to requireNotNull(spelled)) else mapOf("choice" to choice)
        val request = version(game) + ("questionId" to question.id) + answer
        val command = if (game.combat == null) request else request + ("action" to action.name)
        return write("answerSurvival", id, command) { data ->
            val feedback = data["feedback"].asMap()
            val correct = feedback.boolean("correct")
            SurvivalAnswer(session(data["game"].asMap()), SurvivalFeedback(
                choice ?: -1, correct, feedback.number("correctIndex"),
                feedback.boolean("healed"), feedback.text("answer"),
                (feedback["bossBonus"] as? Number)?.toInt() ?: 0,
                (feedback["damage"] as? Number)?.toInt() ?: if (correct) 20 else 0,
                feedback["skillTriggered"]?.let(::skill),
                feedback["intent"]?.let(::intent), feedback["blocked"] == true,
                (feedback["healthLost"] as? Number)?.toInt(),
                (feedback["energyLost"] as? Number)?.toInt() ?: 0,
                feedback["explanation"]?.let(::word),
                feedback["relaxedSave"] == true,
            ))
        }
    }

    suspend fun stop(id: String, game: SurvivalSession): SurvivalSession =
        write("stopSurvival", id, version(game), ::session)

    suspend fun continueGame(id: String, game: SurvivalSession, review: Boolean, skill: SurvivalSkill?, replay: SurvivalReplay?): SurvivalSession {
        val request = (version(game) + ("review" to review)).toMutableMap()
        if (skill != null) request["skill"] = skill.name
        if (replay != null) request["replay"] = replay.name
        return write("continueSurvival", id, request, ::session)
    }

    suspend fun useLeaf(id: String, game: SurvivalSession): SurvivalSession =
        write("useSurvivalLeaf", id, version(game), ::session)

    private suspend fun <T> write(name: String, id: String, request: Map<String, Any?>, decode: (Map<String, Any?>) -> T): T {
        journal?.save(SurvivalWrite(name, id, request))
        return try {
            val response = decode(receipts.submit(name, id, request, "commandId"))
            journal?.clear(id)
            response
        } catch (failure: LearningException) {
            if (failure.code !in uncertainCallableWrites) journal?.clear(id)
            throw failure
        }
    }

    private fun version(game: SurvivalSession) = mapOf("sessionId" to game.id, "expectedVersion" to game.version)

    private fun source(deck: Deck?): Map<String, Any?> {
        val details = if (deck == null) {
            mapOf("sourceType" to "PERSONAL_VOCABULARY")
        } else {
            mapOf("sourceType" to "SYSTEM_DECK", "wordSetId" to deck.id, "revisionId" to deck.revisionId)
        }
        return mapOf("source" to details)
    }

    private fun session(data: Map<String, Any?>): SurvivalSession {
        val status = SurvivalStatus.entries.find { it.name == data["status"] }
            ?: throw LearningException("INVALID_RESPONSE")
        val question = data["question"]?.asMap()?.let { row ->
            val challenge = row["challenge"]?.let { kind ->
                SurvivalChallenge.entries.find { it.name == kind } ?: throw LearningException("INVALID_RESPONSE")
            }
            val options = row["options"].strings()
            val letters = row["letters"].strings()
            if (challenge == SurvivalChallenge.SPELLING && letters.size !in 3..12 ||
                challenge != SurvivalChallenge.SPELLING && options.size != 4
            ) throw LearningException("INVALID_RESPONSE")
            val audio = if (challenge == SurvivalChallenge.LISTEN) row.text("audioText") else null
            SurvivalQuestion(
                row.text("id"), row.text("direction"), row.text("prompt"), options,
                challenge, letters, audio, row["clue"] as? String,
            )
        }
        if ((status == SurvivalStatus.ACTIVE) != (question != null)) throw LearningException("INVALID_RESPONSE")
        val missed = (data["missed"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")).map(::word)
        val kit = data["kit"]?.asMap()?.let {
            SurvivalKit(skill(it["skill"]), it.boolean("skillUsed"), it.boolean("leafUsed"), it.number("leaves"), it.number("earnedLeaves"))
        }
        val combat = data["combat"]?.asMap()?.let {
            SurvivalCombat(
                it.number("energy"), it.number("maxEnergy"), it.number("cooldown"), it.number("guardCost"),
                it.number("skillCost"), intent(it["intent"]), (it["skillUses"] as? Number)?.toInt() ?: 0,
            )
        }
        return SurvivalSession(
            data.text("id"), data.number("version"), status, data.number("health"), data.number("round"),
            data.number("xp"), data.number("streak"), data.number("correct"), data.number("incorrect"),
            data.number("bestStreak"), data.number("practiced"), data.number("enemyHealth"), question, missed,
            (data["remainingWords"] as? Number)?.toInt() ?: 0, (data["reviewSize"] as? Number)?.toInt() ?: 0,
            (data["stage"] as? Number)?.toInt() ?: 1,
            (data["sourceSize"] as? Number)?.toInt() ?: 0,
            (data["seenCount"] as? Number)?.toInt() ?: 0,
            activityDay(data["activityDay"]),
            (data["bossCombo"] as? Number)?.toInt(),
            kit,
            combat,
            (data["correctWords"] as? List<*>)?.map(::word).orEmpty(),
            data["journey"]?.let(::journey),
        )
    }

    private fun word(value: Any?): SurvivalWord {
        val row = value.asMap()
        return SurvivalWord(row.text("id"), row.text("spelling"), row.text("meaning"), row["example"] as? String)
    }

    private fun journey(value: Any?): SurvivalJourney {
        val row = value.asMap()
        return SurvivalJourney(
            row.number("unlocked"), row.number("stages"), (row["retryWave"] as? Number)?.toInt(),
            row["objective"] as? String, row["goalMet"] == true,
        )
    }

    private fun skill(value: Any?) = SurvivalSkill.entries.firstOrNull { it.name == value }
        ?: throw LearningException("INVALID_RESPONSE")

    private fun intent(value: Any?) = SurvivalIntent.entries.firstOrNull { it.name == value }
        ?: throw LearningException("INVALID_RESPONSE")

    private fun Any?.strings() = (this as? List<*>)?.filterIsInstance<String>().orEmpty()
    private fun activityDay(value: Any?): LocalDate? {
        if (value == null) return null
        val day = value as? String ?: throw LearningException("INVALID_RESPONSE")
        return try {
            LocalDate.parse(day)
        } catch (_: DateTimeParseException) {
            throw LearningException("INVALID_RESPONSE")
        }
    }

    private fun Map<String, Any?>.text(key: String) = this[key] as? String ?: throw LearningException("INVALID_RESPONSE")
    private fun Map<String, Any?>.number(key: String) = (this[key] as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
    private fun Map<String, Any?>.boolean(key: String) = this[key] as? Boolean ?: throw LearningException("INVALID_RESPONSE")
}
