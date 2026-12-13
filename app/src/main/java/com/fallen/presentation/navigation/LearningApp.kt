package com.fallen.presentation.navigation

import com.fallen.data.store.LearningTopic
import com.fallen.data.store.TopicStore
import com.fallen.presentation.features.topics.TopicDetailScreen
import com.fallen.presentation.features.topics.TopicsScreen

import com.fallen.presentation.features.learning.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.fallen.data.store.TopicStudySync
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.store.GuestLearningStore
import com.fallen.presentation.features.games.GameRepository
import com.fallen.presentation.features.chat.ChatScreen
import com.fallen.presentation.features.games.GameScreen
import com.fallen.presentation.features.games.GameMode
import com.fallen.presentation.features.games.ReviewPracticeScreen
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
import com.fallen.presentation.features.home.PracticeModeSection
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
    profileAvatar: (@Composable () -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    todayContent: (@Composable (LearningViewModel, Int?, @Composable () -> Unit) -> Unit)? = null,
    onLaunch: ((LearningViewModel) -> Unit)? = null,
    reports: ReportStore? = null,
    guestGames: GameRepository? = null,
    topics: TopicStore? = null,
    topicInterests: List<String> = emptyList(),
    topicLevel: String? = null,
    recommendedContent: (@Composable (LearningViewModel) -> Unit)? = null,
    adaptiveFeedback: AdaptiveFeedbackStore? = null,
    topicStudyOutbox: TopicStudyOutbox? = null,
    topicStudySync: TopicStudySync? = null,
) {
    val viewModel: LearningViewModel = viewModel(
        key = "learning:$owner:$quick",
        factory = remember(store, history, speech, owner, initialQuery, quick, localDictionary, localLearningStore, offlineSync, adaptiveFeedback, topicStudyOutbox, topicStudySync) {
            LearningViewModelFactory(store, history, speech, owner, initialQuery, quick, localDictionary, localLearningStore, offlineSync, adaptiveFeedback, topicStudyOutbox, topicStudySync)
        },
    )
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var topicId by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    var topicTitle by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    val explorePage = if (topics != null) LearningPage.TOPICS else LearningPage.DECKS
    val prefs = LocalStudyPreferences.current
    val feedback = LocalHapticFeedback.current
    val context = LocalContext.current
    var lastRating by remember(viewModel) { mutableIntStateOf(uiState.ratingFeedbackVersion) }
    LaunchedEffect(viewModel, prefs.autoRead) { viewModel.setAutoRead(prefs.autoRead) }
    LaunchedEffect(viewModel, prefs.britishAccent) { viewModel.setDefaultAccent(prefs.britishAccent) }
    LaunchedEffect(uiState.ratingFeedbackVersion) {
        if (prefs.haptics && lastRating != uiState.ratingFeedbackVersion) {
            feedback.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        lastRating = uiState.ratingFeedbackVersion
    }
    LaunchedEffect(uiState.savedCount, uiState.due?.items?.size, uiState.result) {
        if (!quick) StudyWidget.refresh(context)
    }
    LaunchedEffect(onLaunch) { onLaunch?.invoke(viewModel) }
    LaunchedEffect(topics, uiState.page, owner) {
        if (topics != null && owner != "guest" && uiState.page == LearningPage.RESULT &&
            uiState.session?.source?.isTopic == true
        ) {
            topics.offlineSync.syncPendingTopics(topicId, signedIn = true)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, topics, owner, topicId) {
        if (topics == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(30_000)
                topics.offlineSync.syncPendingTopics(topicId, signedIn = owner != "guest")
            }
        }
    }
    LaunchedEffect(lifecycle, offlineSync, topicStudySync, viewModel) {
        if (offlineSync == null && topicStudySync == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (offlineSync != null) {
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
            if (topicStudySync != null) {
                launch {
                    while (true) {
                        viewModel.flushTopicStudy()
                        delay(30_000)
                    }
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
    val firebaseStore = (store as? FirebaseLearningStore) ?: (store as? GuestLearningStore)?.catalog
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
            owner == "guest" && target in setOf(ConnectedFeature.GAMES, ConnectedFeature.LISTEN) && guestGames != null -> feature = target
            owner == "guest" && target == ConnectedFeature.CHAT -> demoFeature = target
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
        QuickLearningPopup(uiState, viewModel, onClose)
    } else if (feature != null && firebaseStore != null && (owner != "guest" || (guestGames != null && feature in setOf(ConnectedFeature.GAMES, ConnectedFeature.LISTEN)))) {
        val insets = if (feature == ConnectedFeature.SURVIVAL_V4) Modifier else Modifier.safeDrawingPadding()
        Column(Modifier.fillMaxSize().background(Paper).then(insets)) {
            when (feature) {
                ConnectedFeature.GAMES -> GameScreen(
                    firebaseStore, speech, guest = guestGames,
                    onSurvival = ({ feature = ConnectedFeature.SURVIVAL }).takeIf { owner != "guest" },
                    onSurvivalV4 = if (BuildConfig.SURVIVAL_V4_ENABLED && owner != "guest") ({
                        survivalFromGames = true
                        feature = ConnectedFeature.SURVIVAL_V4
                    }) else null,
                ) { feature = null }
                ConnectedFeature.CHAT -> ChatScreen(firebaseStore) { feature = null }
                ConnectedFeature.LISTEN -> GameScreen(firebaseStore, speech, GameMode.LISTEN_AND_TYPE, guest = guestGames) { feature = null }
                ConnectedFeature.SURVIVAL -> SurvivalScreen(firebaseStore, speech, owner) { feature = ConnectedFeature.GAMES }
                ConnectedFeature.SURVIVAL_V4 -> if (BuildConfig.SURVIVAL_V4_ENABLED) {
                    entryScreenState.SaveableStateProvider("survival-v4:$owner") {
                        SurvivalV4Screen(firebaseStore, speech, owner, history, onLookup = {
                            viewModel.navigate(LearningPage.SEARCH)
                            survivalLookup = true
                            feature = null
                        }, showEntry = true, savedWordIds = uiState.savedWordIds, onSaveWord = viewModel::saveEncounteredWord) { feature = ConnectedFeature.GAMES.takeIf { survivalFromGames } }
                    }
                }
                null -> Unit
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding()) {
            if (store.isDemo && uiState.page !in setOf(LearningPage.STUDY, LearningPage.REVIEW_PRACTICE, LearningPage.SEARCH, LearningPage.DETAIL)) DemoBanner()
            when (uiState.page) {
                LearningPage.TODAY -> entryScreenState.SaveableStateProvider(LearningPage.TODAY.name) {
                    if (localLearningStore != null) {
                        LaunchedEffect(viewModel, lifecycle) {
                            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                val zone = java.time.ZoneId.of("Asia/Ho_Chi_Minh")
                                while (true) {
                                    viewModel.loadDue(quiet = true)
                                    val now = java.time.ZonedDateTime.now(zone)
                                    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
                                    kotlinx.coroutines.delay(java.time.Duration.between(now, midnight).toMillis() + 1)
                                }
                            }
                        }
                    }
                    TodayScreen(
                        viewModel, uiState.due?.items?.size.takeIf { localLearningStore != null },
                        recentDeck = uiState.deck?.takeIf { it.id == uiState.session?.source?.deckId },
                        onSignIn = onSignIn.takeIf { owner == "guest" && offlineSync != null },
                        onProfile = onProfile,
                        profileAvatar = profileAvatar,
                        explorePage = explorePage,
                        onSettings = onSettings,
                        onReports = { showHistory = true }.takeIf { reports != null },
                        dashboard = todayContent,
                        recommended = recommendedContent?.let { content -> { content(viewModel) } },
                        onGames = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.GAMES) }) else null,
                        onListen = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.LISTEN) }) else null,
                        onChat = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.CHAT) }) else null,
                        onSurvival = if (BuildConfig.SURVIVAL_V4_ENABLED && showConnectedFeatures) {
                            { openFeature(ConnectedFeature.SURVIVAL_V4) }
                        } else null,
                        requiresSignInForConnected = owner == "guest" || firebaseStore == null,
                    )
                }
                LearningPage.DECKS -> entryScreenState.SaveableStateProvider(LearningPage.DECKS.name) {
                    DecksScreen(uiState, viewModel)
                }
                LearningPage.DECK -> DeckScreen(uiState, viewModel)
                LearningPage.TOPICS -> if (topics != null) TopicsScreen(
                    topics, topicInterests, owner != "guest", { viewModel.navigate(LearningPage.DECKS) },
                ) { topic ->
                    topicId = topic.id
                    topicTitle = topic.title
                    viewModel.navigate(LearningPage.TOPIC)
                }
                LearningPage.TOPIC -> if (topics != null) {
                    val id = topicId
                    val title = topicTitle
                    if (id != null && title != null) {
                        TopicDetailScreen(topics, LearningTopic(id, title), topicLevel, topicInterests, owner != "guest",
                            uiState.busy, uiState.error, uiState.audioError,
                            onBack = viewModel::back,
                            onWord = { viewModel.openWord(it, LearningPage.TOPIC) },
                            onPlay = { viewModel.speak(it, uiState.britishAccent) },
                        ) { lesson, index ->
                            viewModel.startTopic(id, lesson.releaseId, lesson.words.drop(index), reviewOnly = lesson.reviewOnly) { seen ->
                                topics.lesson(
                                    id, topicLevel, topicInterests, owner != "guest", seen, refreshPackIfEmpty = true,
                                ).words
                            }
                        }
                    } else LaunchedEffect(Unit) { viewModel.navigate(LearningPage.TOPICS) }
                }
                LearningPage.SEARCH -> SearchScreen(uiState, viewModel)
                LearningPage.DETAIL -> DetailScreen(
                    uiState, viewModel, onReport = { showReport = true }.takeIf { target != null && reports != null },
                )
                LearningPage.SAVED -> SavedScreen(uiState, viewModel)
                LearningPage.DUE -> DueScreen(uiState, viewModel)
                LearningPage.STUDY -> StudyScreen(uiState, viewModel)
                LearningPage.REVIEW_PRACTICE -> viewModel.reviewPractice?.let { ReviewPracticeScreen(it, uiState, viewModel) }
                LearningPage.RESULT -> ResultScreen(uiState, viewModel)
            }
            if (survivalLookup) {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = Rule)
                    Box(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                        OutlineButton("Tiếp tục hành trình", Modifier.testTag("v4_resume"), onClick = ::resumeSurvival)
                    }
                }
            } else if (uiState.page in listOf(LearningPage.TODAY, LearningPage.DECKS, LearningPage.DECK, LearningPage.TOPICS, LearningPage.SEARCH, LearningPage.DETAIL, LearningPage.SAVED, LearningPage.DUE)) {
                LearningDock(uiState.page, explorePage, viewModel::navigate)
            }
        }
    }
    demoFeature?.let { target ->
        AlertDialog(
            onDismissRequest = { demoFeature = null },
            title = { Text(if (owner == "guest") "Luyện hội thoại cùng AI" else "Kết nối để luyện tập", color = Ink) },
            text = { Text(if (owner == "guest") "Đăng nhập để bắt đầu hội thoại AI và giữ lại tổng kết của bạn. Bạn vẫn có thể học từ và chơi các trò luyện tập khi chưa đăng nhập." else "Đăng nhập để tiếp tục luyện tập với dữ liệu tài khoản.", color = Muted) },
            confirmButton = {
                TextButton(
                    onClick = {
                        demoFeature = null
                        if (onConnectForFeature != null) onConnectForFeature.invoke(target) else onSignIn()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Đăng nhập") }
            },
            dismissButton = {
                TextButton(onClick = { demoFeature = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Để sau", color = Ink) }
            },
        )
    }
    if (showReport && reports != null && target != null) {
        ReportSheet(reports, target, onClose = { showReport = false }) {
            showReport = false
            showHistory = true
        }
    }
    if (uiState.confirm != null) ConfirmDialog(uiState.confirm!!, viewModel, uiState.studyRemovalName)
    if (uiState.authRequired) AlertDialog(
        onDismissRequest = viewModel::dismissAuth,
        title = { Text("Cần đăng nhập", color = Ink) },
        text = { Text("Đăng nhập để tiếp tục.", color = Muted) },
        confirmButton = {
            TextButton(onClick = { viewModel.dismissAuth(); onSignIn() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Đăng nhập") }
        },
        dismissButton = {
            TextButton(onClick = viewModel::dismissAuth, modifier = Modifier.heightIn(min = 48.dp)) { Text("Để sau", color = Ink) }
        },
    )
}

@Composable private fun DemoBanner() {
    Row(
        Modifier.fillMaxWidth().background(Tint).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FallenIcon(AppIcon.Info, Modifier.size(16.dp), tint = Primary)
        Text("Đang xem dữ liệu mẫu", color = Ink, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable private fun ColumnScope.TodayScreen(
    viewModel: LearningViewModel,
    localDue: Int?,
    recentDeck: Deck?,
    onSignIn: (() -> Unit)?,
    onGames: (() -> Unit)?,
    onListen: (() -> Unit)?,
    onChat: (() -> Unit)?,
    onSurvival: (() -> Unit)?,
    onProfile: (() -> Unit)?,
    profileAvatar: (@Composable () -> Unit)?,
    explorePage: LearningPage,
    onSettings: (() -> Unit)?,
    onReports: (() -> Unit)?,
    dashboard: (@Composable (LearningViewModel, Int?, @Composable () -> Unit) -> Unit)?,
    recommended: (@Composable () -> Unit)? = null,
    requiresSignInForConnected: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val date = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                Text(
                    date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d 'tháng' M", java.util.Locale.forLanguageTag("vi"))),
                    color = Muted,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    "Hôm nay",
                    modifier = Modifier.semantics { heading() },
                    color = Ink,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            onSignIn?.let {
                TextButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Đăng nhập", color = Primary, style = MaterialTheme.typography.labelLarge)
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
            if (onSettings != null || onReports != null) {
                Box {
                    androidx.compose.material3.IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                        FallenIcon(AppIcon.More, description = "Tùy chọn", tint = Primary)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        onSettings?.let { DropdownMenuItem(text = { Text("Cài đặt học tập") }, onClick = { menu = false; it() }) }
                        onReports?.let { DropdownMenuItem(text = { Text("Báo lỗi của tôi") }, onClick = { menu = false; it() }) }
                    }
                }
            }
        }
        val practiceSlot: @Composable () -> Unit = {
            PracticeModeSection(
                onMatch = onGames,
                onListen = onListen,
                onChat = onChat,
                onSurvival = onSurvival,
                requiresSignInForConnected = requiresSignInForConnected,
            )
        }
        if (dashboard != null) {
            dashboard(viewModel, localDue, practiceSlot)
        } else {
            recommended?.invoke()
            val due = localDue ?: 0
            val cardColor = if (recommended == null) Tint else White
            if (due > 0) {
                ActionButton("Ôn $due từ", onClick = { viewModel.navigate(LearningPage.DUE) })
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
                        Text("Hôm nay, học một ít từ mới", color = Ink, style = MaterialTheme.typography.headlineMedium)
                        Text("Chọn một bộ từ để bắt đầu. Tiến độ sẽ được lưu sau mỗi lượt học.", color = Muted, style = MaterialTheme.typography.bodyLarge)
                        ActionButton(
                            if (explorePage == LearningPage.TOPICS) "Khám phá chủ đề" else "Khám phá bộ từ",
                            onClick = { viewModel.navigate(explorePage) },
                        )
                    }
                }
            }
            if (due > 0 && recentDeck != null) {
                OutlineButton(recentDeck.name, onClick = { viewModel.openDeck(recentDeck) })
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
                        Text("Giữ lại những gì bạn đã học", color = Ink, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Từ đã lưu và tiến độ đang được giữ trên thiết bị này. Đăng nhập để gắn dữ liệu đã học với tài khoản của bạn.",
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlineButton("Đăng nhập để đồng bộ", modifier = Modifier.testTag("guest_sign_in"), onClick = signIn)
                }
            }
        }
    }
}

@Composable private fun ConfirmDialog(action: ConfirmAction, viewModel: LearningViewModel, studyRemovalName: String?) {
    val endingStudy = action == ConfirmAction.END_SESSION || action == ConfirmAction.END_REVIEW_PRACTICE
    val removingStudyWord = action == ConfirmAction.REMOVE_STUDY_WORD
    val (title, body, button) = when (action) {
        ConfirmAction.CLEAR_HISTORY -> Triple("Xóa lịch sử tra cứu?", "Những từ đã tra gần đây sẽ bị xóa khỏi thiết bị này.", "Xóa lịch sử")
        ConfirmAction.REMOVE_SAVED -> Triple("Xóa từ khỏi kho?", "Từ sẽ không còn trong kho từ của bạn.", "Xóa từ")
        ConfirmAction.REMOVE_STUDY_WORD -> Triple(
            "Bỏ lưu “$studyRemovalName”?", "Từ này sẽ được xóa khỏi Kho từ cùng lịch ôn của từ.", "Bỏ lưu",
        )
        ConfirmAction.END_SESSION -> Triple("Dừng buổi học?", "Kết quả của những từ đã đánh giá sẽ được lưu.", "Dừng học")
        ConfirmAction.END_REVIEW_PRACTICE -> Triple("Dừng luyện tập?", "Lịch ôn của các từ đã được lưu.", "Xem kết quả")
    }
    AlertDialog(
        onDismissRequest = viewModel::dismissConfirm,
        title = { Text(title, color = Ink) }, text = { Text(body, color = Muted) },
        confirmButton = {
            TextButton(
                onClick = viewModel::confirm,
                modifier = Modifier.heightIn(min = 48.dp).testTag(if (removingStudyWord) "confirm_unsave_study_word" else "confirm_stop"),
            ) {
                Text(button, color = if (endingStudy) Primary else MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::dismissConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    when {
                        removingStudyWord -> "Tiếp tục học"
                        endingStudy -> "Tiếp tục"
                        else -> "Hủy"
                    },
                    color = Ink,
                )
            }
        },
    )
}
