package com.fallen.presentation.navigation

import com.fallen.presentation.features.learning.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.*
import com.fallen.BuildConfig
import com.fallen.data.store.OfflineLearningSync
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.presentation.features.chat.ChatScreen
import com.fallen.presentation.features.games.GameScreen
import com.fallen.presentation.features.games.GameMode
import com.fallen.presentation.features.games.SurvivalScreen
import com.fallen.presentation.features.games.SurvivalV4Screen
import com.fallen.presentation.theme.FallenTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.fallen.data.local.LocalStudyPreferences
import com.fallen.platform.widget.StudyWidget
import com.fallen.presentation.components.*
import com.fallen.presentation.features.learning.*
import com.fallen.presentation.features.dictionary.*
import com.fallen.presentation.features.decks.*
import com.fallen.presentation.features.vocabulary.*
import com.fallen.presentation.features.study.*
import com.fallen.presentation.features.srs.*
import com.fallen.presentation.features.home.TodayDiscover
import com.fallen.presentation.features.home.TodayContinue
import com.fallen.presentation.features.home.SurvivalV4Shortcut
import com.fallen.presentation.features.home.TodayReview
import com.fallen.presentation.features.home.StudyShortcut
import com.fallen.presentation.features.reports.ReportHistory
import com.fallen.presentation.features.reports.ReportSheet
import com.fallen.presentation.features.reports.ReportStore
import com.fallen.presentation.features.reports.reportTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ConnectedFeature { GAMES, LISTEN, CHAT, SURVIVAL, SURVIVAL_V4 }

