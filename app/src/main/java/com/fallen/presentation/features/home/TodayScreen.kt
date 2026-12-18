package com.fallen.presentation.features.home

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fallen.domain.model.Deck
import com.fallen.presentation.components.*
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Tint
import com.fallen.presentation.theme.White

/** The learner's start page: what to study today, practice games and, for guests, why to sign in. */
@Composable
internal fun ColumnScope.TodayScreen(
    localDue: Int?,
    recentDeck: Deck?,
    onSignIn: (() -> Unit)?,
    onGames: (() -> Unit)?,
    onListen: (() -> Unit)?,
    onSurvival: (() -> Unit)?,
    onProfile: (() -> Unit)?,
    profileAvatar: (@Composable () -> Unit)?,
    exploreTopics: Boolean,
    onSettings: (() -> Unit)?,
    onReports: (() -> Unit)?,
    dashboard: (@Composable (Int?, @Composable () -> Unit) -> Unit)?,
    recommended: (@Composable () -> Unit)? = null,
    requiresSignInForConnected: Boolean = false,
    onReview: () -> Unit,
    onExplore: () -> Unit,
    onOpenDeck: (Deck) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            onSignIn?.let {
                TextButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.dang_nhap), color = Primary, style = MaterialTheme.typography.labelLarge)
                }
            }
            onProfile?.let {
                androidx.compose.material3.IconButton(
                    onClick = it,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Tint, CircleShape)
                        .border(1.dp, Rule, CircleShape)
                        .semantics { contentDescription = "Hồ sơ" },
                ) {
                    if (profileAvatar != null) profileAvatar() else FallenIcon(AppIcon.User, tint = Primary)
                }
            }
            Spacer(Modifier.weight(1f))
            if (onSettings != null || onReports != null) {
                Box {
                    androidx.compose.material3.IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                        FallenIcon(AppIcon.More, description = "Tùy chọn", tint = Primary)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        onSettings?.let { DropdownMenuItem(text = { Text(stringResource(R.string.cai_dat_hoc_tap)) }, onClick = { menu = false; it() }) }
                        onReports?.let { DropdownMenuItem(text = { Text(stringResource(R.string.bao_loi_cua_toi)) }, onClick = { menu = false; it() }) }
                    }
                }
            }
        }
        val practiceSlot: @Composable () -> Unit = {
            PracticeModeSection(
                onMatch = onGames,
                onListen = onListen,
                onSurvival = onSurvival,
                requiresSignInForConnected = requiresSignInForConnected,
            )
        }
        if (dashboard != null) {
            dashboard(localDue, practiceSlot)
        } else {
            recommended?.invoke()
            val due = localDue ?: 0
            val cardColor = if (recommended == null) Tint else White
            if (due > 0) {
                ActionButton("Ôn $due từ", onClick = onReview)
            } else {
                androidx.compose.material3.Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = cardColor,
                    border = if (cardColor == White) BorderStroke(1.dp, Rule) else null,
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(44.dp).background(if (cardColor == White) Tint else White, MaterialTheme.shapes.small),
                            contentAlignment = Alignment.Center,
                        ) {
                            FallenIcon(AppIcon.Decks, Modifier.size(24.dp), tint = Primary)
                        }
                        Text(stringResource(R.string.hom_nay_hoc_mot_it_tu), color = Ink, style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.chon_mot_bo_tu_de_bat), color = Muted, style = MaterialTheme.typography.bodyLarge)
                        ActionButton(
                            if (exploreTopics) "Khám phá chủ đề" else "Khám phá bộ từ",
                            onClick = onExplore,
                        )
                    }
                }
            }
            if (due > 0 && recentDeck != null) {
                OutlineButton(recentDeck.name, onClick = { onOpenDeck(recentDeck) })
            }
            practiceSlot()
        }
        onSignIn?.let { signIn ->
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = SurfaceLow,
                border = BorderStroke(1.dp, Rule),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(36.dp).background(Tint, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                            FallenIcon(AppIcon.User, Modifier.size(18.dp), tint = Primary)
                        }
                        Text(stringResource(R.string.giu_lai_nhung_gi_ban_da), color = Ink, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        stringResource(R.string.tu_da_luu_va_tien_do),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlineButton("Đăng nhập để đồng bộ", modifier = Modifier.testTag("guest_sign_in"), onClick = signIn)
                }
            }
        }
    }
}
