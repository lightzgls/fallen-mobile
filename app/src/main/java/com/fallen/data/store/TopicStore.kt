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
import com.fallen.data.local.learning.TopicMemory
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.model.Word
import com.fallen.domain.model.mergeTopicRecalls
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
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.text.Normalizer
import java.util.Locale

internal data class LearningTopic(val id: String, val title: String)
internal data class TopicLesson(
    val releaseId: String,
    val level: String,
    val words: List<Word>,
    val learnedMeaningIds: Set<String> = emptySet(),
    val nextPosition: Long? = null,
    val total: Int = words.size,
    val recalls: List<TopicRecall> = emptyList(),
    val reviewOnly: Boolean = false,
)

internal val Word.topicMeaningId: String get() = meanings.single().id

private fun lookupKey(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)

private const val STUDY_BATCH_SIZE = 10
private const val SYNC_BATCH_SIZE = 30

internal class TopicStore(
    context: Context,
    private val callable: LearningCallable,
    private val owner: String,
    private val local: SQLiteLocalLearningStore,
    private val lookupHistory: HistoryStore? = null,
    private val feedback: AdaptiveFeedbackStore? = null,
) {
    private val syncLock = Mutex()
    private val packLock = Mutex()
    private var rankedPackKey: Pair<String, List<String>>? = null
    private var rankedPack: OfflineTopicPack? = null
    private val offlineSyncLock = Mutex()
    private val offlineChanges = MutableStateFlow(0)
    val offlineRevision = offlineChanges.asStateFlow()
    private val cache = context.getSharedPreferences("learning_topics", Context.MODE_PRIVATE)
    private val prefix = "$owner:"

    suspend fun syncStudy(inBatches: Boolean = false) = syncLock.withLock {
        val queued = local.pendingTopicStudy()
        var offset = 0
        while (offset < queued.size) {
            val first = queued[offset]
            var end = offset + 1
            while (inBatches && end < queued.size && end - offset < SYNC_BATCH_SIZE &&
                queued[end].releaseId == first.releaseId && queued[end].topicId == first.topicId
            ) {
                end++
            }
            val batch = queued.subList(offset, end)
            val commandId = if (batch.size == 1) first.commandId else UUID.nameUUIDFromBytes(
                batch.joinToString(",") { it.commandId }.toByteArray(Charsets.UTF_8),
            ).toString()
            try {
                callable.call("recordTopicStudy", mapOf(
                    "commandId" to commandId,
                    "topicId" to first.topicId,
                    "releaseId" to first.releaseId,
                    "attempts" to batch.map { event ->
                        mapOf("meaningId" to event.meaningId, "outcome" to event.outcome, "occurredAt" to event.occurredAt)
                    },
                ))
            } catch (error: LearningException) {
                // The active catalog cannot accept results for a retired release.
                if (error.code != "RELEASE_UNAVAILABLE") throw error
            }
            local.acknowledgeTopicStudy(batch.map { it.commandId })
            offset = end
        }
    }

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
            try {
                withTimeoutOrNull(3_000) { syncOfflineTopic(topicId, signedIn = true, pull = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Use the downloaded pack when cloud progress is unavailable.
            }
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
        val pack = OfflineTopicPack(
            releaseId, now, candidates, includesHarder = true, recentSearchOrder = order,
            indexedMeaningCount = (response["indexedMeaningCount"] as? Number)?.toInt() ?: 0,
        )
        local.updateOfflineTopic(topicId) { it.copy(pack = pack) }
        pack.also {
            rankedPackKey = rankingKey
            rankedPack = it.takeIf { recentQueries.isEmpty() || order.isNotEmpty() }
        }
    }

    private suspend fun localLesson(
        topicId: String,
        initial: TopicLevel,
        interests: List<String>,
        signedIn: Boolean,
        excluded: Set<String>,
    ): TopicLesson {
        val pack = loadPack(topicId)
        val otherTopics = interests.filter { it != topicId }
        val recentRank = pack.recentSearchOrder.withIndex().associate { it.value to it.index }
        val ranked = pack.candidates.sortedWith(compareBy<OfflineTopicCandidate> {
            recentRank[it.word.topicMeaningId] ?: Int.MAX_VALUE
        }.thenByDescending { candidate ->
            val topicScore = candidate.scores[topicId] ?: 0.0
            val liked = otherTopics.mapNotNull(candidate.scores::get).maxOrNull()
            if (liked == null) topicScore else 0.6 * topicScore + 0.4 * liked
        }.thenBy { it.word.topicMeaningId })
        val learned = local.learnedTopicMeaningIds() + feedback?.encountered(owner).orEmpty()
        val lookedUp = lookupHistory?.recentQueries(owner).orEmpty().map { lookupKey(it) }.toSet()
        var selected = emptyList<Word>()
        var level = initial
        local.updateOfflineTopic(topicId) { current ->
            val alreadyCollected = current.words.mapTo(mutableSetOf(), Word::topicMeaningId)
            val difficulty = selectTopicDifficulty(initial, current.recalls, topicToday())
            level = difficulty.level
            val unseen = ranked.filterNot {
                it.word.topicMeaningId in learned || it.word.topicMeaningId in current.learned ||
                    it.word.topicMeaningId in excluded || lookupKey(it.word.spelling) in lookedUp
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
            selected = select(fresh).ifEmpty { select(unseen) }
            val additions = selected.filter { alreadyCollected.add(it.topicMeaningId) }
            current.copy(
                words = current.words + additions,
                pending = if (signedIn) current.pending + additions.map(Word::topicMeaningId) else current.pending,
            )
        }
        if (selected.isNotEmpty()) offlineChanges.update { it + 1 }
        return TopicLesson(pack.releaseId, level.name, selected)
    }

    suspend fun syncPendingTopics(activeTopicId: String?, signedIn: Boolean) {
        val pending = if (signedIn) local.pendingOfflineTopicIds() else emptyList()
        for (topicId in (pending + listOfNotNull(activeTopicId)).distinct()) {
            syncOfflineTopic(topicId, signedIn)
        }
        if (signedIn) syncStudy(inBatches = true)
    }

    suspend fun syncOfflineTopic(topicId: String, signedIn: Boolean, pull: Boolean = false) = offlineSyncLock.withLock {
        val state = local.offlineTopic(topicId) ?: return@withLock
        if (signedIn) {
            val pending = state.words.filter { it.topicMeaningId in state.pending }
            for ((releaseId, words) in pending.groupBy { it.releaseId }) {
                if (releaseId == null) continue
                for (chunk in words.chunked(SYNC_BATCH_SIZE)) {
                    val ids = chunk.map(Word::topicMeaningId)
                    val response = callable.call("syncOfflineTopic", mapOf(
                        "topicId" to topicId,
                        "releaseId" to releaseId, "meaningIds" to ids,
                    ))
                    if (response["meaningIds"] != ids) throw LearningException("INVALID_RESPONSE")
                    local.updateOfflineTopic(topicId) { it.copy(pending = it.pending - ids.toSet()) }
                }
            }
            val hadRatings = local.pendingTopicStudy().isNotEmpty()
            if (hadRatings) syncStudy(inBatches = true)
            if (pull || pending.isNotEmpty() || hadRatings || !state.hasSyncedCollection) {
                var after: Long? = null
                var previous = state
                do {
                    val page = collectedPage(topicId, after)
                    val updated = local.updateOfflineTopic(topicId) { current ->
                        current.copy(
                            words = (current.words + page.words).distinctBy(Word::topicMeaningId),
                            learned = current.learned + page.learnedMeaningIds,
                            recalls = mergeTopicRecalls(current.recalls, page.recalls),
                            hasSyncedCollection = page.nextPosition == null,
                        )
                    }
                    if (updated.words != previous.words || updated.learned != previous.learned || updated.recalls != previous.recalls) offlineChanges.update { it + 1 }
                    previous = updated
                    after = page.nextPosition
                } while (after != null)
            }
        }
        loadPack(topicId, refreshExpired = true)
    }

    private suspend fun collectedPage(topicId: String, after: Long?): TopicLesson {
        val response = callable.call("getTopicCollection", buildMap {
            put("topicId", topicId)
            if (after != null) put("after", after)
        })
        val words = response.words()
        val releases = words.associate { it.topicMeaningId to it.releaseId }
        val memories = (response["studiedMeanings"] as? List<*>).orEmpty().mapNotNull { item ->
            val row = item.asMap()
            val meaningId = row["meaningId"] as? String ?: return@mapNotNull null
            val releaseId = releases[meaningId] ?: return@mapNotNull null
            val learnedAt = row["learnedAt"] as? String ?: return@mapNotNull null
            meaningId to TopicMemory(topicId, releaseId, learnedAt, row["lastReviewDay"] as? String)
        }.toMap()
        local.mergeTopicMemories(memories)
        val recalls = (response["reviewEvidence"] as? List<*>).orEmpty().mapNotNull { item ->
            val row = item.asMap()
            val meaningId = row["meaningId"] as? String ?: return@mapNotNull null
            val cefr = TopicLevel.parse(row["cefr"] as? String) ?: return@mapNotNull null
            val day = row["day"] as? String ?: return@mapNotNull null
            val remembered = row["remembered"] as? Boolean ?: return@mapNotNull null
            TopicRecall(meaningId, cefr, LocalDate.parse(day), remembered)
        }
        return TopicLesson(
            words.firstOrNull()?.releaseId.orEmpty(), TopicLevel.A1.name, words,
            (response["learnedMeaningIds"] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
            nextPosition = (response["nextPosition"] as? Number)?.toLong(),
            total = (response["total"] as? Number)?.toInt() ?: words.size,
            recalls = recalls,
        )
    }

    suspend fun lesson(
        topicId: String,
        level: String?,
        interests: List<String>,
        signedIn: Boolean,
        excludeMeaningIds: Set<String> = emptySet(),
        refreshPackIfEmpty: Boolean = false,
    ): TopicLesson {
        val initial = TopicLevel.parse(level) ?: TopicLevel.A1
        val cached = localLesson(topicId, initial, interests, signedIn, excludeMeaningIds)
        if (!refreshPackIfEmpty || cached.words.isNotEmpty()) return cached
        loadPack(topicId, force = true, excluded = excludeMeaningIds)
        return localLesson(topicId, initial, interests, signedIn, excludeMeaningIds)
    }

    private fun Map<String, Any?>.words(): List<Word> {
        val items = this["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return items.map { item ->
            val row = item.asMap()
            row.topicWord(row.requiredText("releaseId"))
        }
    }

    private fun Map<String, Any?>.topicWord(releaseId: String): Word {
        val meaning = this["meaning"].asMap()
        if (meaning.requiredText("id") != requiredText("meaningId")) throw LearningException("INVALID_RESPONSE")
        return LearningResponseMapper.word(this + mapOf("releaseId" to releaseId, "meanings" to listOf(meaning)))
    }

    private fun Map<String, Any?>.requiredText(key: String): String =
        (get(key) as? String)?.takeIf(String::isNotBlank) ?: throw LearningException("INVALID_RESPONSE")
}
