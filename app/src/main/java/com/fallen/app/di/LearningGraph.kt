package com.fallen.app.di

import com.fallen.BuildConfig
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.fallen.domain.store.LearningStore
import com.fallen.data.store.DemoLearningStore
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.data.store.OfflineLearningSync
import com.fallen.data.store.GuestLearningStore
import com.fallen.data.store.GuestProgressTransfer
import com.fallen.presentation.features.games.LocalGameRepository
import com.fallen.data.local.dictionary.KalaDictionary
import com.fallen.data.local.dictionary.DictionaryPreview
import com.fallen.data.local.dictionary.FormattedKalaDictionary
import com.fallen.data.local.dictionary.AssetDictionaryBundle
import com.fallen.data.local.dictionary.PublishedDictionaryDatabase
import com.fallen.domain.port.LocalDictionaryReader
import com.fallen.data.local.room.RoomHistoryStore
import com.fallen.data.remote.callable.FirebaseLearningCallable
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.store.AccountStore
import com.fallen.data.store.AccountDeletionStore
import com.fallen.data.store.AvatarStore
import com.fallen.data.local.DeletionReceiptStore
import com.fallen.data.local.LocalAdaptiveFeedbackStore
import com.fallen.data.local.LocalLearnerProfileStore
import com.fallen.data.local.LocalLearningTopicsCache
import com.fallen.data.local.LocalRecommendedSessionCache
import com.fallen.data.local.LocalTopicStudyOutbox
import com.fallen.data.local.OnboardingDraftStore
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

/** Feature entry point; Auth, widget and reporting can replace these ports independently. */
class LearningGraph(private val context: Context) {
    val history by lazy { RoomHistoryStore(context.applicationContext) }
    val demoStore: LearningStore by lazy {
        if (BuildConfig.FORMATTED_DICTIONARY_PREVIEW) {
            localLearning("dictionary-preview")
        } else if (BuildConfig.DICTIONARY_PREVIEW) {
            val preview = DictionaryPreview.load(context.applicationContext)
            DemoLearningStore(preview.words, preview.aliases, preview.releaseId)
        } else DemoLearningStore()
    }
    val bundledDictionary: LocalDictionaryReader? by lazy {
        when {
            BuildConfig.FORMATTED_DICTIONARY_PREVIEW -> FormattedKalaDictionary(context.applicationContext)
            BuildConfig.USE_KALA_DICTIONARY -> KalaDictionary(context.applicationContext)
            else -> null
        }
    }
    private val localStores = mutableMapOf<String, SQLiteLocalLearningStore>()
    @Synchronized fun localLearning(owner: String): SQLiteLocalLearningStore =
        localStores.getOrPut(owner) { SQLiteLocalLearningStore(context.applicationContext, owner) }
    private val publishedDictionary by lazy { PublishedDictionaryDatabase(context.applicationContext, includeSample = true, bundle = AssetDictionaryBundle(context)) }
    internal val guestStore by lazy { GuestLearningStore(context.applicationContext, firebase(), localLearning("guest")) }
    internal val guestGames by lazy { LocalGameRepository(context.applicationContext, guestStore) }
    internal val guestTransfer by lazy { GuestProgressTransfer(context.applicationContext, localLearning("guest"), ::localLearning, callable()) }
    private val syncByOwner = mutableMapOf<String, OfflineLearningSync>()
    @Synchronized fun offlineSync(owner: String): OfflineLearningSync = syncByOwner.getOrPut(owner) {
        OfflineLearningSync(owner, firebase(), localLearning(owner), publishedDictionary) { auth().currentUser?.uid == owner }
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
        val callable = if (BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATORS) {
            // Optional debug-source adapter; release builds never load scenario code or fixtures.
            runCatching {
                Class.forName("com.fallen.debug.SampleScenarioCallable")
                    .getConstructor(Context::class.java, LearningCallable::class.java)
                    .newInstance(context.applicationContext, transport) as LearningCallable
            }.getOrDefault(transport)
        } else transport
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

    internal val account by lazy { AccountStore(auth(), callable()) }
    internal val preferences by lazy { StudyPreferencesStore(context) }
    internal val onboardingDrafts by lazy { OnboardingDraftStore(context.applicationContext) }
    internal val learnerProfiles by lazy { LocalLearnerProfileStore(context.applicationContext) }
    internal val learningTopicsCache by lazy { LocalLearningTopicsCache(context.applicationContext) }
    internal val samplePlacementRepository: PlacementRepository by lazy { SamplePlacementRepository() }
    internal val placementRepository: PlacementRepository get() = samplePlacementRepository
    internal fun placementRepository(mode: String): PlacementRepository =
        if (mode == "demo") {
            samplePlacementRepository
        } else {
            FirebasePlacementRepository(callable(), fallback = samplePlacementRepository)
        }
    internal val recommendedSessionCache by lazy { LocalRecommendedSessionCache(context.applicationContext) }
    internal val adaptiveFeedback: AdaptiveFeedbackStore by lazy { LocalAdaptiveFeedbackStore(context.applicationContext) }
    internal val topicStudyOutbox: TopicStudyOutbox by lazy { LocalTopicStudyOutbox(context.applicationContext) }
    internal val sampleRecommendationRepository by lazy { SampleRecommendationRepository() }
    internal val recommendationRepository: RecommendationRepository get() = sampleRecommendationRepository
    internal val firebaseTopicsRepository: LearningTopicsRepository by lazy {
        FirebaseRecommendationRepository(
            callable = callable(),
            topicsCache = learningTopicsCache,
            emulatorHost = BuildConfig.EMULATOR_HOST.takeIf { BuildConfig.USE_FIREBASE_EMULATORS },
        )
    }
    internal fun recommendationRepository(mode: String): RecommendationRepository =
        if (mode == "demo") {
            sampleRecommendationRepository
        } else {
            FirebaseRecommendationRepository(
                callable = callable(),
                topicsCache = learningTopicsCache,
                emulatorHost = BuildConfig.EMULATOR_HOST.takeIf { BuildConfig.USE_FIREBASE_EMULATORS },
                lookupHistory = history.takeIf { BuildConfig.USE_FIREBASE_EMULATORS },
                learnedMeanings = {
                    if (BuildConfig.USE_FIREBASE_EMULATORS) localLearning(it).learnedTopicMeaningIds() else emptySet()
                },
                encounteredMeanings = {
                    if (BuildConfig.USE_FIREBASE_EMULATORS) adaptiveFeedback.encountered(it) else emptySet()
                },
                activeStudyTopic = {
                    if (BuildConfig.USE_FIREBASE_EMULATORS) localLearning(it).lastStudyTopicId() else null
                },
            )
        }
    internal fun topicStudySync(owner: String): TopicStudySync = TopicStudySync(
        owner = owner,
        outbox = topicStudyOutbox,
        callable = callable(),
        isSignedIn = { auth().currentUser?.uid == owner },
    )
    internal val deletion by lazy { AccountDeletionStore(callable()) }
    internal val deletionReceipts by lazy { DeletionReceiptStore(context) }
    internal val avatars by lazy {
        val transport = callable()
        val storage = FirebaseStorage.getInstance(firebaseApp())
        if (BuildConfig.USE_FIREBASE_EMULATORS) storage.useEmulator(BuildConfig.EMULATOR_HOST, 9199)
        AvatarStore(storage, transport)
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
        @Volatile private var instance: LearningGraph? = null
        fun get(context: Context): LearningGraph = instance ?: synchronized(this) {
            instance ?: LearningGraph(context.applicationContext).also { instance = it }
        }
    }
}
