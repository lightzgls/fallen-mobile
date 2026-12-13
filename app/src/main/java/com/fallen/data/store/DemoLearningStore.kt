package com.fallen.data.store

import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.core.errors.LearningException
import com.fallen.data.local.dictionary.SampleDictionary
import java.time.LocalDate
import java.time.ZoneId

/** Explicit, deterministic local learning fixture. It is never selected implicitly by FirebaseLearningStore. */
class DemoLearningStore(
    previewWords: List<Word> = emptyList(),
    previewAliases: Map<String, List<String>> = emptyMap(),
    private val release: String = SampleDictionary.releaseId,
    private val today: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) },
) : LearningStore {
    override val isDemo: Boolean = true
    private val aliases = SampleDictionary.aliases + previewAliases
    private val replacedSpellings = previewWords.map { it.spelling.lowercase() }.toSet()
    private val words = (SampleDictionary.words.filterNot { it.spelling.lowercase() in replacedSpellings } + previewWords).associate { word ->
        val image = when (word.id) {
            "bank", "daily" -> "d9128.png"
            "journey", "reservation" -> "418d4.png"
            "book" -> "8f641.png"
            "available", "work" -> "a1cb1.png"
            "food" -> "9b86b.png"
            else -> null
        }
        word.id to word.copy(releaseId = release, image = word.image ?: image?.let { "asset://figma/$it" })
    }
    private val decksFixture = listOf(
        Deck("travel", "travel-r4", "Đi đây, đi đó", "Từ vựng thiết thực cho những chuyến đi và hành trình khám phá.", "Du lịch", "asset://figma/418d4.png", 4),
        Deck("daily-life", "daily-r2", "Một ngày thường", "Những từ quen thuộc giúp bạn kể về nhịp sống mỗi ngày.", "Đời sống", "asset://figma/d9128.png", 4),
        Deck("work", "work-r3", "Ở nơi làm việc", "Từ vựng hữu ích cho công việc, đồng nghiệp và các cuộc họp.", "Công việc", "asset://figma/a1cb1.png", 3),
        Deck("food", "food-r1", "Một bàn ăn", "Gọi món, hỏi nguyên liệu và trò chuyện trong bữa ăn.", "Ẩm thực", "asset://figma/9b86b.png", 2)
    )
    private data class Membership(var active: Boolean, var version: Int, val origin: String)
    private data class Plan(var level: Int, var due: String, var version: Int, var cycle: String)
    private data class Item(val wordId: String, val word: Word, val plan: Plan? = null, val membershipVersion: Int = 0, var rated: Boolean = false)
    private data class Session(val id: String, val srs: Boolean, val source: StudySource, val items: List<Item>, var index: Int = 0, var remembered: Int = 0, var forgotten: Int = 0, var ended: Boolean = false, val forgottenIds: MutableList<String> = mutableListOf())
    private data class Receipt(val kind: String, val payload: String, val result: Any)
    private val memberships = linkedMapOf<String, Membership>()
    private val plans = linkedMapOf<String, Plan>()
    private val sessions = linkedMapOf<String, Session>()
    private val receipts = mutableMapOf<String, Receipt>()
    private val memories = mutableMapOf<String, Int>()
    private val ratings = mutableSetOf<String>()
    private val places = mutableMapOf<StudySource, String?>()
    private val placeVersions = mutableMapOf<StudySource, Int>()
    private var serial = 0
    init {
        // Server-shaped fixture: currently due, pinned to a prior cycle and membership version.
        listOf("bank", "book", "journey").forEachIndexed { index, spelling ->
            val wordId = fixtureWord(spelling).id
            memberships[wordId] = Membership(true, 2, "DICTIONARY")
            plans[wordId] = Plan(index + 1, today().minusDays(1).toString(), 3, "fixture-cycle-$wordId")
        }
        val dailyId = fixtureWord("daily").id
        memberships[dailyId] = Membership(true, 1, "DICTIONARY")
        plans[dailyId] = Plan(2, today().plusDays(2).toString(), 2, "fixture-cycle-daily")
    }
    private fun nextId(prefix: String) = "$prefix-${++serial}"
    private suspend fun <T : Any> command(id: String, kind: String, payload: Any, action: suspend () -> T): T {
        val encoded = payload.toString()
        val old = receipts[id]
        if (old != null) {
            if (old.kind != kind || old.payload != encoded) throw LearningException("CONFLICT", "Command ID was already used with a different request")
            @Suppress("UNCHECKED_CAST") return old.result as T
        }
        val result = action()
        receipts[id] = Receipt(kind, encoded, result)
        return result
    }
    private fun wordOrThrow(id: String) = words[id] ?: throw LearningException("WORD_NOT_FOUND")
    private fun fixtureWord(spelling: String) = words.values.first { it.spelling == spelling }
    override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage {
        if (releaseId != null && releaseId != release) throw LearningException("RELEASE_UNAVAILABLE")
        val queryText = query.trim().lowercase()
        if (queryText.isEmpty()) throw LearningException("VALIDATION_FAILED")
        val matches = words.values.filter { word ->
            word.spelling.contains(queryText) || aliases[word.id].orEmpty().any { it.contains(queryText) } ||
                word.meanings.any { meaning -> meaning.text.contains(queryText, true) }
        }
        val offset = cursor?.toIntOrNull() ?: 0
        val pageItems = matches.drop(offset).take(20)
        val nextCursor = if (offset + 20 < matches.size) (offset + 20).toString() else null
        return WordPage(pageItems, nextCursor, release)
    }
    override suspend fun word(id: String, releaseId: String?) = wordOrThrow(id).let { if (releaseId != null && releaseId != release) throw LearningException("RELEASE_UNAVAILABLE") else it }
    override suspend fun connections(word: Word, type: ConnectionType): List<Connection> = emptyList()
    override suspend fun decks() = decksFixture
    override suspend fun deckProgress(deck: Deck): DeckProgress {
        val source = StudySource(deck.id, deck.revisionId)
        val words = deckWords(source)
        val position = if (places.containsKey(source) && places[source] == null) words.size else
            words.indexOfFirst { it.id == places[source] }.coerceAtLeast(0)
        return DeckProgress(position, words.size)
    }
    private fun deckWords(src: StudySource): List<Word> {
        val deck = decksFixture.firstOrNull { it.id == src.deckId } ?: throw LearningException("DECK_NOT_FOUND")
        if (src.revisionId != null && src.revisionId != deck.revisionId) throw LearningException("REVISION_NOT_FOUND")
        val wordIds = when (src.deckId) {
            "travel" -> listOf("journey", "reservation", "available", "bank")
            "daily-life" -> listOf("daily", "bank", "food", "book")
            "work" -> listOf("work", "available", "bank")
            "food" -> listOf("food", "reservation")
            else -> listOf("book", "bank")
        }
        return wordIds.map(::fixtureWord)
    }
    override suspend fun source(source: StudySource): SourceContent {
        val pinned = if (source.deckId == null) StudySource() else {
            val deck = decksFixture.firstOrNull { it.id == source.deckId } ?: throw LearningException("DECK_NOT_FOUND")
            StudySource(deck.id, source.revisionId ?: deck.revisionId)
        }
        val list = if (pinned.deckId == null) memberships.filterValues { it.active }.keys.mapNotNull(words::get) else deckWords(pinned)
        return SourceContent(pinned, list, places[pinned])
    }
    override suspend fun saved(cursor: String?): SavedPage {
        val wordIds = memberships.filterValues { it.active }.keys.toList().asReversed()
        val pageStart = cursor?.toIntOrNull() ?: 0
        val pageItems = wordIds.drop(pageStart).take(30).map { wordId ->
            SavedWord(wordId, memberships.getValue(wordId).version, words[wordId], words.containsKey(wordId), plans[wordId]?.level)
        }
        val nextCursor = if (pageStart + 30 < wordIds.size) (pageStart + 30).toString() else null
        return SavedPage(pageItems, nextCursor)
    }
    override suspend fun savedCount() = memberships.values.count { it.active }
    override suspend fun save(word: Word, commandId: String, origin: String, studyId: String?): SavedWord = command(commandId, "saveWord", listOf(word.id, word.version, origin, studyId, word.releaseId)) {
        val knownWord = wordOrThrow(word.id)
        if (knownWord.version != word.version) throw LearningException("WORD_VERSION_INVALID")
        if (word.releaseId != null && word.releaseId != release) throw LearningException("RELEASE_UNAVAILABLE")
        val existingMembership = memberships[word.id]
        if (existingMembership?.active == true) return@command SavedWord(word.id, existingMembership.version, knownWord)
        if (origin == "FLASHCARD" && (studyId == null || sessions[studyId]?.items?.none { it.word.id == word.id } != false)) throw LearningException("VALIDATION_FAILED")
        val newMembership = Membership(true, (existingMembership?.version ?: 0) + 1, origin)
        memberships.remove(word.id)
        memberships[word.id] = newMembership
        plans[word.id] = Plan(1, today().plusDays(1).toString(), 1, nextId("cycle-${word.id}"))
        SavedWord(word.id, newMembership.version, knownWord)
    }
    override suspend fun remove(saved: SavedWord, commandId: String) { command(commandId, "removeWord", listOf(saved.wordId, saved.membershipVersion)) {
        val membership = memberships[saved.wordId] ?: throw LearningException("NOT_FOUND")
        if (!membership.active || membership.version != saved.membershipVersion) throw LearningException("CONFLICT")
        membership.active = false
        membership.version++
        plans.remove(saved.wordId)
        Unit
    } }
    override suspend fun due(): DuePage = DuePage(plans.filter { (id, p) -> p.due <= today().toString() && memberships[id]?.active == true }.mapNotNull { (id, p) -> words[id]?.let { DueWord(it, p.due, p.level, p.version, p.cycle, memberships.getValue(id).version) } }, today().toString())
    private fun newSession(source: StudySource, srs: Boolean, items: List<Item>, id: String) = Session(id, srs, source, items).also { sessions[id] = it }
    private fun view(session: Session) = StudySession(session.id, session.srs, session.source, session.items.map { it.word })
    override suspend fun start(source: StudySource, mode: String, wordId: String?, commandId: String): StudySession = command(commandId, "startStudy", listOf(source, mode, wordId)) {
        val content = this.source(source)
        if (content.words.isEmpty()) throw LearningException("EMPTY_SOURCE")
        val startIndex = when (mode) {
            "START_OVER" -> 0
            "FROM_WORD" -> content.words.indexOfFirst { it.id == wordId }.also {
                if (it < 0) throw LearningException("CONFLICT")
            }
            "CONTINUE" -> content.words.indexOfFirst { it.id == content.nextWordId }.takeIf { it >= 0 } ?: 0
            else -> throw LearningException("VALIDATION_FAILED")
        }
        val studyItems = content.words.drop(startIndex).map { word -> Item(word.id, word) }
        val session = newSession(content.source, false, studyItems, nextId("study"))
        places[content.source] = studyItems.firstOrNull()?.word?.id
        placeVersions[content.source] = (placeVersions[content.source] ?: 0) + 1
        view(session)
    }
    override suspend fun startReview(commandId: String): StudySession = command(commandId, "startReview", emptyList<String>()) {
        val dueWords = due().items
        if (dueWords.isEmpty()) throw LearningException("EMPTY_SOURCE")
        val reviewItems = dueWords.map { dueWord ->
            Item(dueWord.word.id, dueWord.word, plans[dueWord.word.id]!!.copy(), dueWord.membershipVersion)
        }
        view(newSession(StudySource(), true, reviewItems, nextId("review")))
    }
    override suspend fun ratingContext(sessionId: String, wordId: String): RatingContext {
        val session = sessions[sessionId] ?: throw LearningException("NOT_FOUND")
        val item = session.items.firstOrNull { it.word.id == wordId } ?: throw LearningException("NOT_FOUND")
        return if (!session.srs) {
            RatingContext(memories[wordId] ?: 0, placeVersion = placeVersions[session.source] ?: 1)
        } else {
            val plan = item.plan ?: throw LearningException("CONFLICT")
            RatingContext(memories[wordId] ?: 0, planVersion = plan.version, cycleId = plan.cycle, membershipVersion = item.membershipVersion)
        }
    }
    override suspend fun rate(request: RatingRequest): RatingReceipt = command(request.eventId, "saveRating", request) {
        val session = sessions[request.sessionId] ?: throw LearningException("NOT_FOUND")
        val studyItem = session.items.firstOrNull { it.word.id == request.wordId } ?: throw LearningException("NOT_FOUND")
        if (studyItem.rated || session.ended || memories.getOrDefault(request.wordId, 0) != request.context.memoryVersion) throw LearningException("CONFLICT")
        if (session.srs) {
            val current = plans[request.wordId] ?: throw LearningException("CONFLICT")
            if (memberships[request.wordId]?.active != true || current.version != request.context.planVersion || current.cycle != request.context.cycleId || current.due > today().toString() || memberships[request.wordId]?.version != request.context.membershipVersion) throw LearningException("CONFLICT")
            current.level = (current.level + if (request.choice == RatingChoice.REMEMBERED) 1 else -1).coerceIn(1, 5)
            current.due = today().plusDays(listOf(1L, 3L, 7L, 14L, 30L)[current.level - 1]).toString()
            current.version++
        } else {
            if (request.context.placeVersion != placeVersions[session.source] || places[session.source] != request.wordId) throw LearningException("CONFLICT")
            session.index = session.items.indexOf(studyItem) + 1
            places[session.source] = session.items.getOrNull(session.index)?.word?.id
            placeVersions[session.source] = (placeVersions[session.source] ?: 0) + 1
            if (request.choice == RatingChoice.NOT_REMEMBERED && memberships[request.wordId]?.active != true) {
                val membership = Membership(true, (memberships[request.wordId]?.version ?: 0) + 1, "FLASHCARD")
                memberships[request.wordId] = membership
                plans[request.wordId] = Plan(1, today().plusDays(1).toString(), 1, nextId("auto-cycle-${request.wordId}"))
            }
        }
        studyItem.rated = true
        memories[request.wordId] = memories.getOrDefault(request.wordId, 0) + 1
        ratings += request.eventId
        if (request.choice == RatingChoice.REMEMBERED) {
            session.remembered++
        } else {
            session.forgotten++
            session.forgottenIds += request.wordId
        }
        val nextWordId = if (session.srs) {
            session.items.firstOrNull { !it.rated }?.word?.id
        } else {
            session.items.getOrNull(session.index)?.word?.id
        }
        RatingReceipt(session.items.all { it.rated }, nextWordId)
    }
    override suspend fun end(sessionId: String, commandId: String): StudyResult = command(commandId, "endStudy", sessionId) {
        val session = sessions[sessionId] ?: throw LearningException("NOT_FOUND")
        session.ended = true
        StudyResult(session.id, session.items.size, session.items.count { it.rated }, session.remembered, session.forgotten, session.items.count { !it.rated }, session.forgottenIds.toList())
    }
}
