package com.fallen.presentation.features.learning

import com.fallen.core.errors.LearningException
import com.fallen.domain.model.RatingChoice
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.Word
import com.fallen.domain.port.LocalLearningStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val REFILL_REMAINING = 3
private const val REFILL_TIMEOUT_MILLIS = 12_000L

/** Coordinates refills for one rolling topic session on the ViewModel's scope. */
internal class TopicSessionRefill(
    private val scope: CoroutineScope,
    private val local: LocalLearningStore,
    private val loadMore: suspend (Set<String>, Int) -> List<Word>,
    private val publish: (Update) -> Unit,
) {
    sealed interface Update {
        data object Loading : Update
        data class Extended(val session: StudySession) : Update
        data class Failed(val error: Exception) : Update
        data object Finished : Update
    }

    private var job: Job? = null
    private var closed = false
    private var lastRefillSize: Int? = null
    private var triedAtEnd = false
    private var rememberedStreak = 0
    private val rememberedMeanings = mutableSetOf<String>()

    fun afterRating(session: StudySession, nextIndex: Int, word: Word, choice: RatingChoice) {
        word.meanings.singleOrNull()?.id?.let { meaningId ->
            if (choice == RatingChoice.NOT_REMEMBERED) rememberedStreak = 0
            else if (rememberedMeanings.add(meaningId)) rememberedStreak++
        }
        if (session.words.size - nextIndex <= REFILL_REMAINING) {
            request(session, atEnd = nextIndex >= session.words.size)
        }
    }

    fun retry(session: StudySession, index: Int) {
        if (index >= session.words.size) request(session, atEnd = true, retry = true)
    }

    fun close() {
        closed = true
        job?.cancel()
    }

    private fun request(session: StudySession, atEnd: Boolean, retry: Boolean = false) {
        if (closed || job?.isActive == true) return
        if (!retry && lastRefillSize == session.words.size && (!atEnd || triedAtEnd)) return
        lastRefillSize = session.words.size
        triedAtEnd = atEnd
        val earlyTrialStreak = if (atEnd) 0 else rememberedStreak
        publish(Update.Loading)
        job = scope.launch {
            try {
                val seenMeanings = session.words.mapNotNullTo(mutableSetOf()) { it.meanings.singleOrNull()?.id }
                val words = withTimeoutOrNull(REFILL_TIMEOUT_MILLIS) { loadMore(seenMeanings, earlyTrialStreak) }
                    ?: throw LearningException("DEADLINE_EXCEEDED")
                ensureActive()
                if (words.isNotEmpty()) {
                    val updated = local.appendTopicWords(session.id, words)
                    ensureActive()
                    if (updated.words.size > session.words.size) publish(Update.Extended(updated))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (!closed) publish(Update.Failed(error))
            } finally {
                if (!closed) publish(Update.Finished)
            }
        }
    }
}
