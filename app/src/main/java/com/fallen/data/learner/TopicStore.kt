package com.fallen.data.learner

import com.fallen.core.errors.LearningException
import com.fallen.data.content.TopicSenses
import com.fallen.data.database.OfflineTopic
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.model.selectTopicDifficulty
import com.fallen.domain.model.studyDay
import com.fallen.domain.model.topicMeaningId
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.TopicRepository
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal fun lookupKey(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)

private const val STUDY_BATCH_SIZE = 10

/** Topics and lessons of one learner, chosen on the device from the bundled [content]. */
internal class TopicStore(
    private val owner: String,
    private val local: SQLiteLocalLearningStore,
    private val content: TopicSenses,
    private val lookupHistory: HistoryStore? = null,
    private val feedback: AdaptiveFeedbackStore? = null,
) : TopicRepository {
    private val changes = MutableStateFlow(0)
    override val collectionRevision: StateFlow<Int> = changes.asStateFlow()

    /** Open screens read the collection again, for example after a sync. */
    fun reload() = changes.update { it + 1 }

    override var knownTopics: List<LearningTopic>? = null
        private set

    override suspend fun topics(): List<LearningTopic> = content.topics().also { knownTopics = it }

    override suspend fun collection(topicId: String, level: String?): TopicLesson {
        val renew = dropOffTopicWords(topicId)
        if (!renew) saved(topicId, level)?.let { return it }
        val first = nextLesson(topicId, level, emptySet(), refill = false)
        return saved(topicId, level) ?: first
    }

    override suspend fun lesson(topicId: String, level: String?, excludeMeaningIds: Set<String>): TopicLesson =
        nextLesson(topicId, level, excludeMeaningIds, refill = true)

    /**
     * Removes collected words the bundled content no longer counts as words of the topic, for example after an update.
     * Words already studied stay. True when that left too few words to study, so new ones have to open the topic.
     */
    private suspend fun dropOffTopicWords(topicId: String): Boolean {
        val topic = local.offlineTopic(topicId) ?: return false
        val studied = topic.learned + topic.recalls.map { it.meaningId }
        val stale = content.offTopic(topicId, topic.words.map(Word::topicMeaningId).filter { it !in studied })
        if (stale.isEmpty()) return false
        val left = local.updateOfflineTopic(topicId) { current ->
            current.copy(words = current.words.filter { it.topicMeaningId !in stale }, levels = current.levels - stale)
        }
        return left.words.count { it.topicMeaningId !in studied } < STUDY_BATCH_SIZE
    }

    /** The words handed out for this topic so far, or null before the first lesson. */
    private suspend fun saved(topicId: String, level: String?): TopicLesson? =
        local.offlineTopic(topicId)?.takeIf { it.words.isNotEmpty() }?.let { topic ->
            TopicLesson(
                releaseId = topic.words.first().releaseId.orEmpty(),
                level = selectTopicDifficulty(initialLevel(level), topic.recalls, studyDay()).level.name,
                words = topic.words,
                learnedMeaningIds = topic.learned,
            )
        }

    /**
     * The next words to study, added to the topic's collection. The first lesson avoids words the
     * learner just looked up; a [refill] prefers them and may repeat collected words not learned yet.
     */
    private suspend fun nextLesson(topicId: String, level: String?, excluded: Set<String>, refill: Boolean): TopicLesson {
        val initial = initialLevel(level)
        val queries = lookupHistory?.recentQueries(owner).orEmpty()
        val known = local.learnedTopicMeaningIds() + feedback?.encountered(owner).orEmpty() + excluded
        val pack = content.pack(topicId, queries, known) ?: throw LearningException("RELEASE_UNAVAILABLE")
        val lookedUp = queries.map(::lookupKey).toSet()
        val today = studyDay()
        var selected = emptyList<Word>()
        var current = initial
        local.updateOfflineTopic(topicId) { topic ->
            val collected = topic.words.mapTo(mutableSetOf(), Word::topicMeaningId)
            val difficulty = selectTopicDifficulty(initial, topic.recalls, today)
            current = difficulty.level
            val seenSpellings = if (refill) {
                topic.words.filter { it.topicMeaningId in excluded }.mapTo(mutableSetOf()) { lookupKey(it.spelling) }
            } else {
                lookedUp
            }
            val unseen = pack.candidates.filterNot {
                it.word.topicMeaningId in topic.learned || lookupKey(it.word.spelling) in seenSpellings
            }
            selected = selectTopicFlashcards(
                unseen, collected, if (refill) queries else emptyList(), difficulty, topic.recalls, today, STUDY_BATCH_SIZE,
            )
            val additions = selected.filter { collected.add(it.topicMeaningId) }
            topic.copy(
                words = if (refill) topic.words + additions else additions + topic.words,
                levels = topic.levels + pack.candidates.filter { it.word.topicMeaningId in collected }
                    .associate { it.word.topicMeaningId to it.level },
            )
        }
        if (selected.isNotEmpty()) changes.update { it + 1 }
        return TopicLesson(pack.releaseId, current.name, selected)
    }

    /** Words for a game: up to [studied] from this topic's collection, then [fresh] more at the learner's level. */
    suspend fun playWords(
        topic: String, level: String?, studied: Int, fresh: Int, accept: (Word) -> Boolean = { true },
    ): List<Word> {
        val queries = lookupHistory?.recentQueries(owner).orEmpty()
        val current: OfflineTopic? = local.offlineTopic(topic)
        val recalls = current?.recalls.orEmpty()
        val difficulty = selectTopicDifficulty(initialLevel(level), recalls, studyDay())
        val pack = content.pack(topic, queries, emptySet()) ?: return emptyList()
        val ranked = selectTopicFlashcards(
            pack.candidates.filter { accept(it.word) }, current?.learned.orEmpty(), queries, difficulty, recalls, studyDay(), fresh,
        )
        return (current?.words.orEmpty().filter(accept).shuffled().take(studied) + ranked).distinctBy { it.id }
    }

    /** The learner's saved words, newest first. */
    suspend fun savedWords(limit: Int): List<Word> {
        val words = mutableListOf<Word>()
        var cursor: String? = null
        do {
            val page = local.saved(cursor)
            page.items.mapNotNullTo(words) { it.word?.takeIf { word -> word.meanings.isNotEmpty() } }
            cursor = page.cursor
        } while (cursor != null && words.size < limit)
        return words.take(limit)
    }

    private fun initialLevel(level: String?) = TopicLevel.parse(level) ?: TopicLevel.A1
}
