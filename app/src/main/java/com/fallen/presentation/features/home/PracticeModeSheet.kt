package com.fallen.presentation.features.home

import androidx.compose.foundation.layout.*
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

@Composable
internal fun PracticeModeSection(
    onMatch: (() -> Unit)?,
    onListen: (() -> Unit)?,
    onChat: (() -> Unit)?,
    onSurvival: (() -> Unit)?,
    modifier: Modifier = Modifier,
    requiresSignInForConnected: Boolean = false,
) {
    if (onMatch == null && onListen == null && onChat == null && onSurvival == null) return
    var showSheet by rememberSaveable { mutableStateOf(false) }

    HomeShortcutCard(
        title = "Chọn cách luyện tập",
        description = "Nối nghĩa, Nghe điền từ, Hội thoại AI, Sinh tồn",
        icon = AppIcon.Grid,
        modifier = modifier.testTag("home_choose_practice"),
        onClick = { showSheet = true },
    )

    if (showSheet) {
        PracticeModeSheet(
            onMatch = onMatch,
            onListen = onListen,
            onChat = onChat,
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
    onChat: (() -> Unit)?,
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        "Chọn cách luyện tập",
                        modifier = Modifier.semantics { heading() },
                        color = Ink,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "Chọn một chế độ để bắt đầu ngay",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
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

            if (onChat != null || onSurvival != null) {
                val signInBadge = if (requiresSignInForConnected) "Cần đăng nhập" else null
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeading("Thực hành nâng cao")
                    onChat?.let { chat ->
                        HomeShortcutCard(
                            title = "Luyện hội thoại AI",
                            description = "Chọn bộ từ và tình huống để luyện dùng từ.",
                            icon = AppIcon.Chat,
                            modifier = Modifier.testTag("home_chat"),
                            badge = signInBadge,
                            onClick = {
                                onDismiss()
                                chat()
                            },
                        )
                    }
                    onSurvival?.let { survival ->
                        HomeShortcutCard(
                            title = "Sinh tồn từ vựng",
                            description = "Thử thách phản xạ và ôn từ theo hành trình.",
                            icon = AppIcon.Play,
                            modifier = Modifier.testTag("home_survival"),
                            badge = signInBadge,
                            onClick = {
                                onDismiss()
                                survival()
                            },
                        )
                    }
                }
            }
        }
    }
}
