package com.fallen.presentation.features.study

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import com.fallen.testing.TestTopicSenses
import com.fallen.testing.testDictionary
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class TopicFlashcardJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun nextSuggestionsAppearInSameSessionAfterRememberedAndForgottenCards() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "topic-ui-" + UUID.randomUUID()
        val local = SQLiteLocalLearningStore(context, owner)
        val speech = object : SpeechPlayer {
            override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) = Unit
            override fun stop() = Unit
            override fun close() = Unit
        }
        // The account backup stays unreachable for the whole journey; nothing on screen depends on it.
        val topics = TopicStore(
            owner, local, TestTopicSenses(listOf("coffee", "tea", "milk"), LearningTopic("food", "Food")),
        )

        compose.setContent {
            FallenTheme {
                LearningApp(
                    DemoLearningStore(), testDictionary, LearningGraph.get(context).history, speech, owner,
                    localLearningStore = local, topics = topics, topicLevel = "A2", topicInterests = listOf("food"),
                )
            }
        }
        compose.onNodeWithTag("nav_topics").performClick()
        awaitEnabled("topic_food")
        compose.onNodeWithTag("topic_food").performClick()
        awaitEnabled("start_topic")
        compose.onNodeWithTag("start_topic").performScrollTo().performClick()
        awaitEnabled("flip_card")
        rate("rate_remembered")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("tea").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Đã học 1 thẻ").assertIsDisplayed()
        compose.onNodeWithText("3 thẻ trong phiên").assertIsDisplayed()
        compose.onNodeWithTag("results_done").assertDoesNotExist()
        rate("rate_not_remembered")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("milk").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Đã học 2 thẻ").assertIsDisplayed()
        rate("rate_not_remembered")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Chưa có thêm từ phù hợp").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("results_done").assertDoesNotExist()
        compose.onNodeWithTag("stop_study").performClick()
        compose.onNodeWithTag("confirm_stop").performClick()
        awaitEnabled("results_done")
        compose.onNodeWithText("Đã học 3 thẻ").assertIsDisplayed()
        compose.onNodeWithTag("results_done").performClick()
        awaitEnabled("start_topic")
        compose.onNodeWithText("Từ vựng của bạn").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("word_coffee").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("word_tea").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("word_milk").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("start_topic").performScrollTo().performClick()
        awaitEnabled("flip_card")
        compose.onNodeWithText("tea").assertIsDisplayed()
    }

    private fun rate(tag: String) {
        compose.onNodeWithTag("flip_card").performClick()
        awaitEnabled(tag)
        compose.onNodeWithTag(tag).performClick()
    }

    private fun awaitEnabled(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { !it.config.contains(SemanticsProperties.Disabled) }
    }
}
