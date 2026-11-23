package com.fallen.presentation.features.study

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun FlashcardFace(word: Word, state: LearningUiState, model: LearningViewModel, back: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val reviewFront = !back && state.session?.srs == true
    val cardInk = when {
        back -> Ink
        reviewFront -> Green
        else -> colors.onPrimaryContainer
    }
    val accent = if (reviewFront) Green else Primary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (back) "Mặt sau" else "Mặt trước", Modifier.weight(1f), color = cardInk,
                style = MaterialTheme.typography.labelLarge)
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
            val scroll = rememberScrollState()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 6.dp),
                verticalArrangement = if (back) Arrangement.spacedBy(14.dp) else Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = if (back) Alignment.Start else Alignment.CenterHorizontally) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = if (back) Alignment.Start else Alignment.CenterHorizontally) {
                    Text(word.spelling, color = cardInk, fontFamily = FontFamily.Serif,
                        style = if (back) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayLarge,
                        textAlign = if (back) TextAlign.Start else TextAlign.Center)
                    if (word.phonetic.isNotBlank()) Text(word.phonetic, color = if (back) Muted else cardInk,
                        style = MaterialTheme.typography.bodyMedium, textAlign = if (back) TextAlign.Start else TextAlign.Center)
                }
                if (back) {
                    HorizontalDivider(color = Rule)
                    word.meanings.forEachIndexed { index, meaning ->
                        val label = partOfSpeechLabel(meaning.partOfSpeech)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (label.isNotBlank()) Text(label, color = Primary, style = MaterialTheme.typography.labelLarge)
                            val definition = wordPreview(word.spelling, meaning.text).ifBlank { meaning.text }
                            Text(definition, color = Ink,
                                style = if (index == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                                fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal)
                            if (index == 0) {
                                val example = meaning.examples.firstOrNull()
                                ExamplePassage(example?.text ?: meaning.example, example?.translation ?: meaning.translation)
                            }
                        }
                    }
                } else {
                    word.image?.let { image ->
                        Asset(image, Modifier.fillMaxWidth().height(88.dp).clip(MaterialTheme.shapes.medium), scale = ContentScale.Crop)
                    }
                    val sentence = word.meanings.firstOrNull()?.let { it.examples.firstOrNull()?.text ?: it.example }.orEmpty()
                    ExamplePassage(sentence, centered = true)
                }
            }
        }
    }
}
