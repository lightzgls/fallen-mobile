package com.fallen.data.game

import android.content.Context
import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.model.*
import com.fallen.domain.port.GameRepository
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.port.LearningStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** Guest rounds are graded and committed on-device, without account or server requests. */
internal class LocalGameRepository(context: Context, private val learning: LearningStore, preferenceName: String = "guest_games") : GameRepository {
    private val prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private val mutex = Mutex()
    override suspend fun decks() = learning.decks()
    private suspend fun words(deck: Deck?): List<Word> = learning.source(StudySource(deck?.id, deck?.revisionId)).words
        .filter { it.spelling.isNotBlank() && it.meanings.firstOrNull()?.text?.isNotBlank() == true }
        .distinctBy { normalize(it.meanings.first().text) }
    override suspend fun preview(deck: Deck?) = words(deck).take(2)
    override suspend fun eligible(mode: GameMode, deck: Deck?) = words(deck).size

    override suspend fun start(id: String, mode: GameMode, deck: Deck?, voice: SpeechConfiguration?): GameSession = mutex.withLock {
        val fingerprint = "$mode:${deck?.id}:${deck?.revisionId}"
        replay(id, "start", fingerprint)?.let { return@withLock decode(it) }
        if (mode == GameMode.LISTEN_AND_TYPE && voice == null) throw LearningException("TTS_UNAVAILABLE")
        val pool = words(deck).shuffled()
        if (pool.size < if (mode == GameMode.MATCH_MEANINGS) 5 else 1) throw LearningException("INSUFFICIENT_GAME_SOURCE")
        val state = JSONObject().put("id", "guest-game-${UUID.randomUUID()}").put("mode", mode.name).put("version", 1)
            .put("pool", JSONArray().apply { pool.forEach { put(LocalLearningCodec.word(it)) } }).put("offset", 0).put("order", 0)
            .put("correct", 0).put("incorrect", 0).put("unanswered", 0).put("streak", 0).put("best", 0).put("saved", false).put("ended", false)
        round(state)
        commit(id, "start", fingerprint, state)
        decode(state)
    }

    override suspend fun next(id: String, game: GameSession, voice: SpeechConfiguration?): GameSession = mutex.withLock {
        replay(id, "next", "${game.id}:${game.version}")?.let { return@withLock decode(it) }
        val state = read(game)
        if (!state.getBoolean("saved")) throw LearningException("CONFLICT")
        round(state)
        state.put("version", game.version + 1)
        commit(id, "next", "${game.id}:${game.version}", state)
        decode(state)
    }

    override suspend fun save(id: String, game: GameSession, reason: String, first: List<Map<String, Any?>>, completion: List<Map<String, Any?>>): GameSession = mutex.withLock {
        val fingerprint = JSONObject().put("session", game.id).put("version", game.version).put("reason", reason).put("first", JSONArray(first)).put("completion", JSONArray(completion)).toString()
        replay(id, "save", fingerprint)?.let { return@withLock decode(it) }
        val state = read(game)
        if (state.getBoolean("saved")) throw LearningException("CONFLICT")
        val questions = decode(state).round.questions.associateBy { it.id }
        val seen = mutableSetOf<String>()
        var correct = 0
        var incorrect = 0
        var streak = state.getInt("streak")
        var best = state.getInt("best")
        for (row in first.sortedBy { (it["firstOrder"] as? Number)?.toInt() ?: Int.MAX_VALUE }) {
            val answer = row["answer"] as? Map<*, *> ?: throw LearningException("VALIDATION_FAILED")
            val questionId = answer["questionId"] as? String ?: throw LearningException("VALIDATION_FAILED")
            val question = questions[questionId] ?: throw LearningException("VALIDATION_FAILED")
            if (!seen.add(questionId)) throw LearningException("VALIDATION_FAILED")
            val hit = if (state.getString("mode") == GameMode.MATCH_MEANINGS.name) answer["selectedMeaningId"] == question.meaningId
                else normalize(answer["typedAnswer"] as? String ?: "") == normalize(question.spelling)
            if (hit && (row["hintLevel"] as? Number)?.toInt() == 0) { correct++; streak++ } else { incorrect++; streak = 0 }
            best = maxOf(best, streak)
        }
        state.put("correct", state.getInt("correct") + correct).put("incorrect", state.getInt("incorrect") + incorrect)
            .put("unanswered", state.getInt("unanswered") + questions.size - seen.size).put("streak", streak).put("best", best)
            .put("saved", true).put("version", game.version + 1)
        commit(id, "save", fingerprint, state)
        decode(state)
    }

