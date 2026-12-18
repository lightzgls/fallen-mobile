# Android architecture

The app is one `:app` module under the `com.fallen` namespace. This page states the rules the code follows;
the package tree itself is the list of what exists.

## Layers

```text
            app  (entry points, AppMode, LearningGraph wiring)
          /  |  \
presentation |  platform
          \  |  /
          domain  <---  data
```

| Package | Holds | May depend on |
|---|---|---|
| `domain` | Models and ports (interfaces) | Kotlin and coroutines only |
| `data` | Port implementations: Firebase callables, local storage, offline game rules | `domain`, `core` |
| `presentation` | Compose screens, ViewModels, navigation, theme | `domain`, `core`, `platform` ports |
| `platform` | Device services: speech, Google credentials, reminders, widget, media | `domain`, `core` |
| `app` | `FallenApplication`, activities, `LearningEntry`, `AppMode`, `di/LearningGraph` | everything |
| `core` | Errors and network helpers shared by all layers | nothing in the app |

`LayerBoundaryTest` fails the unit tests when `presentation` or `platform` imports `com.fallen.data`, when
`platform` imports `presentation`, when `data` imports `presentation`, or when `domain` imports Android,
Google or `data`. A screen that needs something new from the backend gets a port in `domain/port` and an
implementation in `data`; `LearningGraph` connects the two.

## Wiring

`FallenApplication` owns one `LearningGraph` for the life of the process; activities, the widget and the
reminder receiver reach it with `LearningGraph.get(context)`. `AppMode` says where data comes from: `FIREBASE`
(the emulator in debug builds, signed in or as a guest, whose data stays on the device until it signs in),
`DEMO` (bundled fixtures, no backend) or `CHOOSE` (the developer picker). The graph picks implementations by
mode, so screens never branch on it themselves.

## Navigation and state

`AppNavigator` keeps one back stack of `Route` values with Today at the bottom; Back pops it and Back on Today
leaves the app. The stack lives as long as the owner's ViewModels and, like them, starts again after the process
is killed. Each feature has its own ViewModel (`DictionaryViewModel`, `VocabularyViewModel`,
`DecksViewModel`, `StudySessionViewModel` and the feature screens' own), scoped to the signed-in owner, so a
change of account clears them. `SavedWords` is shared so a word saved on one screen shows as saved on all of
them.

## Naming

- `…Repository`: reads and writes one kind of data from one source, such as `FirebaseChatRepository` or
  `SampleRecommendationRepository`. The prefix names the source.
- `…Store`: a domain port that combines several sources, such as `LearningStore`, or a local document.
- `…Dao`: a Room data access object.
- `Local…`, `…Cache`, `…Outbox`: device storage; a cache may be dropped, an outbox may not.

## Where data lives

| Kind | Store | Why |
|---|---|---|
| Records that must not be lost: lookup history, recent queries, the topic study outbox, the Survival write journal | Room, one `AppDatabase` (`fallen-history.db`) through KSP, schemas in `app/schemas` | Migrations and transactions |
| Settings, drafts, small documents and caches | DataStore Preferences through `PreferencesFile` | Async writes, corruption handling |
| The published KALA dictionary | Hand-written SQLite, `PublishedDictionaryDatabase` | Same file format the backend's export writes |
| Learning state per owner (saved words, review plans, sessions, receipts) | Hand-written SQLite, `LocalLearningDatabase` | Row-level writes inside one transaction; moving it is its own project |
| The offline topic pack and Survival rules | Assets from `tools/build-offline.ps1` (debug only) | Built from the backend's data |

Older installs kept some of this in SharedPreferences. `LegacyRecordImport` and the DataStore migration copy it
once and delete the old files. Backups are off: learning data syncs through the account, and the deletion
receipt is encrypted with a Keystore key a restore would not bring.

## Offline behaviour

Every backend read has a deadline: Firebase callables give up after 20 seconds (AI chat after 70), and screens
that chain several calls bound the whole wait. When it passes, the screen shows cached data, the offline pack,
or a retry. Where the device already holds an answer, the screen shows it first and lets the server replace it:
dictionary lookups read the on-device dictionary and only ask the backend for words it does not have, and the
onboarding topics come from the last server list or the offline pack while the server is asked.

## Tests

- Unit tests (`app/src/test`): rules, ranking, navigation, the layer boundary.
- Instrumentation tests (`app/src/androidTest`): storage against real SQLite and DataStore, and Compose
  screens. A few journeys (`LearningBackendTest`, `SampleDataSmokeTest`, `GuestUiJourneyTest`,
  `KalaRecentSearchSmokeTest`) need the Firebase Emulator from `tools/setup-local.ps1` running.
