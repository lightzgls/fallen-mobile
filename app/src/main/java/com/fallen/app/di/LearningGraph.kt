package com.fallen.app.di

import com.fallen.app.FallenApplication
import com.fallen.domain.model.GUEST_OWNER
import com.fallen.app.AppMode
import com.fallen.debug.DebugHooks
import com.fallen.BuildConfig
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.fallen.domain.port.WidgetWordCache
import com.fallen.domain.port.DictionaryReader
import com.fallen.data.store.DemoLearningStore
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.OfflineLearningSync
import com.fallen.data.store.GuestLearningStore
import com.fallen.data.store.GuestProgressTransfer
import com.fallen.data.game.LocalGameRepository
import com.fallen.data.content.ContentDatabase
import com.fallen.data.content.LocalDictionary
import com.fallen.data.content.TopicContent
import com.fallen.data.local.room.AppDatabase
import com.fallen.data.local.room.RoomHistoryStore
import com.fallen.data.local.room.RoomTopicStudyOutbox
import com.fallen.data.remote.callable.FirebaseLearningCallable
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.FirebaseAccountRepository
import com.fallen.data.remote.FirebaseAccountDeletionRepository
import com.fallen.data.remote.FirebaseAvatarRepository
import com.fallen.data.local.KeystoreDeletionReceiptStore
import com.fallen.data.local.LocalAdaptiveFeedbackStore
import com.fallen.data.local.LocalLearnerProfileStore
import com.fallen.data.local.LocalLearningTopicsCache
import com.fallen.data.local.LocalRecommendedSessionCache
import com.fallen.data.local.OnboardingDraftStore
import com.fallen.data.local.PreferencesFile
import com.fallen.data.local.PreferencesWidgetWordCache
import com.fallen.data.local.learning.LocalLearningDatabase
import com.fallen.data.local.StudyPreferencesStore
import com.fallen.data.store.FirebasePlacementRepository
import com.fallen.data.store.FirebaseRecommendationRepository
import com.fallen.data.store.SamplePlacementRepository
import com.fallen.data.store.SampleRecommendationRepository
import com.fallen.data.store.TopicStudySync
import com.fallen.domain.port.AdaptiveFeedbackStore
import com.fallen.domain.port.LearningTopicsRepository
import com.fallen.domain.port.PlacementRepository
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.TopicStudyOutbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Feature entry point; Auth, widget and reporting can replace these ports independently. */
class LearningGraph(private val context: Context) {
    private val content = ContentDatabase(context.applicationContext)

    init {
        // Read the settings the first screen needs off the main thread; a read before this finishes waits for it.
        listOf(StudyPreferencesStore.FILE, LocalLearnerProfileStore.FILE, OnboardingDraftStore.FILE, KeystoreDeletionReceiptStore.FILE)
            .forEach { PreferencesFile.get(context, it).preload() }
        // A new build copies its content in once; start before the first screen asks for it.
        CoroutineScope(Dispatchers.IO).launch { content.prepare() }
    }

    internal val database by lazy { AppDatabase.get(context) }
    val history by lazy { RoomHistoryStore(database) }
    val demoStore by lazy { DemoLearningStore() }
    private val localStores = mutableMapOf<String, SQLiteLocalLearningStore>()
    @Synchronized fun localLearning(owner: String): SQLiteLocalLearningStore =
        localStores.getOrPut(owner) { SQLiteLocalLearningStore(context.applicationContext, owner) }
    val dictionary: DictionaryReader by lazy { LocalDictionary(content) }
    internal val topicContent by lazy { TopicContent(content) }
    internal val guestStore by lazy { GuestLearningStore(context.applicationContext, firebase(), localLearning(GUEST_OWNER)) }
    internal val guestGames by lazy { LocalGameRepository(context.applicationContext, guestStore) }
    internal val guestTransfer by lazy { GuestProgressTransfer(context.applicationContext, localLearning(GUEST_OWNER), ::localLearning, callable()) }
    private val syncByOwner = mutableMapOf<String, OfflineLearningSync>()
    @Synchronized fun offlineSync(owner: String): OfflineLearningSync = syncByOwner.getOrPut(owner) {
        OfflineLearningSync(owner, firebase(), localLearning(owner), dictionary) { auth().currentUser?.uid == owner }
    }
    private var firebaseStore: FirebaseLearningStore? = null
    private var firebaseAuth: FirebaseAuth? = null
    private var firebaseCallable: LearningCallable? = null

