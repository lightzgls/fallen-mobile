package com.fallen.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.MeaningExample

@Composable
internal fun ContextExample(example: MeaningExample, headword: String) {
    val accent = Primary
    val sentence = remember(example.text, headword, accent) {
        buildAnnotatedString {
            append(example.text)
            if (headword.isNotBlank()) {
                val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(headword)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
                pattern.findAll(example.text).forEach { match ->
                    addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), match.range.first, match.range.last + 1)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(2.dp).fillMaxHeight().background(Primary.copy(alpha = 0.35f)))
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(sentence, color = Ink, style = MaterialTheme.typography.bodyMedium)
            if (example.translation.isNotBlank()) {
                Text(example.translation, color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
