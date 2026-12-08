package com.fallen.presentation.features.study

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Word
import com.fallen.domain.model.isTopic
import com.fallen.presentation.components.*
import com.fallen.presentation.features.games.ReviewPracticeResult
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun ColumnScope.ResultScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val topicStudy = uiState.session?.source?.isTopic == true
    val recommended = uiState.session?.id?.let(viewModel::isRecommendedSession) == true
    ResultContent(
        uiState = uiState,
        topicStudy = topicStudy,
        recommended = recommended,
        practiceResult = viewModel.reviewPractice?.result(),
        onBack = viewModel::back,
        onDone = { if (topicStudy) viewModel.back() else viewModel.navigate(LearningPage.TODAY) },
        onOpenWord = { word -> viewModel.openWord(word, LearningPage.RESULT) },
    )
}

@Composable
internal fun ColumnScope.ResultContent(
    uiState: LearningUiState,
    topicStudy: Boolean,
    recommended: Boolean,
    practiceResult: ReviewPracticeResult?,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onOpenWord: (Word) -> Unit,
) {
    val result = uiState.result ?: return
    val srs = uiState.session?.srs == true
    val complete = result.unrated == 0 && result.rated == result.planned
    val colors = MaterialTheme.colorScheme
    val words = uiState.session?.words.orEmpty().associateBy { it.id }
    val forgottenSet = result.forgottenWordIds.toSet()
    val needsReviewIds = (result.forgottenWordIds + practiceResult?.needsPractice.orEmpty()).distinct()
    val needsReviewWords = needsReviewIds.mapNotNull { id ->
        words[id]?.let { word ->
            word to if (id in forgottenSet) "Chưa nhớ" else "Luyện lại"
        }
    }
    val categories = listOf(
        ResultCategory("Đã nhớ", result.remembered, Green, "result_remembered"),
        ResultCategory("Chưa nhớ", result.notRemembered, Warning, "result_not_remembered"),
        ResultCategory("Chưa đánh giá", result.unrated, colors.outline, "result_unrated"),
    )
    val headline = when {
        topicStudy || recommended -> "Đã học ${result.rated} thẻ"
        srs -> "Đã ôn ${result.rated} / ${result.planned} từ"
        complete -> "Hoàn thành buổi học"
        else -> "Đã dừng buổi học"
    }

    Header("Kết quả", onBack)
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FallenCard(color = Tint) {
            val contentColor = colors.onPrimaryContainer
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(48.dp).background(White, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center,
                ) {
                    FallenIcon(if (complete) AppIcon.Check else AppIcon.Flip, tint = if (complete) Green else Primary)
                }
                StatusPill(
                    label = if (complete || topicStudy || recommended) "Đã lưu tiến độ" else "Tạm dừng",
                    tone = if (complete) StatusTone.SUCCESS else StatusTone.INFO,
                    icon = if (complete) AppIcon.Check else null,
                )
            }
            Text(
                headline,
                Modifier.semantics { heading() },
                color = contentColor,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif),
            )
            Text(
                "${result.remembered} Đã nhớ · ${result.notRemembered} Chưa nhớ",
                color = Primary,
                style = MaterialTheme.typography.titleMedium,
            )
            if (!topicStudy && !recommended && !srs && result.planned > 0) {
                Text(
                    "${result.rated} / ${result.planned} từ đã đánh giá",
                    color = contentColor,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val barTotal = if (topicStudy || recommended) result.rated else result.planned
            if (barTotal > 0) {
                Row(
                    Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(White),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    categories.filter { it.count > 0 }.forEach { item ->
                        Box(Modifier.weight(item.count.toFloat()).fillMaxHeight().background(item.color))
                    }
                }
            }
        }

        FallenCard {
            categories.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = Rule)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(10.dp).background(item.color, CircleShape))
                    Text(item.label, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        item.count.toString(),
                        Modifier.testTag(item.tag),
                        color = Ink,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        if (practiceResult != null) {
            FallenCard {
                Text(practiceResult.mode.title, color = Ink, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${practiceResult.correct}/${practiceResult.total} từ đúng lần đầu",
                    color = Primary,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                if (practiceResult.answered < practiceResult.total) {
                    Text(
                        "${practiceResult.total - practiceResult.answered} từ chưa trả lời",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        if (needsReviewWords.isNotEmpty()) {
            SectionHeading("Cần ôn thêm")
            FallenCard {
                needsReviewWords.forEachIndexed { index, (word, label) ->
                    WordRow(
                        word = word,
                        detail = "$label · Xem chi tiết",
                        onClick = { onOpenWord(word) },
                        showDivider = index < needsReviewWords.lastIndex,
                    )
                }
            }
        }
    }

    HorizontalDivider(color = Rule)
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
        ActionButton(
            label = if (topicStudy) "Về chủ đề" else "Về hôm nay",
            modifier = Modifier.testTag("results_done"),
            onClick = onDone,
        )
    }
}

private data class ResultCategory(val label: String, val count: Int, val color: Color, val tag: String)
