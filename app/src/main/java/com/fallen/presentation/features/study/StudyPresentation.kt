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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun FlashcardFace(word: Word, state: LearningUiState, model: LearningViewModel, back: Boolean, modifier: Modifier) {
    val review = state.session?.srs == true
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        key(back) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val viewportHeight = maxHeight
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    if (back) FlashcardAnswer(word, showImage = review)
                    else FlashcardPrompt(word, withContext = !review, viewportHeight = viewportHeight)
                }
            }
        }
        FlashcardTools(word, state, model)
        if (back && state.studyIndex == 0) {
            Text(
                "← Chưa nhớ · Đã nhớ →", Modifier.fillMaxWidth().testTag("study_swipe_hint"),
                color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FlashcardTools(word: Word, state: LearningUiState, model: LearningViewModel) {
    val container = MaterialTheme.colorScheme.surfaceContainerLow
    val slowLabel = if (LocalDensity.current.fontScale >= 1.3f) "Chậm" else "Nghe chậm"
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        PronounceButton("Nghe", "study_pronunciation", AppIcon.Audio, containerColor = container) {
            model.speak(word, state.britishAccent)
        }
        PronounceButton(slowLabel, "study_pronunciation_slow", containerColor = container) {
            model.speak(word, state.britishAccent, slow = true)
        }
        val saved = word.id in state.savedWordIds
        IconButton(onClick = { model.saveWord(word, "FLASHCARD") }, modifier = Modifier.size(48.dp).testTag("study_save")) {
            FallenIcon(if (saved) AppIcon.Saved else AppIcon.Bookmark,
                description = if (saved) "Đã lưu" else "Lưu từ", tint = Primary)
        }
    }
}

@Composable
private fun ColumnScope.FlashcardPrompt(word: Word, withContext: Boolean, viewportHeight: Dp) {
    val image = word.image?.takeIf { withContext && it.isNotBlank() }
    val sentence = if (withContext) {
        word.meanings.firstOrNull()?.let { it.examples.firstOrNull()?.text ?: it.example }.orEmpty()
    } else ""
    val captionBelow = image == null || viewportHeight >= 244.dp
    if (image != null) {
        val imageHeight = (viewportHeight * 0.43f).coerceIn(72.dp, 152.dp)
        FlashcardImage(image, imageHeight) {
            if (!captionBelow) FlashcardCaption(sentence)
        }
    }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            word.spelling, color = MaterialTheme.colorScheme.onPrimaryContainer, fontFamily = FontFamily.Serif,
            style = if (withContext) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
            textAlign = TextAlign.Center,
        )
        if (word.phonetic.isNotBlank()) Text(
            word.phonetic, color = Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
    }
    if (captionBelow) FlashcardCaption(sentence)
}

@Composable
private fun FlashcardCaption(sentence: String) {
    if (sentence.isBlank()) return
    Text(
        sentence, Modifier.fillMaxWidth(), color = Ink, style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun FlashcardAnswer(word: Word, showImage: Boolean) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(word.spelling, color = Ink, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleLarge)
        if (word.phonetic.isNotBlank()) Text(word.phonetic, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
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
                if (showImage && !word.image.isNullOrBlank()) FlashcardImage(word.image, 104.dp)
            }
        }
    }
}

@Composable
private fun ColumnScope.FlashcardImage(image: String, height: Dp, fallback: @Composable () -> Unit = {}) {
    val imageRatio = 3f / 2f
    Asset(
        image,
        Modifier.align(Alignment.CenterHorizontally)
            .width(height * imageRatio)
            .aspectRatio(imageRatio)
            .clip(MaterialTheme.shapes.medium)
            .testTag("study_card_image"),
        scale = ContentScale.Crop,
        fallback = fallback,
    )
}
