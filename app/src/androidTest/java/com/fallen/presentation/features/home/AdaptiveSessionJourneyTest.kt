package com.fallen.presentation.features.home

import kotlinx.coroutines.runBlocking
import org.junit.After
import java.util.UUID
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.database.LocalLearningDatabase
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fallen.data.preferences.LocalAdaptiveFeedbackStore
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.preferences.LocalRecommendedSessionCache
import com.fallen.data.sample.DemoLearningStore
import com.fallen.data.sample.SampleRecommendationRepository
import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.Word
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.home.RecommendedSessionSection
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.fallen.testing.testDictionary

@RunWith(AndroidJUnit4::class)
class AdaptiveSessionJourneyTest {
    @get:Rule val compose = createComposeRule()

    private class MemoryHistoryStore : HistoryStore {
        override suspend fun list(owner: String) = emptyList<Word>()
        override suspend fun record(owner: String, word: Word) = Unit
        override suspend fun clear(owner: String) = Unit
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

    @Test fun completingRecommendedSessionAdaptsNextSessionOnToday() {
        val profileStore = LocalLearnerProfileStore(context).apply {
            clear(owner)
            save(owner, LearnerProfile(selectedTopicIds = listOf("travel"), level = CefrLevel.A2))
        }
        val cache = LocalRecommendedSessionCache(context).apply { clear(owner) }
        val feedbackStore = LocalAdaptiveFeedbackStore(context).apply { clear(owner) }
        val repo = SampleRecommendationRepository(clock = { 100_000L })

        compose.setContent {
            FallenTheme(darkTheme = false) {
                LearningApp(
                    store = DemoLearningStore(),
                    localLearningStore = local,
                    words = testDictionary,
                    history = MemoryHistoryStore(),
                    speech = speech,
                    owner = owner,
                    adaptiveFeedback = feedbackStore,
                    recommendedContent = { model ->
                        val learningState by model.study.state.collectAsStateWithLifecycle()
                        RecommendedSessionSection(
                            owner = owner,
                            profileStore = profileStore,
                            repository = repo,
                            cache = cache,
                            feedbackStore = feedbackStore,
                            refreshKey = learningState.adaptiveFeedbackVersion,
                            onStartNow = model::startRecommended,
                        )
                    },
                )
            }
        }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("recommended_study_now").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("recommended_adaptation_badge").assertDoesNotExist()
        compose.onNodeWithTag("recommended_study_now").performScrollTo().performClick()

        // Mark word 1 ("journey") as NOT_REMEMBERED
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("study_card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("journey").assertIsDisplayed()
        compose.onNodeWithTag("flip_card").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("hành trình").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("rate_not_remembered").performClick()

        // Mark word 2 ("book") as REMEMBERED, then end session early
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("book").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("flip_card").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("đặt chỗ").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("rate_remembered").performClick()

        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("results_done").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("results_done").performClick()

        // Returning to TodayScreen automatically refreshes and displays adaptation badge
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("recommended_adaptation_badge").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("recommended_adaptation_badge").performScrollTo().performClick()
        compose.onNodeWithText("Điều chỉnh từ buổi trước · Ôn lại 1 từ chưa nhớ · Hạ về A1")
            .performScrollTo()
            .assertIsDisplayed()

        // "journey" waits in the review schedule; the next session brings words not seen yet.
        assertTrue(feedbackStore.snapshot(owner).forgottenWordIds.contains("journey"))
        assertEquals(setOf("journey"), runBlocking { local.savedWordIds() })
        compose.onNodeWithTag("recommended_study_now").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("study_card").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("ticket").assertIsDisplayed()
        compose.onNodeWithText("journey").assertDoesNotExist()
    }
}
