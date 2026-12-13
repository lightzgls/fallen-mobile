package com.fallen.presentation.components

import com.fallen.presentation.features.learning.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.fallen.data.local.LocalStudyPreferences
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
internal val SurfaceLow: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
internal val Warning: Color @Composable get() = MaterialTheme.colorScheme.tertiary
internal val WarningSurface: Color @Composable get() = MaterialTheme.colorScheme.tertiaryContainer
internal val Danger: Color @Composable get() = MaterialTheme.colorScheme.error
internal val OnDanger: Color @Composable get() = MaterialTheme.colorScheme.onError
internal val DangerSurface: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
internal val OnDangerSurface: Color @Composable get() = MaterialTheme.colorScheme.onErrorContainer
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

@Composable internal fun Header(
    title: String,
    back: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    compact: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = if (back == null) 24.dp else 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back != null) {
            IconButton(
                onClick = back,
                modifier = Modifier.size(48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(White, MaterialTheme.shapes.medium)
                    .border(1.dp, Rule, MaterialTheme.shapes.medium),
            ) {
                FallenIcon(AppIcon.Back, description = "Quay lại", tint = Primary)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                title,
                Modifier.semantics { heading() },
                color = Ink,
                style = if (back == null && !compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable internal fun FallenCard(modifier: Modifier = Modifier, color: Color = White, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape = Radius, color = color, content = body)
    else Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = Radius, color = color, content = body)
}

@Composable internal fun SectionHeading(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleMedium)
        if (action != null && onAction != null) {
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(action, color = Primary) }
        }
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

@Composable internal fun WordRow(
    word: Word,
    detail: String,
    onClick: () -> Unit,
    secondaryAction: (() -> Unit)? = null,
    showDivider: Boolean = true,
) {
    WordListItem(
        word.spelling,
        detail,
        onClick,
        Modifier.testTag("word_${word.id}"),
        trailing = secondaryAction?.let { study ->
            {
                IconButton(onClick = study, modifier = Modifier.size(48.dp).testTag("study_from_word_${word.id}")) {
                    FallenIcon(AppIcon.Play, description = "Học từ ${word.spelling}", tint = Primary)
                }
            }
        },
        showDivider = showDivider,
    )
}

@Composable internal fun WordListItem(
    spelling: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    showDivider: Boolean = true,
) {
    val preview = remember(spelling, detail) { wordPreview(spelling, detail).ifBlank { "Xem nghĩa và ví dụ" } }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier.fillMaxWidth().heightIn(min = 72.dp)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Xem chi tiết $spelling", onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(spelling, color = Ink, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 22.sp, lineHeight = 28.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(preview, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            if (trailing != null) trailing()
            else Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { FallenIcon(AppIcon.Next, Modifier.size(20.dp), tint = Muted) }
        }
        if (showDivider) HorizontalDivider(color = Rule)
    }
}

@Composable
private fun RowScope.ButtonLabelContent(
    label: String,
    style: androidx.compose.ui.text.TextStyle,
    loading: Boolean,
    leadingIcon: String? = null,
    trailingIcon: AppIcon? = null,
) {
    if (loading) {
        CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
    } else if (leadingIcon != null) {
        Asset(leadingIcon, Modifier.size(20.dp), tint = LocalContentColor.current)
        Spacer(Modifier.width(8.dp))
    }
    if (trailingIcon == null || loading) {
        Text(
            label,
            if (leadingIcon == null && !loading) Modifier.fillMaxWidth() else Modifier,
            style = style,
            textAlign = TextAlign.Center,
        )
    } else {
        Text(label, Modifier.weight(1f), style = style)
        Spacer(Modifier.width(8.dp))
        FallenIcon(trailingIcon, Modifier.size(20.dp))
    }
}

