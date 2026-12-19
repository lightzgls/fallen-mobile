package com.fallen.domain.port

import com.fallen.domain.model.*

interface DeckReader {
    /** The decks on this device. */
    suspend fun decks(): List<Deck>
    /** Looks for newly published decks, which needs a connection. */
    suspend fun refreshDecks(): List<Deck> = decks()
    suspend fun source(source: StudySource): SourceContent
    suspend fun deckProgress(deck: Deck): DeckProgress {
        val content = source(StudySource(deck.id, deck.revisionId))
        val position = content.words.indexOfFirst { it.id == content.nextWordId }.coerceAtLeast(0)
        return DeckProgress(position, content.words.size)
    }
}

interface VocabularyStore {
    suspend fun saved(cursor: String? = null): SavedPage
    suspend fun savedWord(wordId: String): SavedWord? {
        val seenCursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val page = saved(cursor)
            page.items.firstOrNull { it.wordId == wordId }?.let { return it }
            cursor = page.cursor
            check(cursor == null || seenCursors.add(cursor))
        } while (cursor != null)
        return null
    }
    suspend fun savedCount(): Int
    suspend fun save(word: Word, commandId: String, origin: String = "DICTIONARY", studyId: String? = null): SavedWord
    suspend fun remove(saved: SavedWord, commandId: String)
}

interface StudyStore {
    suspend fun due(): DuePage
    suspend fun start(source: StudySource, mode: String, wordId: String?, commandId: String): StudySession
    suspend fun startReview(commandId: String): StudySession
    suspend fun ratingContext(sessionId: String, wordId: String): RatingContext
    suspend fun rate(request: RatingRequest): RatingReceipt
    suspend fun end(sessionId: String, commandId: String): StudyResult
}

/** Composition of the ports used by the learning feature entry point. */
interface LearningStore : DeckReader, VocabularyStore, StudyStore {
    val isDemo: Boolean
}
