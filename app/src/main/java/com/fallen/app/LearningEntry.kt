package com.fallen.app

import androidx.compose.ui.res.stringResource
import com.fallen.R
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.fallen.domain.model.DEMO_OWNER
import com.fallen.domain.model.GUEST_OWNER
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.app.di.AppConnectedFeatures
import com.fallen.BuildConfig
import com.fallen.app.di.LearningGraph
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fallen.presentation.navigation.ConnectedFeature
import com.fallen.presentation.navigation.LearningApp
import com.fallen.presentation.components.ActionButton
import com.fallen.presentation.components.FallenCard
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.theme.Paper
import com.fallen.presentation.components.StatusBanner
import com.fallen.presentation.components.StatusTone
import com.fallen.platform.tts.TtsSpeechPlayer
import com.fallen.presentation.features.account.ProfileScreen
import com.fallen.presentation.features.account.ProfileAvatar
import com.fallen.presentation.features.account.SignInScreen
import com.fallen.presentation.features.account.DeletionStatusScreen
import com.fallen.domain.model.DeletionReceipt
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.AccountProfile
import com.fallen.data.store.TopicStore
import com.fallen.platform.reminders.StudyReminders
import com.fallen.platform.widget.StudyWidget
import com.fallen.presentation.features.home.TodayDashboard
import com.fallen.presentation.features.home.GuestTodayDashboard
import com.fallen.presentation.features.home.RecommendedSessionSection
import com.fallen.presentation.features.stats.StatsScreen
import java.time.LocalDate
import com.fallen.presentation.navigation.LearningController
import com.fallen.presentation.features.onboarding.InterestSelectionFlow
import com.fallen.presentation.features.onboarding.LevelPlacementFlow
import com.fallen.presentation.features.settings.SettingsScreen
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fallen.data.remote.FirebaseTodayRepository
import com.fallen.data.remote.FirebaseReportRepository

class LearningHostState(context: android.content.Context) : ViewModel() {
    val speech = TtsSpeechPlayer(context.applicationContext)
    private var ownerKey: String? = null
    private var featureOwner: ViewModelStoreOwner? = null
    fun scope(key: String): ViewModelStoreOwner {
        if (ownerKey != key) {
            featureOwner?.viewModelStore?.clear()
            speech.stop()
            featureOwner = object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
            ownerKey = key
        }
        return checkNotNull(featureOwner)
    }
    override fun onCleared() { featureOwner?.viewModelStore?.clear(); speech.close() }
}

