package com.fallen.presentation.components

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint

/** Marks screens that show sample data instead of the learner's own. */
@Composable
internal fun DemoBanner() {
    Row(
        Modifier.fillMaxWidth().background(Tint).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FallenIcon(AppIcon.Info, Modifier.size(16.dp), tint = Primary)
        Text(stringResource(R.string.dang_xem_du_lieu_mau), color = Ink, style = MaterialTheme.typography.labelMedium)
    }
}
