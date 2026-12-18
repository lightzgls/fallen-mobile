package com.fallen.presentation.features.home

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.*
import com.fallen.presentation.features.survival.V4PixelIcon
import com.fallen.presentation.features.survival.V4PixelMark
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.Warning

@Composable
internal fun PracticeModeSection(
    onMatch: (() -> Unit)?,
    onListen: (() -> Unit)?,
    onSurvival: (() -> Unit)?,
    modifier: Modifier = Modifier,
    requiresSignInForConnected: Boolean = false,
) {
    if (onMatch == null && onListen == null && onSurvival == null) return
    var showSheet by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home_choose_practice")
                .clickable(role = Role.Button) { showSheet = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.luyen_tap), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = Ink)
            FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val modes = listOf(
                Triple("Nối nghĩa", AppIcon.Match, onMatch),
                Triple("Nghe", AppIcon.Listen, onListen),
                Triple("Sinh tồn", AppIcon.Play, onSurvival),
            )
            modes.forEachIndexed { index, (title, icon, action) ->
                if (action != null) {
                    Column(
                        Modifier.weight(1f).clickable(role = Role.Button, onClick = action),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = if (index % 2 == 0) Tint else Warning.copy(alpha = 0.12f),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                                if (icon == AppIcon.Play) {
                                    V4PixelMark(V4PixelIcon.Book, Primary, Modifier.size(36.dp))
                                } else {
                                    FallenIcon(icon, Modifier.size(34.dp), tint = Primary)
                                }
                            }
                        }
                        Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = Ink)
                    }
                }
            }
        }
    }

    if (showSheet) {
        PracticeModeSheet(
            onMatch = onMatch,
            onListen = onListen,
            onSurvival = onSurvival,
            requiresSignInForConnected = requiresSignInForConnected,
            onDismiss = { showSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PracticeModeSheet(
    onMatch: (() -> Unit)?,
    onListen: (() -> Unit)?,
    onSurvival: (() -> Unit)?,
    requiresSignInForConnected: Boolean = false,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Paper,
        contentColor = Ink,
        modifier = Modifier.testTag("practice_mode_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    stringResource(R.string.chon_cach_luyen_tap),
                    modifier = Modifier.weight(1f).align(Alignment.CenterVertically).semantics { heading() },
                    color = Ink,
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("practice_sheet_close"),
                ) {
                    FallenIcon(AppIcon.Close, description = "Đóng", tint = Muted)
                }
            }

            HorizontalDivider(color = Rule)

            if (onMatch != null || onListen != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeading("Luyện tập nhanh")
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        onMatch?.let { match ->
                            PracticeCard(
                                title = "Nối nghĩa",
                                description = "Ghép từ với nghĩa",
                                icon = AppIcon.Match,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("home_match"),
                                onClick = {
                                    onDismiss()
                                    match()
                                },
                            )
                        }
                        onListen?.let { listen ->
                            PracticeCard(
                                title = "Nghe điền từ",
                                description = "Nghe và viết lại",
                                icon = AppIcon.Listen,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("home_listen"),
                                onClick = {
                                    onDismiss()
                                    listen()
                                },
                            )
                        }
                    }
                }
            }

            if (onSurvival != null) {
                val signInBadge = if (requiresSignInForConnected) "Cần đăng nhập" else null
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeading("Thực hành nâng cao")
                    HomeShortcutCard(
                        title = "Sinh tồn từ vựng",
                        description = "Hành trình hoặc Vô tận",
                        icon = { V4PixelMark(V4PixelIcon.Book, Primary, Modifier.size(28.dp)) },
                        modifier = Modifier.testTag("home_survival"),
                        badge = signInBadge,
                        onClick = {
                            onDismiss()
                            onSurvival()
                        },
                    )
                }
            }
        }
    }
}
