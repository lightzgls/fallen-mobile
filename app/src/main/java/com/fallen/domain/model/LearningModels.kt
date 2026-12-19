package com.fallen.domain.model

data class MeaningExample(val text: String, val translation: String = "")
data class DictionarySection(val title: String, val text: String)
data class WordForm(val label: String, val spelling: String, val phonetic: String = "")
data class Meaning(val id: String, val partOfSpeech: String, val text: String, val example: String = "", val translation: String = "", val image: String? = null, val examples: List<MeaningExample> = emptyList(), val englishGlosses: List<String> = emptyList())
data class Word(val id: String, val version: Int, val spelling: String, val phonetic: String = "", val meanings: List<Meaning> = emptyList(), val releaseId: String? = null, val image: String? = null, val speechText: String = spelling, val related: Map<ConnectionType, List<RelatedWordGroup>> = emptyMap(), val supplements: List<DictionarySection> = emptyList(), val englishMeanings: List<Meaning> = emptyList(), val forms: List<WordForm> = emptyList(), val usageNotes: List<String> = emptyList(), val references: List<String> = emptyList(), val level: WordLevel? = null)
data class Deck(val id: String, val revisionId: String, val name: String, val description: String = "", val topic: String = "", val image: String? = null, val count: Int = 0)
data class StudySource(val deckId: String? = null, val revisionId: String? = null)

internal val StudySource.isTopic: Boolean get() = deckId?.startsWith("topic:") == true

private const val RECOMMENDED = "recommended"
internal fun recommendedSource(releaseId: String) = StudySource(RECOMMENDED, releaseId)
internal val StudySource.isRecommended: Boolean get() = deckId == RECOMMENDED

/** Position in the current pass through a deck, not a measure of word mastery. */
data class DeckProgress(val studied: Int, val total: Int) {
    val fraction: Float get() = if (total > 0) (studied.toFloat() / total).coerceIn(0f, 1f) else 0f
}
data class SourceContent(val source: StudySource, val words: List<Word>, val nextWordId: String? = null)
data class SavedWord(
    val wordId: String,
    val membershipVersion: Int,
    val word: Word?,
    val available: Boolean = true,
    val reviewLevel: Int? = null,
)
data class SavedPage(val items: List<SavedWord>, val cursor: String? = null)
data class DueWord(val word: Word, val dueDate: String, val level: Int, val planVersion: Int, val cycleId: String, val membershipVersion: Int)
data class DuePage(val items: List<DueWord>, val asOfDay: String)
data class StudySession(val id: String, val srs: Boolean, val source: StudySource, val words: List<Word>)
data class RatingContext(val memoryVersion: Int, val placeVersion: Int? = null, val planVersion: Int? = null, val cycleId: String? = null, val membershipVersion: Int? = null)
enum class RatingChoice { REMEMBERED, NOT_REMEMBERED }
data class RatingRequest(val sessionId: String, val wordId: String, val choice: RatingChoice, val eventId: String, val context: RatingContext)
data class RatingReceipt(val completed: Boolean, val nextWordId: String? = null)
data class StudyResult(val sessionId: String, val planned: Int, val rated: Int, val remembered: Int, val notRemembered: Int, val unrated: Int, val forgottenWordIds: List<String> = emptyList())
enum class ConnectionType { SYNONYM, ANTONYM, COLLOCATION, WORD_FAMILY }

/** Source-supplied lexical groups can include phrases or words outside the downloaded release. */
data class RelatedWordGroup(val label: String, val text: String)
