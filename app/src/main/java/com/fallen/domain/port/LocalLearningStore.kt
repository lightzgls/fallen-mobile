package com.fallen.domain.port

import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.Word
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.SavedWord

/** Persistent vocabulary and learning data for the active owner. */
interface LocalLearningStore : LearningStore {
    /** A word kept with the learner's own data, such as one saved from the old bundled dictionary. */
    suspend fun word(id: String): Word?
    suspend fun savedWordIds(): Set<String>
    suspend fun removeCurrentReviewWord(sessionId: String, saved: SavedWord, commandId: String): StudySession
    suspend fun startTopic(topicId: String, releaseId: String, words: List<Word>): StudySession
    /** Studies a suggested set once; its ratings count like any other. */
    suspend fun startRecommended(recommended: RecommendedSession): StudySession
    suspend fun appendTopicWords(sessionId: String, words: List<Word>): StudySession
    suspend fun importEntry(entry: LocalDictionaryEntry): Word
    suspend fun originalEntry(wordId: String): LocalDictionaryEntry?
    suspend fun legacySavedEntries(): List<Pair<String, LocalDictionaryEntry>> = emptyList()
    suspend fun migrateLegacy(id: String, word: Word) = Unit
    suspend fun pendingVocabulary(): List<VocabularyChange> = emptyList()
    suspend fun acknowledge(change: VocabularyChange, remoteVersion: Int?) = Unit
    suspend fun mergeVocabulary(items: List<RemoteMembership>): Boolean = false
    suspend fun adoptGuestVocabulary() = Unit
}

data class VocabularyChange(val id: String, val commandId: String, val saved: Boolean)
data class RemoteMembership(val id: String, val version: Int, val active: Boolean, val word: Word?, val plan: RemoteReviewPlan?)
data class RemoteReviewPlan(val level: Int, val due: String, val version: Int, val cycle: String)
data class RemoteVocabularyPage(val items: List<RemoteMembership>, val cursor: String?)
