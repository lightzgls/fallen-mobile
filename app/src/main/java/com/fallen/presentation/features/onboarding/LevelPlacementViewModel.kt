package com.fallen.presentation.features.onboarding

import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.DONT_KNOW_OPTION_INDEX
import com.fallen.domain.model.LearnerProfile
import com.fallen.domain.model.LevelSource
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementResult
import com.fallen.domain.model.PlacementScorer
import com.fallen.domain.model.PlacementTestPack
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.PlacementRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class LevelFlowStep { CHOOSE_PATH, TAKING_TEST, TEST_RESULT }

internal enum class PlacementErrorAction { START_TEST, SUBMIT_TEST, CONFIRM_MANUAL, CONFIRM_RESULT }

internal data class LevelPlacementUiState(
    val step: LevelFlowStep = LevelFlowStep.CHOOSE_PATH,
    val selectedLevel: CefrLevel? = null,
    val testPack: PlacementTestPack? = null,
    val questionIndex: Int = 0,
    val answers: Map<String, Int> = emptyMap(),
    val result: PlacementResult? = null,
    val confirmExitTest: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val errorAction: PlacementErrorAction? = null,
) {
    val currentQuestion: PlacementQuestion? get() = testPack?.questions?.getOrNull(questionIndex)
    val totalQuestions: Int get() = testPack?.questions?.size ?: 0
    val answeredCount: Int get() = testPack?.questions?.count { it.id in answers } ?: 0
    val canSubmitTest: Boolean get() = testPack != null && totalQuestions > 0 && answeredCount == totalQuestions
}

