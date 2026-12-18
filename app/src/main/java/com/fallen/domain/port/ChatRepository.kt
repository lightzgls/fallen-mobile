package com.fallen.domain.port

import com.fallen.domain.model.ChatAck
import com.fallen.domain.model.ChatHistory
import com.fallen.domain.model.ChatPair
import com.fallen.domain.model.ChatReply
import com.fallen.domain.model.ChatSession
import com.fallen.domain.model.ChatSummary
import com.fallen.domain.model.ChatTopic
import com.fallen.domain.model.ChatWords
import com.fallen.domain.model.Deck

/** Conversation practice with the AI tutor; needs an account. */
internal interface ChatRepository {
    suspend fun decks(): List<Deck>
    suspend fun topics(): List<ChatTopic>
    suspend fun words(deckId: String): ChatWords
    suspend fun start(id: String, deckId: String, topicId: String, supplement: Boolean, words: ChatWords): ChatSession
    suspend fun send(session: ChatSession, turnId: String, message: String, pairs: List<ChatPair>): ChatReply
    suspend fun acknowledge(sessionId: String, turnId: String, version: Int): ChatAck
    suspend fun end(id: String, session: ChatSession, pairs: List<ChatPair>): ChatSummary
    suspend fun summary(id: String): ChatSummary
    suspend fun history(cursor: String?): ChatHistory
    /** Whether the conversation so far still fits in one acknowledgement request. */
    fun canAcknowledge(pairs: List<ChatPair>): Boolean
}
