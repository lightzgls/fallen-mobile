# Android architecture

The Android app is a single `:app` module. Kotlin packages follow the `com.fallen`
namespace. The source tree currently contains these implemented areas:

```text
app/src/main/java/com/fallen/
  app/
    MainActivity.kt
    QuickDictionaryActivity.kt
    LearningEntry.kt
    di/LearningGraph.kt
  core/errors/LearningException.kt
  data/
    local/LocalLearnerProfileStore.kt
    local/LocalRecommendedSessionCache.kt
    local/OnboardingDraftStore.kt
    local/dictionary/PublishedDictionaryDatabase.kt
    local/dictionary/SampleDictionary.kt
    local/learning/LocalLearningDatabase.kt
    local/learning/LocalLearningModels.kt
    local/learning/LocalLearningState.kt
    local/room/HistoryEntry.java
    local/room/HistoryDao.java
    local/room/HistoryDatabase.java
    local/room/RoomHistoryStore.kt
    mapper/LearningResponseMapper.kt
    remote/callable/LearningCallable.kt
    remote/dto/RatingCallableDto.kt
    store/DemoLearningStore.kt
    store/FirebaseLearningStore.kt
    store/SQLiteLocalLearningStore.kt
    store/SamplePlacementRepository.kt
    store/SampleRecommendationRepository.kt
  domain/
    model/LearningModels.kt
    model/LocalReviewSchedule.kt
    model/OnboardingModels.kt
    model/PlacementModels.kt
    model/RecommendedSessionModels.kt
    port/LearnerProfileStore.kt
    port/LearningDevicePorts.kt
    port/LocalDictionaryReader.kt
    port/LocalLearningStore.kt
    port/RecommendationPorts.kt
    store/LearningStore.kt
  platform/tts/TtsSpeechPlayer.kt
  presentation/
    components/LearningComponents.kt
    features/decks/
    features/dictionary/
    features/home/
    features/learning/
    features/onboarding/
    features/srs/
    features/study/
    features/vocabulary/
    navigation/LearningApp.kt
    theme/Theme.kt
```

`LearningGraph` connects the feature to Firebase, demo fixtures, Room history,
and the device speech adapter. `LearningEntry` selects the debug environment,
tracks the authenticated UID, and scopes feature ViewModels to that owner. A UID
change clears the old ViewModel store; Room rows remain keyed by owner so signing
back in restores that account's local history.

Compose screens render state and forward user actions. `LearningViewModel`
coordinates the flows through the domain store and device ports. For account
vocabulary, Firebase owns authorization, membership, study progress and SRS
results. Device vocabulary uses the separate offline store described below.

Room history stores successful word lookups only. It keeps at most 30 unique
canonical or local word IDs per owner. Passwords remain in composition memory and are
never put in saved state, Room, logs, or backups. App backup is disabled.

The optional bundled dictionary is a read-only offline lexical source. Its
`LocalDictionaryReader` port and entries have no Firebase word ID or version,
so local results use a separate device vocabulary and learning store.
`LearningGraph` opens the dictionary lazily on first use;
the packaged SQLite asset is copied unchanged into app-private no-backup storage
on the IO dispatcher, then queried read-only.

`SQLiteLocalLearningStore` persists owner-scoped entry snapshots, memberships,
review plans, pinned sessions and idempotent command receipts in a separate
SQLite database. Entities and session items have separate rows; only changed
rows are written inside each transaction. The pure `LocalReviewSchedule` rule
owns the five review intervals. Device word and session namespaces select the
local store for commands; account IDs continue through Firebase. Room history
can hold both kinds of snapshot and keeps its existing schema.

Only implemented package directories are listed. Add contract or use-case
packages when they contain code instead of creating empty placeholders.
