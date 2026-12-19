package com.fallen.data.store

import com.fallen.core.errors.LearningException
import com.fallen.data.content.TopicSenses
import com.fallen.data.local.learning.OfflineTopic
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.model.isAccountOwner
import com.fallen.domain.model.selectTopicDifficulty
import com.fallen.domain.model.topicMeaningId
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.TopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

internal fun lookupKey(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)

private const val STUDY_BATCH_SIZE = 10

/**
 * Topics and lessons of one learner, chosen on the device from the bundled [content]. The backend
 * only stores an account's collection; see [offlineSync].
 */
internal class TopicStore(
    callable: LearningCallable,
    private val owner: String,
    private val local: SQLiteLocalLearningStore,
    private val content: TopicSenses,
    private val lookupHistory: HistoryStore? = null,
    private val feedback: AdaptiveFeedbackStore? = null,
) : TopicRepository {
    private val signedIn = isAccountOwner(owner)
    private val changes = MutableStateFlow(0)
    override val collectionRevision: StateFlow<Int> = changes.asStateFlow()
    val offlineSync = OfflineTopicSync(callable, local, collectionChanged = { changes.update { it + 1 } })

    override suspend fun syncCollection(topicId: String) {
        if (signedIn) offlineSync.refreshCollection(topicId)
    }

    override suspend fun syncPendingTopics(activeTopicId: String?) {
        if (signedIn) offlineSync.syncPendingTopics(activeTopicId)
    }

    override suspend fun topics(): List<LearningTopic> = content.topics()

    override suspend fun collection(topicId: String, level: String?): TopicLesson {
        saved(topicId, level)?.let { return it }
        val first = nextLesson(topicId, level, emptySet(), refill = false)
        return saved(topicId, level) ?: first
    }

    override suspend fun lesson(topicId: String, level: String?, excludeMeaningIds: Set<String>): TopicLesson =
        nextLesson(topicId, level, excludeMeaningIds, refill = true)

    /** The words handed out for this topic so far, or null before the first lesson. */
    private suspend fun saved(topicId: String, level: String?): TopicLesson? =
        local.offlineTopic(topicId)?.takeIf { it.words.isNotEmpty() }?.let { topic ->
            TopicLesson(
                releaseId = topic.words.first().releaseId.orEmpty(),
                level = selectTopicDifficulty(initialLevel(level), topic.recalls, topicToday()).level.name,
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
        val today = topicToday()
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
                words = topic.words + additions,
                levels = topic.levels + pack.candidates.filter { it.word.topicMeaningId in collected }
                    .associate { it.word.topicMeaningId to it.level },
                pending = if (signedIn) topic.pending + additions.map(Word::topicMeaningId) else topic.pending,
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
        val difficulty = selectTopicDifficulty(initialLevel(level), recalls, topicToday())
        val pack = content.pack(topic, queries, emptySet()) ?: return emptyList()
        val ranked = selectTopicFlashcards(
            pack.candidates.filter { accept(it.word) }, current?.learned.orEmpty(), queries, difficulty, recalls, topicToday(), fresh,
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

    private fun topicToday() = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
}

internal fun Map<String, Any?>.topicWord(releaseId: String = requiredText("releaseId")): Word {
    val meaning = this["meaning"].asMap()
    if (meaning.requiredText("id") != requiredText("meaningId")) throw LearningException("INVALID_RESPONSE")
    return LearningResponseMapper.word(this + mapOf("releaseId" to releaseId, "meanings" to listOf(meaning)))
}

private fun Map<String, Any?>.requiredText(key: String): String =
    (get(key) as? String)?.takeIf(String::isNotBlank) ?: throw LearningException("INVALID_RESPONSE")
