package com.fallen.presentation.features.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel
import kotlinx.coroutines.CancellationException

@Composable
internal fun FlashcardFace(word: Word, state: LearningUiState, model: LearningViewModel, back: Boolean, modifier: Modifier) {
    val review = state.session?.srs == true
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        key(back) {
            val scroll = rememberScrollState()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val viewportHeight = maxHeight
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    if (back) FlashcardAnswer(word, review)
                    else FlashcardPrompt(word, withContext = !review, viewportHeight = viewportHeight)
                }
            }
            if (back && scroll.canScrollForward) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FallenIcon(AppIcon.Down, Modifier.size(14.dp), tint = Muted)
                    Text("Cuộn để xem thêm", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (back && state.studyIndex == 0) {
            Text(
                "← Chưa nhớ · Đã nhớ →",
                Modifier.fillMaxWidth().testTag("study_swipe_hint"),
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
        FlashcardTools(word, state, model, back)
    }
}

@Composable
private fun FlashcardTools(word: Word, state: LearningUiState, model: LearningViewModel, back: Boolean) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(MaterialTheme.shapes.medium)
                .testTag("study_pronunciation")
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = "Nghe thường",
                    onLongClickLabel = "Nghe chậm",
                    onClick = { model.speak(word, state.britishAccent) },
                    onLongClick = { model.speak(word, state.britishAccent, slow = true) },
                ),
            shape = MaterialTheme.shapes.medium,
            color = if (back) SurfaceLow else White.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, Rule),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FallenIcon(AppIcon.Audio, Modifier.size(22.dp), description = "Phát âm", tint = Primary)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Nghe phát âm", color = Primary, style = MaterialTheme.typography.labelLarge)
                    Text("Giữ để nghe chậm", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        val session = state.session
        if (session != null && model.supportsStudyBookmark(session)) {
            FlashcardBookmark(word, session.id, state, model)
        }
    }
}

@Composable
private fun FlashcardBookmark(
    word: Word,
    sessionId: String,
    state: LearningUiState,
    model: LearningViewModel,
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
        modifier = Modifier.heightIn(min = 48.dp).testTag("study_bookmark"),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isSaved) colors.primary else colors.surface,
            contentColor = if (isSaved) colors.onPrimary else colors.primary,
        ),
    ) {
        FallenIcon(if (isSaved) AppIcon.Saved else AppIcon.Bookmark, tint = LocalContentColor.current)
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

@Composable
private fun ColumnScope.FlashcardPrompt(
    word: Word,
    withContext: Boolean,
    viewportHeight: Dp,
) {
    val image = (word.image ?: word.meanings.firstOrNull()?.image)?.takeIf { withContext && it.isNotBlank() }
    val sentence = if (withContext) {
        word.meanings.firstOrNull()?.let { it.examples.firstOrNull()?.text ?: it.example }.orEmpty()
    } else ""
    val largeText = LocalDensity.current.fontScale >= 1.3f
    if (image != null) {
        val imageFraction = if (largeText) 0.46f else 0.51f
        FlashcardImage(image, (viewportHeight * imageFraction).coerceIn(72.dp, 164.dp), word.spelling, review = false)
    }
    val wordStyle = when {
        word.spelling.length >= 22 -> MaterialTheme.typography.headlineSmall
        word.spelling.length >= 14 -> if (largeText) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium
        !withContext -> if (largeText) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge
        largeText -> MaterialTheme.typography.displaySmall
        else -> MaterialTheme.typography.displayMedium
    }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            word.spelling,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontFamily = FontFamily.Serif,
            style = wordStyle,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (word.phonetic.isNotBlank()) {
            Text(
                word.phonetic,
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        FlashcardCaption(sentence)
    }
}

@Composable
private fun FlashcardCaption(sentence: String) {
    if (sentence.isBlank()) return
    Text(
        sentence,
        Modifier.fillMaxWidth(),
        color = Ink,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun FlashcardAnswer(word: Word, review: Boolean) {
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
            Text(
                definition,
                color = Ink,
                style = if (index == 0) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
            )
            if (index == 0) {
                val example = meaning.examples.firstOrNull()
                ExamplePassage(example?.text ?: meaning.example, example?.translation ?: meaning.translation)
                (word.image ?: word.meanings.firstOrNull()?.image)
                    ?.takeIf(String::isNotBlank)
                    ?.let { FlashcardImage(it, 120.dp, word.spelling, review) }
            }
        }
    }
}

@Composable
private fun ColumnScope.FlashcardImage(image: String, height: Dp, spelling: String, review: Boolean) {
    val imageRatio = 3f / 2f
    Asset(
        image,
        Modifier
            .align(Alignment.CenterHorizontally)
            .width(height * imageRatio)
            .aspectRatio(imageRatio)
            .clip(MaterialTheme.shapes.medium)
            .testTag(if (review) "study_card_image" else "flashcard_image"),
        description = "Minh họa $spelling",
        scale = ContentScale.Crop,
        fallback = {},
    )
}
