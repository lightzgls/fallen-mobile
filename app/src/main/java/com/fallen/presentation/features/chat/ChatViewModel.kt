package com.fallen.presentation.features.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.Deck
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.fallen.domain.model.ChatTopic
import com.fallen.domain.model.ChatWords
import com.fallen.domain.model.ChatSession
import com.fallen.domain.model.ChatPair
import com.fallen.domain.model.ChatReply
import com.fallen.domain.model.ChatSummary
import com.fallen.domain.model.ChatHistory
import com.fallen.domain.port.ChatRepository

internal class ChatViewModel(private val store: ChatRepository) : ViewModel() {
    var decks by mutableStateOf<List<Deck>>(emptyList())
        private set
    var topics by mutableStateOf<List<ChatTopic>>(emptyList())
        private set
    var deck by mutableStateOf<Deck?>(null)
        private set
    var topic by mutableStateOf<ChatTopic?>(null)
        private set
    var session by mutableStateOf<ChatSession?>(null)
        private set
    var pairs by mutableStateOf<List<ChatPair>>(emptyList())
        private set
    var draft by mutableStateOf("")
        private set
    var confirmingReply by mutableStateOf(false)
        private set
    var pendingMessage by mutableStateOf<String?>(null)
        private set
    var summary by mutableStateOf<ChatSummary?>(null)
        private set
    var history by mutableStateOf<ChatHistory?>(null)
        private set
    var showHistory by mutableStateOf(false)
        private set
    var supplement by mutableStateOf<ChatWords?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var interrupted by mutableStateOf(false)
        private set
    var limitReached by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var retry by mutableStateOf<(() -> Unit)?>(null)
        private set
    var waitingForWrite by mutableStateOf(false)
        private set
    private var returnToHistory = false

    init {
        load()
    }

    private fun load(): Unit = runAction(::load) {
        decks = store.decks()
        topics = store.topics()
        deck = decks.firstOrNull()
        topic = topics.firstOrNull()
    }

    fun selectDeck(value: Deck) {
        deck = value
    }

    fun selectTopic(value: ChatTopic) {
        topic = value
    }

    fun prepare() {
        val deckId = deck?.id ?: return
        val topicId = topic?.id ?: return
        val id = UUID.randomUUID().toString()
        var checkedWords: ChatWords? = null
        write {
            val words = checkedWords ?: store.words(deckId).also { checkedWords = it }
            if (words.spellings.isEmpty()) throw LearningException("INSUFFICIENT_CHAT_SOURCE")
            if (words.needsSupplement) supplement = words
            else start(id, deckId, topicId, words, false)
        }
    }

    fun dismissSupplement() {
        supplement = null
    }

    fun confirmSupplement() {
        val words = supplement ?: return
        val deckId = deck?.id ?: return
        val topicId = topic?.id ?: return
        supplement = null
        val id = UUID.randomUUID().toString()
        write { start(id, deckId, topicId, words, true) }
    }

    private suspend fun start(id: String, deckId: String, topicId: String, words: ChatWords, allow: Boolean) {
        try {
            session = store.start(id, deckId, topicId, allow, words)
            pairs = emptyList()
            draft = ""
            interrupted = false
        } catch (failure: LearningException) {
            if (failure.code == "SUPPLEMENT_CONFIRMATION_REQUIRED") {
                supplement = store.words(deckId)
            } else {
                if (failure.code == "AI_DAILY_LIMIT") limitReached = true
                throw failure
            }
        }
    }

    fun type(text: String) {
        if (!busy && retry == null) draft = text.take(2000)
    }