@Composable
internal fun LearningApp(
    store: LearningStore,
    history: HistoryStore,
    speech: SpeechPlayer,
    owner: String,
    initialQuery: String? = null,
    quick: Boolean = false,
    onClose: () -> Unit = {},
    onSignIn: () -> Unit = {},
    localDictionary: LocalDictionaryReader? = null,
    localLearningStore: LocalLearningStore? = null,
    offlineSync: OfflineLearningSync? = null,
    onConnectForFeature: ((ConnectedFeature) -> Unit)? = null,
    pendingFeature: ConnectedFeature? = null,
    onFeatureOpened: () -> Unit = {},
    onProfile: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    todayContent: (@Composable (LearningViewModel, Int?, () -> Unit, () -> Unit, (() -> Unit)?) -> Unit)? = null,
    onLaunch: ((LearningViewModel) -> Unit)? = null,
    reports: ReportStore? = null,
) {
    val viewModel: LearningViewModel = viewModel(
        key = "learning:$owner:$quick",
        factory = remember(store, history, speech, owner, initialQuery, quick, localDictionary, localLearningStore, offlineSync) { LearningViewModelFactory(store, history, speech, owner, initialQuery, quick, localDictionary, localLearningStore, offlineSync) },
    )
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val prefs = LocalStudyPreferences.current
    val feedback = LocalHapticFeedback.current
    val context = LocalContext.current
    var lastRating by remember(viewModel) { mutableIntStateOf(uiState.ratingFeedbackVersion) }
    LaunchedEffect(viewModel, prefs.autoRead) { viewModel.setAutoRead(prefs.autoRead) }
    LaunchedEffect(uiState.ratingFeedbackVersion) {
        if (prefs.haptics && lastRating != uiState.ratingFeedbackVersion) {
            feedback.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        lastRating = uiState.ratingFeedbackVersion
    }
    LaunchedEffect(uiState.savedCount) { if (!quick) StudyWidget.refresh(context) }
    LaunchedEffect(onLaunch) { onLaunch?.invoke(viewModel) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, offlineSync, viewModel) {
        if (offlineSync == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                while (true) {
                    viewModel.syncVocabulary()
                    delay(30_000)
                }
            }
            launch {
                while (true) {
                    try {
                        if (offlineSync.updateDictionary()) viewModel.dictionaryUpdated()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { /* Keep serving the last complete release. */ }
                    delay(60_000)
                }
            }
        }
    }
    DisposableEffect(lifecycle, viewModel) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) viewModel.stopSpeech() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); viewModel.stopSpeech() }
    }
    var feature by rememberSaveable { mutableStateOf<ConnectedFeature?>(null) }
    var survivalFromGames by rememberSaveable { mutableStateOf(false) }
    var survivalLookup by rememberSaveable { mutableStateOf(false) }
    val entryScreenState = rememberSaveableStateHolder()
    val firebaseStore = store as? FirebaseLearningStore
    var demoFeature by rememberSaveable { mutableStateOf<ConnectedFeature?>(null) }
    val showConnectedFeatures = firebaseStore != null || (store.isDemo && onConnectForFeature != null)
    LaunchedEffect(pendingFeature, firebaseStore, owner) {
        if (!quick && pendingFeature != null && firebaseStore != null && owner != "guest") {
            viewModel.navigate(if (pendingFeature == ConnectedFeature.CHAT) LearningPage.DECKS else LearningPage.TODAY)
            if (pendingFeature == ConnectedFeature.SURVIVAL_V4) survivalFromGames = false
            feature = pendingFeature
            onFeatureOpened()
        }
    }
    fun openFeature(target: ConnectedFeature) {
        if (target == ConnectedFeature.SURVIVAL_V4) survivalFromGames = false
        when {
            firebaseStore == null -> demoFeature = target
            owner != "guest" -> feature = target
            onConnectForFeature != null -> onConnectForFeature(target)
            else -> onSignIn()
        }
    }
    fun resumeSurvival() {
        survivalLookup = false
        viewModel.navigate(LearningPage.TODAY)
        feature = ConnectedFeature.SURVIVAL_V4
    }
    BackHandler {
        when {
            quick -> onClose()
            survivalLookup && uiState.page == LearningPage.SEARCH -> resumeSurvival()
            else -> viewModel.back()
        }
    }
    var showReport by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val target = uiState.word?.takeIf {
        uiState.page == LearningPage.DETAIL && uiState.localEntry == null && !uiState.wordUnavailable
    }?.let { word -> reportTarget(word, uiState.deck.takeIf { uiState.previousPage == LearningPage.DECK }) }
    if (showHistory && reports != null) {
        ReportHistory(reports) { showHistory = false }
        return
    }

    if (quick) {
        QuickLearningPopup(uiState, viewModel, onClose, onSignIn)
    } else if (feature != null && firebaseStore != null && owner != "guest") {
        val insets = if (feature == ConnectedFeature.SURVIVAL_V4) Modifier else Modifier.safeDrawingPadding()
        Column(Modifier.fillMaxSize().background(Paper).then(insets)) {
            when (feature) {
                ConnectedFeature.GAMES -> GameScreen(
                    firebaseStore, speech,
                    onSurvival = { feature = ConnectedFeature.SURVIVAL },
                    onSurvivalV4 = if (BuildConfig.SURVIVAL_V4_ENABLED) ({
                        survivalFromGames = true
                        feature = ConnectedFeature.SURVIVAL_V4
                    }) else null,
                ) { feature = null }
                ConnectedFeature.CHAT -> ChatScreen(firebaseStore) { feature = null }
                ConnectedFeature.LISTEN -> GameScreen(firebaseStore, speech, GameMode.LISTEN_AND_TYPE) { feature = null }
                ConnectedFeature.SURVIVAL -> SurvivalScreen(firebaseStore, speech, owner) { feature = ConnectedFeature.GAMES }
                ConnectedFeature.SURVIVAL_V4 -> if (BuildConfig.SURVIVAL_V4_ENABLED) {
                    entryScreenState.SaveableStateProvider("survival-v4:$owner") {
                        SurvivalV4Screen(firebaseStore, speech, owner, history, onLookup = {
                            viewModel.navigate(LearningPage.SEARCH)
                            survivalLookup = true
                            feature = null
                        }) { feature = ConnectedFeature.GAMES.takeIf { survivalFromGames } }
                    }
                }
                null -> Unit
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding()) {
            if (store.isDemo && uiState.page !in setOf(LearningPage.STUDY, LearningPage.SEARCH, LearningPage.DETAIL)) DemoBanner()
            when (uiState.page) {
                LearningPage.TODAY -> entryScreenState.SaveableStateProvider(LearningPage.TODAY.name) {
                    if (localLearningStore != null) {
                        LaunchedEffect(viewModel) { viewModel.loadDue(quiet = true) }
                    }
                    TodayScreen(
                        viewModel, uiState.due?.items?.size.takeIf { localLearningStore != null },
                        recentDeck = uiState.deck?.takeIf { it.id == uiState.session?.source?.deckId },
                        onSignIn = onSignIn.takeIf { owner == "guest" && offlineSync != null },
                        onProfile = onProfile,
                        onSettings = onSettings,
                        onReports = { showHistory = true }.takeIf { reports != null },
                        dashboard = todayContent,
                        onGames = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.GAMES) }) else null,
                        onListen = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.LISTEN) }) else null,
                        onSurvival = if (BuildConfig.SURVIVAL_V4_ENABLED && showConnectedFeatures) {
                            { openFeature(ConnectedFeature.SURVIVAL_V4) }
                        } else null,
                    )
                }
                LearningPage.DECKS -> entryScreenState.SaveableStateProvider(LearningPage.DECKS.name) {
                    DecksScreen(uiState, viewModel)
                }
                LearningPage.DECK -> DeckScreen(
                    uiState, viewModel,
                    onChat = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.CHAT) }) else null,
                )
                LearningPage.SEARCH -> SearchScreen(uiState, viewModel)
                LearningPage.DETAIL -> DetailScreen(
                    uiState, viewModel, onReport = { showReport = true }.takeIf { target != null && reports != null },
                )
                LearningPage.SAVED -> SavedScreen(uiState, viewModel)
                LearningPage.DUE -> DueScreen(uiState, viewModel)
                LearningPage.STUDY -> StudyScreen(uiState, viewModel)
                LearningPage.RESULT -> ResultScreen(uiState, viewModel)
            }
            if (survivalLookup) {
                Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    OutlineButton("Tiếp tục hành trình", Modifier.testTag("v4_resume"), onClick = ::resumeSurvival)
                }
            } else if (uiState.page in listOf(LearningPage.TODAY, LearningPage.DECKS, LearningPage.DECK, LearningPage.SEARCH, LearningPage.DETAIL, LearningPage.SAVED, LearningPage.DUE)) {
                Dock(uiState.page, viewModel)
            }
        }
    }
    demoFeature?.let { target ->
        AlertDialog(
            onDismissRequest = { demoFeature = null },
            title = { Text("Cần kết nối Firebase") },
            text = { Text("Tính năng này dùng dữ liệu tài khoản. Kết nối Firebase và đăng nhập để tiếp tục.") },
            confirmButton = {
                TextButton(onClick = {
                    demoFeature = null
                    onConnectForFeature?.invoke(target)
                }) { Text("Kết nối Firebase Emulator") }
            },
            dismissButton = { TextButton(onClick = { demoFeature = null }) { Text("Để sau") } },
        )
    }
    if (showReport && reports != null && target != null) {
        ReportSheet(reports, target, onClose = { showReport = false }) {
            showReport = false
            showHistory = true
        }
    }
    if (uiState.confirm != null) ConfirmDialog(uiState.confirm!!, viewModel)
    if (uiState.authRequired) AlertDialog(
        onDismissRequest = viewModel::dismissAuth,
        title = { Text("Cần đăng nhập", color = Ink) },
        text = { Text("Đăng nhập để tiếp tục.") },
        confirmButton = { TextButton(onClick = { viewModel.dismissAuth(); onSignIn() }) { Text("Đăng nhập") } },
        dismissButton = { TextButton(onClick = viewModel::dismissAuth) { Text("Để sau") } },
    )
}

