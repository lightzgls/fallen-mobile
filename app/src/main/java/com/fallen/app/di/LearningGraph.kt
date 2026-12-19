package com.fallen.app.di

import android.content.Context
import com.fallen.BuildConfig
import com.fallen.app.AppMode
import com.fallen.app.FallenApplication
import com.fallen.data.content.ContentDatabase
import com.fallen.data.content.LocalDictionary
import com.fallen.data.content.TopicContent
import com.fallen.data.database.AppDatabase
import com.fallen.data.database.LocalLearningDatabase
import com.fallen.data.game.SurvivalSaves
import com.fallen.data.learner.DeviceLearningStore
import com.fallen.data.learner.InterestWords
import com.fallen.data.learner.LearnerProgress
import com.fallen.data.learner.LocalRecommendationRepository
import com.fallen.data.learner.OwnerTransfer
import com.fallen.data.learner.RoomHistoryStore
import com.fallen.data.learner.SQLiteLocalLearningStore
import com.fallen.data.preferences.KeystoreDeletionReceiptStore
import com.fallen.data.preferences.LocalAdaptiveFeedbackStore
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.preferences.LocalRecommendedSessionCache
import com.fallen.data.preferences.OnboardingDraftStore
import com.fallen.data.preferences.PreferencesFile
import com.fallen.data.preferences.StudyPreferencesStore
import com.fallen.data.remote.FirebaseAccountDeletionRepository
import com.fallen.data.remote.FirebaseAccountRepository
import com.fallen.data.remote.FirebaseAvatarRepository
import com.fallen.data.remote.FirebaseDeckDownloads
import com.fallen.data.remote.PublicImages
import com.fallen.data.remote.callable.FirebaseLearningCallable
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.sample.DemoLearningStore
import com.fallen.data.sample.SampleRecommendationRepository
import com.fallen.data.stats.LocalStatsRepository
import com.fallen.data.stats.LocalTodayRepository
import com.fallen.data.sync.AccountImport
import com.fallen.data.sync.HistoryRecords
import com.fallen.data.sync.LearnerDataSync
import com.fallen.data.sync.LearningRecords
import com.fallen.data.sync.PreferenceRecords
import com.fallen.debug.DebugHooks
import com.fallen.domain.model.isAccountOwner
import com.fallen.domain.model.studyDay
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.RecommendationRepository
import com.fallen.domain.port.TodayRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Feature entry point; Auth, widget and reporting can replace these ports independently. */
class LearningGraph(private val context: Context) {
    // Declared before init, which reads them on other threads while this object is still being built.
    private val content = ContentDatabase(context.applicationContext)
    internal val database by lazy { AppDatabase.get(context) }

    init {
        // Read the settings the first screen needs off the main thread; a read before this finishes waits for it.
        listOf(StudyPreferencesStore.FILE, LocalLearnerProfileStore.FILE, OnboardingDraftStore.FILE, KeystoreDeletionReceiptStore.FILE)
            .forEach { PreferencesFile.get(context, it).preload() }
        // A new build copies its content in once; open it and the records before the first screen asks for them.
        CoroutineScope(Dispatchers.IO).launch { content.prepare() }
        CoroutineScope(Dispatchers.IO).launch { database.openHelper.writableDatabase }
    }

    val history by lazy { RoomHistoryStore(database) }
    val demoStore by lazy { DemoLearningStore() }
    private val localStores = mutableMapOf<String, SQLiteLocalLearningStore>()
    @Synchronized fun localLearning(owner: String): SQLiteLocalLearningStore =
        localStores.getOrPut(owner) { SQLiteLocalLearningStore(context.applicationContext, owner) }
    internal fun stats(owner: String) = LocalStatsRepository(LocalLearningDatabase(context), owner, ::studyDay)
    internal fun today(owner: String, stats: LocalStatsRepository): TodayRepository =
        LocalTodayRepository(localLearning(owner), stats, ::studyDay)
    val dictionary: DictionaryReader by lazy { LocalDictionary(content) }
    internal val topicContent by lazy { TopicContent(content) }
    private val learningStores = mutableMapOf<String, DeviceLearningStore>()
    @Synchronized internal fun learningStore(owner: String): DeviceLearningStore = learningStores.getOrPut(owner) {
        DeviceLearningStore(context.applicationContext, FirebaseDeckDownloads(callable(), images), localLearning(owner))
    }
    private val ownerTransfer by lazy {
        OwnerTransfer(::localLearning, history, learnerProfiles, onboardingDrafts, adaptiveFeedback, recommendedSessionCache, SurvivalSaves(context))
    }
    internal val learnerSync by lazy {
        val import = AccountImport(callable(), images, ::localLearning, topicContent, account::profile, learnerProfiles, onboardingDrafts)
        LearnerDataSync(
            callable = callable(),
            dao = database.sync(),
            records = listOf(LearningRecords(LocalLearningDatabase(context), topicContent), HistoryRecords(history), PreferenceRecords(context)),
            signedIn = { auth().currentUser?.uid == it },
            openAccount = { account.ensureProfile(null) },
            importOlderAccount = import::run,
        )
    }

