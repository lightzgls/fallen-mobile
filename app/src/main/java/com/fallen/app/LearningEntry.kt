package com.fallen.app

import com.fallen.data.sync.keepUpToDate
import com.fallen.data.sync.networkAvailable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withTimeoutOrNull
import com.fallen.app.di.AppPracticeFeatures
import androidx.compose.ui.res.stringResource
import com.fallen.R
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.fallen.domain.model.DEMO_OWNER
import com.fallen.domain.model.GUEST_OWNER
import com.fallen.BuildConfig
import com.fallen.app.di.LearningGraph
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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

/** How long a sign-in waits for the choices an account made on another device. */
private const val FIRST_SYNC_MILLIS = 8_000L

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
    var showAuth by rememberSaveable { mutableStateOf(false) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var statisticsDay by rememberSaveable { mutableStateOf<String?>(null) }
    var authRevision by remember { mutableIntStateOf(0) }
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
    // The owner whose records are ready to show; a sign-in changes the owner before its data has moved.
    var readyOwner by rememberSaveable { mutableStateOf<String?>(null) }
    val ready = mode == AppMode.DEMO || readyOwner == owner
    var showOnboarding by rememberSaveable(mode, owner, ready) {
        mutableStateOf(!quick && !graph.onboardingDrafts.hasDraftOrDecision(owner))
    }
    var editingInterests by rememberSaveable(mode, owner) { mutableStateOf(false) }
    var showLevelSettings by rememberSaveable(mode, owner) { mutableStateOf(false) }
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
            graph.prepare(uid)
            if (!graph.onboardingDrafts.hasDraftOrDecision(uid)) {
                // Nothing chosen on this device: the account may have its topics and level from another one.
                withTimeoutOrNull(FIRST_SYNC_MILLIS) {
                    try {
                        graph.learnerSync.sync(uid)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // The sync below tries again.
                    }
                }
            }
            readyOwner = uid
            showAuth = false
        }) {
            if (auth.currentUser != null) auth.signOut()
            showAuth = false
        }
        return
    }
    LaunchedEffect(owner) {
        if (owner == GUEST_OWNER) showProfile = false
    }
    if (!ready) {
        LaunchedEffect(owner) {
            graph.prepare(owner)
            readyOwner = owner
        }
        Surface(Modifier.fillMaxSize(), color = Paper) {}
        return
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(uid, quick, lifecycle) {
        val account = uid?.takeUnless { quick } ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { graph.learnerSync.keepUpToDate(account, networkAvailable(context)) }
    }
    val synced = remember(uid) { if (uid == null) null else graph.learnerSync.revision.drop(1) }
    // Reading this redraws what comes straight from the profile, such as the level.
    val syncRevision by remember(uid) { if (uid == null) MutableStateFlow(0) else graph.learnerSync.revision }.collectAsState()
    LaunchedEffect(synced, editingInterests) {
        // The account's choices may arrive after the sign-in stopped waiting for them.
        if (!editingInterests) synced?.collect {
            if (graph.onboardingDrafts.read(owner).completed && graph.learnerProfiles.read(owner).level != null) showOnboarding = false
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
            profileStore = graph.learnerProfiles,
            editingExisting = editingInterests,
            topics = graph.topicContent::topics,
        ) {
            showOnboarding = false
            editingInterests = false
        }
        return
    }
    if (showLevelSettings) {
        val draft = remember(owner, showLevelSettings) { graph.onboardingDrafts.read(owner) }
        val topicTitles by produceState(emptyMap<String, String>()) { value = graph.topicContent.topics().associate { it.id to it.title } }
        LevelPlacementFlow(
            owner = owner,
            selectedTopicIds = draft.selectedTopicIds,
            selectedTopicLabels = draft.allTopicLabels(topicTitles),
            profileStore = graph.learnerProfiles,
            standalone = true,
            onBack = { showLevelSettings = false },
            onFinished = { showLevelSettings = false },
        )
        return
    }
    val featureOwner = remember(mode, owner) { hostState.scope("$mode:$owner") }
    val stats = remember(owner) { graph.stats(owner) }
    val today = remember(owner, mode) { if (mode == AppMode.FIREBASE) graph.today(owner, stats) else null }
    val reports = remember(uid) { uid?.let { FirebaseReportRepository(graph.callable()) } }
    val topics = remember(owner, mode) {
        if (mode == AppMode.FIREBASE) TopicStore(
            owner, graph.localLearning(owner), graph.topicContent,
            lookupHistory = graph.history,
            feedback = graph.adaptiveFeedback,
        ) else null
    }
    val exploreLabel = if (topics == null) "Bộ từ" else "Chủ đề"
    if (topics != null) LaunchedEffect(topics, synced) { synced?.collect { topics.reload() } }
    key(mode, owner) {
        var hasRecommendedSession by remember { mutableStateOf(false) }
        val recommendedTodaySlot: (@Composable (LearningController, Boolean, Boolean) -> Unit)? = if (quick) null else { model, hasDueReviews, compactUnavailable ->
            val studyState by model.study.state.collectAsStateWithLifecycle()
            val queryRevision by graph.history.recentQueryRevision.collectAsStateWithLifecycle()
            RecommendedSessionSection(
                owner = owner,
                profileStore = graph.learnerProfiles,
                repository = remember(graph, mode, owner) { graph.recommendationRepository(mode) },
                cache = graph.recommendedSessionCache,
                feedbackStore = graph.adaptiveFeedback,
                refreshKey = studyState.adaptiveFeedbackVersion + queryRevision + syncRevision,
                onStartNow = model::startRecommended,
                hasDueReviews = hasDueReviews,
                compactUnavailable = compactUnavailable,
                onSessionAvailabilityChanged = { hasRecommendedSession = it },
            )
        }
        CompositionLocalProvider(LocalViewModelStoreOwner provides featureOwner) {
            LearningApp(
                if (mode == AppMode.FIREBASE) graph.learningStore(owner) else store,
                if (mode == AppMode.DEMO) graph.demoStore else graph.dictionary,
                graph.history, speech, owner, initialQuery, quick, onClose, { showAuth = true }.takeIf { mode == AppMode.FIREBASE },
                practice = remember(mode, owner, topics) {
                    if (mode == AppMode.DEMO) null
                    else AppPracticeFeatures(
                        context, owner, graph.learningStore(owner), topics, graph.learnerProfiles, graph.dictionary, graph.topicContent, stats,
                    )
                },
                localLearningStore = graph.localLearning(owner),
                synced = synced,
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
                topicInterests = graph.learnerProfiles.read(owner).selectedTopicIds,
                topicLevel = graph.learnerProfiles.read(owner).level?.code,
                adaptiveFeedback = graph.adaptiveFeedback,
                recommendedContent = if (today != null || recommendedTodaySlot == null) null else { model ->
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
                },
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
