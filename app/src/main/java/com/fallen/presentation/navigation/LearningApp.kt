package com.fallen.presentation.navigation

import androidx.compose.ui.res.stringResource
import com.fallen.R
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.domain.model.GUEST_OWNER
import com.fallen.domain.model.GameMode
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.isTopic
import com.fallen.domain.model.reportTarget
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalLearningStore
import com.fallen.domain.port.OfflineSync
import com.fallen.domain.port.ReportRepository
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.TopicRepository
import com.fallen.domain.port.TopicStudyOutbox
import com.fallen.domain.port.TopicStudyUploader
import com.fallen.platform.widget.StudyWidget
import com.fallen.presentation.components.DemoBanner
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.features.chat.ChatScreen
import com.fallen.presentation.features.decks.DeckScreen
import com.fallen.presentation.features.decks.DecksScreen
import com.fallen.presentation.features.decks.DecksViewModel
import com.fallen.presentation.features.decks.DecksViewModelFactory
import com.fallen.presentation.features.dictionary.DetailScreen
import com.fallen.presentation.features.dictionary.DictionaryViewModel
import com.fallen.presentation.features.dictionary.DictionaryViewModelFactory
import com.fallen.presentation.features.dictionary.QuickLearningPopup
import com.fallen.presentation.features.dictionary.SearchScreen
import com.fallen.presentation.features.home.TodayScreen
import com.fallen.presentation.features.learning.ConfirmDialog
import com.fallen.presentation.features.practice.GameScreen
import com.fallen.presentation.features.practice.ReviewPracticeScreen
import com.fallen.presentation.features.reports.ReportHistory
import com.fallen.presentation.features.reports.ReportSheet
import com.fallen.presentation.features.study.DueScreen
import com.fallen.presentation.features.study.ResultScreen
import com.fallen.presentation.features.study.StudyPhase
import com.fallen.presentation.features.study.StudyScreen
import com.fallen.presentation.features.study.StudySessionViewModel
import com.fallen.presentation.features.study.StudySessionViewModelFactory
import com.fallen.presentation.features.survival.SurvivalV4Screen
import com.fallen.presentation.features.topics.TopicDetailScreen
import com.fallen.presentation.features.topics.TopicsScreen
import com.fallen.presentation.features.vocabulary.SavedScreen
import com.fallen.presentation.features.vocabulary.VocabularyViewModel
import com.fallen.presentation.features.vocabulary.VocabularyViewModelFactory
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.theme.Rule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

/** Keeps the back stack for as long as the learner's view models. */
internal class NavigationHolder(start: Route) : ViewModel() {
    val navigator = AppNavigator(start)
}

