package com.fallen.presentation.features.study

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.presentation.components.Rule
import com.fallen.presentation.components.Tint
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

/** Keep upcoming cards keyed as they move from the back of the deck to the front. */
@Composable
internal fun FlashcardDeck(state: LearningUiState, model: LearningViewModel, modifier: Modifier = Modifier) {
    val session = state.session ?: return
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val shape = RoundedCornerShape(28.dp)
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
                Box(Modifier.matchParentSize().graphicsLayer {
                    scaleX = 1f - depth * 0.045f
                    translationY = 12.dp.toPx() * depth
                }) {
                    val word = session.words[index]
                    if (index == state.studyIndex) {
                        Flashcard(word, state, model, Modifier.matchParentSize().testTag("study_card"))
                    } else {
                        // Covered cards preview the next word without exposing extra actions
                        // or hidden vocabulary to accessibility and UI navigation.
                        Column(
                            Modifier.matchParentSize()
                                .clearAndSetSemantics { testTag = "study_card_preview" }
                                .shadow(2.dp, shape)
                                .clip(shape)
                                .background(Tint)
                                .border(1.dp, Rule, shape)
                                .padding(24.dp),
                        ) {
                            FlashcardFace(word, state, model, back = false, modifier = Modifier.fillMaxSize(), enabled = false)
                        }
                    }
                }
            }
        }
    }
}
