package com.fallen.presentation.features.study

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun FlashcardFace(word: Word, state: LearningUiState, model: LearningViewModel, back: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val review = state.session?.srs == true
    val accent = if (review && !back) Green else Primary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (back) {
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(word.spelling, color = Ink, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleLarge)
                    if (word.phonetic.isNotBlank()) Text(word.phonetic, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            IconButton(onClick = { model.speak(word, state.britishAccent) }, modifier = Modifier.size(48.dp)) {
                FallenIcon(AppIcon.Audio, description = "Nghe phát âm", tint = accent)
            }
            val saved = word.id in state.savedWordIds
            IconButton(onClick = { model.saveWord(word, "FLASHCARD") }, modifier = Modifier.size(48.dp).testTag("study_save")) {
                FallenIcon(if (saved) AppIcon.Saved else AppIcon.Bookmark,
                    description = if (saved) "Đã lưu" else "Lưu từ", tint = accent)
            }
        }
        key(back) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 6.dp),
                verticalArrangement = if (back) Arrangement.spacedBy(14.dp) else Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                if (back) {
                    FlashcardAnswer(word, showImage = review)
                } else {
                    FlashcardPrompt(word, if (review) Green else colors.onPrimaryContainer, withContext = !review)
                }
            }
        }
        if (back && state.studyIndex == 0) {
            Text(
                "← Chưa nhớ · Đã nhớ →", Modifier.fillMaxWidth().testTag("study_swipe_hint"),
                color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FlashcardPrompt(word: Word, ink: Color, withContext: Boolean) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            word.spelling, color = ink, fontFamily = FontFamily.Serif,
            style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center,
        )
        if (word.phonetic.isNotBlank()) Text(
            word.phonetic, color = ink, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
    }
    if (withContext) {
        val sentence = word.meanings.firstOrNull()?.let { it.examples.firstOrNull()?.text ?: it.example }.orEmpty()
        if (word.image.isNullOrBlank()) {
            ExamplePassage(sentence, centered = true)
        } else {
            FlashcardImage(word.image) { ExamplePassage(sentence, centered = true) }
        }
    }
}

@Composable
private fun FlashcardAnswer(word: Word, showImage: Boolean) {
    HorizontalDivider(color = Rule)
    word.meanings.forEachIndexed { index, meaning ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val label = partOfSpeechLabel(meaning.partOfSpeech)
            if (label.isNotBlank()) Text(label, color = Primary, style = MaterialTheme.typography.labelLarge)
            val definition = wordPreview(word.spelling, meaning.text).ifBlank { meaning.text }
            Text(definition, color = Ink,
                style = if (index == 0) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge)
            if (index == 0) {
                val example = meaning.examples.firstOrNull()
                ExamplePassage(example?.text ?: meaning.example, example?.translation ?: meaning.translation)
                if (showImage && !word.image.isNullOrBlank()) FlashcardImage(word.image) {}
            }
        }
    }
}

@Composable
private fun FlashcardImage(image: String, fallback: @Composable () -> Unit) {
    Asset(
        image,
        Modifier.fillMaxWidth().height(88.dp).clip(MaterialTheme.shapes.medium).testTag("study_card_image"),
        scale = ContentScale.Crop,
        fallback = fallback,
    )
}
