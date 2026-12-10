package com.fallen.data.store

import android.content.Context
import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.data.local.learning.OfflineTopic
import com.fallen.data.local.learning.OfflineTopicCandidate
import com.fallen.data.local.learning.OfflineTopicPack
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.model.selectTopicDifficulty
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal data class LearningTopic(val id: String, val title: String)
internal data class TopicLesson(
    val releaseId: String,
    val level: String,
    val words: List<Word>,
    val learnedMeaningIds: Set<String> = emptySet(),
    val total: Int = words.size,
    val reviewOnly: Boolean = false,
)

internal val Word.topicMeaningId: String get() = meanings.single().id

private const val STUDY_BATCH_SIZE = 10
private const val TOPIC_EARLY_TRIAL_STREAK = 3
private const val TOPIC_DOUBLE_TRIAL_STREAK = 6
private const val TOPIC_EARLY_TRIALS_AFTER_REGULAR = 2

internal class TopicStore(
    context: Context,
    private val callable: LearningCallable,
    owner: String,
    private val local: SQLiteLocalLearningStore,
) {
    private val packLock = Mutex()
    private val offlineChanges = MutableStateFlow(0)
    val offlineRevision = offlineChanges.asStateFlow()
    val offlineSync = OfflineTopicSync(
        callable,
        local,
        refreshPack = { topicId -> loadPack(topicId, refreshExpired = true) },
        collectionChanged = { offlineChanges.update { it + 1 } },
    )
    private val cache = context.getSharedPreferences("learning_topics", Context.MODE_PRIVATE)
    private val prefix = "$owner:"

    suspend fun cachedTopics(): List<LearningTopic>? = withContext(Dispatchers.IO) {
        cache.getString(prefix + "catalog", null)?.let { saved ->
            runCatching {
                val items = JSONArray(saved)
                List(items.length()) { index ->
                    val row = items.getJSONObject(index)
                    LearningTopic(row.getString("id"), row.getString("title"))
                }
            }.getOrNull()
        }
    }

    suspend fun topics(interests: List<String>, signedIn: Boolean): List<LearningTopic> {
        val input = mapOf("interestTopicIds" to interests, "useLearningProgress" to signedIn)
        val items = (callable.call("getLearningTopics", input)["items"] as? List<*>)
            ?: throw LearningException("INVALID_RESPONSE")
        val topics = items.map { item ->
            val row = item.asMap()
            LearningTopic(row.requiredText("id"), row.requiredText("title"))
        }
        withContext(Dispatchers.IO) {
            val saved = JSONArray()
            topics.forEach { saved.put(JSONObject().put("id", it.id).put("title", it.title)) }
            cache.edit().putString(prefix + "catalog", saved.toString()).apply()
        }
        return topics
    }

    suspend fun cachedLesson(topicId: String): TopicLesson? = withContext(Dispatchers.IO) {
        cache.getString(prefix + "lesson:" + topicId, null)?.let { saved ->
            runCatching {
                val row = JSONObject(saved)
                val words = row.getJSONArray("words")
                val learned = row.optJSONArray("learned")
                TopicLesson(
                    row.getString("release"), row.getString("level"),
                    List(words.length()) { LocalLearningCodec.readWord(words.getJSONObject(it)) },
                    if (learned == null) emptySet() else List(learned.length()) { learned.getString(it) }.toSet(),
                    total = row.optInt("total", words.length()),
                )
            }.getOrNull()
        }
    }

    suspend fun collection(
        topicId: String,
        level: String?,
        interests: List<String>,
        signedIn: Boolean,
    ): TopicLesson {
        val initial = TopicLevel.parse(level) ?: TopicLevel.A1
        var saved = local.offlineTopic(topicId)
        if (saved == null) {
            val legacy = cachedLesson(topicId)
            saved = local.updateOfflineTopic(topicId) { current ->
                current.copy(
                    words = (current.words + legacy?.words.orEmpty()).distinctBy(Word::topicMeaningId),
                    learned = current.learned + legacy?.learnedMeaningIds.orEmpty(),
                )
            }
        }
        if (saved.words.isNotEmpty()) return saved.asLesson(initial)
        if (signedIn && !saved.hasSyncedCollection) {
            offlineSync.refreshCollection(topicId, signedIn = true, timeoutMillis = 3_000)
            cachedOfflineCollection(topicId, level)?.let { return it }
        }
        return localLesson(topicId, initial, interests, signedIn, emptySet()).let {
            cachedOfflineCollection(topicId, level) ?: it
        }
    }

    suspend fun cachedOfflineCollection(topicId: String, level: String? = null): TopicLesson? =
        local.offlineTopic(topicId)?.takeIf { it.words.isNotEmpty() }
            ?.asLesson(TopicLevel.parse(level) ?: TopicLevel.A1)

    private fun OfflineTopic.asLesson(initial: TopicLevel) = TopicLesson(
        pack?.releaseId ?: words.firstOrNull()?.releaseId.orEmpty(),
        selectTopicDifficulty(initial, recalls, topicToday()).level.name, words, learned,
    )

    private fun topicToday() = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))

    private suspend fun loadPack(topicId: String, refreshExpired: Boolean = false, force: Boolean = false): OfflineTopicPack = packLock.withLock {
        val cached = local.offlineTopic(topicId)?.pack
        val now = System.currentTimeMillis()
        if (!force && cached != null && (!refreshExpired || (cached.includesHarder && now - cached.cachedAtMillis < TimeUnit.DAYS.toMillis(1)))) {
            return@withLock cached
        }
        val response = callable.call("getOfflineTopicPack", mapOf(
            "topicId" to topicId, "includeHarder" to true,
        ))
        val releaseId = response.requiredText("releaseId")
        val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        val candidates = items.map { item ->
            val row = item.asMap()
            OfflineTopicCandidate(
                row.topicWord(row["releaseId"] as? String ?: releaseId),
                row["scores"].asMap().mapNotNull { (key, value) -> (value as? Number)?.toDouble()?.let { key to it } }.toMap(),
                TopicLevel.parse(row["cefr"] as? String) ?: TopicLevel.A1,
            )
        }
        val pack = OfflineTopicPack(releaseId, now, candidates, includesHarder = true)
        local.updateOfflineTopic(topicId) { it.copy(pack = pack) }
        pack
    }

    private suspend fun localLesson(
        topicId: String,
        initial: TopicLevel,
        interests: List<String>,
        signedIn: Boolean,
        excluded: Set<String>,
        earlyRememberedStreak: Int = 0,
    ): TopicLesson {
        val pack = loadPack(topicId)
        val otherTopics = interests.filter { it != topicId }
        val ranked = pack.candidates.sortedWith(compareByDescending<OfflineTopicCandidate> { candidate ->
            val topicScore = candidate.scores[topicId] ?: 0.0
            val liked = otherTopics.mapNotNull(candidate.scores::get).maxOrNull()
            if (liked == null) topicScore else 0.6 * topicScore + 0.4 * liked
        }.thenBy { it.word.topicMeaningId })
        var selected = emptyList<Word>()
        var level = initial
        local.updateOfflineTopic(topicId) { current ->
            val alreadyCollected = current.words.mapTo(mutableSetOf(), Word::topicMeaningId)
            val difficulty = selectTopicDifficulty(initial, current.recalls, topicToday())
            level = difficulty.level
            val unseen = ranked.filterNot {
                it.word.topicMeaningId in current.learned || it.word.topicMeaningId in excluded
            }
            val fresh = unseen.filterNot { it.word.topicMeaningId in alreadyCollected }
            fun select(pool: List<OfflineTopicCandidate>): List<Word> {
                val challenges = pool.filter { it.level == difficulty.challengeLevel }.take(difficulty.challengeCount)
                val regular = pool.filter { it.level <= difficulty.level }.sortedByDescending { it.level }
                val nearestHigher = pool.asSequence()
                    .map(OfflineTopicCandidate::level)
                    .filter { it > difficulty.level }
                    .minOrNull()
                val requestedTrials = when {
                    earlyRememberedStreak < TOPIC_EARLY_TRIAL_STREAK || challenges.isNotEmpty() ||
                        regular.isEmpty() || nearestHigher == null -> 0
                    earlyRememberedStreak >= TOPIC_DOUBLE_TRIAL_STREAK -> 2
                    else -> 1
                }
                val trialCount = requestedTrials.coerceAtMost(
                    (STUDY_BATCH_SIZE - challenges.size - 1).coerceAtLeast(0),
                )
                val trialWords = if (trialCount == 0) emptyList() else pool.asSequence()
                    .filter { it.level == nearestHigher }
                    .take(trialCount)
                    .map(OfflineTopicCandidate::word)
                    .toList()
                val regularLimit = (STUDY_BATCH_SIZE - challenges.size - trialWords.size).coerceAtLeast(0)
                val regularWords = regular.take(regularLimit).map(OfflineTopicCandidate::word)
                if (trialWords.isEmpty()) return regularWords + challenges.map(OfflineTopicCandidate::word)
                val familiar = regularWords.take(TOPIC_EARLY_TRIALS_AFTER_REGULAR)
                return familiar + trialWords + regularWords.drop(familiar.size) +
                    challenges.map(OfflineTopicCandidate::word)
            }
            selected = select(fresh).ifEmpty { select(unseen) }
            if (selected.isEmpty()) {
                // Keep the starting level and recall-based challenge policy when it
                // has suitable words. Once that pool is exhausted, take a batch
                // from the nearest published higher level. Prefer fresh
                // additions, but let prior unlearned collection words fill the bridge.
                val nearestHigher = unseen.asSequence()
                    .map(OfflineTopicCandidate::level)
                    .filter { it > difficulty.level }
                    .minOrNull()
                if (nearestHigher != null) {
                    val bridge = (fresh.filter { it.level == nearestHigher } + unseen.filter { it.level == nearestHigher })
                        .distinctBy { it.word.topicMeaningId }
                    selected = bridge.take(STUDY_BATCH_SIZE).map(OfflineTopicCandidate::word)
                }
            }
            val additions = selected.filter { alreadyCollected.add(it.topicMeaningId) }
            current.copy(
                words = current.words + additions,
                pending = if (signedIn) current.pending + additions.map(Word::topicMeaningId) else current.pending,
            )
        }
        if (selected.isNotEmpty()) offlineChanges.update { it + 1 }
        return TopicLesson(pack.releaseId, level.name, selected)
    }

    suspend fun lesson(
        topicId: String,
        level: String?,
        interests: List<String>,
        signedIn: Boolean,
        excludeMeaningIds: Set<String> = emptySet(),
        refreshPackIfEmpty: Boolean = false,
        earlyRememberedStreak: Int = 0,
    ): TopicLesson {
        val initial = TopicLevel.parse(level) ?: TopicLevel.A1
        val cached = localLesson(topicId, initial, interests, signedIn, excludeMeaningIds, earlyRememberedStreak)
        if (!refreshPackIfEmpty || cached.words.isNotEmpty()) return cached
        loadPack(topicId, force = true)
        return localLesson(topicId, initial, interests, signedIn, excludeMeaningIds, earlyRememberedStreak)
    }
}

internal fun Map<String, Any?>.topicWord(releaseId: String = requiredText("releaseId")): Word {
    val meaning = this["meaning"].asMap()
    if (meaning.requiredText("id") != requiredText("meaningId")) throw LearningException("INVALID_RESPONSE")
    return LearningResponseMapper.word(this + mapOf("releaseId" to releaseId, "meanings" to listOf(meaning)))
}

private fun Map<String, Any?>.requiredText(key: String): String =
    (get(key) as? String)?.takeIf(String::isNotBlank) ?: throw LearningException("INVALID_RESPONSE")
