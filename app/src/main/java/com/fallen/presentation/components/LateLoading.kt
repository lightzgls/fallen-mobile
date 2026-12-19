package com.fallen.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Hides a loading sign for the first moments. Data on the device arrives within a few frames, and a
 * spinner shown for that long only flickers.
 */
@Composable
internal fun Modifier.lateLoading(): Modifier {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(durationMillis = 150, delayMillis = 250)) }
    return graphicsLayer { this.alpha = alpha.value }
}