    fun send() {
        val current = session ?: return
        val message = draft.trim()
        if (message.isEmpty() || busy || retry != null || interrupted || pairs.size >= 15) return
        val turnId = UUID.randomUUID().toString()
        val context = pairs
        var received: ChatReply? = null
        write {
            pendingMessage = message
            val reply = received ?: store.send(current, turnId, message, context)
            when (reply.status) {
                "REPLY_READY" -> {
                    val text = reply.text?.takeIf { it.isNotBlank() } ?: throw LearningException("INVALID_RESPONSE")
                    val next = context + ChatPair(turnId, message, text)
                    if (!store.canAcknowledge(next)) {
                        session = current.copy(version = reply.version)
                        interrupted = true
                        error = "Hội thoại đã đủ dài. Chọn Kết thúc để lưu."
                        return@write
                    }
                    received = reply
                    confirmingReply = true
                    val ack = store.acknowledge(current.id, turnId, reply.version)
                    if (ack.completedTurns != context.size + 1) throw LearningException("INVALID_RESPONSE")
                    pairs = next
                    session = current.copy(version = ack.version)
                    draft = ""
                }
                "INTERRUPTED" -> {
                    session = current.copy(version = reply.version)
                    interrupted = true
                    error = "Không lấy được câu trả lời. Chọn Kết thúc để lưu phần trước."
                }
                "FAILED" -> throw LearningException("AI_REPLY_UNAVAILABLE")
                else -> throw LearningException("INVALID_RESPONSE")
            }
        }
    }

    fun end() {
        val current = session ?: return
        if (busy || waitingForWrite) return
        val context = pairs
        val id = UUID.randomUUID().toString()
        write {
            summary = store.end(id, current, context)
            session = null
            pairs = emptyList()
            draft = ""
            returnToHistory = false
        }
    }

    fun openHistory() {
        showHistory = true
        summary = null
        fetchHistory()
    }

    fun loadMore() {
        val cursor = history?.cursor ?: return
        fetchHistory(cursor)
    }

    private fun fetchHistory(cursor: String? = null): Unit = runAction({ fetchHistory(cursor) }) {
        val page = store.history(cursor)
        history = if (cursor == null) page else page.copy(items = history?.items.orEmpty() + page.items)
    }

    fun openSummary(id: String): Unit = runAction({ openSummary(id) }) {
        summary = store.summary(id)
        returnToHistory = true
    }

    val canGoBack: Boolean
        get() = !waitingForWrite && (!busy || (session == null && summary == null && !showHistory))

    fun back(): Boolean {
        if (!canGoBack || session != null) return false
        error = null
        retry = null
        if (summary != null) {
            summary = null
            showHistory = returnToHistory
            return false
        }
        if (showHistory) {
            showHistory = false
            return false
        }
        limitReached = false
        return true
    }

    private fun write(action: suspend () -> Unit): Unit = runAction({ write(action) }, true, action)

    private fun runAction(tryAgain: () -> Unit, mutation: Boolean = false, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        waitingForWrite = mutation
        retry = null
        error = null
        viewModelScope.launch {
            try {
                action()
                waitingForWrite = false
                confirmingReply = false
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: LearningException) {
                waitingForWrite = mutation && failure.code in retryable
                if (!mutation || waitingForWrite || failure.code == "AI_REPLY_UNAVAILABLE") retry = tryAgain
                error = when {
                    confirmingReply && retry != null -> "Chưa thể lưu câu trả lời."
                    pendingMessage != null && retry != null -> "Chưa nhận được câu trả lời."
                    else -> failureMessage(failure.code)
                }
            } finally {
                if (retry == null) confirmingReply = false
                pendingMessage = null
                busy = false
            }
        }
    }

    private fun failureMessage(code: String) = when (code) {
        "AI_DAILY_LIMIT" -> "Bạn đã dùng hết lượt hội thoại hôm nay."
        "INSUFFICIENT_CHAT_SOURCE" -> "Bộ từ này chưa có từ phù hợp để luyện."
        "AI_REPLY_UNAVAILABLE" -> "Chưa nhận được phản hồi AI. Hãy thử lại."
        "TURN_IN_PROGRESS", "COMMAND_PENDING" -> "Hãy thử lại sau ít giây."
        "CONTEXT_INVALID" -> "Hãy bắt đầu cuộc trò chuyện mới."
        else -> "Chưa thể kết nối hoặc hoàn tất thao tác."
    }

    private companion object {
        val retryable = setOf(
            "UNAVAILABLE", "DEADLINE_EXCEEDED", "INTERNAL", "UNKNOWN", "INVALID_RESPONSE",
            "COMMAND_PENDING", "TURN_IN_PROGRESS",
        )
    }
}
