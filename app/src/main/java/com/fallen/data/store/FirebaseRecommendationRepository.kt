package com.fallen.data.store

import com.fallen.data.local.CachedBackendTopic
import com.fallen.data.local.LocalLearningTopicsCache
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.AdaptationSummary
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DefaultInterestTopics
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.RecommendedWordItem
import com.fallen.domain.model.enrichBackendTopic
import com.fallen.domain.model.normalizeLegacyTopicIds
import com.fallen.domain.port.LearningTopicsRepository
import com.fallen.domain.port.RecommendationRepository
import kotlinx.coroutines.CancellationException
import java.net.URI

internal class FirebaseRecommendationRepository(
    private val callable: LearningCallable,
    private val topicsCache: LocalLearningTopicsCache? = null,
    private val emulatorHost: String? = null,
    private val emulatorStoragePort: Int = 9199,
    private val clock: () -> Long = System::currentTimeMillis,
) : LearningTopicsRepository, RecommendationRepository {

    override suspend fun listTopics(
        interestTopicIds: List<String>,
        useLearningProgress: Boolean,
    ): List<InterestTopic> = try {
        val raw = callable.call(
            "getLearningTopics",
            mapOf(
                "interestTopicIds" to interestTopicIds,
                "useLearningProgress" to useLearningProgress,
            ),
        )
        val cached = parseTopics(raw)
        topicsCache?.save(cached)
        cached.mapIndexed { index, topic -> enrichBackendTopic(topic.id, topic.title, topic.description, resolveTopicImage(topic.image), index) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        cachedOrDefaultTopics()
    }

    override suspend fun fetchSession(
        owner: String,
        profile: LearnerProfile,
        feedback: AdaptiveFeedbackSnapshot,
    ): RecommendedSession {
        val isSignedIn = owner != "guest" && owner != "demo"
        val catalogResponse = callable.call(
            "getLearningTopics",
            mapOf(
                "interestTopicIds" to emptyList<String>(),
                "useLearningProgress" to isSignedIn,
            ),
        )
        val serverTopics = parseTopics(catalogResponse)
        topicsCache?.save(serverTopics)

        val validTopicIds = serverTopics.map(CachedBackendTopic::id).toSet()
        if (serverTopics.isEmpty()) throw LearningException("TOPIC_CATALOG_EMPTY")
        val titleById = serverTopics.associate { it.id to it.title }
        val normalizedInterests = normalizeLegacyTopicIds(profile.selectedTopicIds)
            .filter { it in validTopicIds }

        val topicId = normalizedInterests.firstOrNull() ?: serverTopics.first().id
        val requestedLevel = profile.level ?: CefrLevel.A1

        val response = callable.call(
            "getLearningTopicRecommendations",
            mapOf(
                "topicId" to topicId,
                "cefrLevel" to requestedLevel.code,
                "interestTopicIds" to normalizedInterests,
                "useLearningProgress" to isSignedIn,
            ),
        )

        val releaseId = response["releaseId"] as? String ?: ""
        val effectiveCode = response["effectiveCefrLevel"] as? String ?: requestedLevel.code
        val effectiveLevel = CefrLevel.entries.firstOrNull { it.code == effectiveCode } ?: requestedLevel
        val resolvedTopicId = (response["topicId"] as? String)?.takeIf(String::isNotBlank) ?: topicId
        val topicLabel = titleById[resolvedTopicId]
            ?: DefaultInterestTopics.firstOrNull { it.id == resolvedTopicId }?.titleVi
            ?: resolvedTopicId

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
            )
        }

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
            title = "Buổi học · $topicLabel",
            topicId = resolvedTopicId,
            topicLabel = topicLabel,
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
            emulatorHost != null && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == emulatorStoragePort ->
                "http://$emulatorHost:$emulatorStoragePort${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
            else -> null
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun parseTopics(raw: Map<String, Any?>): List<CachedBackendTopic> =
        ((raw["items"] as? List<*>) ?: throw LearningException("INVALID_RESPONSE")).mapNotNull { entry ->
            val obj = entry.asMap()
            val id = (obj["id"] as? String)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val title = (obj["title"] as? String)?.takeIf(String::isNotBlank) ?: id
            CachedBackendTopic(id = id, title = title,
                description = (obj["description"] as? String)?.takeIf(String::isNotBlank),
                image = (obj["image"] as? String)?.takeIf(String::isNotBlank))
        }

    private fun cachedOrDefaultTopics(): List<InterestTopic> {
        val cached = topicsCache?.read() ?: return DefaultInterestTopics
        return cached.mapIndexed { index, topic -> enrichBackendTopic(topic.id, topic.title, topic.description, resolveTopicImage(topic.image), index) }
    }

    private fun resolveTopicImage(image: String?): String? = image?.takeIf(String::isNotBlank)?.let { value ->
        runCatching {
            val uri = URI(value)
            if (emulatorHost != null && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == emulatorStoragePort) {
                "http://$emulatorHost:$emulatorStoragePort${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
            } else value
        }.getOrDefault(value)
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
