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
| `data` | Port implementations: Local storage, content and games on the device; Firebase callables for the account | `domain`, `core` |
| `presentation` | Compose screens, ViewModels, navigation, theme | `domain`, `core`, `platform` ports |
| `platform` | Device services: speech, Google credentials, reminders, widget, media | `domain`, `core` |
| `app` | `FallenApplication`, activities, `LearningEntry`, `AppMode`, `di/LearningGraph` | everything |
| `core` | Errors and small helpers shared by all layers | nothing in the app |

`LayerBoundaryTest` fails the unit tests when `presentation` or `platform` imports `com.fallen.data`, when
`platform` imports `presentation`, when `data` imports `presentation`, or when `domain` imports Android,
Google or `data`. It also fails when anything in `data` besides `remote` and `sync` calls the backend, and when
a test is not in the package of the code it tests. A screen that needs new data gets a port in `domain/port`
and an implementation in `data`; `LearningGraph` connects the two.

Inside `data`, a package is named after what it keeps:

| Package | Holds |
|---|---|
| `content` | The read-only words, related words and topics the build ships |
| `database` | The two databases that hold a learner's records, and their rows |
| `learner` | Saved words, reviews, study sessions, history, suggestions, and the hand-over from guest to account |
| `preferences` | Settings, drafts and small caches |
| `game`, `stats` | Games and their saved runs; Today, streak and charts |
| `remote` | Account, avatar, reports, account deletion and deck downloads |
| `sync` | The background copy of a learner's records |
| `sample` | The small fixtures of the demo mode |

In `presentation`, each feature folder holds its screens and ViewModels, `components` what several features
draw, and `navigation` the back stack and the dock.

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

- `…Repository`: reads and writes one kind of data from one source, such as `FirebaseAccountRepository` or
  `SampleRecommendationRepository`. The prefix names the source.
- `…Store`: a domain port that combines several sources, such as `LearningStore`, or a local document.
- `…Dao`: a Room data access object.
- `Local…`, `…Cache`: device storage; a cache may be dropped.
- `…Records`: one store's records as rows the sync can compare, in `data/sync`.

## Where data lives

| Kind | Store | Why |
|---|---|---|
| Records that must not be lost: lookup history, recent queries, what was last synced | Room, one `AppDatabase` (`fallen-history.db`) through KSP, schemas in `app/schemas` | Migrations and transactions |
| Settings, drafts, small documents and caches | DataStore Preferences through `PreferencesFile` | Async writes, corruption handling |
| Words, related words, topics, game synonyms | One read-only SQLite, `ContentDatabase`, shipped with the build | The same for every learner; a new build replaces it |
| Learning state per owner (saved words, review plans, sessions, receipts) | Hand-written SQLite, `LocalLearningDatabase` | Row-level writes inside one transaction; moving it is its own project |
| Survival rules | `endless.js` from `tools/build-offline.ps1` (debug only), like the content | Built from the backend's code |

Older installs kept some of this in SharedPreferences. `LegacyRecordImport` and the DataStore migration copy it
once and delete the old files. Backups are off: learning data syncs through the account, and the deletion
receipt is encrypted with a Keystore key a restore would not bring.

## Offline behaviour

The backend stores data; it does not decide what a screen shows. Guests and accounts use the same screens over
the same device stores, split by owner: `LocalDictionary` and `TopicContent` read the content the build ships,
`SQLiteLocalLearningStore` holds words, plans and sessions, and `data/stats` derives Today, the streak, the heatmap
and the charts from the answers counted there per day and kind of practice. None of them waits for the network.
Sign-in, sync, word reports, avatars and account deletion do need it; their calls give up after 20 seconds and
offer a retry.

## Sync

An account keeps its records on the device like a guest does; syncing copies them between its devices.

1. **Signing in.** `OwnerTransfer` moves the guest's records to the account before any screen shows the account.
   Each store moves in one write, so a transfer cut short continues and nothing counts twice. Topics and level
   are copied only when the account has none.
2. **An older account.** `AccountImport` reads once, through the Callables that used to run its studying, the saved
   words, topics and study days. The result is synced, so later devices skip this.
3. **Staying the same.** `LearnerDataSync` compares the stores with `sync_rows`, what it last exchanged, so no
   store has to note its own changes. `syncLearnerData` keeps rows of `collection, key, value, changedAt` in the
   order they came and returns those a device has not read; it accepts changes only from a device that has read
   everything. The backend does not look inside a value.

`keepUpToDate` runs this while the app is open: at once, when the network returns, and a few seconds after a change.
A failed sync is tried again and never shows on a screen.

When two devices changed the same record, `mergeRows` decides. The later change wins, except that:

- counts per day are kept for each device and added up when shown;
- the first day a word was remembered, the latest review and the best Survival result are kept;
- a word learned on either device stays learned;
- records from before a device joined the account add to it but do not replace its choices.

Sessions, receipts and version numbers guard writes on one device and are not synced.

## Tests

- Unit tests (`app/src/test`): rules, ranking, navigation, the layer boundary.
- Instrumentation tests (`app/src/androidTest`): storage against real SQLite and DataStore, and Compose
  screens. Shared helpers are in `com.fallen.testing`. A few journeys (`LearningBackendTest`, `SampleDataSmokeTest`, `GuestUiJourneyTest`,
  `KalaRecentSearchSmokeTest`) need the Firebase Emulator from `tools/setup-local.ps1` running.
