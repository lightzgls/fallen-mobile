package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.local.dictionary.PublishedDictionaryDatabase
import com.fallen.domain.port.PublishedDictionary
import com.fallen.domain.port.RemoteMembership
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class OfflineLearningSync internal constructor(
    private val owner: String,
    private val remote: FirebaseLearningStore,
    private val local: SQLiteLocalLearningStore,
    private val dictionary: PublishedDictionaryDatabase,
    private val signedIn: () -> Boolean,
) {
    val published: PublishedDictionary get() = dictionary
    private val vocabularyLock = Mutex()

    suspend fun updateDictionary(): Boolean {
        val updated = dictionary.update(remote::dictionaryChanges)
        if (updated) {
            var cursor: String? = null
            do {
                val page = local.saved(cursor)
                local.cacheVocabularyWords(page.items.mapNotNull { dictionary.word(it.wordId) })
                cursor = page.cursor
            } while (cursor != null)
        }
        return updated
    }

    suspend fun updateVocabulary() = vocabularyLock.withLock {
        var migrated = false
        for ((id, entry) in local.legacySavedEntries()) {
            dictionary.resolveLegacy(entry)?.let { word ->
                local.migrateLegacy(id, word)
                migrated = true
            }
        }
        if (!signedIn()) return@withLock migrated

        for (change in local.pendingVocabulary()) {
            if (!signedIn()) break
            try {
                val version = try {
                    remote.sendVocabularyChange(owner, change)
                } catch (error: LearningException) {
                    if (error.code != "COMMAND_REUSED" || !change.saved || !local.isRatingCommand(change.commandId)) throw error
                    // Older builds used the same ID for a rating's vocabulary save and topic event.
                    remote.sendVocabularyChange(owner, change.copy(commandId = ratingCommandId("saveWord", change.commandId)))
                }
                local.acknowledge(change, version)
            } catch (error: LearningException) {
                if (error.code != "WORD_UNAVAILABLE" && error.code != "WORD_NOT_FOUND") throw error
                // A retired word remains in the user's local collection. A later release may restore it.
            }
        }

        val saved = mutableListOf<RemoteMembership>()
        val seenCursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val page = remote.syncSaved(owner, cursor)
            saved += page.items
            cursor = page.cursor
            check(cursor == null || seenCursors.add(cursor))
        } while (cursor != null)
        val merged = local.mergeVocabulary(saved)
        migrated || merged
    }
}
