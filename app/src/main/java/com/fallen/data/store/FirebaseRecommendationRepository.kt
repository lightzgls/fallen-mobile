package com.fallen.data.store

import com.fallen.core.errors.LearningException
import kotlinx.coroutines.withTimeoutOrNull
import com.fallen.domain.model.isAccountOwner
import com.fallen.data.local.CachedBackendTopic
import com.fallen.data.local.LocalLearningTopicsCache
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.AdaptationSummary
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.model.enrichBackendTopic
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearningTopicsRepository
import com.fallen.domain.port.RecommendationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

internal val CALLABLE_MEANING_ID = Regex("[A-Za-z0-9_-]{1,160}")
private const val TOPICS_TIMEOUT_MILLIS = 8_000L

internal class FirebaseRecommendationRepository(
    private val callable: LearningCallable,
    private val topicsCache: LocalLearningTopicsCache? = null,
    private val emulatorHost: String? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val lookupHistory: HistoryStore? = null,
    private val learnedMeanings: suspend (String) -> Set<String> = { emptySet() },
    private val encounteredMeanings: (String) -> Set<String> = { emptySet() },
    private val activeStudyTopic: suspend (String) -> String? = { null },
    /** Topic ids and titles from the offline pack, for a first launch with no connection and nothing cached. */
    private val offlineTopics: suspend () -> List<LearningTopic> = { emptyList() },
) : LearningTopicsRepository, RecommendationRepository {

    override suspend fun listTopics(
        interestTopicIds: List<String>,
        useLearningProgress: Boolean,
    ): List<InterestTopic> = try {
        // Give up early so the cached or offline topics below still show within the screen's own wait.
        val raw = withTimeoutOrNull(TOPICS_TIMEOUT_MILLIS) {
            callable.call(
                "getLearningTopics",
                mapOf(
                    "interestTopicIds" to interestTopicIds,
                    "useLearningProgress" to useLearningProgress,
                ),
            )
        } ?: throw LearningException("DEADLINE_EXCEEDED")
        val topics = parseTopics(raw)
        topicsCache?.save(topics)
        topics.mapIndexed { index, topic -> enrichBackendTopic(topic.id, topic.title, index) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        localTopics().ifEmpty { throw error }
    }

    override suspend fun localTopics(): List<InterestTopic> {
        val cached = withContext(Dispatchers.IO) { topicsCache?.read().orEmpty() }.map { LearningTopic(it.id, it.title) }
        val local = cached.ifEmpty {
            try {
                offlineTopics()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
        return local.mapIndexed { index, topic -> enrichBackendTopic(topic.id, topic.title, index) }
    }

    override suspend fun fetchSession(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot,
    ): RecommendedSession = fetchAlternative(owner, profile, feedback, emptySet())

    override suspend fun fetchAlternative(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot,
        excluded: Set<String>,
    ): RecommendedSession {
        val isSignedIn = isAccountOwner(owner)
        val catalogResponse = callable.call(
            "getLearningTopics",
            mapOf(
                "interestTopicIds" to emptyList<String>(),
                "useLearningProgress" to isSignedIn,
            ),
        )
        val serverTopics = parseTopics(catalogResponse)
        if (serverTopics.isNotEmpty()) {
            topicsCache?.save(serverTopics)
        }

        val validTopicIds = serverTopics.map(CachedBackendTopic::id).toSet()
        val titleById = serverTopics.associate { it.id to it.title }
        val normalizedInterests = normalizeLegacyTopicIds(profile.selectedTopicIds, validTopicIds)
            .let { ids -> if (validTopicIds.isEmpty()) ids else ids.filter { it in validTopicIds } }

        val topicId = normalizedInterests.firstOrNull()
            ?: serverTopics.firstOrNull()?.id
            ?: "travel"
        val activeTopicId = activeStudyTopic(owner)?.takeIf { it in validTopicIds }
        val requestedLevel = profile.level ?: CefrLevel.A1
        val recentQueries = lookupHistory?.recentQueries(owner).orEmpty()
        val localLearned = learnedMeanings(owner) + feedback.rememberedMeaningIds + encounteredMeanings(owner)
        val previouslySeen = (feedback.encounteredMeaningIds +
            lookupHistory?.list(owner).orEmpty().flatMap { word -> word.meanings.map { it.id } })
            .filter { CALLABLE_MEANING_ID.matches(it) }.take(600)

        val response = callable.call(
            "getLearningTopicRecommendations",
            buildMap {
                put("topicId", topicId)
                activeTopicId?.let { put("activeTopicId", it) }
                put("cefrLevel", requestedLevel.code)
                put("interestTopicIds", normalizedInterests)
                put("useLearningProgress", isSignedIn)
                val excludedIds = (localLearned + excluded).filter { CALLABLE_MEANING_ID.matches(it) }
                if (excludedIds.isNotEmpty()) put("excludeMeaningIds", excludedIds)
                if (lookupHistory != null) {
                    if (previouslySeen.isNotEmpty()) put("seenMeaningIds", previouslySeen)
                    feedback.recentAccuracyPercent?.let { put("recentRecallPercent", it) }
                }
                if (recentQueries.isNotEmpty()) {
                    put("recentQueries", recentQueries)
                    put("preferRecentTopic", true)
                }
            },
        )

        val releaseId = response["releaseId"] as? String ?: ""
        val effectiveCode = response["effectiveCefrLevel"] as? String ?: requestedLevel.code
        val effectiveLevel = CefrLevel.entries.firstOrNull { it.code == effectiveCode } ?: requestedLevel
        val resolvedTopicId = (response["topicId"] as? String)?.takeIf(String::isNotBlank) ?: topicId
        val topicLabel = titleById[resolvedTopicId] ?: resolvedTopicId

        val rawItems = (response["items"] as? List<*>).orEmpty()
        val items = rawItems.mapNotNull { entry ->
            val row = entry.asMap()
            val wordId = row["wordId"] as? String ?: return@mapNotNull null
            val spelling = row["spelling"] as? String ?: return@mapNotNull null
            val meaningMap = row["meaning"].asMap()
            val meaningId = row["meaningId"] as? String
                ?: meaningMap["id"] as? String
                ?: return@mapNotNull null
            val wordVersion = (row["wordVersion"] as? Number)?.toInt() ?: 1
            val itemLevelCode = row["cefr"] as? String ?: effectiveLevel.code
            val itemLevel = CefrLevel.entries.firstOrNull { it.code == itemLevelCode } ?: effectiveLevel
            val isChallenge = row["isChallenge"] as? Boolean ?: false
            val imageAssetId = (meaningMap["imageAssetId"] as? String)?.takeIf(String::isNotBlank)
            val resolvedImage = imageAssetId?.let { assetId ->
                resolveImageUrl(
                    assetId = assetId,
                    wordId = wordId,
                    wordVersion = wordVersion,
                    releaseId = releaseId,
                ) ?: "asset://$assetId"
            }

            RecommendedWordItem(
                wordId = wordId,
                wordVersion = wordVersion,
                releaseId = releaseId,
                spelling = spelling,
                phonetic = row["phonetic"] as? String ?: "",
                meaningId = meaningId,
                partOfSpeech = meaningMap["partOfSpeech"] as? String ?: "",
                meaningText = meaningMap["text"] as? String ?: "",
                example = meaningMap["example"] as? String ?: "",
                translation = meaningMap["exampleTranslation"] as? String ?: "",
                image = resolvedImage,
                level = itemLevel,
                isChallenge = isChallenge,
                topicId = row["topicId"] as? String,
            )
        }

        val topicCount = items.mapNotNull { it.topicId }.distinct().size
        val sessionLabel = if (topicCount > 1) "$topicCount chủ đề" else topicLabel
        val challengeIds = items.filter(RecommendedWordItem::isChallenge).map(RecommendedWordItem::wordId)
        val levelAdjusted = effectiveLevel != requestedLevel
        val adaptationSummary = buildAdaptationSummary(
            levelAdjusted = levelAdjusted,
            effectiveLevel = effectiveLevel,
            challengeIds = challengeIds,
            hasHistory = isSignedIn && feedback.hasHistory,
        )

        return RecommendedSession(
            id = "firebase-$resolvedTopicId-${effectiveLevel.code.lowercase()}-${releaseId.ifBlank { "latest" }}",
            title = if (topicCount > 1) "Buổi học theo tra cứu gần đây" else "Buổi học · $topicLabel",
            topicId = resolvedTopicId,
            topicLabel = sessionLabel,
            level = requestedLevel,
            releaseId = releaseId,
            items = items,
            generatedAtMillis = clock(),
            effectiveLevel = effectiveLevel,
            adaptationSummary = adaptationSummary,
        )
    }

    private suspend fun resolveImageUrl(
        assetId: String,
        wordId: String,
        wordVersion: Int,
        releaseId: String,
    ): String? = try {
        val result = callable.call(
            "getPublicImageAsset",
            buildMap {
                put("assetId", assetId)
                put("wordId", wordId)
                put("wordVersion", wordVersion)
                if (releaseId.isNotBlank()) put("releaseId", releaseId)
            },
        )
        val url = result["url"] as? String ?: return null
        val uri = URI(url)
        when {
            uri.scheme == "https" -> url
            emulatorHost != null && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == 9199 ->
                "http://$emulatorHost:9199${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
            else -> null
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun parseTopics(raw: Map<String, Any?>): List<CachedBackendTopic> =
        (raw["items"] as? List<*>).orEmpty().mapNotNull { entry ->
            val obj = entry.asMap()
            val id = (obj["id"] as? String)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val title = (obj["title"] as? String)?.takeIf(String::isNotBlank) ?: id
            CachedBackendTopic(id = id, title = title)
        }

    private fun buildAdaptationSummary(
        levelAdjusted: Boolean,
        effectiveLevel: CefrLevel,
        challengeIds: List<String>,
        hasHistory: Boolean,
    ): AdaptationSummary? {
        val reason = when {
            levelAdjusted && challengeIds.isNotEmpty() ->
                "Điều chỉnh theo tiến độ · Mức ${effectiveLevel.code} · ${challengeIds.size} từ thử thách"
            levelAdjusted ->
                "Điều chỉnh theo tiến độ · Mức ${effectiveLevel.code}"
            challengeIds.isNotEmpty() ->
                "Điều chỉnh theo tiến độ · Gồm ${challengeIds.size} từ thử thách"
            hasHistory ->
                "Điều chỉnh từ kết quả học · Lọc từ đã học"
            else -> null
        } ?: return null

        return AdaptationSummary(
            reasonLabel = reason,
            challengeWordIds = challengeIds,
            effectiveLevel = effectiveLevel,
            levelAdjusted = levelAdjusted,
        )
    }
}
