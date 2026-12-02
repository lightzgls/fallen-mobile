package com.fallen.presentation.features.onboarding

import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.DefaultInterestTopics
import com.fallen.domain.model.InterestDraft
import com.fallen.domain.model.InterestInputNormalizer
import com.fallen.domain.model.InterestTopic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class OnboardingStep { INTERESTS, LEVEL_HANDOFF }

internal data class InterestUiState(
    val step: OnboardingStep = OnboardingStep.INTERESTS,
    val topics: List<InterestTopic> = DefaultInterestTopics,
    val selectedTopicIds: Set<String> = emptySet(),
    val customTopics: List<String> = emptyList(),
    val customInput: String = "",
    val inputError: String? = null,
    val editingExisting: Boolean = false,
) {
    val selectedCount: Int get() = selectedTopicIds.size + customTopics.size
    val canContinue: Boolean get() = selectedCount > 0

    fun selectedLabels(): List<String> {
        val byId = topics.associateBy(InterestTopic::id)
        val orderedIds = topics.map(InterestTopic::id).filter { it in selectedTopicIds }
        return orderedIds.mapNotNull { byId[it]?.titleVi } + customTopics
    }
}

internal class InterestSelectionController(
    private val owner: String,
    private val store: InterestDraftStore,
    editingExisting: Boolean = false,
    topics: List<InterestTopic> = DefaultInterestTopics,
) {
    private val validTopicIds = topics.map(InterestTopic::id).toSet()
    private val mutable: MutableStateFlow<InterestUiState>

    init {
        val draft = store.read(owner)
        mutable = MutableStateFlow(
            InterestUiState(
                topics = topics,
                selectedTopicIds = draft.selectedTopicIds.filter { it in validTopicIds }.toSet(),
                customTopics = draft.customTopics,
                editingExisting = editingExisting,
            ),
        )
    }

    val state: StateFlow<InterestUiState> = mutable.asStateFlow()

    fun toggleTopic(topicId: String) {
        if (topicId !in validTopicIds) return
        mutable.update { current ->
            val nextIds = if (topicId in current.selectedTopicIds) {
                current.selectedTopicIds - topicId
            } else {
                current.selectedTopicIds + topicId
            }
            current.copy(selectedTopicIds = nextIds, inputError = null)
        }
        persistDraft(skipped = false, completed = false)
    }

    fun setCustomInput(text: String) {
        mutable.update { it.copy(customInput = text, inputError = null) }
    }

    fun addCustomTopic() {
        val current = mutable.value
        when (val result = InterestInputNormalizer.validate(current.customInput, current.customTopics, current.topics)) {
            InterestInputNormalizer.Result.Blank -> return
            InterestInputNormalizer.Result.TooLong -> {
                mutable.update { it.copy(inputError = "Chủ đề tối đa ${InterestInputNormalizer.MAX_TOPIC_LENGTH} ký tự.") }
            }
            InterestInputNormalizer.Result.Duplicate -> {
                mutable.update { it.copy(inputError = "Chủ đề này đã có trong danh sách.") }
            }
            is InterestInputNormalizer.Result.MatchesPreset -> {
                mutable.update {
                    it.copy(
                        selectedTopicIds = it.selectedTopicIds + result.topic.id,
                        customInput = "",
                        inputError = null,
                    )
                }
                persistDraft(skipped = false, completed = false)
            }
            is InterestInputNormalizer.Result.Valid -> {
                mutable.update {
                    it.copy(
                        customTopics = it.customTopics + result.normalized,
                        customInput = "",
                        inputError = null,
                    )
                }
                persistDraft(skipped = false, completed = false)
            }
        }
    }

    fun removeCustomTopic(topic: String) {
        mutable.update { current ->
            current.copy(customTopics = current.customTopics - topic, inputError = null)
        }
        persistDraft(skipped = false, completed = false)
    }

    fun proceedToLevel() {
        if (!mutable.value.canContinue) return
        persistDraft(skipped = false, completed = false)
        mutable.update { it.copy(step = OnboardingStep.LEVEL_HANDOFF, inputError = null) }
    }

    fun backFromLevel() {
        mutable.update { it.copy(step = OnboardingStep.INTERESTS, inputError = null) }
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
                customTopics = current.customTopics,
                skipped = skipped,
                completed = completed,
            ),
        )
    }
}
