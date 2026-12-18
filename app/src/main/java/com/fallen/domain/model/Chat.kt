package com.fallen.domain.model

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
