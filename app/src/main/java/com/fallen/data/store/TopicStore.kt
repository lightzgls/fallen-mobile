package com.fallen.data.store

import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import com.fallen.domain.port.TopicRepository
import kotlinx.coroutines.flow.StateFlow
import android.content.Context
import com.fallen.data.local.dictionary.OfflineKala
import com.fallen.core.network.offline
import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.data.local.learning.OfflineTopic
import com.fallen.data.local.learning.OfflineTopicCandidate
import com.fallen.data.local.learning.OfflineTopicPack
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.model.Word
import com.fallen.domain.model.selectTopicDifficulty
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.text.Normalizer
import java.util.Locale
import com.fallen.domain.model.topicMeaningId

internal fun lookupKey(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)

private const val STUDY_BATCH_SIZE = 10

internal class TopicStore(
    context: Context,
    private val callable: LearningCallable,
    private val owner: String,
    private val local: SQLiteLocalLearningStore,
    private val lookupHistory: HistoryStore? = null,
    private val feedback: AdaptiveFeedbackStore? = null,
) : TopicRepository {
    private val app = context.applicationContext
    private val packLock = Mutex()
    private var rankedPackKey: Pair<String, List<String>>? = null
    private var rankedPack: OfflineTopicPack? = null
    private var lookupPack: Pair<String, OfflineTopicPack>? = null
    private val offlineChanges = MutableStateFlow(0)
    override val offlineRevision: StateFlow<Int> = offlineChanges.asStateFlow()
    val offlineSync = OfflineTopicSync(
        callable,
        local,
        refreshPack = { topicId -> loadPack(topicId, refreshExpired = true) },
        collectionChanged = { offlineChanges.update { it + 1 } },
    )
    private val cache = context.getSharedPreferences("learning_topics", Context.MODE_PRIVATE)
    private val prefix = "$owner:"

    override suspend fun refreshCollection(topicId: String, signedIn: Boolean) =
        offlineSync.refreshCollection(topicId, signedIn)

    override suspend fun syncPendingTopics(activeTopicId: String?, signedIn: Boolean) =
        offlineSync.syncPendingTopics(activeTopicId, signedIn)

    override suspend fun cachedTopics(): List<LearningTopic>? = withContext(Dispatchers.IO) {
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

    override suspend fun topics(interests: List<String>, signedIn: Boolean): List<LearningTopic> {
        if (app.offline()) {
            val catalog = withContext(Dispatchers.IO) { OfflineKala.open(app)?.topics() }
            if (catalog != null) return catalog.map { LearningTopic(it.first, it.second) }
            cachedTopics()?.let { return it }
        }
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

    override suspend fun cachedLesson(topicId: String): TopicLesson? = withContext(Dispatchers.IO) {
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

    override suspend fun collection(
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
        if (signedIn && !saved.hasSyncedCollection && !app.offline()) {
            offlineSync.refreshCollection(topicId, signedIn = true, timeoutMillis = 3_000)
            cachedOfflineCollection(topicId, level)?.let { return it }
        }
        return localLesson(topicId, initial, interests, signedIn, emptySet()).let {
            cachedOfflineCollection(topicId, level) ?: it
        }
    }

    override suspend fun cachedOfflineCollection(topicId: String, level: String?): TopicLesson? =
        local.offlineTopic(topicId)?.takeIf { it.words.isNotEmpty() }
            ?.asLesson(TopicLevel.parse(level) ?: TopicLevel.A1)

    private fun OfflineTopic.asLesson(initial: TopicLevel) = TopicLesson(
        pack?.releaseId ?: words.firstOrNull()?.releaseId.orEmpty(),
        selectTopicDifficulty(initial, recalls, topicToday()).level.name, words, learned,
    )

    private fun topicToday() = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))

    private suspend fun loadPack(
        topicId: String, refreshExpired: Boolean = false, force: Boolean = false,
        excluded: Set<String> = emptySet(),
    ): OfflineTopicPack = packLock.withLock {
        val cached = local.offlineTopic(topicId)?.pack
        val now = System.currentTimeMillis()
        val recentQueries = lookupHistory?.recentQueries(owner).orEmpty()
        val rankingKey = topicId to recentQueries
        val needsFullIndex = lookupHistory != null && cached?.releaseId?.startsWith("kala-local-") == true &&
            cached.indexedMeaningCount == 0
        if (!force && !needsFullIndex && cached != null &&
            (!refreshExpired || (cached.includesHarder && now - cached.cachedAtMillis < TimeUnit.DAYS.toMillis(1)))) {
            if (recentQueries.isEmpty()) return@withLock cached
            rankedPack?.takeIf { rankedPackKey == rankingKey && it.cachedAtMillis == cached.cachedAtMillis }
                ?.let { return@withLock it }
        }
        val request = buildMap {
            put("topicId", topicId)
            put("includeHarder", true)
            if (recentQueries.isNotEmpty()) put("recentQueries", recentQueries)
            if (lookupHistory != null) {
                val known = local.learnedTopicMeaningIds() + feedback?.encountered(owner).orEmpty() + excluded
                val valid = known.filter { CALLABLE_MEANING_ID.matches(it) }
                if (valid.isNotEmpty()) put("excludeMeaningIds", valid)
            }
        }
        val response = try {
            callable.call("getOfflineTopicPack", request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!force && cached != null && (recentQueries.isNotEmpty() || needsFullIndex)) return@withLock cached
            throw e
        }
        val pack = readPack(response, now)
        val order = pack.recentSearchOrder
        local.updateOfflineTopic(topicId) { it.copy(pack = pack) }
        pack.also {
            rankedPackKey = rankingKey
            rankedPack = it.takeIf { recentQueries.isEmpty() || order.isNotEmpty() }
        }
    }

    private fun readPack(response: Map<String, Any?>, now: Long): OfflineTopicPack {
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
        val order = (response["recentSearchOrder"] as? List<*>).orEmpty().filterIsInstance<String>()
        return OfflineTopicPack(
            releaseId, now, candidates, includesHarder = true, recentSearchOrder = order,
            indexedMeaningCount = (response["indexedMeaningCount"] as? Number)?.toInt() ?: 0,
        )
    }

    // The search-ranked pack can omit the exact headwords in its lookup context.
    // Reuse the regular topic pack to recover those headwords without bypassing topic or level checks.
    private suspend fun lookupCandidates(
        topicId: String,
        pack: OfflineTopicPack,
        queries: List<String>,
    ): List<OfflineTopicCandidate> {
        if (queries.isEmpty() || pack.indexedMeaningCount == 0 || pack.recentSearchOrder.isEmpty()) return emptyList()
        val lookedUp = queries.take(12).map(::lookupKey).toSet()
        val base = withTimeoutOrNull(1_200) {
            packLock.withLock {
                val now = System.currentTimeMillis()
                lookupPack?.takeIf { (cachedTopic, saved) ->
                    cachedTopic == topicId && saved.releaseId == pack.releaseId &&
                        now - saved.cachedAtMillis < TimeUnit.DAYS.toMillis(1)
                }?.second ?: try {
                    readPack(callable.call("getOfflineTopicPack", mapOf("topicId" to topicId, "includeHarder" to true)), now)
                        .takeIf { it.releaseId == pack.releaseId }
                        ?.also { lookupPack = topicId to it }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }
        return base?.candidates.orEmpty().filter { lookupKey(it.word.spelling) in lookedUp }
    }

    private suspend fun localLesson(
        topicId: String,
        initial: TopicLevel,
        interests: List<String>,
        signedIn: Boolean,
        excluded: Set<String>,
        flashcardRanking: Boolean = false,
    ): TopicLesson {
        val recentQueries = lookupHistory?.recentQueries(owner).orEmpty()
        val learned = local.learnedTopicMeaningIds() + feedback?.encountered(owner).orEmpty()
        val offline = if (app.offline()) OfflineKala.open(app) else null
        val pack = if (offline != null) {
            withContext(Dispatchers.IO) { offline.pack(topicId, recentQueries, learned + excluded) }
        } else loadPack(topicId)
        val extra = if (flashcardRanking) lookupCandidates(topicId, pack, recentQueries) else emptyList()
        val otherTopics = interests.filter { it != topicId }
        val recentRank = pack.recentSearchOrder.withIndex().associate { it.value to it.index }
        val candidates = if (extra.isEmpty()) pack.candidates else (pack.candidates + extra).distinctBy { it.word.topicMeaningId }
        val ranked = candidates.sortedWith(compareBy<OfflineTopicCandidate> {
            recentRank[it.word.topicMeaningId] ?: Int.MAX_VALUE
        }.thenByDescending { candidate ->
            val topicScore = candidate.scores[topicId] ?: 0.0
            val liked = otherTopics.mapNotNull(candidate.scores::get).maxOrNull()
            if (liked == null) topicScore else 0.6 * topicScore + 0.4 * liked
        }.thenBy { it.word.topicMeaningId })
        val lookedUp = recentQueries.map(::lookupKey).toSet()
        val today = topicToday()
        var selected = emptyList<Word>()
        var level = initial
        local.updateOfflineTopic(topicId) { current ->
            val alreadyCollected = current.words.mapTo(mutableSetOf(), Word::topicMeaningId)
            val difficulty = selectTopicDifficulty(initial, current.recalls, today)
            level = difficulty.level
            val seenSpellings = if (flashcardRanking && excluded.isNotEmpty()) {
                (current.words.asSequence() + ranked.asSequence().map { it.word })
                    .filter { it.topicMeaningId in excluded }.map { lookupKey(it.spelling) }.toSet()
            } else {
                emptySet()
            }
            val unseen = ranked.filterNot {
                it.word.topicMeaningId in learned || it.word.topicMeaningId in current.learned ||
                    it.word.topicMeaningId in excluded || lookupKey(it.word.spelling) in seenSpellings ||
                    (!flashcardRanking && lookupKey(it.word.spelling) in lookedUp)
            }
            val fresh = unseen.filterNot { it.word.topicMeaningId in alreadyCollected }
            fun select(pool: List<OfflineTopicCandidate>): List<Word> {
                val challenges = pool.filter { it.level == difficulty.challengeLevel }
                    .distinctBy { it.word.id }.take(difficulty.challengeCount)
                val challengeWords = challenges.mapTo(mutableSetOf()) { it.word.id }
                val regular = pool.filter { it.level <= difficulty.level && it.word.id !in challengeWords }
                    .sortedByDescending { it.level }.distinctBy { it.word.id }
                return (regular.take(STUDY_BATCH_SIZE - challenges.size) + challenges).map(OfflineTopicCandidate::word)
            }
            selected = if (flashcardRanking) {
                selectTopicFlashcards(unseen, alreadyCollected, recentQueries, difficulty, current.recalls, today, STUDY_BATCH_SIZE)
            } else {
                select(fresh).ifEmpty { select(unseen) }
            }
            val additions = selected.filter { alreadyCollected.add(it.topicMeaningId) }
            current.copy(
                words = current.words + additions,
                levels = current.levels + ranked.filter { it.word.topicMeaningId in alreadyCollected }
                    .associate { it.word.topicMeaningId to it.level },
                pending = if (signedIn) current.pending + additions.map(Word::topicMeaningId) else current.pending,
            )
        }
        if (selected.isNotEmpty()) offlineChanges.update { it + 1 }
        return TopicLesson(pack.releaseId, level.name, selected)
    }

    suspend fun battleWords(kala: OfflineKala, topic: String, level: String?, queries: List<String>): List<Word> {
        val current = local.offlineTopic(topic)
        val recalls = current?.recalls.orEmpty()
        val difficulty = selectTopicDifficulty(TopicLevel.parse(level) ?: TopicLevel.A1, recalls, topicToday())
        val pack = kala.pack(topic, queries, emptySet())
        val ranked = selectTopicFlashcards(
            pack.candidates, current?.learned.orEmpty(), queries, difficulty, recalls, topicToday(), 28,
        )
        return (current?.words.orEmpty().shuffled().take(5) + ranked).distinctBy { it.id }
    }

    /** Words saved on this device, newest first; Survival Journey draws from them when it runs locally. */
    suspend fun savedBattleWords(limit: Int = 60): List<Word> {
        val words = mutableListOf<Word>()
        var cursor: String? = null
        do {
            val page = local.saved(cursor)
            page.items.mapNotNullTo(words) { it.word?.takeIf { word -> word.meanings.isNotEmpty() } }
            cursor = page.cursor
        } while (cursor != null && words.size < limit)
        return words.take(limit)
    }

    override suspend fun lesson(
        topicId: String,
        level: String?,
        interests: List<String>,
        signedIn: Boolean,
        excludeMeaningIds: Set<String>,
        refreshPackIfEmpty: Boolean,
    ): TopicLesson {
        val initial = TopicLevel.parse(level) ?: TopicLevel.A1
        val cached = localLesson(topicId, initial, interests, signedIn, excludeMeaningIds, flashcardRanking = true)
        if (!refreshPackIfEmpty || cached.words.isNotEmpty() || app.offline()) return cached
        loadPack(topicId, force = true, excluded = excludeMeaningIds)
        return localLesson(topicId, initial, interests, signedIn, excludeMeaningIds, flashcardRanking = true)
    }
}

internal fun Map<String, Any?>.topicWord(releaseId: String = requiredText("releaseId")): Word {
    val meaning = this["meaning"].asMap()
    if (meaning.requiredText("id") != requiredText("meaningId")) throw LearningException("INVALID_RESPONSE")
    return LearningResponseMapper.word(this + mapOf("releaseId" to releaseId, "meanings" to listOf(meaning)))
}

private fun Map<String, Any?>.requiredText(key: String): String =
    (get(key) as? String)?.takeIf(String::isNotBlank) ?: throw LearningException("INVALID_RESPONSE")
