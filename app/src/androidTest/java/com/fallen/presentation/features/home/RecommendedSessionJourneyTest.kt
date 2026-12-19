package com.fallen.presentation.features.home

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.sample.DemoLearningStore
import com.fallen.data.sample.SampleRecommendationRepository
import com.fallen.domain.model.AdaptiveFeedbackSnapshot
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.RecommendedSessionCache
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.home.RecommendedSessionSection
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.testDictionary
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecommendedSessionJourneyTest {
    @get:Rule val compose = createComposeRule()

    private class MemoryHistoryStore : HistoryStore {
        override suspend fun list(owner: String) = emptyList<Word>()
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
    }

    private class MemoryProfileStore(private val profile: LearnerProfile) : LearnerProfileStore {
        override fun read(owner: String) = profile
        override fun save(owner: String, profile: LearnerProfile) = Unit
        override fun clear(owner: String) = Unit
    }

    private class MemorySessionCache : RecommendedSessionCache {
        val data = mutableMapOf<String, RecommendedSession>()
        override fun read(owner: String) = data[owner]
        override fun save(owner: String, session: RecommendedSession) { data[owner] = session }
        override fun clear(owner: String) { data.remove(owner) }
    }

    private val speech = object : SpeechPlayer {
        override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
        override fun stop() = Unit
        override fun close() = Unit
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val owner = "recommended-" + UUID.randomUUID()
    private val local = SQLiteLocalLearningStore(context, owner)

    @After fun removeOwner() = runBlocking { LocalLearningDatabase(context).removeOwner(owner) }

    @Test fun studyNowOpensExactRecommendedWordImageAndMeaning() {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A2)
        val cache = MemorySessionCache()
        val repo = SampleRecommendationRepository(clock = { 1000L })

        compose.setContent {
            FallenTheme(darkTheme = false) {
                LearningApp(
                    store = DemoLearningStore(),
                    localLearningStore = local,
                    words = testDictionary,
                    history = MemoryHistoryStore(),
                    speech = speech,
                    owner = owner,
                    recommendedContent = { model ->
                        RecommendedSessionSection(
                            owner = owner,
                            profileStore = MemoryProfileStore(profile),
                            repository = repo,
                            cache = cache,
                            onStartNow = model::startRecommended,
                        )
                    },
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("recommended_study_now").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("recommended_study_now").performScrollTo().performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("study_card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("journey").assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("Minh họa journey").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Minh họa journey").assertIsDisplayed()
        compose.onNode(
            hasTestTag("flashcard_image") and hasAnyAncestor(hasTestTag("study_card")),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        compose.onNodeWithTag("flip_card").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("hành trình").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("hành trình").assertIsDisplayed()
        compose.onNodeWithTag("rate_remembered").assertIsEnabled().performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("book").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("flip_card").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("đặt chỗ").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("đặt chỗ").assertIsDisplayed()

        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("results_done").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("result_remembered").assertTextEquals("1")
        compose.onNodeWithTag("result_not_remembered").assertTextEquals("0")
    }

    @Test fun slowBackendKeepsNavigationResponsive() {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A1)
        val pending = CompletableDeferred<RecommendedSession>()
        val slowRepo = object : RecommendationRepository {
            override suspend fun fetchSession(
                owner: String,
                profile: LearnerProfile,
                feedback: AdaptiveFeedbackSnapshot,
            ): RecommendedSession = pending.await()
        }

        compose.setContent {
            FallenTheme(darkTheme = false) {
                LearningApp(
                    store = DemoLearningStore(),
                    localLearningStore = local,
                    words = testDictionary,
                    history = MemoryHistoryStore(),
                    speech = speech,
                    owner = owner,
                    recommendedContent = { model ->
                        RecommendedSessionSection(
                            owner = owner,
                            profileStore = MemoryProfileStore(profile),
                            repository = slowRepo,
                            cache = MemorySessionCache(),
                            onStartNow = model::startRecommended,
                        )
                    },
                )
            }
        }

        compose.onNodeWithTag("recommended_session_card").assertIsDisplayed()
        compose.onNodeWithTag("nav_dictionary").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("search_input").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("search_input").assertIsDisplayed()
    }

    @Test fun cachedSessionStillOpensWhenANewOneFails() {
        val profile = LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.B1)
        val cache = MemorySessionCache()
        val cached = runBlocking { SampleRecommendationRepository(clock = { 1000L }).fetchSession(owner, profile) }
        cache.save(owner, cached)
        val failingRepo = object : RecommendationRepository {
            override suspend fun fetchSession(
                owner: String,
                profile: LearnerProfile,
                feedback: AdaptiveFeedbackSnapshot,
            ): RecommendedSession {
                error("offline")
            }
        }

        compose.setContent {
            FallenTheme(darkTheme = false) {
                LearningApp(
                    store = DemoLearningStore(),
                    localLearningStore = local,
                    words = testDictionary,
                    history = MemoryHistoryStore(),
                    speech = speech,
                    owner = owner,
                    recommendedContent = { model ->
                        RecommendedSessionSection(
                            owner = owner,
                            profileStore = MemoryProfileStore(profile),
                            repository = failingRepo,
                            cache = cache,
                            onStartNow = model::startRecommended,
                        )
                    },
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("recommended_study_now").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("recommended_study_now").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("study_card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("itinerary").assertIsDisplayed()
    }
}