@Composable
internal fun LearningEntry(
    initialQuery: String? = null,
    quick: Boolean = false,
    onClose: () -> Unit = {},
    launch: LearningLaunch? = null,
    onLaunchHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val graph = remember { LearningGraph.get(context) }
    var mode by rememberSaveable { mutableStateOf(when {
        BuildConfig.SHOW_ENVIRONMENT_PICKER && !quick -> AppMode.CHOOSE
        else -> AppMode.FIREBASE
    }) }
    var pendingFeature by rememberSaveable { mutableStateOf<ConnectedFeature?>(null) }
    var showAuth by rememberSaveable { mutableStateOf(false) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var statisticsDay by rememberSaveable { mutableStateOf<String?>(null) }
    var authRevision by remember { mutableIntStateOf(0) }
    var guestClaimRevision by remember { mutableIntStateOf(0) }
    val hostState: LearningHostState = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LearningHostState(context.applicationContext) as T
    })
    val speech = hostState.speech
    DisposableEffect(speech) { onDispose { speech.stop() } }
    LaunchedEffect(speech) {
        // The frame clock resumes before rendering. Start the service on the following frame.
        withFrameNanos { }
        withFrameNanos { }
        speech.prepare()
    }

    if (mode == AppMode.CHOOSE) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.brand_name), color = Ink, style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.tu_vung_tung_ngay), color = Muted, style = MaterialTheme.typography.titleLarge)
                }
                FallenCard {
                    Text(stringResource(R.string.chon_moi_truong), color = Ink, style = MaterialTheme.typography.bodyLarge)
                    ActionButton("Dùng dữ liệu mẫu") { mode = AppMode.DEMO }
                    OutlineButton("Kết nối Firebase Emulator") { mode = AppMode.FIREBASE }
                }
                Text(stringResource(R.string.du_lieu_mau_chi_phuc_vu), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }
    val storeResult = remember(mode) { runCatching { if (mode == AppMode.DEMO) graph.demoStore else graph.firebase() } }
    val store = storeResult.getOrNull()
    if (store == null) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.chua_the_ket_noi), color = Ink, style = MaterialTheme.typography.titleLarge)
                StatusBanner(
                    message = storeResult.exceptionOrNull()?.message ?: "Hãy kiểm tra cấu hình ứng dụng.",
                    tone = StatusTone.ERROR,
                )
                if (BuildConfig.SHOW_ENVIRONMENT_PICKER) ActionButton("Chọn môi trường") { mode = AppMode.CHOOSE }
                if (quick) {
                    TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.dong)) }
                }
            }
        }
        return
    }
    val auth = remember(mode) { if (mode == AppMode.FIREBASE) graph.auth() else null }
    DisposableEffect(auth) {
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { authRevision++ }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }
    val owner = if (mode == AppMode.DEMO) DEMO_OWNER else remember(authRevision) { auth?.currentUser?.uid ?: GUEST_OWNER }
    val uid = owner.takeIf { auth != null && it != GUEST_OWNER }
    var headerProfile by remember(uid) { mutableStateOf<AccountProfile?>(null) }
    LaunchedEffect(uid, quick, showAuth, showProfile) {
        if (uid == null || quick || showAuth || showProfile) return@LaunchedEffect
        try {
            headerProfile = graph.account.profile()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep the last profile for this account when the connection is unavailable.
        }
    }
    var showOnboarding by rememberSaveable(mode, owner) {
        mutableStateOf(!quick && !graph.onboardingDrafts.hasDraftOrDecision(owner))
    }
    var editingInterests by rememberSaveable(mode, owner) { mutableStateOf(false) }
    var showLevelSettings by rememberSaveable(mode, owner) { mutableStateOf(false) }
    LaunchedEffect(pendingFeature, owner) {
        if (pendingFeature != null && owner == GUEST_OWNER) showAuth = true
    }
    val preferences = LocalStudyPreferences.current
    LaunchedEffect(uid, preferences.appearance, preferences.widgetMinutes) {
        StudyReminders(context).update(if (mode == AppMode.FIREBASE) owner else uid)
        StudyWidget.refresh(context)
    }
    LaunchedEffect(launch, uid) {
        if (launch == null) return@LaunchedEffect
        showSettings = false
        showProfile = false
        showOnboarding = false
        editingInterests = false
        showLevelSettings = false
        statisticsDay = null
    }
    var pendingDeletion by remember(auth) { mutableStateOf(if (auth == null) null else graph.deletionReceipts.read()) }
    val deletionScope = rememberCoroutineScope()
    val trackDeletion: (DeletionReceipt) -> Unit = { receipt ->
        // The deletion screen saved the receipt before submitting; this records the backend's answer.
        deletionScope.launch { graph.deletionReceipts.save(receipt) }
        if (receipt.accepted && auth?.currentUser?.uid == receipt.uid) auth.signOut()
        pendingDeletion = receipt
        showProfile = false
    }
    val receipt = pendingDeletion
    if (receipt != null) {
        LaunchedEffect(receipt) {
            if (receipt.accepted && auth?.currentUser?.uid == receipt.uid) auth.signOut()
        }
        DeletionStatusScreen(graph.account, graph.deletion, receipt, trackDeletion) {
            graph.clearDeletedAccount(receipt.uid)
            graph.deletionReceipts.clear()
            pendingDeletion = null
        }
        return
    }
    if (auth != null && showAuth) {
        val guestProgress by produceState<String?>(null) {
            val local = graph.localLearning(GUEST_OWNER)
            val saved = local.savedCount()
            val learned = local.learnedCount()
            if (saved > 0 || learned > 0) value = "$saved từ đã lưu · $learned từ đã học"
        }
        SignInScreen(graph.account, initializing = owner != GUEST_OWNER, guestProgress = guestProgress, complete = { uid ->
            graph.offlineSync(GUEST_OWNER).updateVocabulary()
            graph.guestTransfer.adopt(uid)
            guestClaimRevision++
            showAuth = false
        }) {
            if (auth.currentUser != null) auth.signOut()
            pendingFeature = null
            showAuth = false
        }
        return
    }
    LaunchedEffect(owner) {
        if (owner == GUEST_OWNER) showProfile = false
    }
    LaunchedEffect(mode, owner) {
        if (mode == AppMode.FIREBASE && owner != GUEST_OWNER) {
            val currentProfile = graph.learnerProfiles.read(owner)
            if (currentProfile.level == null) {
                try {
                    val remote = graph.placementRepository(mode).fetchSavedLevel(owner)
                    if (remote != null) {
                        graph.learnerProfiles.save(
                            owner,
                            currentProfile.copy(
                                level = remote.first,
                                levelSource = remote.second,
                                updatedAtMillis = System.currentTimeMillis(),
                            ),
                        )
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep local profile state when offline.
                }
            }
        }
    }
    if (showSettings) {
        SettingsScreen(
            prefs = preferences,
            speech = speech,
            update = graph.preferences::update,
            owner = if (mode == AppMode.FIREBASE) owner else uid,
            onEditInterests = {
                showSettings = false
                editingInterests = true
                showOnboarding = true
            },
            onEditLevel = {
                showSettings = false
                showLevelSettings = true
            },
        ) { showSettings = false }
        return
    }
    if (auth != null && owner != GUEST_OWNER && showProfile) {
        key(owner) {
            ProfileScreen(graph.account, graph.avatars, graph.deletion, graph.deletionReceipts, trackDeletion) {
                showProfile = false
            }
        }
        return
    }
    if (showOnboarding) {
        InterestSelectionFlow(
            owner = owner,
            store = graph.onboardingDrafts,
            speech = speech,
            profileStore = graph.learnerProfiles,
            placementRepository = graph.placementRepository(mode),
            editingExisting = editingInterests,
            topicsRepository = graph.firebaseTopicsRepository.takeIf { mode == AppMode.FIREBASE },
        ) {
            showOnboarding = false
            editingInterests = false
        }
        return
    }
    if (showLevelSettings) {
        val draft = remember(owner, showLevelSettings) { graph.onboardingDrafts.read(owner) }
        LevelPlacementFlow(
            owner = owner,
            selectedTopicIds = draft.selectedTopicIds,
            selectedTopicLabels = draft.allTopicLabels(graph.learningTopicsCache.read().associate { it.id to it.title }),
            speech = speech,
            profileStore = graph.learnerProfiles,
            placementRepository = graph.placementRepository(mode),
            standalone = true,
            onBack = { showLevelSettings = false },
            onFinished = { showLevelSettings = false },
        )
        return
    }
    val featureOwner = remember(mode, owner, guestClaimRevision) { hostState.scope("$mode:$owner:$guestClaimRevision") }
    LaunchedEffect(uid) {
        val account = uid ?: return@LaunchedEffect
        while (true) {
            try { if (graph.guestTransfer.flush(account)) guestClaimRevision++ }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* A pending import stays on disk until connectivity returns. */ }
            kotlinx.coroutines.delay(30_000)
        }
    }
    val today = remember(uid) { uid?.let { FirebaseTodayRepository(graph.callable()) } }
    val reports = remember(uid) { uid?.let { FirebaseReportRepository(graph.callable()) } }
    val topics = remember(owner, mode) {
        if (mode == AppMode.FIREBASE) TopicStore(
            context.applicationContext, graph.callable(), owner, graph.localLearning(owner), graph.topicContent,
            lookupHistory = graph.history,
            feedback = graph.adaptiveFeedback,
        ) else null
    }
    val exploreLabel = if (topics == null) "Bộ từ" else "Chủ đề"
    key(mode, owner, guestClaimRevision) {
        var hasRecommendedSession by remember { mutableStateOf(false) }
        val hasTodayDashboard = today != null || (owner == GUEST_OWNER && mode == AppMode.FIREBASE)
        val recommendedTodaySlot: (@Composable (LearningController, Boolean, Boolean) -> Unit)? = if (quick) null else { model, hasDueReviews, compactUnavailable ->
            val studyState by model.study.state.collectAsStateWithLifecycle()
            val queryRevision by graph.history.recentQueryRevision.collectAsStateWithLifecycle()
            RecommendedSessionSection(
                owner = owner,
                profileStore = graph.learnerProfiles,
                repository = remember(graph, mode, owner) { graph.recommendationRepository(mode) },
                cache = graph.recommendedSessionCache,
                feedbackStore = graph.adaptiveFeedback,
                refreshKey = studyState.adaptiveFeedbackVersion + queryRevision,
                onStartNow = model::startRecommended,
                hasDueReviews = hasDueReviews,
                compactUnavailable = compactUnavailable,
                onSessionAvailabilityChanged = { hasRecommendedSession = it },
            )
        }
        CompositionLocalProvider(LocalViewModelStoreOwner provides featureOwner) {
            LearningApp(
                if (mode == AppMode.FIREBASE && owner == GUEST_OWNER) graph.guestStore else store,
                if (mode == AppMode.DEMO) graph.demoStore else graph.dictionary,
                graph.history, speech, owner, initialQuery, quick, onClose, { showAuth = true },
                onConnectForFeature = { target ->
                    pendingFeature = target
                    mode = AppMode.FIREBASE
                },
                pendingFeature = pendingFeature.takeUnless { showAuth },
                onFeatureOpened = { pendingFeature = null },
                connected = remember(store, owner, topics) {
                    (store as? FirebaseLearningStore)?.takeIf { mode == AppMode.FIREBASE }?.let { learning ->
                        AppConnectedFeatures(
                            context, learning, owner, graph.learnerProfiles, graph.dictionary, graph.topicContent, graph.history, topics,
                            guestGames = graph.guestGames.takeIf { owner == GUEST_OWNER },
                        )
                    }
                },
                localLearningStore = graph.localLearning(owner),
                offlineSync = if (mode == AppMode.FIREBASE) graph.offlineSync(owner) else null,
                onProfile = { showProfile = true }.takeIf { auth != null && owner != GUEST_OWNER },
                profileAvatar = if (uid != null) {
                    {
                        val name = headerProfile?.displayName ?: auth?.currentUser?.displayName
                            ?: auth?.currentUser?.email?.substringBefore('@').orEmpty()
                        ProfileAvatar(name, headerProfile?.avatarUrl, Modifier.size(44.dp), description = null)
                    }
                } else null,
                onSettings = { showSettings = true }.takeUnless { quick },
                reports = reports.takeUnless { quick },
                topics = topics,
                topicInterests = graph.learnerProfiles.read(owner).selectedTopicIds.ifEmpty { headerProfile?.interestTopicIds.orEmpty() },
                topicLevel = graph.learnerProfiles.read(owner).level?.code ?: headerProfile?.englishLevel,
                adaptiveFeedback = graph.adaptiveFeedback,
                topicStudyOutbox = graph.topicStudyOutbox.takeIf { mode == AppMode.FIREBASE && owner != GUEST_OWNER },
                topicStudySync = graph.topicStudySync(owner).takeIf { mode == AppMode.FIREBASE && owner != GUEST_OWNER },
                recommendedContent = if (hasTodayDashboard || recommendedTodaySlot == null) null else { model ->
                    recommendedTodaySlot(model, false, false)
                },
                todayContent = today?.let { dashboard ->
                    { model, localDue, practiceSlot ->
                        TodayDashboard(
                            store = dashboard,
                            onReview = model::openDue,
                            onExplore = model::openExplore,
                            onStatistics = { statisticsDay = it.toString() },
                            localDue = localDue,
                            exploreLabel = exploreLabel,
                            practiceSlot = practiceSlot,
                            recommendedSlot = recommendedTodaySlot?.let { slot ->
                                { hasDue, compactUnavailable -> slot(model, hasDue, compactUnavailable) }
                            },
                            hasRecommendedSession = hasRecommendedSession,
                        )
                    }
                } ?: if (owner == GUEST_OWNER && mode == AppMode.FIREBASE) {
                    { model, _, practiceSlot ->
                        GuestTodayDashboard(
                            store = graph.localLearning(GUEST_OWNER),
                            onReview = model::openDue,
                            onExplore = model::openExplore,
                            exploreLabel = exploreLabel,
                            practiceSlot = practiceSlot,
                            recommendedSlot = recommendedTodaySlot?.let { slot ->
                                { hasDue, compactUnavailable -> slot(model, hasDue, compactUnavailable) }
                            },
                            hasRecommendedSession = hasRecommendedSession,
                        )
                    }
                } else null,
                onLaunch = launch?.let { target ->
                    { model ->
                        when {
                            target.review -> model.openDue()
                            target.wordId != null && target.owner == owner -> model.openWordId(target.wordId)
                            else -> model.openToday()
                        }
                        onLaunchHandled()
                    }
                },
            )
        }
    }
    if (statisticsDay != null && today != null) {
        CompositionLocalProvider(LocalViewModelStoreOwner provides featureOwner) {
            StatsScreen(today.stats, LocalDate.parse(statisticsDay)) { statisticsDay = null }
        }
    }
}
