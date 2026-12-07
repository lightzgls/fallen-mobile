package com.fallen.presentation.features.onboarding

import com.fallen.data.local.InterestDraftStore
import com.fallen.domain.model.DefaultInterestTopics
import com.fallen.domain.model.InterestDraft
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
    val editingExisting: Boolean = false,
    val loadingTopics: Boolean = false,
    val topicsError: String? = null,
) {
    val selectedCount: Int get() = selectedTopicIds.size
    val canContinue: Boolean get() = selectedCount > 0

    fun selectedLabels(): List<String> {
        val byId = topics.associateBy(InterestTopic::id)
        return topics.map(InterestTopic::id).filter { it in selectedTopicIds }.mapNotNull { byId[it]?.titleVi }
    }
}

internal class InterestSelectionController(
    private val owner: String,
    private val store: InterestDraftStore,
    editingExisting: Boolean = false,
    topics: List<InterestTopic> = DefaultInterestTopics,
) {
    private var validTopicIds = topics.map(InterestTopic::id).toSet()
    private val mutable: MutableStateFlow<InterestUiState>

    init {
        val draft = store.read(owner)
        mutable = MutableStateFlow(
            InterestUiState(
                topics = topics,
                selectedTopicIds = draft.selectedTopicIds.filter { it in validTopicIds }.toSet(),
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
            current.copy(selectedTopicIds = nextIds)
        }
        persistDraft(skipped = false, completed = false)
    }

    fun replaceTopics(newTopics: List<InterestTopic>) {
        if (newTopics.isEmpty()) return
        val nextValid = newTopics.map(InterestTopic::id).toSet()
        validTopicIds = nextValid
        mutable.update { current ->
            current.copy(
                topics = newTopics,
                selectedTopicIds = current.selectedTopicIds.filter { it in nextValid }.toSet(),
            )
        }
    }

    suspend fun loadTopicsAsync(repository: com.fallen.domain.port.LearningTopicsRepository) {
        mutable.update { it.copy(loadingTopics = true, topicsError = null) }
        try {
            replaceTopics(repository.listTopics())
            mutable.update { it.copy(loadingTopics = false, topicsError = null) }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            mutable.update {
                it.copy(
                    loadingTopics = false,
                    topicsError = e.message?.takeIf { msg -> msg.isNotBlank() }
                        ?: "Không tải được danh sách chủ đề mới. Bạn vẫn có thể chọn chủ đề gợi ý bên dưới.",
                )
            }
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
