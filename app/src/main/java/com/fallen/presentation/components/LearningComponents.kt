package com.fallen.presentation.components

import com.fallen.presentation.features.learning.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caverock.androidsvg.SVG
import com.fallen.R
import com.fallen.presentation.theme.LocalFallenBrandColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*


internal val Paper: Color @Composable get() = MaterialTheme.colorScheme.background
internal val Ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
internal val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val Primary: Color @Composable get() = MaterialTheme.colorScheme.primary
internal val OnPrimary: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
internal val Tint: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
internal val Rule: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
internal val Green: Color @Composable get() = LocalFallenBrandColors.current.success
internal val SuccessSurface: Color @Composable get() = LocalFallenBrandColors.current.successSurface
internal val White: Color @Composable get() = MaterialTheme.colorScheme.surface
internal val Radius = RoundedCornerShape(24.dp)

@Composable
internal fun PronounceButton(
    label: String,
    tag: String,
    icon: AppIcon? = null,
    containerColor: Color = White,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag),
        shape = Radius, color = containerColor, contentColor = Primary) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            if (icon != null) FallenIcon(icon, Modifier.size(18.dp), tint = Primary)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable internal fun RootTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier, color = Ink, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
@Composable internal fun Header(title: String, back: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = if (back == null) 24.dp else 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.size(48.dp).background(White, MaterialTheme.shapes.medium)) {
                FallenIcon(AppIcon.Back, description = "Quay lại", tint = Primary)
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, color = Ink,
            style = if (back == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        trailing?.invoke()
    }
}

@Composable internal fun FallenCard(modifier: Modifier = Modifier, color: Color = White, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape = Radius, color = color, content = body)
    else Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = Radius, color = color, content = body)
}

@Composable internal fun SectionHeading(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleMedium)
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, color = Primary) }
    }
}

