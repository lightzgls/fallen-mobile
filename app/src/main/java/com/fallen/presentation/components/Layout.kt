package com.fallen.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.*
import com.fallen.domain.port.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White
import com.fallen.presentation.theme.Radius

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
                CircularProgressIndicator(Modifier.lateLoading().padding(horizontal = 10.dp).size(18.dp), color = Primary, strokeWidth = 2.dp)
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
