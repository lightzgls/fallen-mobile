package com.fallen.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.app.di.LearningGraph
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.DemoLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.theme.FallenTheme
import java.util.UUID
import org.junit.Assert.assertEquals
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
        fun item(spelling: String) = mapOf(
            "wordId" to spelling, "spelling" to spelling, "wordVersion" to 1,
            "scores" to mapOf("food" to (3 - listOf("coffee", "tea", "milk").indexOf(spelling)).toDouble()),
            "meaningId" to spelling, "meaning" to mapOf("id" to spelling, "text" to spelling),
        )
        var sentLearned = false
        val collected = linkedMapOf<String, Map<String, Any?>>()
        val topics = TopicStore(context, LearningCallable { name, input ->
            when (name) {
                "getLearningTopics" -> mapOf("items" to listOf(mapOf("id" to "food", "title" to "Food")))
                "getTopicCollection" -> mapOf(
                    "items" to collected.values.toList(),
                    "learnedMeaningIds" to if (sentLearned) listOf("coffee") else emptyList<String>(),
                    "total" to collected.size,
                )
                "recordTopicStudy" -> {
                    val attempt = (input.getValue("attempts") as List<*>).single() as Map<*, *>
                    assertEquals("coffee", attempt["meaningId"])
                    sentLearned = true
                    mapOf("learned" to 1)
                }
                "getOfflineTopicPack" -> {
                    assertEquals("food", input["topicId"])
                    assertEquals(true, input["includeHarder"])
                    mapOf("releaseId" to "test-release", "items" to
                        listOf(item("coffee"), item("tea"), item("milk")))
                }
                "syncOfflineTopic" -> {
                    val ids = (input["meaningIds"] as List<*>).filterIsInstance<String>()
                    ids.forEach { id -> collected.putIfAbsent(id, item(id) + ("releaseId" to "test-release")) }
                    mapOf("meaningIds" to ids)
                }
                else -> error("Unexpected call: " + name)
            }
        }, owner, local, noTopicContent(context))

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
