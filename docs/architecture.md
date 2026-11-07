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
    local/dictionary/LocalDictionaryAsset.kt
    local/dictionary/SQLiteLocalDictionaryReader.kt
    local/room/HistoryEntry.java
    local/room/HistoryDao.java
    local/room/HistoryDatabase.java
    local/room/RoomHistoryStore.kt
    mapper/LearningResponseMapper.kt
    remote/callable/LearningCallable.kt
    remote/dto/RatingCallableDto.kt
    store/DemoLearningStore.kt
    store/FirebaseLearningStore.kt
  domain/
    model/LearningModels.kt
    port/LearningDevicePorts.kt
    port/LocalDictionaryReader.kt
    store/LearningStore.kt
  platform/tts/TtsSpeechPlayer.kt
  presentation/
    components/LearningComponents.kt
    features/decks/
    features/dictionary/
    features/home/
    features/learning/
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
coordinates the flows through the domain store and device ports. Firebase owns
authorization, vocabulary membership, study progress, and SRS results. Android
does not duplicate server learning rules.

Room history stores successful word lookups only. It keeps at most 30 unique
canonical word IDs per owner. Passwords remain in composition memory and are
never put in saved state, Room, logs, or backups. App backup is disabled.

The optional bundled dictionary is a read-only offline lexical source. Its
`LocalDictionaryReader` port and entries have no Firebase word ID or version,
so local results remain separate from canonical vocabulary and cannot write
to server-backed learning state. `LearningGraph` opens it lazily on first use;
the packaged SQLite asset is copied unchanged into app-private no-backup storage
on the IO dispatcher, then queried read-only.

Only implemented package directories are listed. Add contract or use-case
packages when they contain code instead of creating empty placeholders.