    @Synchronized
    fun firebase(): FirebaseLearningStore {
        firebaseStore?.let { return it }
        val app = firebaseApp()
        if (!BuildConfig.USE_FIREBASE_EMULATORS) {
            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance(),
            )
        }
        val auth = FirebaseAuth.getInstance(app)
        val functions = FirebaseFunctions.getInstance(app, "asia-southeast1")
        if (BuildConfig.USE_FIREBASE_EMULATORS) {
            auth.useEmulator(BuildConfig.EMULATOR_HOST, 9099)
            functions.useEmulator(BuildConfig.EMULATOR_HOST, 5001)
        }
        firebaseAuth = auth
        val transport: LearningCallable = FirebaseLearningCallable(functions)
        // Debug builds can replay sample scenarios; the release DebugHooks returns the transport unchanged.
        val callable = if (BuildConfig.USE_FIREBASE_EMULATORS) DebugHooks.wrapCallable(context.applicationContext, transport) else transport
        firebaseCallable = callable
        val emulatorHost = BuildConfig.EMULATOR_HOST.takeIf { BuildConfig.USE_FIREBASE_EMULATORS }
        return FirebaseLearningStore(callable, emulatorHost).also { firebaseStore = it }
    }

    private fun firebaseApp(): FirebaseApp {
        if (BuildConfig.USE_FIREBASE_EMULATORS) {
            return FirebaseApp.getApps(context).firstOrNull { it.name == DEBUG_APP_NAME }
                ?: checkNotNull(FirebaseApp.initializeApp(context, debugOptions(), DEBUG_APP_NAME)) {
                    "Không thể khởi tạo Firebase Emulator."
                }
        }

        val options = FirebaseOptions.fromResource(context)
            ?: error("Chưa cấu hình Firebase cho ứng dụng này.")
        check(
            BuildConfig.FIREBASE_PROJECT_ID != "SET_FIREBASE_PROJECT_ID" &&
                !BuildConfig.FIREBASE_PROJECT_ID.startsWith("demo-") &&
                options.projectId == BuildConfig.FIREBASE_PROJECT_ID,
        ) { "Cấu hình project Firebase của bản phát hành chưa hợp lệ." }

        val existing = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        if (existing != null) {
            check(existing.options.projectId == BuildConfig.FIREBASE_PROJECT_ID) {
                "Firebase đã được khởi tạo với project không đúng cho bản phát hành."
            }
            return existing
        }
        return checkNotNull(FirebaseApp.initializeApp(context, options)) {
            "Không thể khởi tạo Firebase cho ứng dụng này."
        }
    }

    private fun debugOptions(): FirebaseOptions = FirebaseOptions.Builder()
        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
        .setApplicationId("1:1234567890:android:321abc456def7890")
        .setApiKey("AIza" + "0".repeat(35))
        .setStorageBucket("${BuildConfig.FIREBASE_PROJECT_ID}.firebasestorage.app")
        .build()

    fun auth(): FirebaseAuth {
        firebase()
        return checkNotNull(firebaseAuth)
    }

    internal fun callable(): LearningCallable {
        firebase()
        return checkNotNull(firebaseCallable)
    }

    internal val account by lazy { FirebaseAccountRepository(auth(), callable()) }
    internal val preferences by lazy { StudyPreferencesStore(context) }
    internal val onboardingDrafts by lazy { OnboardingDraftStore(context.applicationContext) }
    internal val learnerProfiles by lazy { LocalLearnerProfileStore(context.applicationContext) }
    internal val learningTopicsCache by lazy { LocalLearningTopicsCache(context.applicationContext) }
    internal val samplePlacementRepository: PlacementRepository by lazy { SamplePlacementRepository() }
    internal fun placementRepository(mode: AppMode): PlacementRepository =
        if (mode == AppMode.DEMO) {
            samplePlacementRepository
        } else {
            FirebasePlacementRepository(callable(), fallback = samplePlacementRepository)
        }
    internal val recommendedSessionCache by lazy { LocalRecommendedSessionCache(context.applicationContext) }
    internal val adaptiveFeedback: AdaptiveFeedbackStore by lazy { LocalAdaptiveFeedbackStore(context.applicationContext) }
    internal val topicStudyOutbox: TopicStudyOutbox by lazy { RoomTopicStudyOutbox(database.topicStudyOutbox()) }
    internal val sampleRecommendationRepository by lazy { SampleRecommendationRepository() }
    internal val firebaseTopicsRepository: LearningTopicsRepository by lazy {
        FirebaseRecommendationRepository(
            callable = callable(),
            topicsCache = learningTopicsCache,
            emulatorHost = BuildConfig.EMULATOR_HOST.takeIf { BuildConfig.USE_FIREBASE_EMULATORS },
            offlineTopics = topicContent::topics,
        )
    }
    internal fun recommendationRepository(mode: AppMode): RecommendationRepository =
        if (mode == AppMode.DEMO) {
            sampleRecommendationRepository
        } else {
            FirebaseRecommendationRepository(
                callable = callable(),
                topicsCache = learningTopicsCache,
                emulatorHost = BuildConfig.EMULATOR_HOST.takeIf { BuildConfig.USE_FIREBASE_EMULATORS },
                lookupHistory = history,
                learnedMeanings = { localLearning(it).learnedTopicMeaningIds() },
                encounteredMeanings = { adaptiveFeedback.encountered(it) },
                activeStudyTopic = { localLearning(it).lastStudyTopicId() },
                offlineTopics = topicContent::topics,
            )
        }
    internal fun topicStudySync(owner: String): TopicStudySync = TopicStudySync(
        owner = owner,
        outbox = topicStudyOutbox,
        callable = callable(),
        isSignedIn = { auth().currentUser?.uid == owner },
    )
    internal val deletion by lazy { FirebaseAccountDeletionRepository(callable()) }
    internal val deletionReceipts by lazy { KeystoreDeletionReceiptStore(context) }
    internal val widgetWordCache: WidgetWordCache by lazy { PreferencesWidgetWordCache(context) }
    internal val avatars by lazy {
        val transport = callable()
        val storage = FirebaseStorage.getInstance(firebaseApp())
        if (BuildConfig.USE_FIREBASE_EMULATORS) storage.useEmulator(BuildConfig.EMULATOR_HOST, 9199)
        FirebaseAvatarRepository(storage, transport)
    }

    internal suspend fun clearDeletedAccount(uid: String) {
        history.clear(uid)
        onboardingDrafts.clear(uid)
        learnerProfiles.clear(uid)
        recommendedSessionCache.clear(uid)
        adaptiveFeedback.clear(uid)
        topicStudyOutbox.clear(uid)
        LocalLearningDatabase(context).removeOwner(uid)
    }

    companion object {
        private const val DEBUG_APP_NAME = "fallen_emulator"
        fun get(context: Context): LearningGraph = (context.applicationContext as FallenApplication).graph
    }
}