private val dockRoutes = setOf(Route.Today, Route.Decks, Route.Deck, Route.Topics, Route.Search, Route.Detail, Route.Saved, Route.Due)
private val survivalRoute = Route.Connected(ConnectedFeature.SURVIVAL_V4)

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
    localLearningStore: LocalLearningStore? = null,
    offlineSync: OfflineSync? = null,
    onConnectForFeature: ((ConnectedFeature) -> Unit)? = null,
    pendingFeature: ConnectedFeature? = null,
    onFeatureOpened: () -> Unit = {},
    onProfile: (() -> Unit)? = null,
    profileAvatar: (@Composable () -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    todayContent: (@Composable (LearningController, Int?, @Composable () -> Unit) -> Unit)? = null,
    onLaunch: ((LearningController) -> Unit)? = null,
    reports: ReportRepository? = null,
    connected: ConnectedFeatures? = null,
    topics: TopicRepository? = null,
    topicInterests: List<String> = emptyList(),
    topicLevel: String? = null,
    recommendedContent: (@Composable (LearningController) -> Unit)? = null,
    adaptiveFeedback: AdaptiveFeedbackStore? = null,
    topicStudyOutbox: TopicStudyOutbox? = null,
    topicStudySync: TopicStudyUploader? = null,
) {
    val key = "$owner:$quick"
    val vocabulary: VocabularyViewModel = viewModel(
        key = "vocabulary:$key",
        factory = remember(store, speech, owner, initialQuery, quick, localLearningStore, offlineSync) {
            VocabularyViewModelFactory(store, speech, owner, initialQuery, quick, localLearningStore, offlineSync)
        },
    )
    val dictionary: DictionaryViewModel = viewModel(
        key = "dictionary:$key",
        factory = remember(store, history, speech, owner, initialQuery, quick, vocabulary, offlineSync) {
            DictionaryViewModelFactory(store, history, speech, owner, initialQuery, quick, vocabulary.savedWords, offlineSync)
        },
    )
    val decks: DecksViewModel = viewModel(key = "decks:$key", factory = remember(store, speech) { DecksViewModelFactory(store, speech) })
    val study: StudySessionViewModel = viewModel(
        key = "study:$key",
        factory = remember(vocabulary, speech, owner, adaptiveFeedback, topicStudyOutbox, topicStudySync) {
            StudySessionViewModelFactory(vocabulary.savedWords, speech, owner, adaptiveFeedback, topicStudyOutbox, topicStudySync)
        },
    )
    val start = if (owner == GUEST_OWNER && initialQuery.isNullOrBlank() && !quick) Route.Today else Route.Search
    val navigator = viewModel(key = "navigation:$key") { NavigationHolder(start) }.navigator
    val explore = if (topics != null) Route.Topics else Route.Decks
    val controller = remember(navigator, dictionary, vocabulary, decks, study, speech, explore) {
        LearningController(navigator, dictionary, vocabulary, decks, study, speech, explore)
    }
    val dictionaryState by dictionary.state.collectAsStateWithLifecycle()
    val vocabularyState by vocabulary.state.collectAsStateWithLifecycle()
    val decksState by decks.state.collectAsStateWithLifecycle()
    val studyState by study.state.collectAsStateWithLifecycle()
    val route = navigator.current

    val prefs = LocalStudyPreferences.current
    val feedback = LocalHapticFeedback.current
    val context = LocalContext.current
    var lastRating by remember(study) { mutableIntStateOf(studyState.ratingFeedbackVersion) }
    LaunchedEffect(study, prefs.autoRead) { study.setAutoRead(prefs.autoRead) }
    LaunchedEffect(controller, prefs.britishAccent) {
        dictionary.setDefaultAccent(prefs.britishAccent)
        vocabulary.setDefaultAccent(prefs.britishAccent)
        decks.setDefaultAccent(prefs.britishAccent)
        study.setDefaultAccent(prefs.britishAccent)
    }
    LaunchedEffect(studyState.ratingFeedbackVersion) {
        if (prefs.haptics && lastRating != studyState.ratingFeedbackVersion) feedback.performHapticFeedback(HapticFeedbackType.Confirm)
        lastRating = studyState.ratingFeedbackVersion
    }
    LaunchedEffect(vocabularyState.savedCount, vocabularyState.due?.items?.size, studyState.result) {
        if (!quick) StudyWidget.refresh(context)
    }
    LaunchedEffect(onLaunch) { onLaunch?.invoke(controller) }

    var lastTopicId by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    LaunchedEffect(route) { (route as? Route.Topic)?.let { lastTopicId = it.id } }
    LaunchedEffect(topics, route, studyState.phase, owner) {
        if (topics != null && owner != GUEST_OWNER && route == Route.Study && studyState.phase == StudyPhase.RESULT &&
            studyState.session?.source?.isTopic == true
        ) {
            topics.syncPendingTopics(lastTopicId, signedIn = true)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, topics, owner, lastTopicId) {
        if (topics == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(30_000)
                topics.syncPendingTopics(lastTopicId, signedIn = owner != GUEST_OWNER)
            }
        }
    }
    LaunchedEffect(lifecycle, offlineSync, topicStudySync, controller) {
        if (offlineSync == null && topicStudySync == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (offlineSync != null) {
                launch {
                    while (true) {
                        vocabulary.syncVocabulary()
                        delay(30_000)
                    }
                }
                launch {
                    while (true) {
                        try {
                            if (offlineSync.updateDictionary()) {
                                dictionary.dictionaryUpdated(searchShown = navigator.current == Route.Search)
                                if (navigator.current == Route.Saved && !vocabulary.state.value.busy) vocabulary.refreshSaved(quiet = true)
                                vocabulary.syncVocabulary()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("fallEN", "Dictionary sync failed; keeping the last complete release", e)
                        }
                        delay(60_000)
                    }
                }
            }
            if (topicStudySync != null) {
                launch {
                    while (true) {
                        study.flushTopicStudy()
                        delay(30_000)
                    }
                }
            }
        }
    }
    DisposableEffect(lifecycle, speech) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) speech.stop() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            speech.stop()
        }
    }

    val screens = rememberSaveableStateHolder()
    var demoFeature by rememberSaveable { mutableStateOf<ConnectedFeature?>(null) }
    val showConnectedFeatures = connected != null || (store.isDemo && onConnectForFeature != null)
    LaunchedEffect(pendingFeature, connected, owner) {
        if (!quick && pendingFeature != null && connected != null && owner != GUEST_OWNER) {
            controller.openTab(if (pendingFeature == ConnectedFeature.CHAT) Route.Decks else Route.Today)
            navigator.push(Route.Connected(pendingFeature))
            onFeatureOpened()
        }
    }
    val guestEndless = owner == GUEST_OWNER && connected?.offlineSurvival == true
    fun openFeature(target: ConnectedFeature) {
        when {
            guestEndless && target == ConnectedFeature.SURVIVAL_V4 -> controller.open(Route.Connected(target))
            owner == GUEST_OWNER && target in setOf(ConnectedFeature.GAMES, ConnectedFeature.LISTEN) && connected?.games != null ->
                controller.open(Route.Connected(target))
            owner == GUEST_OWNER && target == ConnectedFeature.CHAT -> demoFeature = target
            connected == null -> demoFeature = target
            owner != GUEST_OWNER -> controller.open(Route.Connected(target))
            onConnectForFeature != null -> onConnectForFeature(target)
            else -> onSignIn()
        }
    }
    BackHandler(enabled = quick || navigator.canGoBack) {
        if (quick) onClose() else controller.back()
    }

    var showReport by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val target = dictionaryState.word?.takeIf {
        route == Route.Detail && dictionaryState.localEntry == null && !dictionaryState.wordUnavailable
    }?.let { word -> reportTarget(word, decksState.deck.takeIf { navigator.previous == Route.Deck }) }
    if (showHistory && reports != null) {
        ReportHistory(reports) { showHistory = false }
        return
    }

    if (quick) {
        QuickLearningPopup(dictionaryState, dictionary, onClose)
    } else if (route is Route.Connected) {
        val insets = if (route.feature == ConnectedFeature.SURVIVAL_V4) Modifier else Modifier.safeDrawingPadding()
        Column(Modifier.fillMaxSize().background(Paper).then(insets)) {
            val close: () -> Unit = { controller.back() }
            val games = connected?.games
            val chat = connected?.chat
            when {
                route.feature == ConnectedFeature.GAMES && games != null -> GameScreen(games, speech, onBack = close)
                route.feature == ConnectedFeature.LISTEN && games != null -> GameScreen(games, speech, GameMode.LISTEN_AND_TYPE, onBack = close)
                route.feature == ConnectedFeature.CHAT && chat != null -> ChatScreen(chat, onBack = close)
                route.feature == ConnectedFeature.SURVIVAL_V4 && connected != null -> screens.SaveableStateProvider("survival-v4:$owner") {
                    val survival = remember(connected, owner) { connected.survival() }
                    DisposableEffect(survival) { onDispose { survival.close() } }
                    SurvivalV4Screen(
                        survival, speech, owner, connected.profiles, history = history,
                        onLookup = { controller.open(Route.Search) },
                        showEntry = true,
                        savedWordIds = vocabularyState.savedWordIds,
                        onSaveWord = { word -> vocabulary.savedWords.save(word) },
                        back = close,
                    )
                }
                // The feature is gone, for example after switching to sample data.
                else -> LaunchedEffect(route) { controller.back() }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding()) {
            val inSession = route == Route.Study && studyState.phase != StudyPhase.RESULT
            if (store.isDemo && !inSession && route != Route.Search && route != Route.Detail) DemoBanner()
            when (route) {
                Route.Today -> screens.SaveableStateProvider("TODAY") {
                    if (localLearningStore != null) {
                        LaunchedEffect(vocabulary, lifecycle) {
                            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                // Reviews fall due at midnight in Vietnam, the backend's study day.
                                val zone = ZoneId.of("Asia/Ho_Chi_Minh")
                                while (true) {
                                    vocabulary.loadDue(quiet = true)
                                    val now = ZonedDateTime.now(zone)
                                    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
                                    delay(Duration.between(now, midnight).toMillis() + 1)
                                }
                            }
                        }
                    }
                    TodayScreen(
                        localDue = vocabularyState.due?.items?.size.takeIf { localLearningStore != null },
                        recentDeck = decksState.deck?.takeIf { it.id == studyState.session?.source?.deckId },
                        onSignIn = onSignIn.takeIf { owner == GUEST_OWNER && offlineSync != null },
                        onProfile = onProfile,
                        profileAvatar = profileAvatar,
                        exploreTopics = explore == Route.Topics,
                        onSettings = onSettings,
                        onReports = { showHistory = true }.takeIf { reports != null },
                        dashboard = todayContent?.let { content -> { localDue, practice -> content(controller, localDue, practice) } },
                        recommended = recommendedContent?.let { content -> { content(controller) } },
                        onGames = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.GAMES) }) else null,
                        onListen = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.LISTEN) }) else null,
                        onSurvival = if (showConnectedFeatures) ({ openFeature(ConnectedFeature.SURVIVAL_V4) }) else null,
                        requiresSignInForConnected = owner == GUEST_OWNER || connected == null,
                        onReview = controller::openDue,
                        onExplore = controller::openExplore,
                        onOpenDeck = controller::openDeck,
                    )
                }
                Route.Decks -> screens.SaveableStateProvider("DECKS") {
                    DecksScreen(decksState, decks, onOpenDeck = controller::openDeck)
                }
                Route.Deck -> DeckScreen(
                    decksState, decks,
                    onBack = { controller.back() },
                    onStartDeck = controller::startDeck,
                    onOpenWord = controller::openWord,
                )
                Route.Topics -> if (topics != null) TopicsScreen(
                    topics, topicInterests, owner != GUEST_OWNER, { controller.open(Route.Decks) },
                ) { topic -> controller.openTopic(topic) }
                is Route.Topic -> if (topics != null) TopicDetailScreen(
                    topics, LearningTopic(route.id, route.title), topicLevel, topicInterests, owner != GUEST_OWNER,
                    studyState.busy, studyState.error, studyState.audioError,
                    onBack = { controller.back() },
                    onWord = controller::openWord,
                    onPlay = { study.speak(it, studyState.britishAccent) },
                ) { lesson, index ->
                    controller.startTopic(route, lesson.releaseId, lesson.words.drop(index), lesson.reviewOnly) { seen ->
                        topics.lesson(route.id, topicLevel, topicInterests, owner != GUEST_OWNER, seen, refreshPackIfEmpty = true).words
                    }
                }
                Route.Search -> SearchScreen(dictionaryState, dictionary, onOpenWord = controller::openWord)
                Route.Detail -> DetailScreen(
                    dictionaryState, dictionary,
                    onBack = { controller.back() },
                    onOpenWord = controller::openWord,
                    onRetryWord = controller::retryWord,
                    onLookUp = controller::lookUp,
                    onReport = { showReport = true }.takeIf { target != null && reports != null },
                )
                Route.Saved -> SavedScreen(
                    vocabularyState, vocabulary,
                    onGoToSearch = { controller.openTab(Route.Search) },
                    onOpenDue = controller::openDue,
                    onStudySaved = { controller.startSaved() },
                    onOpenWord = controller::openWord,
                )
                Route.Due -> DueScreen(
                    vocabularyState, vocabulary,
                    onBack = { controller.back() },
                    onOpenWord = controller::openWord,
                    onStartReview = { controller.startReview() },
                )
                Route.Study -> when (studyState.phase) {
                    StudyPhase.STUDYING -> StudyScreen(studyState, study, onBack = { controller.back() })
                    StudyPhase.PRACTICE -> study.reviewPractice?.let { ReviewPracticeScreen(it, studyState, study, onBack = { controller.back() }) }
                    StudyPhase.RESULT -> ResultScreen(
                        studyState, study,
                        onBack = { controller.back() },
                        onDone = controller::finishSession,
                        onOpenWord = controller::openWord,
                    )
                    StudyPhase.NONE -> LaunchedEffect(Unit) { controller.back() }
                }
                is Route.Connected -> Unit
            }
            if (route != survivalRoute && survivalRoute in navigator) {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = Rule)
                    Box(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                        OutlineButton("Tiếp tục hành trình", Modifier.testTag("v4_resume")) { controller.returnTo(survivalRoute) }
                    }
                }
            } else if (route in dockRoutes) {
                LearningDock(route, explore, controller::openTab)
            }
        }
    }
    demoFeature?.let { feature ->
        AlertDialog(
            onDismissRequest = { demoFeature = null },
            title = { Text(if (owner == GUEST_OWNER) "Luyện hội thoại cùng AI" else "Kết nối để luyện tập", color = Ink) },
            text = {
                Text(
                    if (owner == GUEST_OWNER) "Đăng nhập để bắt đầu hội thoại AI và giữ lại tổng kết của bạn. Bạn vẫn có thể học từ và chơi các trò luyện tập khi chưa đăng nhập."
                    else "Đăng nhập để tiếp tục luyện tập với dữ liệu tài khoản.",
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        demoFeature = null
                        if (onConnectForFeature != null) onConnectForFeature.invoke(feature) else onSignIn()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.dang_nhap)) }
            },
            dismissButton = {
                TextButton(onClick = { demoFeature = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.de_sau), color = Ink) }
            },
        )
    }
    if (showReport && reports != null && target != null) {
        ReportSheet(reports, target, onClose = { showReport = false }) {
            showReport = false
            showHistory = true
        }
    }
    dictionaryState.confirm?.let { ConfirmDialog(it, null, dictionary::confirm, dictionary::dismissConfirm) }
    vocabularyState.confirm?.let { ConfirmDialog(it, null, vocabulary::confirm, vocabulary::dismissConfirm) }
    studyState.confirm?.let { ConfirmDialog(it, studyState.studyRemovalName, study::confirm, study::dismissConfirm) }
    if (dictionaryState.authRequired || vocabularyState.authRequired || decksState.authRequired || studyState.authRequired) {
        val dismissAuth = {
            dictionary.dismissAuth()
            vocabulary.dismissAuth()
            decks.dismissAuth()
            study.dismissAuth()
        }
        AlertDialog(
            onDismissRequest = dismissAuth,
            title = { Text(stringResource(R.string.can_dang_nhap), color = Ink) },
            text = { Text(stringResource(R.string.dang_nhap_de_tiep_tuc), color = Muted) },
            confirmButton = {
                TextButton(onClick = { dismissAuth(); onSignIn() }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.dang_nhap)) }
            },
            dismissButton = {
                TextButton(onClick = dismissAuth, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.de_sau), color = Ink) }
            },
        )
    }
}