@Composable internal fun FeatureTile(title: String, icon: AppIcon, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FallenCard(modifier, onClick = onClick) {
        Box(Modifier.size(44.dp).background(Tint, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
            FallenIcon(icon, Modifier.size(24.dp), tint = Primary)
        }
        Text(title, color = Ink, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun ExamplePassage(sentence: String, translation: String = "", centered: Boolean = false) {
    if (sentence.isBlank() && translation.isBlank()) return
    val colors = MaterialTheme.colorScheme
    val align = if (centered) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start
    Column(
        Modifier.fillMaxWidth().background(colors.surfaceContainerLow, MaterialTheme.shapes.small).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (sentence.isNotBlank()) Text(sentence, Modifier.fillMaxWidth(), color = Ink,
            style = MaterialTheme.typography.bodyMedium, textAlign = align)
        if (translation.isNotBlank()) Text(translation, Modifier.fillMaxWidth(), color = Muted,
            style = MaterialTheme.typography.bodyMedium, textAlign = align)
    }
}

internal fun partOfSpeechLabel(value: String): String = if ('/' in value) {
    value.split('/').map(::partOfSpeechLabel).filter(String::isNotBlank).distinct().joinToString(" / ")
} else when (value.trim().lowercase(Locale.ROOT)) {
    "noun", "n", "n." -> "Danh từ"
    "verb", "v", "v." -> "Động từ"
    "adjective", "adj", "adj." -> "Tính từ"
    "adverb", "adv", "adv." -> "Trạng từ"
    "pronoun", "pron", "pron." -> "Đại từ"
    "preposition", "prep", "prep." -> "Giới từ"
    "conjunction", "conj", "conj." -> "Liên từ"
    "interjection", "interj", "interj." -> "Thán từ"
    "determiner", "det", "det." -> "Từ hạn định"
    "phrasal verb" -> "Cụm động từ"
    "auxiliary verb" -> "Trợ động từ"
    "modal verb" -> "Động từ tình thái"
    "phrase" -> "Cụm từ"
    "abbreviation" -> "Từ viết tắt"
    "idiom" -> "Thành ngữ"
    "article" -> "Mạo từ"
    "numeral" -> "Số từ"
    "verb form" -> "Dạng động từ"
    "verb phrase" -> "Cụm động từ"
    "noun phrase" -> "Cụm danh từ"
    "prefix" -> "Tiền tố"
    "suffix" -> "Hậu tố"
    "other" -> ""
    else -> value
}

@Composable internal fun WordRow(word: Word, detail: String, onClick: () -> Unit, secondaryAction: (() -> Unit)? = null) {
    WordListItem(word.spelling, detail, onClick, Modifier.testTag("word_${word.id}"), trailing = secondaryAction?.let { study ->
        {
            IconButton(onClick = study, modifier = Modifier.size(48.dp).testTag("study_from_word_${word.id}")) {
                FallenIcon(AppIcon.Play, description = "Học từ ${word.spelling}", tint = Primary)
            }
        }
    })
}

@Composable internal fun WordListItem(
    spelling: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val preview = remember(spelling, detail) { wordPreview(spelling, detail).ifBlank { "Xem nghĩa và ví dụ" } }
    Row(modifier.fillMaxWidth().heightIn(min = 72.dp)
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Xem chi tiết $spelling", onClick = onClick)
        .padding(horizontal = 4.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(spelling, color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 22.sp, lineHeight = 28.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preview, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) trailing()
        else Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Muted) }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Rule))
}
@Composable
internal fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: String? = null,
    enabled: Boolean = true,
    trailingIcon: AppIcon? = null,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled,
        shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        colors = primaryActionColors()) {
        if (leadingIcon != null) {
            Asset(leadingIcon, Modifier.size(20.dp), tint = LocalContentColor.current)
            Spacer(Modifier.width(8.dp))
        }
        val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
        if (trailingIcon == null) {
            Text(
                label, if (leadingIcon == null) Modifier.fillMaxWidth() else Modifier,
                style = style, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        } else {
            Text(label, Modifier.weight(1f), style = style)
            Spacer(Modifier.width(8.dp))
            FallenIcon(trailingIcon, Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun primaryActionColors(): ButtonColors {
    val brand = LocalFallenBrandColors.current
    return ButtonDefaults.buttonColors(
        containerColor = brand.action,
        contentColor = brand.onAction,
        disabledContainerColor = Rule,
        disabledContentColor = Muted,
    )
}

@Composable internal fun OutlineButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled,
        shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Rule),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = White, contentColor = Primary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
        Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
internal data class RatingColors(val container: Color, val content: Color)

@Composable
internal fun ratingColors(remembered: Boolean): RatingColors {
    val colors = MaterialTheme.colorScheme
    return if (remembered) RatingColors(colors.primaryContainer, colors.primary)
    else RatingColors(colors.surfaceContainer, colors.onSurfaceVariant)
}

@Composable internal fun RatingButton(label: String, enabled: Boolean, remembered: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = ratingColors(remembered)
    Button(onClick = onClick, modifier = modifier.heightIn(min = 56.dp), enabled = enabled, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (enabled) colors.content else Rule),
        colors = ButtonDefaults.buttonColors(containerColor = colors.container, contentColor = colors.content,
            disabledContainerColor = Rule, disabledContentColor = Muted), contentPadding = PaddingValues(10.dp)) {
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.3f) {
            FallenIcon(if (remembered) AppIcon.Check else AppIcon.Back, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
@Composable internal fun EmptyState(title: String, subtitle: String) {
    FallenCard(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Text(title, color = Ink, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}
@Composable internal fun CenterLoading() { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Primary, modifier = Modifier.size(26.dp)) } }
@Composable internal fun ErrorText(message: String, retry: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    FallenCard(color = colors.errorContainer) {
        Text(message, color = colors.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        if (retry != null) {
            TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Thử lại", color = colors.onErrorContainer)
            }
        }
    }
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
    val displayDensity = context.resources.displayMetrics.density
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = filename, key2 = context) {
        value = withContext(Dispatchers.IO) {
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
                        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                            AndroidCanvas(bitmap).apply { scale(canvasScale, canvasScale); drawPicture(picture) }
                        }.asImageBitmap()
                    } else BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            } catch (error: Exception) { if (error is CancellationException) throw error; null }
        }
    }
    val image = bitmap
    if (image != null) Image(image, description, modifier, contentScale = scale, colorFilter = tint?.let { ColorFilter.tint(it) })
    else if (fallback != null) fallback()
    else Box(modifier.background(Tint, RoundedCornerShape(8.dp)))
}
