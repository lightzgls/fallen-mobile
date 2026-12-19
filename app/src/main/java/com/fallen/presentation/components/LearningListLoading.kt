package com.fallen.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow

@Composable
internal fun LearningListLoading(label: String) {
    Column(Modifier.lateLoading().fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        LinearProgressIndicator(
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            color = Primary,
            trackColor = Rule,
        )
        repeat(3) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Spacer(Modifier.fillMaxWidth(0.4f).height(20.dp).background(SurfaceLow, MaterialTheme.shapes.small))
                Spacer(Modifier.fillMaxWidth(0.75f).height(14.dp).background(SurfaceLow, MaterialTheme.shapes.small))
            }
        }
    }
}
