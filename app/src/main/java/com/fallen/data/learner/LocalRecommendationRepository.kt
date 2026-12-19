package com.fallen.data.learner

import com.fallen.core.errors.LearningException
import com.fallen.data.content.TopicSenses
import com.fallen.data.store.lookupKey
import com.fallen.data.store.selectTopicFlashcards
import com.fallen.domain.model.AdaptationSummary
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.model.selectTopicDifficulty
import com.fallen.domain.model.topicMeaningId
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.RecommendationRepository
import java.time.LocalDate
import java.time.ZoneId

private const val SESSION_SIZE = 10
private const val MAX_TOPICS = 3
private const val MAX_CHALLENGES = 2

/** What the learner did that steers the next suggestion. */
internal interface LearnerProgress {
    suspend fun learnedMeanings(owner: String): Set<String>
    suspend fun encounteredMeanings(owner: String): Set<String>
    suspend fun recalls(owner: String, topicId: String): List<TopicRecall>
    suspend fun lastTopic(owner: String): String?
}

/**
 * Suggests a session from the bundled topics: the topic looked up most lately, the one studied last
 * and the learner's interests take turns, at the learner's level and without words already met.
 */
internal class LocalRecommendationRepository(
    private val content: TopicSenses,
    private val history: HistoryStore,
    private val progress: LearnerProgress,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) },
) : RecommendationRepository {
    private class Lane(val topicId: String, val level: TopicLevel, words: List<RecommendedWordItem>) {
        val regular = words.filterNot(RecommendedWordItem::isChallenge).toMutableList()
        val challenges = words.filter(RecommendedWordItem::isChallenge).toMutableList()
        var taken = 0
    }

    override suspend fun fetchSession(owner: String, profile: LearnerProfile, feedback: AdaptiveFeedbackSnapshot) =
        fetchAlternative(owner, profile, feedback, emptySet())

    override suspend fun fetchAlternative(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot,
        excluded: Set<String>,
    ): RecommendedSession {
        val titles = content.topics().associate { it.id to it.title }
        if (titles.isEmpty()) throw LearningException("RELEASE_UNAVAILABLE")
        val requested = profile.level ?: CefrLevel.A1
        val queries = history.recentQueries(owner)
        val topics = topicsFor(owner, profile, queries, titles.keys)
        val learned = progress.learnedMeanings(owner) + feedback.rememberedMeaningIds + excluded
        val met = learned + progress.encounteredMeanings(owner)

        var lanes = lanes(owner, topics, requested, feedback, queries, met)
        // Everything in reach was met before: words that were shown but never learned are the next best.
        if (lanes.isEmpty()) lanes = lanes(owner, topics, requested, feedback, queries, learned)

        val items = deal(lanes)
        val primary = lanes.firstOrNull { it.topicId == items.firstOrNull()?.topicId }
        val topicId = primary?.topicId ?: topics.first()
        val effective = primary?.level?.let { CefrLevel.valueOf(it.name) } ?: requested
        val topicCount = items.distinctBy { it.topicId }.size
        val releaseId = items.firstOrNull()?.releaseId.orEmpty()
        return RecommendedSession(
            id = "local-$topicId-${effective.code.lowercase()}-$releaseId",
            title = if (topicCount > 1) "Buổi học theo sở thích và tra cứu" else "Buổi học · ${titles[topicId]}",
            topicId = topicId,
            topicLabel = if (topicCount > 1) "$topicCount chủ đề" else titles[topicId] ?: topicId,
            level = requested,
            releaseId = releaseId,
            items = items,
            generatedAtMillis = clock(),
            effectiveLevel = effective,
            adaptationSummary = adaptation(requested, effective, items, feedback.hasHistory),
        )
    }

    private suspend fun topicsFor(owner: String, profile: LearnerProfile, queries: List<String>, known: Set<String>): List<String> {
        val interests = normalizeLegacyTopicIds(profile.selectedTopicIds, known).filter { it in known }
        // Start from another interest each day, so more than three still all get their turn.
        val offset = if (interests.isEmpty()) 0 else Math.floorMod(today().toEpochDay(), interests.size.toLong()).toInt()
        val wanted = content.topicsOf(queries).take(1) + listOfNotNull(progress.lastTopic(owner)) +
            interests.drop(offset) + interests.take(offset)
        return wanted.filter { it in known }.distinct().take(MAX_TOPICS).ifEmpty { listOf(known.first()) }
    }

    private suspend fun lanes(
        owner: String,
        topics: List<String>,
        requested: CefrLevel,
        feedback: AdaptiveFeedbackSnapshot,
        queries: List<String>,
        excluded: Set<String>,
    ): List<Lane> = topics.mapNotNull { topicId ->
        val recalls = progress.recalls(owner, topicId)
        val difficulty = selectTopicDifficulty(TopicLevel.valueOf(requested.name), recalls, today()).let {
            // Nothing harder right after a session that went badly.
            if ((feedback.recentAccuracyPercent ?: 100) <= 50) it.copy(challengeCount = 0) else it
        }
        val pack = content.pack(topicId, emptyList(), excluded) ?: return@mapNotNull null
        val lookedUp = queries.mapTo(mutableSetOf(), ::lookupKey)
        val candidates = pack.candidates.filterNot { lookupKey(it.word.spelling) in lookedUp }
        val levels = candidates.associate { it.word.topicMeaningId to it.level }
        val words = selectTopicFlashcards(candidates, emptySet(), emptyList(), difficulty, recalls, today(), SESSION_SIZE)
        if (words.isEmpty()) return@mapNotNull null
        Lane(topicId, difficulty.level, words.map { word ->
            val level = levels.getValue(word.topicMeaningId)
            word.asItem(topicId, CefrLevel.valueOf(level.name), isChallenge = level > difficulty.level)
        })
    }

    /** Takes words from each topic in turn, with the harder ones at the end. */
    private fun deal(lanes: List<Lane>): List<RecommendedWordItem> {
        val used = mutableSetOf<String>()
        fun take(lane: Lane, pool: MutableList<RecommendedWordItem>): RecommendedWordItem? {
            while (pool.isNotEmpty()) {
                val item = pool.removeAt(0)
                if (used.add(lookupKey(item.spelling))) return item.also { lane.taken++ }
            }
            return null
        }
        val challenges = mutableListOf<RecommendedWordItem>()
        var withChallenges = lanes
        while (challenges.size < MAX_CHALLENGES && withChallenges.isNotEmpty()) {
            withChallenges = withChallenges.filter { lane ->
                challenges.size < MAX_CHALLENGES && take(lane, lane.challenges)?.let(challenges::add) == true
            }
        }
        val regular = mutableListOf<RecommendedWordItem>()
        while (regular.size + challenges.size < SESSION_SIZE) {
            val next = lanes.sortedBy(Lane::taken).firstNotNullOfOrNull { take(it, it.regular) } ?: break
            regular += next
        }
        return regular + challenges
    }

    private fun Word.asItem(topicId: String, level: CefrLevel, isChallenge: Boolean): RecommendedWordItem {
        val meaning = meanings.single()
        return RecommendedWordItem(
            wordId = id,
            wordVersion = version,
            releaseId = releaseId.orEmpty(),
            spelling = spelling,
            phonetic = phonetic,
            meaningId = meaning.id,
            partOfSpeech = meaning.partOfSpeech,
            meaningText = meaning.text,
            example = meaning.example,
            translation = meaning.translation,
            image = meaning.image,
            level = level,
            isChallenge = isChallenge,
            topicId = topicId,
        )
    }

    private fun adaptation(
        requested: CefrLevel,
        effective: CefrLevel,
        items: List<RecommendedWordItem>,
        hasHistory: Boolean,
    ): AdaptationSummary? {
        val challenges = items.filter(RecommendedWordItem::isChallenge).map(RecommendedWordItem::wordId)
        val adjusted = effective != requested
        val reasons = listOfNotNull(
            "Mức ${effective.code}".takeIf { adjusted },
            "Gồm ${challenges.size} từ thử thách".takeIf { challenges.isNotEmpty() },
        )
        val reason = when {
            reasons.isNotEmpty() -> "Điều chỉnh theo tiến độ · " + reasons.joinToString(" · ")
            hasHistory -> "Điều chỉnh từ kết quả học · Lọc từ đã học"
            else -> return null
        }
        return AdaptationSummary(
            reasonLabel = reason,
            challengeWordIds = challenges,
            effectiveLevel = effective,
            levelAdjusted = adjusted,
        )
    }
}
