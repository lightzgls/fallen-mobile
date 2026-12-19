package com.fallen.presentation.features.onboarding

import com.fallen.domain.port.InterestDraftStore
import com.fallen.domain.model.normalizeLegacyTopicIds
import kotlinx.coroutines.CancellationException
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.InterestTopic
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.asInterest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class OnboardingStep { INTERESTS, LEVEL_HANDOFF }

internal data class InterestUiState(
    val step: OnboardingStep = OnboardingStep.INTERESTS,
    val topics: List<InterestTopic> = emptyList(),
    val selectedTopicIds: Set<String> = emptySet(),
    val editingExisting: Boolean = false,
    val loadingTopics: Boolean = false,
    val topicsError: String? = null,
) {
    val selectedCount: Int get() = selectedTopicIds.size
    val canContinue: Boolean get() = !loadingTopics && selectedCount > 0

    fun selectedLabels(): List<String> {
        val byId = topics.associateBy(InterestTopic::id)
        return topics.map(InterestTopic::id).filter { it in selectedTopicIds }.mapNotNull { byId[it]?.titleVi }
    }
}

internal class InterestSelectionController(
    private val owner: String,
    private val store: InterestDraftStore,
    editingExisting: Boolean = false,
    loadingTopics: Boolean = false,
) {
    private val mutable = MutableStateFlow(
        InterestUiState(editingExisting = editingExisting, loadingTopics = loadingTopics),
    )
    val state: StateFlow<InterestUiState> = mutable.asStateFlow()

    fun toggleTopic(topicId: String) {
        if (mutable.value.loadingTopics || mutable.value.topics.none { it.id == topicId }) return
        mutable.update { current ->
            val nextIds = if (topicId in current.selectedTopicIds) {
                current.selectedTopicIds - topicId
            } else {
                current.selectedTopicIds + topicId
            }
            current.copy(selectedTopicIds = nextIds)
        }
        persistDraft(skipped = false, completed = false)
    }

    fun replaceTopics(newTopics: List<InterestTopic>) {
        val validIds = newTopics.mapTo(mutableSetOf(), InterestTopic::id)
        val current = mutable.value
        val selectedIds = if (current.topics.isEmpty()) {
            normalizeLegacyTopicIds(store.read(owner).selectedTopicIds, validIds)
        } else {
            current.selectedTopicIds
        }
        mutable.update {
            it.copy(
                topics = newTopics,
                selectedTopicIds = selectedIds.filterTo(mutableSetOf()) { id -> id in validIds },
                loadingTopics = false,
                topicsError = null,
            )
        }
    }

    suspend fun loadTopics(load: suspend () -> List<LearningTopic>) {
        mutable.update { it.copy(loadingTopics = true, topicsError = null) }
        try {
            replaceTopics(load().mapIndexed { index, topic -> topic.asInterest(index) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.update { it.copy(loadingTopics = false, topicsError = "Hãy thử lại.") }
        }
    }

    fun proceedToLevel() {
        if (!mutable.value.canContinue) return
        persistDraft(skipped = false, completed = false)
        mutable.update { it.copy(step = OnboardingStep.LEVEL_HANDOFF) }
    }

    fun backFromLevel() {
        mutable.update { it.copy(step = OnboardingStep.INTERESTS) }
    }

    fun skip() {
        persistDraft(skipped = true, completed = false)
    }

    fun complete() {
        persistDraft(skipped = false, completed = true)
    }

    private fun persistDraft(skipped: Boolean, completed: Boolean) {
        val current = mutable.value
        val orderedIds = current.topics.map(InterestTopic::id).filter { it in current.selectedTopicIds }
        store.save(
            owner,
            InterestDraft(
                selectedTopicIds = orderedIds,
                skipped = skipped,
                completed = completed,
            ),
        )
    }
}
