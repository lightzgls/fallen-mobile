package com.fallen.presentation.components

import androidx.core.graphics.createBitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.roundToInt
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint

/** Decoded pictures, so a tab that is opened again draws them in its first frame. */
private val pictures = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

@Composable internal fun Asset(
    filename: String?,
    modifier: Modifier = Modifier,
    description: String? = null,
    scale: ContentScale = ContentScale.Fit,
    tint: Color? = null,
    fallback: (@Composable () -> Unit)? = null,
) {
    val symbol = when (filename?.substringAfterLast('/')) {
        "0d002.svg" -> AppIcon.Home
        "d7d4e.svg" -> AppIcon.Decks
        "da93a.svg", "7451c.svg" -> AppIcon.Search
        "cb946.svg" -> AppIcon.Library
        "0b77a.svg", "ab4f9.svg" -> AppIcon.Back
        "77600.svg" -> AppIcon.Next
        "86ca5.svg" -> AppIcon.Close
        "1256d.svg", "57071.svg" -> AppIcon.Audio
        "48eb4.svg" -> AppIcon.Bookmark
        "50b0a.svg" -> AppIcon.Saved
        "7910d.svg", "a3d77.svg" -> AppIcon.Check
        "e6f2b.svg" -> AppIcon.Flip
        else -> null
    }
    if (symbol != null) { FallenIcon(symbol, modifier, description, tint ?: Primary); return }
    val context = LocalContext.current
    val displayDensity = LocalDensity.current.density
    val bitmap by produceState(initialValue = filename?.let(pictures::get), key1 = filename, key2 = context) {
        value = filename?.let(pictures::get) ?: withContext(Dispatchers.IO) {
            if (filename.isNullOrBlank()) null else try {
                val remote = filename.startsWith("https://") || filename.startsWith("http://")
                val name = filename.substringAfterLast('/')
                val input = if (remote) URL(filename).openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }.getInputStream() else context.assets.open("figma/$name")
                input.use { stream ->
                    if (name.endsWith(".svg", true)) {
                        val picture = SVG.getFromInputStream(stream).renderToPicture()
                        val canvasScale = minOf(displayDensity, 1024f / maxOf(picture.width, picture.height).coerceAtLeast(1))
                        val width = (picture.width * canvasScale).roundToInt().coerceAtLeast(1)
                        val height = (picture.height * canvasScale).roundToInt().coerceAtLeast(1)
                        createBitmap(width, height).also { bitmap ->
                            AndroidCanvas(bitmap).apply { scale(canvasScale, canvasScale); drawPicture(picture) }
                        }.asImageBitmap()
                    } else BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            } catch (error: Exception) { if (error is CancellationException) throw error; null }
        }?.also { if (filename != null) pictures.put(filename, it) }
    }
    val image = bitmap
    if (image != null) Image(image, description, modifier, contentScale = scale, colorFilter = tint?.let { ColorFilter.tint(it) })
    else if (fallback != null) fallback()
    else Box(modifier.background(Tint, RoundedCornerShape(8.dp)))
}
