package com.fallen.presentation.features.study

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.domain.model.Word
import com.fallen.presentation.components.AppIcon
import com.fallen.presentation.components.FallenIcon
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.SurfaceLow
import com.fallen.presentation.components.Tint
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel
import kotlinx.coroutines.CancellationException

/** Keep upcoming cards keyed as they move from the back of the deck to the front. */
@Composable
internal fun FlashcardDeck(state: LearningUiState, model: LearningViewModel, modifier: Modifier = Modifier) {
    val session = state.session ?: return
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val shape = MaterialTheme.shapes.extraLarge
    val frontColor = Tint
    val backPreviewBase = SurfaceLow
    // Reserve the full depth even on the last card, keeping the study area steady.
    Box(modifier.padding(bottom = 28.dp).testTag("study_card_stack")) {
        val lastVisibleIndex = minOf(state.studyIndex + 2, session.words.lastIndex)
        for (index in lastVisibleIndex downTo state.studyIndex) {
            key(session.id, index) {
                val depth by animateFloatAsState(
                    targetValue = (index - state.studyIndex).toFloat(),
                    animationSpec = tween(if (reduceMotion) 0 else 260, easing = FastOutSlowInEasing),
                    label = "flashcard_stack_depth",
                )
                Box(
                    Modifier.matchParentSize().graphicsLayer {
                        scaleX = 1f - depth * 0.045f
                        translationY = 12.dp.toPx() * depth
                        if (index != state.studyIndex) {
                            alpha = (1f - depth * 0.14f).coerceIn(0.65f, 1f)
                        }
                    },
                ) {
                    if (index == state.studyIndex) {
                        val word = session.words[index]
                        val supportsBookmark = model.supportsStudyBookmark(session)
                        Flashcard(
                            word, state, model, frontColor, Modifier.matchParentSize().testTag("study_card"),
                            reserveBookmarkSpace = supportsBookmark,
                        )
                        if (supportsBookmark) {
                            FlashcardBookmark(word, session.id, state, model, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp))
                        }
                    } else {
                        val previewColor = lerp(frontColor, backPreviewBase, (depth * 0.35f).coerceIn(0f, 0.7f))
                        Box(
                            Modifier.matchParentSize()
                                .clearAndSetSemantics { testTag = "study_card_preview" }
                                .shadow(2.dp, shape)
                                .clip(shape)
                                .background(previewColor)
                                .border(1.dp, Rule, shape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardBookmark(
    word: Word,
    sessionId: String,
    state: LearningUiState,
    model: LearningViewModel,
    modifier: Modifier,
) {
    val motion = LocalFlashcardMotionController.current
    val savedInCollection = word.id in state.savedWordIds
    var retry by remember(sessionId, word.id) { mutableIntStateOf(0) }
    var saved by remember(sessionId, word.id, savedInCollection, state.studyVocabularyRevision, retry) { mutableStateOf<Boolean?>(null) }
    var unavailable by remember(sessionId, word.id, savedInCollection, state.studyVocabularyRevision, retry) { mutableStateOf(false) }
    LaunchedEffect(sessionId, word.id, savedInCollection, state.studyVocabularyRevision, retry) {
        try {
            saved = model.isStudyWordSaved(word.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            unavailable = true
        }
    }
    val colors = MaterialTheme.colorScheme
    val isSaved = saved == true
    OutlinedButton(
        onClick = { if (unavailable) retry++ else saved?.let { model.toggleStudyWord(sessionId, word, it) } },
        enabled = (saved != null || unavailable) && !motion.isLocked && !state.busy && !state.conflict &&
            !state.awaitingResult && state.pendingRating == null && state.confirm == null,
        modifier = modifier.heightIn(min = 48.dp).testTag("study_bookmark"),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isSaved) colors.primary else colors.surface,
            contentColor = if (isSaved) colors.onPrimary else colors.primary,
        ),
    ) {
        FallenIcon(if (isSaved) AppIcon.Saved else AppIcon.Bookmark, tint = androidx.compose.material3.LocalContentColor.current)
        Spacer(Modifier.width(6.dp))
        Text(
            when {
                unavailable -> "Thử lại trạng thái lưu"
                isSaved -> "Đã lưu"
                saved == false -> "Lưu từ"
                else -> "Đang kiểm tra"
            },
        )
    }
}
