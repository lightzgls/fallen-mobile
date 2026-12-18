package com.fallen.data.remote

import com.fallen.BuildConfig
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.asMap
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.domain.model.ChatAck
import com.fallen.domain.model.Deck
import com.fallen.domain.model.ChatHistory
import com.fallen.domain.model.ChatPair
import com.fallen.domain.model.ChatReply
import com.fallen.domain.model.ChatSession
import com.fallen.domain.model.ChatSummary
import com.fallen.domain.model.ChatTopic
import com.fallen.domain.model.ChatWords
import com.fallen.domain.port.ChatRepository
import org.json.JSONObject
import java.net.URI

/** Conversation practice through the backend callables. */
internal class FirebaseChatRepository(private val learning: FirebaseLearningStore) : ChatRepository {
    private val callable = learning.callable
    private val commands = CommandReceipts(callable)

    override suspend fun decks(): List<Deck> = learning.decks()

    override suspend fun topics(): List<ChatTopic> =
        callable.call("getTopics", emptyMap()).rows("items").map {
            val item = it.asMap()
            val image = (item["imageUrl"] as? String)?.let { value ->
                runCatching {
                    val uri = URI(value)
                    when {
                        uri.scheme == "https" -> value
                        BuildConfig.USE_FIREBASE_EMULATORS && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == 9199 ->
                            "http://${BuildConfig.EMULATOR_HOST}:9199${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
                        else -> null
                    }
                }.getOrNull()
            }
            ChatTopic(item.string("id"), item.string("name"), item.string("context"), image)
        }

    override suspend fun words(deckId: String): ChatWords {
        val response = callable.call("getChatWords", mapOf("wordSetId" to deckId))
        val words = response.rows("refs").associate {
            val ref = it.asMap()
            ref.string("wordId") to ref.string("spelling")
        }
        return ChatWords(words, response.number("rememberedCount"), response["needsSupplement"] == true)
    }

    override suspend fun start(id: String, deckId: String, topicId: String, supplement: Boolean, words: ChatWords): ChatSession {
        val response = commands.submit("startChat", id, mapOf(
            "wordSetId" to deckId, "scenarioId" to topicId, "allowSupplement" to supplement,
        ), "commandId")
        return ChatSession(
            response.string("id"),
            response.number("version"),
            response["scenarioSnapshot"].asMap().string("openingLine"),
            response.rows("referenceWordIds").filterIsInstance<String>().map { words.spellings[it] ?: it },
        )
    }

    override suspend fun send(session: ChatSession, turnId: String, message: String, pairs: List<ChatPair>): ChatReply {
        val response = callable.call("sendMessage", mapOf(
            "sessionId" to session.id, "turnId" to turnId, "expectedVersion" to session.version,
            "message" to message, "context" to context(pairs),
        ))
        if (response.string("turnId") != turnId) throw LearningException("INVALID_RESPONSE")
        return ChatReply(response.string("status"), response.number("chatVersion"), response["reply"] as? String)
    }

    override suspend fun acknowledge(sessionId: String, turnId: String, version: Int): ChatAck {
        val response = callable.call("acknowledgeTurn", mapOf(
            "sessionId" to sessionId, "turnId" to turnId, "expectedVersion" to version,
        ))
        if (response.string("turnId") != turnId) throw LearningException("INVALID_RESPONSE")
        return ChatAck(response.number("chatVersion"), response.number("completedTurns"))
    }

    override suspend fun end(id: String, session: ChatSession, pairs: List<ChatPair>): ChatSummary =
        summary(commands.submit("endChat", id, mapOf(
            "sessionId" to session.id, "expectedVersion" to session.version, "context" to context(pairs),
        ), "commandId"))

    override suspend fun summary(id: String): ChatSummary =
        summary(callable.call("getChatSummary", mapOf("sessionId" to id)))

    override suspend fun history(cursor: String?): ChatHistory {
        val response = callable.call("getChatHistory", if (cursor == null) emptyMap() else mapOf("cursor" to cursor))
        return ChatHistory(response.rows("items").map { summary(it.asMap()) }, response["cursor"] as? String)
    }

    override fun canAcknowledge(pairs: List<ChatPair>): Boolean =
        JSONObject(context(pairs)).toString().length <= 32_000

    private fun context(pairs: List<ChatPair>) = mapOf("pairs" to pairs.map {
        mapOf("turnId" to it.turnId, "learner" to it.learner, "assistant" to it.assistant)
    })

    private fun summary(data: Map<String, Any?>) = ChatSummary(
        data.string("sessionId"), data.string("scenarioId"), data.number("completedTurns"),
        data.rows("mentionedWordIds").size, data.rows("strengths").filterIsInstance<String>(),
        data.rows("tips").filterIsInstance<String>(), data.string("feedbackStatus"), data.string("endedAt"),
    )

    private fun Map<String, Any?>.string(key: String) = this[key] as? String ?: throw LearningException("INVALID_RESPONSE")
    private fun Map<String, Any?>.number(key: String) = (this[key] as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
    private fun Map<String, Any?>.rows(key: String) = this[key] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
}
