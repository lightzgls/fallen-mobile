package com.fallen.presentation.features.chat

import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.asMap
import com.fallen.data.store.FirebaseLearningStore
import org.json.JSONObject
import java.net.URI
import com.fallen.BuildConfig

internal data class ChatTopic(val id: String, val name: String, val context: String, val image: String? = null)
internal data class ChatWords(val spellings: Map<String, String>, val rememberedCount: Int, val needsSupplement: Boolean)
internal data class ChatSession(val id: String, val version: Int, val openingLine: String, val words: List<String>)
internal data class ChatPair(val turnId: String, val learner: String, val assistant: String)
internal data class ChatReply(val status: String, val version: Int, val text: String?)
internal data class ChatAck(val version: Int, val completedTurns: Int)
internal data class ChatSummary(
    val id: String,
    val topicId: String,
    val turns: Int,
    val mentionedWords: Int,
    val strengths: List<String>,
    val tips: List<String>,
    val feedbackStatus: String,
    val date: String,
)
internal data class ChatHistory(val items: List<ChatSummary>, val cursor: String?)

internal class ChatStore(private val learning: FirebaseLearningStore) {
    private val callable = learning.callable
    private val commands = CommandReceipts(callable)

    suspend fun decks() = learning.decks()

    suspend fun topics(): List<ChatTopic> =
        callable.call("getTopics", emptyMap()).rows("items").map {
            val item = it.asMap()
            val image = (item["imageUrl"] as? String)?.let { value ->
                runCatching {
                    val uri = URI(value)
                    when {
                        uri.scheme == "https" -> value
                        BuildConfig.USE_FIREBASE_EMULATORS && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == BuildConfig.EMULATOR_STORAGE_PORT ->
                            "http://${BuildConfig.EMULATOR_HOST}:${BuildConfig.EMULATOR_STORAGE_PORT}${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
                        else -> null
                    }
                }.getOrNull()
            }
            ChatTopic(item.string("id"), item.string("name"), item.string("context"), image)
        }

    suspend fun words(deckId: String): ChatWords {
        val response = callable.call("getChatWords", mapOf("wordSetId" to deckId))
        val words = response.rows("refs").associate {
            val ref = it.asMap()
            ref.string("wordId") to ref.string("spelling")
        }
        return ChatWords(words, response.number("rememberedCount"), response["needsSupplement"] == true)
    }

    suspend fun start(id: String, deckId: String, topicId: String, supplement: Boolean, words: ChatWords): ChatSession {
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

    suspend fun send(session: ChatSession, turnId: String, message: String, pairs: List<ChatPair>): ChatReply {
        val response = callable.call("sendMessage", mapOf(
            "sessionId" to session.id, "turnId" to turnId, "expectedVersion" to session.version,
            "message" to message, "context" to context(pairs),
        ))
        if (response.string("turnId") != turnId) throw LearningException("INVALID_RESPONSE")
        return ChatReply(response.string("status"), response.number("chatVersion"), response["reply"] as? String)
    }

    suspend fun acknowledge(sessionId: String, turnId: String, version: Int): ChatAck {
        val response = callable.call("acknowledgeTurn", mapOf(
            "sessionId" to sessionId, "turnId" to turnId, "expectedVersion" to version,
        ))
        if (response.string("turnId") != turnId) throw LearningException("INVALID_RESPONSE")
        return ChatAck(response.number("chatVersion"), response.number("completedTurns"))
    }

    suspend fun end(id: String, session: ChatSession, pairs: List<ChatPair>): ChatSummary =
        summary(commands.submit("endChat", id, mapOf(
            "sessionId" to session.id, "expectedVersion" to session.version, "context" to context(pairs),
        ), "commandId"))

    suspend fun summary(id: String): ChatSummary =
        summary(callable.call("getChatSummary", mapOf("sessionId" to id)))

    suspend fun history(cursor: String?): ChatHistory {
        val response = callable.call("getChatHistory", if (cursor == null) emptyMap() else mapOf("cursor" to cursor))
        return ChatHistory(response.rows("items").map { summary(it.asMap()) }, response["cursor"] as? String)
    }

    fun canAcknowledge(pairs: List<ChatPair>): Boolean =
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