@Composable
internal fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: String? = null,
    enabled: Boolean = true,
    trailingIcon: AppIcon? = null,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed && !LocalStudyPreferences.current.reduceMotion) 0.982f else 1f,
        animationSpec = if (LocalStudyPreferences.current.reduceMotion) snap() else tween(if (pressed) 80 else 140),
        label = "action_press",
    )
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        interactionSource = interactions,
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        colors = primaryActionColors(),
    ) {
        ButtonLabelContent(
            label = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            loading = loading,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

@Composable
internal fun DestructiveButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    val active = enabled && !loading
    val labelStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = active,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (active) Danger else Rule),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = DangerSurface,
                contentColor = OnDangerSurface,
                disabledContainerColor = Rule,
                disabledContentColor = Muted,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) { ButtonLabelContent(label, labelStyle, loading) }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = active,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = Danger,
                contentColor = OnDanger,
                disabledContainerColor = Rule,
                disabledContentColor = Muted,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) { ButtonLabelContent(label, labelStyle, loading) }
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

@Composable internal fun OutlineButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, Rule),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = White, contentColor = Primary, disabledContentColor = Muted),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        ButtonLabelContent(label, MaterialTheme.typography.labelLarge, loading)
    }
}
internal data class RatingColors(val container: Color, val content: Color)

@Composable
internal fun ratingColors(remembered: Boolean): RatingColors {
    val colors = MaterialTheme.colorScheme
    val brand = LocalFallenBrandColors.current
    return if (remembered) RatingColors(brand.successSurface, brand.success)
    else RatingColors(colors.tertiaryContainer, colors.tertiary)
}

@Composable internal fun RatingButton(
    label: String,
    enabled: Boolean,
    remembered: Boolean,
    modifier: Modifier = Modifier,
    preserveActiveColors: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = ratingColors(remembered)
    val showActiveColors = enabled || preserveActiveColors
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (showActiveColors) colors.content.copy(alpha = 0.65f) else Rule),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.container,
            contentColor = colors.content,
            disabledContainerColor = if (preserveActiveColors) colors.container else Rule,
            disabledContentColor = if (preserveActiveColors) colors.content else Muted,
        ),
        contentPadding = PaddingValues(10.dp),
    ) {
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.3f) {
            FallenIcon(if (remembered) AppIcon.Check else AppIcon.History, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

internal enum class StatusTone { INFO, SUCCESS, WARNING, ERROR, NEUTRAL }

private data class StatusPalette(
    val container: Color,
    val content: Color,
    val border: Color,
    val defaultIcon: AppIcon,
)

@Composable
private fun statusPalette(tone: StatusTone): StatusPalette {
    val colors = MaterialTheme.colorScheme
    return when (tone) {
        StatusTone.INFO -> StatusPalette(Tint, Primary, Primary.copy(alpha = 0.25f), AppIcon.Info)
        StatusTone.SUCCESS -> StatusPalette(SuccessSurface, Green, Green.copy(alpha = 0.30f), AppIcon.Check)
        StatusTone.WARNING -> StatusPalette(WarningSurface, Warning, Warning.copy(alpha = 0.30f), AppIcon.Warning)
        StatusTone.ERROR -> StatusPalette(DangerSurface, OnDangerSurface, Danger.copy(alpha = 0.35f), AppIcon.Warning)
        StatusTone.NEUTRAL -> StatusPalette(colors.surfaceContainer, Muted, Rule, AppIcon.Info)
    }
}

@Composable
internal fun StatusPill(
    label: String,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.INFO,
    icon: AppIcon? = null,
) {
    val palette = statusPalette(tone)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = palette.container,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                FallenIcon(icon, Modifier.size(14.dp), tint = palette.content)
            }
            Text(
                label,
                color = palette.content,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun StatusBanner(
    message: String,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.INFO,
    title: String? = null,
    icon: AppIcon? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = statusPalette(tone)
    val semanticsModifier = if (tone == StatusTone.ERROR || tone == StatusTone.WARNING) {
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    } else Modifier
    Surface(
        modifier = modifier.fillMaxWidth().then(semanticsModifier),
        shape = MaterialTheme.shapes.large,
        color = palette.container,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                FallenIcon(icon ?: palette.defaultIcon, Modifier.padding(top = 2.dp).size(18.dp), tint = palette.content)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!title.isNullOrBlank()) {
                        Text(title, color = palette.content, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(message, color = palette.content, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(actionLabel, color = palette.content, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun FallenSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    inputTag: String? = null,
    clearTag: String? = null,
    clearDescription: String = "Xóa nội dung tìm kiếm",
    loading: Boolean = false,
    enabled: Boolean = true,
    autoCorrect: Boolean = false,
    onSort: (() -> Unit)? = null,
    onSearch: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val shape = MaterialTheme.shapes.medium
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!label.isNullOrBlank()) {
            Text(label, color = Ink, style = MaterialTheme.typography.labelLarge)
        }
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .border(if (focused) 2.dp else 1.dp, if (focused) Primary else Rule, shape)
                .background(White, shape)
                .padding(start = 14.dp, end = if (value.isNotEmpty() || loading) 4.dp else 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FallenIcon(AppIcon.Search, Modifier.size(20.dp), tint = if (focused) Primary else Muted)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth()
                        .then(if (inputTag != null) Modifier.testTag(inputTag) else Modifier)
                        .onFocusChanged { focused = it.isFocused },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                    cursorBrush = SolidColor(Primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = autoCorrect),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        focusManager.clearFocus()
                        onSearch?.invoke()
                    }),
                )
            }
            if (loading) {
                CircularProgressIndicator(Modifier.padding(horizontal = 10.dp).size(18.dp), color = Primary, strokeWidth = 2.dp)
            }
            if (value.isEmpty() && onSort != null) {
                IconButton(onClick = onSort, modifier = Modifier.size(48.dp)) {
                    FallenIcon(AppIcon.Settings, Modifier.size(21.dp), "Sắp xếp", tint = Primary)
                }
            }
            if (value.isNotEmpty() && enabled) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(48.dp).then(if (clearTag != null) Modifier.testTag(clearTag) else Modifier),
                ) {
                    FallenIcon(AppIcon.Close, Modifier.size(18.dp), clearDescription, tint = Muted)
                }
            }
        }
    }
}