    /** Readies [owner]'s records before a screen reads them; an account first takes over what a guest left here. */
    internal suspend fun prepare(owner: String) {
        if (isAccountOwner(owner)) ownerTransfer.adopt(owner)
        val store = localLearning(owner)
        for ((id, entry) in store.legacySavedEntries()) dictionary.resolveLegacy(entry)?.let { store.migrateLegacy(id, it) }
    }

    private class Firebase(val auth: FirebaseAuth, val callable: LearningCallable)

    private var firebase: Firebase? = null
    private val images by lazy { PublicImages(callable(), BuildConfig.EMULATOR_HOST.takeIf { BuildConfig.USE_FIREBASE_EMULATORS }) }

    /** Connects on first use; fails when this build has no valid Firebase configuration. */
    @Synchronized
    private fun firebase(): Firebase {
        firebase?.let { return it }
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
        val transport: LearningCallable = FirebaseLearningCallable(functions)
        // Debug builds can replay sample scenarios; the release DebugHooks returns the transport unchanged.
        val callable = if (BuildConfig.USE_FIREBASE_EMULATORS) DebugHooks.wrapCallable(context.applicationContext, transport) else transport
        return Firebase(auth, callable).also { firebase = it }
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

    fun auth(): FirebaseAuth = firebase().auth

    internal fun callable(): LearningCallable = firebase().callable

    internal val account by lazy { FirebaseAccountRepository(auth(), callable()) }
    internal val preferences by lazy { StudyPreferencesStore(context) }
    internal val onboardingDrafts by lazy { OnboardingDraftStore(context.applicationContext) }
    internal val learnerProfiles by lazy { LocalLearnerProfileStore(context.applicationContext) }
    internal val recommendedSessionCache by lazy { LocalRecommendedSessionCache(context.applicationContext) }
    internal val adaptiveFeedback by lazy { LocalAdaptiveFeedbackStore(context.applicationContext) }
    internal val sampleRecommendationRepository by lazy { SampleRecommendationRepository() }
    private val learnerProgress = object : LearnerProgress {
        override suspend fun learnedMeanings(owner: String) = localLearning(owner).learnedTopicMeaningIds()
        override suspend fun encounteredMeanings(owner: String) = adaptiveFeedback.encountered(owner)
        override suspend fun recalls(owner: String, topicId: String) = localLearning(owner).offlineTopic(topicId)?.recalls.orEmpty()
        override suspend fun lastTopic(owner: String) = localLearning(owner).lastStudyTopicId()
    }
    internal val localRecommendations by lazy { LocalRecommendationRepository(topicContent, history, learnerProgress) }
    internal val interestWords by lazy {
        InterestWords(
            recentQueries = history::recentQueries,
            savedWords = { owner -> localLearning(owner).saved(null).items.mapNotNull { it.word } },
            learnedMeanings = { owner -> localLearning(owner).learnedTopicMeaningIds() },
            similar = topicContent::similar,
            topicWords = { owner ->
                localRecommendations.fetchSession(owner, learnerProfiles.read(owner), adaptiveFeedback.snapshot(owner)).items.map { it.wordId to it.meaningId }
            },
            word = dictionary::word,
        )
    }
    internal fun recommendationRepository(mode: AppMode): RecommendationRepository =
        if (mode == AppMode.DEMO) sampleRecommendationRepository else localRecommendations
    internal val deletion by lazy { FirebaseAccountDeletionRepository(callable()) }
    internal val deletionReceipts by lazy { KeystoreDeletionReceiptStore(context) }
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
        SurvivalSaves(context).clear(uid)
        database.sync().clearRows(uid)
        database.sync().clearCursor(uid)
        LocalLearningDatabase(context).removeOwner(uid)
    }

    companion object {
        private const val DEBUG_APP_NAME = "fallen_emulator"
        fun get(context: Context): LearningGraph = (context.applicationContext as FallenApplication).graph
    }
}
