package com.fallen.domain.store

import com.fallen.domain.model.*

interface DictionaryReader {
    suspend fun search(query: String, cursor: String? = null, releaseId: String? = null): WordPage
    suspend fun quickLookup(query: String): WordPage {
        val page = search(query)
        val first = page.items.firstOrNull() ?: return page
        val full = word(first.id, first.releaseId ?: page.releaseId)
        return page.copy(items = listOf(full) + page.items.drop(1))
    }
    suspend fun word(id: String, releaseId: String? = null): Word
    suspend fun connections(word: Word, type: ConnectionType): List<Connection>
}

interface DeckReader {
    suspend fun decks(): List<Deck>
    suspend fun gameDecks(): List<Deck> = decks()
    suspend fun cachedDecks(): List<Deck>? = null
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
interface LearningStore : DictionaryReader, DeckReader, VocabularyStore, StudyStore {
    val isDemo: Boolean
}
