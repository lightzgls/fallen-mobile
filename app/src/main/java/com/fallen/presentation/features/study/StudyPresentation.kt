package com.fallen.presentation.features.study

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun FlashcardFace(word: Word, state: LearningUiState, model: LearningViewModel, back: Boolean, modifier: Modifier, enabled: Boolean = true) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (back) "Ý NGHĨA" else "TỪ VỰNG", Modifier.weight(1f), color = Muted, fontSize = 11.sp)
            IconButton(onClick = { model.saveWord(word, "FLASHCARD") }, enabled = enabled, modifier = if (enabled) Modifier.testTag("study_save") else Modifier) {
                FallenIcon(if (word.id in state.savedWordIds) AppIcon.Saved else AppIcon.Bookmark,
                    description = if (word.id in state.savedWordIds) "Đã lưu" else "Lưu từ", tint = Primary)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), enabled = enabled),
            verticalArrangement = if (back) Arrangement.spacedBy(12.dp) else Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = if (back) Alignment.Start else Alignment.CenterHorizontally) {
            Text(word.spelling, color = Ink, fontFamily = FontFamily.Serif, fontSize = if (back) 32.sp else 48.sp,
                lineHeight = if (back) 38.sp else 56.sp, textAlign = if (back) TextAlign.Start else TextAlign.Center)
            if (word.phonetic.isNotBlank()) Text(word.phonetic, color = Muted, fontSize = 16.sp)
            (word.image ?: word.meanings.firstOrNull()?.image)?.let { image ->
                Asset(image, Modifier.fillMaxWidth().height(156.dp).clip(RoundedCornerShape(16.dp)).testTag("flashcard_image"), description = "Minh họa ${word.spelling}", scale = ContentScale.Crop)
            }
            if (back) {
                word.meanings.forEachIndexed { index, meaning -> MeaningCard(meaning, index + 1, word.spelling, showExample = index == 0) }
            }
            else word.meanings.firstOrNull()?.example?.takeIf(String::isNotBlank)?.let { example ->
                FallenCard { Text(example, color = Ink, fontSize = 16.sp, lineHeight = 25.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
        }
        TextButton(onClick = { model.speak(word, state.britishAccent) }, enabled = enabled, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            FallenIcon(AppIcon.Audio, Modifier.size(20.dp), tint = Primary)
            Spacer(Modifier.width(8.dp))
            Text("Nghe phát âm", color = Primary)
        }
    }
}
