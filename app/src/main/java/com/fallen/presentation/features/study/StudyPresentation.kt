package com.fallen.presentation.features.study

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.MeaningExample
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordLevel
import com.fallen.domain.model.partOfSpeechLabel
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.Tint
import kotlinx.coroutines.CancellationException

@Composable
internal fun FlashcardFace(word: Word, state: StudyUiState, model: StudySessionViewModel, back: Boolean, modifier: Modifier) {
    val review = state.session?.srs == true
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.levelOf(word)?.let { LevelBadge(it) }
        var expanded by remember(word.id, back) { mutableStateOf(false) }
        key(back) {
            val scroll = rememberScrollState()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val viewportHeight = maxHeight
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    if (back) FlashcardAnswer(word, review, state, model, expanded, viewportHeight)
                    else FlashcardPrompt(word, withContext = !review, viewportHeight = viewportHeight)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (!back) {
                AudioButton(word, state, model)
            } else if (word.meanings.size > 1) {
                androidx.compose.material3.TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.weight(1f, fill = false).testTag("more_meanings"),
                ) {
                    Text(if (expanded) "Thu gọn" else "Xem thêm nghĩa")
                    FallenIcon(if (expanded) AppIcon.Close else AppIcon.Down, Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.weight(0.1f))
            val session = state.session
            if (session != null && model.supportsStudyBookmark(session)) {
                FlashcardBookmark(word, session.id, state, model)
            }
        }
    }
}

@Composable
private fun LevelBadge(level: WordLevel) {
    StatusPill(
        level.name,
        Modifier.testTag("flashcard_level").clearAndSetSemantics { contentDescription = "Trình độ CEFR ${level.name}" },
    )
}

@Composable
private fun AudioButton(word: Word, state: StudyUiState, model: StudySessionViewModel) {
    Box(
        Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(Tint).testTag("study_pronunciation")
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Nghe thường",
                onLongClickLabel = "Nghe chậm",
                onClick = { model.speak(word, state.britishAccent) },
                onLongClick = { model.speak(word, state.britishAccent, slow = true) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        FallenIcon(AppIcon.Audio, Modifier.size(24.dp), description = "Phát âm", tint = Primary)
    }
}

@Composable
private fun FlashcardBookmark(
    word: Word,
    sessionId: String,
    state: StudyUiState,
    model: StudySessionViewModel,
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
    val image = flashcardImage(word)?.takeIf { withContext }
    val sentence = if (withContext) {
        word.meanings.firstOrNull()?.let { it.examples.firstOrNull()?.text ?: it.example }.orEmpty()
    } else ""
    val largeText = LocalDensity.current.fontScale >= 1.3f
    if (image != null) {
        val imageFraction = if (largeText) 0.46f else 0.51f
        FlashcardImage(image, (viewportHeight * imageFraction).coerceIn(72.dp, 196.dp), word.spelling, review = false)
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
    )
}

@Composable
private fun ColumnScope.FlashcardAnswer(
    word: Word,
    review: Boolean,
    state: StudyUiState,
    model: StudySessionViewModel,
    expanded: Boolean,
    height: Dp,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            word.spelling, Modifier.weight(1f, fill = false), color = Ink,
            fontFamily = FontFamily.Serif, style = MaterialTheme.typography.headlineLarge,
        )
        AudioButton(word, state, model)
    }
    val main = word.meanings.firstOrNull()
    val metadata = listOf(word.phonetic, main?.let { partOfSpeechLabel(it.partOfSpeech) }.orEmpty())
        .filter(String::isNotBlank).joinToString(" · ")
    if (metadata.isNotBlank()) {
        Text(metadata, Modifier.fillMaxWidth(), color = Muted, textAlign = TextAlign.Center)
    }
    flashcardImage(word)?.let {
        FlashcardImage(it, (height * 0.38f).coerceIn(96.dp, 210.dp), word.spelling, review, wide = true)
    }
    if (main == null) return
    Text(
        wordPreview(word.spelling, main.text).ifBlank { main.text },
        Modifier.fillMaxWidth(), color = Primary,
        textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium,
    )
    val example = main.examples.firstOrNull() ?: MeaningExample(main.example, main.translation)
    if (example.text.isNotBlank()) {
        Spacer(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 2.dp).background(androidx.compose.ui.graphics.Color(0xFFFFBF43)))
        ContextExample(example, word.spelling, centered = true)
    }
    if (expanded) {
        word.meanings.drop(1).forEach { meaning ->
            HorizontalDivider(color = Rule)
            val label = partOfSpeechLabel(meaning.partOfSpeech)
            if (label.isNotBlank()) Text(label, color = Muted, style = MaterialTheme.typography.labelLarge)
            Text(meaning.text, color = Ink, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Both faces show the same picture: the word's own image first, then its first meaning's. */
private fun flashcardImage(word: Word): String? =
    word.image?.takeIf(String::isNotBlank) ?: word.meanings.firstOrNull()?.image?.takeIf(String::isNotBlank)

@Composable
private fun ColumnScope.FlashcardImage(image: String, height: Dp, spelling: String, review: Boolean, wide: Boolean = false) {
    val imageRatio = 4f / 3f
    Asset(
        image,
        Modifier
            .align(Alignment.CenterHorizontally)
            .then(if (wide) Modifier.fillMaxWidth().height(height) else Modifier.width(height * imageRatio).aspectRatio(imageRatio))
            .clip(MaterialTheme.shapes.medium)
            .testTag(if (review) "study_card_image" else "flashcard_image"),
        description = "Minh họa $spelling",
        scale = ContentScale.Crop,
        fallback = {},
    )
}
