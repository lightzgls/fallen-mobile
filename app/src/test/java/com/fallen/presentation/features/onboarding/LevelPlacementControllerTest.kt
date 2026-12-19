package com.fallen.presentation.features.onboarding

import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementBank
import com.fallen.domain.port.LearnerProfileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LevelPlacementControllerTest {
    private class FakeProfileStore : LearnerProfileStore {
        val profiles = mutableMapOf<String, LearnerProfile>()
        override fun read(owner: String) = profiles[owner] ?: LearnerProfile()
        override fun save(owner: String, profile: LearnerProfile) { profiles[owner] = profile }
        override fun clear(owner: String) { profiles.remove(owner) }
    }

    @Test fun selfSelectSavesTopicsAndLevel() {
        val store = FakeProfileStore()
        val controller = LevelPlacementController(
            owner = "u1",
            selectedTopicIds = listOf("travel", "camping"),
            profileStore = store,
            clock = { 1_000L },
        )

        assertNull(controller.confirmSelfSelectedLevel())
        controller.selectLevel(CefrLevel.A2)
        val saved = controller.confirmSelfSelectedLevel()

        assertEquals(CefrLevel.A2, saved?.level)
        assertEquals(LevelSource.SELF_SELECTED, saved?.levelSource)
        assertEquals(listOf("travel", "camping"), saved?.selectedTopicIds)
        assertEquals(1_000L, saved?.updatedAtMillis)
        assertEquals(saved, store.read("u1"))
    }

    @Test fun placementTestGradesSavesAndSupportsRetakeAndManualOverride() {
        val store = FakeProfileStore()
        val pack = PlacementBank.test
        val controller = LevelPlacementController(
            owner = "guest",
            selectedTopicIds = listOf("food"),
            profileStore = store,
            clock = { 2_000L },
        )

        controller.startPlacementTest()
        assertEquals(LevelFlowStep.TAKING_TEST, controller.state.value.step)
        assertEquals(12, controller.state.value.totalQuestions)

        // Answer 8/12 right -> 66% -> A2
        pack.questions.forEachIndexed { idx, q ->
            val index = if (idx < 8) q.correctIndex else (q.correctIndex + 1) % q.options.size
            controller.selectOption(q.id, index)
        }
        val result = controller.submitTest()
        assertEquals(LevelFlowStep.TEST_RESULT, controller.state.value.step)
        assertEquals(CefrLevel.A2, result?.level)
        assertEquals(66, result?.scorePercent)

        val saved = controller.confirmPlacementResult()
        assertEquals(LevelSource.PLACEMENT_TEST, saved?.levelSource)
        assertEquals("en-vocab-v2", saved?.placementVersion)
        assertEquals(66, saved?.lastScorePercent)

        // Switch to manual override keeps recommended level selected
        controller.chooseLevelManuallyFromResult()
        assertEquals(LevelFlowStep.CHOOSE_PATH, controller.state.value.step)
        assertEquals(CefrLevel.A2, controller.state.value.selectedLevel)

        // Retake resets answers and restarts test
        controller.retakeTest()
        assertEquals(LevelFlowStep.TAKING_TEST, controller.state.value.step)
        assertEquals(0, controller.state.value.answeredCount)
        assertNull(controller.state.value.result)
    }
}
