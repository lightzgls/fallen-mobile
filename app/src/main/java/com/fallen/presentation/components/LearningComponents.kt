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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caverock.androidsvg.SVG
import com.fallen.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*


internal val Paper = Color(0xFFF6F8FD)
internal val Ink = Color(0xFF21314D)
internal val Muted = Color(0xFF65738A)
internal val Primary = Color(0xFF345FE8)
internal val Tint = Color(0xFFE9EFFF)
internal val Rule = Color(0xFFDCE3F0)
internal val Green = Color(0xFF237D57)
internal val White = Color.White
internal val Radius = RoundedCornerShape(14.dp)

@Composable internal fun Header(title: String, back: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = if (back == null) 24.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.size(48.dp).background(Tint, RoundedCornerShape(24.dp))) { Asset("0b77a.svg", Modifier.size(24.dp), "Quay lại") }
            Spacer(Modifier.width(12.dp))
        }
        Text(title, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.invoke()
    }
}

@Composable internal fun MeaningCard(meaning: Meaning, index: Int, spelling: String? = null) {
    val preview = remember(meaning.text, spelling) { spelling?.let { wordPreview(it, meaning.text) }.orEmpty().ifBlank { meaning.text } }
    Column(Modifier.fillMaxWidth().border(1.dp, Rule, Radius).background(White, Radius).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${index.toString().padStart(2, '0')} · ${partOfSpeechLabel(meaning.partOfSpeech)}", color = Ink, fontSize = 12.sp)
        Text(preview, color = Ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        if (preview != meaning.text) DisclosureSection("Xem đầy đủ") {
            Text(meaning.text, color = Ink, style = MaterialTheme.typography.bodyMedium)
        }
        if (meaning.example.isNotBlank()) Text(meaning.example, color = Ink, style = MaterialTheme.typography.bodyMedium)
        if (meaning.translation.isNotBlank()) Text(meaning.translation, color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

internal fun partOfSpeechLabel(value: String): String = when (value.trim().lowercase(Locale.ROOT)) {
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
    else -> value
}

@Composable internal fun WordRow(word: Word, detail: String, onClick: () -> Unit, secondaryAction: (() -> Unit)? = null) {
    WordListItem(word.spelling, detail, onClick, Modifier.testTag("word_${word.id}"), trailing = secondaryAction?.let { study ->
        {
            IconButton(onClick = study, modifier = Modifier.size(48.dp).background(Tint, RoundedCornerShape(24.dp)).testTag("study_from_word_${word.id}")) {
                Icon(painterResource(R.drawable.ic_play), "Học từ ${word.spelling}", tint = Primary, modifier = Modifier.size(22.dp))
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
    Row(modifier.fillMaxWidth().heightIn(min = 88.dp).clip(Radius).background(White).border(1.dp, Rule, Radius)
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Xem chi tiết $spelling", onClick = onClick)
        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(spelling, color = Ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preview, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) trailing()
        else Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Asset("77600.svg", Modifier.size(20.dp)) }
    }
}
@Composable internal fun ActionButton(label: String, modifier: Modifier = Modifier, leadingIcon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Radius).background(if (enabled) Primary else Rule)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (leadingIcon != null) Asset(leadingIcon, Modifier.size(20.dp), null)
            Text(label, color = if (enabled) White else Muted, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
@Composable internal fun OutlineButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Radius).border(1.dp, Rule, Radius).background(White)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) Primary else Muted, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
@Composable internal fun RatingButton(label: String, enabled: Boolean, remembered: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val background = when { !enabled -> Rule; remembered -> Color(0xFF23734E); else -> White }
    val foreground = when { !enabled -> Muted; remembered -> White; else -> Primary }
    Box(modifier.height(48.dp).border(if (enabled && !remembered) 1.dp else 0.dp, Rule, Radius).clip(Radius).background(background).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Asset(if (remembered && enabled) "7910d.svg" else if (remembered) "a3d77.svg" else "ab4f9.svg", Modifier.size(20.dp).alpha(if (enabled) 1f else 0.5f), null)
            Text(label, color = foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
@Composable internal fun EmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
@Composable internal fun CenterLoading() { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Primary, modifier = Modifier.size(26.dp)) } }
@Composable internal fun ErrorText(message: String, retry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(message, color = Color(0xFFAE3542), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = retry) { Text("Thử lại", color = Primary) }
    }
}

@Composable internal fun DisclosureSection(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (expanded) 12.dp else 0.dp)) {
        Row(modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "Đã mở" else "Đã thu gọn" }
            .clickable(role = Role.Button) { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.labelLarge)
            Asset("77600.svg", Modifier.size(20.dp).rotate(if (expanded) -90f else 90f))
        }
        if (expanded) content()
    }
}

@Composable internal fun Asset(filename: String?, modifier: Modifier = Modifier, description: String? = null, scale: ContentScale = ContentScale.Fit) {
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
    if (image != null) Image(image, description, modifier, contentScale = scale)
    else Box(modifier.background(Tint, RoundedCornerShape(8.dp)))
}
