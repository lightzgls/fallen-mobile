package com.fallen.presentation.features.learning

import com.fallen.domain.model.DEMO_OWNER
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.RemoteMembership
import com.fallen.domain.port.RemoteReviewPlan
import com.fallen.domain.model.SavedWord
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.Word
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalLearningStore
import com.fallen.domain.port.OfflineSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.UUID

/**
 * The learner's saved words as the dictionary, vocabulary and study screens see them.
 *
 * One instance per learner, created by the vocabulary view model and handed to the others, so a
 * word saved from a flashcard shows as saved in the dictionary straight away. Call it from the
 * main thread only.
 */
internal class SavedWords(
    /** Decks and, for the sample data, vocabulary; everything else goes to [local] when there is one. */
    val remote: LearningStore,
    /** The device copy of the learner's vocabulary, when there is one. */
    val local: LocalLearningStore?,
    private val dictionary: DictionaryReader,
    private val offlineSync: OfflineSync?,
    owner: String,
    /** Where background syncs run; the owning view model's scope. */
    private val scope: CoroutineScope,
) {
    /** [revision] goes up whenever what is saved may have changed, so open lists know to reload. */
    data class State(val ids: Set<String> = emptySet(), val count: Int? = null, val revision: Int = 0)

    private data class SaveCommand(val word: Word, val origin: String, val studyId: String?, val id: String)

    private val mutable = MutableStateFlow(State())
    val state: StateFlow<State> = mutable.asStateFlow()
    private val saveCommands = mutableMapOf<String, SaveCommand>()
    private val removeCommands = mutableMapOf<String, String>()
    private val syncing = Mutex()
    private var membershipGeneration = 0

    /** Where saved words are read and written: the device copy when there is one. */
    val active: LearningStore get() = local ?: remote

    /** The demo merges the sample store's words into the device copy instead of syncing. */
    val usesSampleVocabulary = owner == DEMO_OWNER && remote.isDemo && local != null

    /** Saved words with the device dictionary's entry, when it has one at least as new as the saved copy. */
    suspend fun latest(items: List<SavedWord>): List<SavedWord> = items.map { item ->
        val latest = dictionary.word(item.wordId)
        if (latest != null && latest.version >= (item.word?.version ?: 0)) item.copy(word = latest, available = true) else item
    }

    suspend fun refreshMembership() {
        val local = local ?: return
        val generation = ++membershipGeneration
        val ids = try {
            local.savedWordIds()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        if (generation == membershipGeneration) mutable.update { it.copy(ids = ids, count = ids.size) }
    }

    /** Exchanges vocabulary changes with the backend; true when what is stored changed. Skips while a sync runs. */
    suspend fun sync(): Boolean {
        if ((offlineSync == null && !usesSampleVocabulary) || !syncing.tryLock()) return false
        return try {
            val changed = offlineSync?.updateVocabulary() ?: mergeSampleVocabulary()
            if (changed) {
                refreshMembership()
                mutable.update { it.copy(revision = it.revision + 1) }
            }
            changed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false // Pending writes stay on disk for the next attempt.
        } finally {
            syncing.unlock()
        }
    }

    fun syncSoon() {
        scope.launch { sync() }
    }

    private suspend fun mergeSampleVocabulary(): Boolean {
        val local = local ?: return false
        val plans = remote.due().items.associateBy { it.word.id }
        return local.mergeVocabulary(remote.saved().items.map { saved ->
            val plan = plans[saved.wordId]?.let { RemoteReviewPlan(it.level, it.dueDate, it.planVersion, it.cycleId) }
            RemoteMembership(saved.wordId, saved.membershipVersion, true, saved.word, plan)
        })
    }

    /** Saves [word]; a retried save reuses its command id so the backend applies it once. */
    suspend fun save(word: Word, origin: String = "DICTIONARY", studyId: String? = null) {
        val key = "save:${word.id}:$origin:${studyId.orEmpty()}"
        val command = saveCommands.getOrPut(key) { SaveCommand(word, origin, studyId, UUID.randomUUID().toString()) }
        active.save(command.word, command.id, command.origin, command.studyId)
        saveCommands.remove(key)
        markSaved(word.id)
        refreshMembership()
        syncSoon()
    }

    /** Saves an entry of the legacy offline dictionary to the device vocabulary. */
    suspend fun saveLocalEntry(entry: LocalDictionaryEntry): Word {
        val local = checkNotNull(local) { "Local learning unavailable" }
        val word = dictionary.resolveLegacy(entry) ?: local.importEntry(entry)
        local.save(word, UUID.randomUUID().toString())
        mutable.update { it.copy(ids = it.ids + word.id, revision = it.revision + 1) }
        refreshMembership()
        syncSoon()
        return word
    }

    /**
     * Removes [target]. In a device review session, also drops it from [review] and returns the
     * updated session.
     */
    suspend fun remove(target: SavedWord, review: StudySession? = null): StudySession? {
        val key = "remove:${target.wordId}:${target.membershipVersion}:${review?.id.orEmpty()}"
        val command = removeCommands.getOrPut(key) { UUID.randomUUID().toString() }
        val updated = if (review != null) {
            checkNotNull(local) { "Local learning unavailable" }.removeCurrentReviewWord(review.id, target, command)
        } else {
            active.remove(target, command)
            null
        }
        removeCommands.remove(key)
        mutable.update {
            it.copy(
                ids = it.ids - target.wordId,
                count = it.count?.minus(if (target.wordId in it.ids) 1 else 0),
                revision = it.revision + 1,
            )
        }
        refreshMembership()
        syncSoon()
        return updated
    }

    suspend fun savedWord(wordId: String): SavedWord? = active.savedWord(wordId)

    /** Records a word the store saved on its own, such as one rated "not remembered". */
    fun markSaved(wordId: String) = mutable.update {
        it.copy(
            ids = it.ids + wordId,
            count = if (wordId in it.ids) it.count else it.count?.plus(1),
            revision = it.revision + 1,
        )
    }

    /** Adds ids seen in a loaded page of saved words; this is not a change, so [State.revision] stays. */
    fun addKnown(ids: Collection<String>, count: Int? = null) = mutable.update {
        it.copy(ids = it.ids + ids, count = count ?: it.count)
    }
}
