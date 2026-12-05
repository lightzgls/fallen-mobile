package com.fallen.presentation.features.study

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.LearningPage
import com.fallen.presentation.features.learning.LearningUiState
import com.fallen.presentation.features.learning.LearningViewModel

@Composable
internal fun ColumnScope.StandardResultScreen(uiState: LearningUiState, viewModel: LearningViewModel) {
    val result = uiState.result ?: return
    val complete = result.unrated == 0 && result.rated == result.planned
    val colors = MaterialTheme.colorScheme
    val words = uiState.session?.words.orEmpty().associateBy { it.id }
    val forgotten = result.forgottenWordIds.mapNotNull(words::get)
    val categories = listOf(
        ResultCategory("Đã nhớ", result.remembered, Green, "result_remembered"),
        ResultCategory("Chưa nhớ", result.notRemembered, colors.tertiary, "result_not_remembered"),
        ResultCategory("Chưa đánh giá", result.unrated, colors.outline, "result_unrated"),
    )

    Header("Kết quả", viewModel::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FallenCard(color = Tint) {
            val contentColor = colors.onPrimaryContainer
            Box(Modifier.size(48.dp).background(White, MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                FallenIcon(if (complete) AppIcon.Check else AppIcon.Flip, tint = if (complete) Green else Primary)
            }
            Text(if (complete) "Hoàn thành buổi học" else "Đã dừng buổi học",
                Modifier.semantics { heading() }, color = contentColor, style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Text(result.rated.toString(), color = contentColor, style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.SemiBold)
                Text("/ ${result.planned} từ đã đánh giá", Modifier.padding(bottom = 6.dp), color = contentColor,
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (result.planned > 0) {
                Row(Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small).background(White),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    categories.filter { it.count > 0 }.forEach { item ->
                        Box(Modifier.weight(item.count.toFloat()).fillMaxHeight().background(item.color))
                    }
                }
            }
        }
        FallenCard {
            categories.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = Rule)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(9.dp).background(item.color, MaterialTheme.shapes.small))
                    Text(item.label, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.bodyLarge)
                    Text(item.count.toString(), Modifier.testTag(item.tag), color = Ink, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (forgotten.isNotEmpty()) {
            SectionHeading("Cần ôn thêm")
            FallenCard {
                forgotten.forEach { word ->
                    WordRow(word, word.meanings.firstOrNull()?.text.orEmpty(), onClick = { viewModel.openWord(word, LearningPage.RESULT) })
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
        ActionButton("Về hôm nay", Modifier.testTag("results_done"), onClick = { viewModel.navigate(LearningPage.TODAY) })
    }
}

private data class ResultCategory(val label: String, val count: Int, val color: Color, val tag: String)