@Composable
internal fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    icon: AppIcon? = null,
    enabled: Boolean = true,
    showDivider: Boolean = true,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                FallenIcon(icon, Modifier.size(20.dp).alpha(contentAlpha), tint = Primary)
            }
            Column(Modifier.weight(1f).alpha(contentAlpha), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Ink, style = MaterialTheme.typography.bodyLarge)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!value.isNullOrBlank()) {
                Text(
                    value,
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp).alpha(contentAlpha),
                )
            }
            FallenIcon(AppIcon.Next, Modifier.size(18.dp).alpha(contentAlpha), tint = Muted)
        }
        if (showDivider) HorizontalDivider(color = Rule)
    }
}

@Composable internal fun EmptyState(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    icon: AppIcon? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    FallenCard(modifier, color = SurfaceLow) {
        if (icon != null) {
            Box(Modifier.size(44.dp).background(Tint, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                FallenIcon(icon, Modifier.size(22.dp), tint = Primary)
            }
        }
        Text(title, Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleLarge)
        if (subtitle != null) {
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        if (actionLabel != null && onAction != null) {
            OutlineButton(actionLabel, onClick = onAction)
        }
    }
}
@Composable internal fun CenterLoading() { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Primary, modifier = Modifier.size(26.dp)) } }
@Composable internal fun ErrorText(message: String, retry: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    FallenCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.errorContainer) {
        Text(message, color = colors.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        if (retry != null) {
            TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Thử lại", color = colors.onErrorContainer, style = MaterialTheme.typography.labelLarge)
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