    override suspend fun end(id: String, game: GameSession, cancelRound: Boolean): GameResult = mutex.withLock {
        val fingerprint = "${game.id}:${game.version}:$cancelRound"
        replay(id, "end", fingerprint)?.let { return@withLock result(it) }
        val state = read(game)
        if (!state.getBoolean("saved")) state.put("unanswered", state.getInt("unanswered") + state.getJSONArray("questions").length())
        state.put("ended", true).put("version", game.version + 1)
        commit(id, "end", fingerprint, state)
        result(state)
    }

    private fun round(state: JSONObject) {
        val pool = state.getJSONArray("pool")
        val offset = state.getInt("offset")
        val size = if (state.getString("mode") == GameMode.MATCH_MEANINGS.name) 5 else 1
        if (pool.length() - offset < size) throw LearningException("SOURCE_EXHAUSTED")
        val order = state.getInt("order") + 1
        state.put("order", order).put("offset", offset + size).put("saved", false)
        state.put("questions", JSONArray().apply { for (i in offset until offset + size) {
            val word = LocalLearningCodec.readWord(pool.getJSONObject(i))
            put(JSONObject().put("id", "q-$order-$i").put("word", LocalLearningCodec.word(word)))
        } })
    }
    private fun decode(state: JSONObject): GameSession {
        val questions = state.getJSONArray("questions")
        return GameSession(state.getString("id"), state.getInt("version"), GameRound("round-${state.getInt("order")}", state.getInt("order"),
            (0 until questions.length()).map { i ->
                val item = questions.getJSONObject(i)
                val word = LocalLearningCodec.readWord(item.getJSONObject("word"))
                val meaning = word.meanings.first()
                GameQuestion(
                    item.getString("id"), word.spelling, emptyList(), meaning.id, meaning.text, null,
                    meaning.partOfSpeech, examples = meaning.gameExamples(),
                )
            }), state.getInt("best"))
    }
    private fun result(state: JSONObject): GameResult {
        val correct = state.getInt("correct")
        val incorrect = state.getInt("incorrect")
        return GameResult(correct, incorrect, state.getInt("unanswered"), state.getInt("best"), if (correct + incorrect == 0) null else correct * 100 / (correct + incorrect), correct + incorrect)
    }
    private fun read(game: GameSession): JSONObject {
        val state = JSONObject(prefs.getString(game.id, null) ?: throw LearningException("NOT_FOUND"))
        if (state.getInt("version") != game.version || state.getBoolean("ended")) throw LearningException("CONFLICT")
        return state
    }
    private fun replay(id: String, kind: String, fingerprint: String): JSONObject? {
        val cached = prefs.getString("command:$id", null)?.let(::JSONObject) ?: return null
        if (cached.getString("kind") != kind || cached.getString("request") != fingerprint) throw LearningException("CONFLICT")
        return cached.getJSONObject("state")
    }
    private fun commit(id: String, kind: String, fingerprint: String, state: JSONObject) {
        check(prefs.edit().putString(state.getString("id"), state.toString()).putString("command:$id", JSONObject().put("kind", kind).put("request", fingerprint).put("state", state).toString()).commit())
    }
    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).trim().replace(Regex("[\\s\\p{Z}]+"), " ").lowercase(Locale.ENGLISH)
}