@Composable private fun DemoBanner() {
    Row(Modifier.fillMaxWidth().background(Tint).padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Đang xem dữ liệu mẫu", color = Ink, fontSize = 12.sp)
    }
}

@Composable private fun Dock(page: LearningPage, viewModel: LearningViewModel) {
    val active = when (page) {
        LearningPage.DECKS, LearningPage.DECK -> LearningPage.DECKS
        LearningPage.DETAIL, LearningPage.SEARCH -> LearningPage.SEARCH
        LearningPage.SAVED, LearningPage.DUE -> LearningPage.SAVED
        else -> LearningPage.TODAY
    }
    val shape = MaterialTheme.shapes.large
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape).background(White).height(IntrinsicSize.Min).selectableGroup(),
    ) {
        listOf(
            Triple(LearningPage.TODAY, "Hôm nay", AppIcon.Home),
            Triple(LearningPage.DECKS, "Bộ từ", AppIcon.Decks),
            Triple(LearningPage.SEARCH, "Tra cứu", AppIcon.Search),
            Triple(LearningPage.SAVED, "Đã lưu", AppIcon.Library),
        ).forEach { (target, label, icon) ->
            val selected = active == target
            val color = if (selected) Primary else Muted
            val tag = when (target) {
                LearningPage.TODAY -> "nav_home"
                LearningPage.DECKS -> "nav_decks"
                LearningPage.SEARCH -> "nav_dictionary"
                else -> "nav_vocabulary"
            }
            Column(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp)
                    .selectable(selected, role = Role.Tab) { viewModel.navigate(target) }
                    .testTag(tag).padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(width = 54.dp, height = 32.dp)
                    .background(if (selected) Tint else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center) {
                    FallenIcon(icon, tint = color)
                }
                Text(label, Modifier.fillMaxWidth(), color = color, style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable private fun ColumnScope.TodayScreen(
    viewModel: LearningViewModel,
    localDue: Int?,
    recentDeck: Deck?,
    onSignIn: (() -> Unit)?,
    onGames: (() -> Unit)?,
    onListen: (() -> Unit)?,
    onSurvival: (() -> Unit)?,
    onProfile: (() -> Unit)?,
    onSettings: (() -> Unit)?,
    onReports: (() -> Unit)?,
    dashboard: (@Composable (LearningViewModel, Int?, () -> Unit, () -> Unit, (() -> Unit)?) -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    Header("Hôm nay", trailing = {
        onSignIn?.let { TextButton(onClick = it) { Text("Đăng nhập", color = Primary) } }
        onProfile?.let { TextButton(onClick = it) { Text("Hồ sơ", color = Primary) } }
        if (onSettings != null || onReports != null) {
            Box {
                androidx.compose.material3.IconButton(onClick = { menu = true }) { FallenIcon(AppIcon.More, description = "Tùy chọn", tint = Primary) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    onSettings?.let { DropdownMenuItem(text = { Text("Cài đặt học tập") }, onClick = { menu = false; it() }) }
                    onReports?.let { DropdownMenuItem(text = { Text("Báo lỗi của tôi") }, onClick = { menu = false; it() }) }
                }
            }
        }
    })
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (dashboard != null && onGames != null && onListen != null) {
            dashboard(viewModel, localDue, onGames, onListen, onSurvival)
        } else {
            val due = localDue ?: 0
            when {
                due > 0 -> TodayReview(due) { viewModel.navigate(LearningPage.DUE) }
                recentDeck != null -> TodayContinue(recentDeck) { viewModel.openDeck(recentDeck) }
                else -> TodayDiscover({ viewModel.navigate(LearningPage.DECKS) })
            }
            if (due > 0 && recentDeck != null) {
                StudyShortcut(recentDeck.name, AppIcon.Decks, "Bộ học gần đây") { viewModel.openDeck(recentDeck) }
            }
            SectionHeading("Tra cứu và lưu từ")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StudyShortcut("Tra cứu từ", AppIcon.Search) { viewModel.navigate(LearningPage.SEARCH) }
                StudyShortcut("Từ đã lưu", AppIcon.Library) { viewModel.navigate(LearningPage.SAVED) }
            }
            onGames?.let {
                SectionHeading("Luyện tập")
                StudyShortcut("Trò chơi ôn từ", AppIcon.Match, onClick = it)
            }
            onSurvival?.let { SurvivalV4Shortcut(it) }
        }
    }
}

@Composable private fun ConfirmDialog(action: ConfirmAction, viewModel: LearningViewModel) {
    val (title, body, button) = when (action) {
        ConfirmAction.CLEAR_HISTORY -> Triple("Xóa lịch sử tra cứu?", "Những từ đã tra gần đây sẽ bị xóa khỏi thiết bị này.", "Xóa lịch sử")
        ConfirmAction.REMOVE_SAVED -> Triple("Xóa từ khỏi kho?", "Từ sẽ không còn trong kho từ của bạn.", "Xóa từ")
        ConfirmAction.END_SESSION -> Triple("Dừng buổi học?", "Kết quả của những từ đã đánh giá sẽ được lưu.", "Dừng học")
    }
    AlertDialog(
        onDismissRequest = viewModel::dismissConfirm,
        title = { Text(title, color = Ink) }, text = { Text(body, color = Muted) },
        confirmButton = { TextButton(onClick = viewModel::confirm, modifier = Modifier.testTag("confirm_stop")) { Text(button, color = if (action == ConfirmAction.END_SESSION) Primary else MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = viewModel::dismissConfirm) { Text(if (action == ConfirmAction.END_SESSION) "Tiếp tục" else "Hủy", color = Ink) } },
    )
}