internal class LevelPlacementController(
    private val owner: String,
    private val selectedTopicIds: List<String>,
    private val profileStore: LearnerProfileStore,
    private val placementRepository: PlacementRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutable = MutableStateFlow(
        LevelPlacementUiState(
            selectedLevel = profileStore.read(owner).level,
        ),
    )

    val state: StateFlow<LevelPlacementUiState> = mutable.asStateFlow()

    fun selectLevel(level: CefrLevel) {
        mutable.update { it.copy(selectedLevel = level, error = null, errorAction = null) }
    }

    fun confirmSelfSelectedLevel(): LearnerProfile? {
        val level = mutable.value.selectedLevel ?: return null
        val profile = LearnerProfile(
            selectedTopicIds = selectedTopicIds,
            level = level,
            levelSource = LevelSource.SELF_SELECTED,
            prioritySkills = emptyList(),
            placementVersion = null,
            lastScorePercent = null,
            updatedAtMillis = clock(),
        )
        profileStore.save(owner, profile)
        return profile
    }

    fun startPlacementTest() {
        val pack = placementRepository.loadTest()
        mutable.update {
            it.copy(
                step = LevelFlowStep.TAKING_TEST,
                testPack = pack,
                questionIndex = 0,
                answers = emptyMap(),
                result = null,
                confirmExitTest = false,
                error = null,
                errorAction = null,
            )
        }
    }

    fun selectOption(questionId: String, optionIndex: Int) {
        mutable.update { current ->
            current.copy(
                answers = current.answers + (questionId to optionIndex),
                error = null,
                errorAction = null,
            )
        }
    }

    fun selectDontKnow(questionId: String) {
        selectOption(questionId, DONT_KNOW_OPTION_INDEX)
    }

    suspend fun startPlacementTestAsync() {
        if (mutable.value.loading) return
        mutable.update { it.copy(loading = true, error = null, errorAction = null) }
        try {
            val pack = placementRepository.fetchTest()
            mutable.update {
                it.copy(
                    step = LevelFlowStep.TAKING_TEST,
                    testPack = pack,
                    questionIndex = 0,
                    answers = emptyMap(),
                    result = null,
                    confirmExitTest = false,
                    loading = false,
                    error = null,
                    errorAction = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            try {
                val fallbackPack = placementRepository.loadTest()
                mutable.update {
                    it.copy(
                        step = LevelFlowStep.TAKING_TEST,
                        testPack = fallbackPack,
                        questionIndex = 0,
                        answers = emptyMap(),
                        result = null,
                        confirmExitTest = false,
                        loading = false,
                        error = null,
                        errorAction = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                mutable.update {
                    it.copy(
                        loading = false,
                        error = e.message?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Chưa tải được bài xếp lớp. Hãy thử lại.",
                        errorAction = PlacementErrorAction.START_TEST,
                    )
                }
            }
        }
    }

    suspend fun submitTestAsync(): PlacementResult? {
        val current = mutable.value
        val pack = current.testPack ?: return null
        if (!current.canSubmitTest || current.loading) return null
        mutable.update { it.copy(loading = true, error = null, errorAction = null) }
        return try {
            val graded = placementRepository.gradeTest(pack, current.answers)
            mutable.update {
                it.copy(
                    step = LevelFlowStep.TEST_RESULT,
                    result = graded,
                    selectedLevel = graded.level,
                    confirmExitTest = false,
                    loading = false,
                    error = null,
                    errorAction = null,
                )
            }
            graded
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!pack.isRemoteGraded) {
                submitTest().also { mutable.update { state -> state.copy(loading = false) } }
            } else {
                mutable.update {
                    it.copy(
                        loading = false,
                        error = "Chưa chấm được bài xếp lớp trực tuyến. Hãy kiểm tra kết nối rồi thử nộp lại.",
                        errorAction = PlacementErrorAction.SUBMIT_TEST,
                    )
                }
                null
            }
        }
    }

    suspend fun confirmSelfSelectedLevelAsync(): LearnerProfile? {
        if (mutable.value.loading) return null
        val profile = confirmSelfSelectedLevel() ?: return null
        val level = profile.level ?: return profile
        mutable.update { it.copy(loading = true, error = null, errorAction = null) }
        try {
            placementRepository.saveSelfSelectedLevel(owner, level)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Local profile is already saved; proceed cleanly offline.
        } finally {
            mutable.update { it.copy(loading = false) }
        }
        return profile
    }

    suspend fun confirmPlacementResultAsync(): LearnerProfile? {
        if (mutable.value.loading) return null
        val pack = mutable.value.testPack
        val answers = mutable.value.answers
        val profile = confirmPlacementResult() ?: return null
        mutable.update { it.copy(loading = true, error = null, errorAction = null) }
        try {
            if (pack != null) {
                placementRepository.saveEstimatedLevel(owner, pack, answers)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Local profile is already saved; proceed cleanly offline.
        } finally {
            mutable.update { it.copy(loading = false) }
        }
        return profile
    }

    fun nextQuestion() {
        mutable.update { current ->
            val maxIndex = (current.totalQuestions - 1).coerceAtLeast(0)
            current.copy(
                questionIndex = (current.questionIndex + 1).coerceAtMost(maxIndex),
                error = null,
                errorAction = null,
            )
        }
    }

    fun previousQuestion() {
        mutable.update { current ->
            current.copy(
                questionIndex = (current.questionIndex - 1).coerceAtLeast(0),
                error = null,
                errorAction = null,
            )
        }
    }

    fun requestExitTest() {
        mutable.update { it.copy(confirmExitTest = true) }
    }

    fun dismissExitTest() {
        mutable.update { it.copy(confirmExitTest = false) }
    }

    fun confirmExitTest() {
        mutable.update {
            it.copy(
                step = LevelFlowStep.CHOOSE_PATH,
                confirmExitTest = false,
                error = null,
                errorAction = null,
            )
        }
    }

    fun submitTest(): PlacementResult? {
        val current = mutable.value
        val pack = current.testPack ?: return null
        if (!current.canSubmitTest) return null
        val graded = PlacementScorer.grade(pack, current.answers)
        mutable.update {
            it.copy(
                step = LevelFlowStep.TEST_RESULT,
                result = graded,
                selectedLevel = graded.level,
                confirmExitTest = false,
                error = null,
                errorAction = null,
            )
        }
        return graded
    }

    fun confirmPlacementResult(): LearnerProfile? {
        val result = mutable.value.result ?: return null
        val profile = LearnerProfile(
            selectedTopicIds = selectedTopicIds,
            level = result.level,
            levelSource = LevelSource.PLACEMENT_TEST,
            prioritySkills = result.prioritySkills,
            placementVersion = result.version,
            lastScorePercent = result.scorePercent,
            updatedAtMillis = clock(),
        )
        profileStore.save(owner, profile)
        return profile
    }

    fun retakeTest() {
        startPlacementTest()
    }

    fun chooseLevelManuallyFromResult() {
        mutable.update {
            it.copy(
                step = LevelFlowStep.CHOOSE_PATH,
                confirmExitTest = false,
                error = null,
                errorAction = null,
            )
        }
    }
}
