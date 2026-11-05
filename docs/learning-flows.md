# Dictionary and learning flows

The learning UI follows Figma `VrMB9EvgkVSZJNxe2pqLXz`, Android UX v2 page
`174:4379`, checked on 5 November 2026. Main references are Search `174:5030`,
Word detail `174:5396`, Vocabulary `174:5176`, Decks `174:4656` and `174:4931`,
Flashcards `174:5508` and `174:5984`, SRS `174:5707` and `174:5893`, and quick
lookup `174:9990`.

The implemented flow covers search, word detail, saved vocabulary, published
decks, flashcards, due review, and session results. `LearningApp` is the
navigation entry point. `LearningViewModel` owns feature state and calls the
`LearningStore`, `HistoryStore`, and `SpeechPlayer` ports.

## Local and Firebase environments

Debug can use sample data or the Firebase Emulator. Sample data is read-only
fixture content and does not write to an account. The Firebase Emulator app is
initialized under its own named Firebase app, so a production default app
cannot be reused accidentally. Android Emulator host is `10.0.2.2`; Auth uses
port `9099`, Functions uses `5001`, and callable region is `asia-southeast1`.
The emulator project ID is `demo-fallen`. Run and seed the backend by following
the README in the separate `fallEN` repository; the local learner is
`learner@fallen.local`.

For a device reachable through `adb reverse`, forward both emulator ports and
run the instrumentation task against loopback:

```powershell
adb reverse tcp:9099 tcp:9099
adb reverse tcp:5001 tcp:5001
adb reverse tcp:9199 tcp:9199
.\gradlew.bat :app:connectedDebugAndroidTest -PfirebaseEmulatorHost=127.0.0.1
```

The default remains `10.0.2.2` for a standard Android Emulator.

Release uses Firebase resources for the registered Android project and checks
their project ID against the release `firebaseProjectId` Gradle property. A
placeholder or demo project ID fails before Firebase services initialize.
App Check Play Integrity is installed before Auth and Functions clients are
created. Never put server credentials in the Android app.

The active authenticated Firebase UID owns the local history and feature
ViewModel scope. Signed-out activity uses the `guest` scope; demo mode uses a
separate `demo` scope. When owner or environment changes, the old feature store
is cleared and speech is stopped. Room history is still retained per owner,
allowing that account to see its history after signing in again.

## Behavior and contracts

- A successful `getWord` detail response is recorded in Room. Search summaries
  and failed lookups do not enter history. History is unique by canonical word
  ID and capped at the latest 30 words per owner.
- Quick lookup accepts selected or shared text through `ACTION_PROCESS_TEXT`
  and `ACTION_SEND`; it needs no overlay permission.
- Save, remove, start, rate, and end operations keep their command/event ID and
  exact request when retrying. The backend receipt is checked after uncertain
  outcomes. Membership, study progress, and SRS state always come from Firebase.
- A study pins the deck revision and word versions. A backend conflict requires
  a fresh choice or reload; the app does not apply an old rating to new state.
- Flashcards reveal before rating. A “not remembered” result may save the word
  through the backend; a “remembered” result does not automatically save it.
  Auto-read defaults off and applies to newly shown flashcards, not SRS.
- Device speech uses exact installed English UK or US voices. Playback stops on
  navigation, a new card, or an owner switch. Missing voices report an error and
  do not affect the learning result.

Backend request and response contracts live in the separate repo at
`fallEN/functions/src/contracts/`; the mobile callable adapter is
`data/remote/callable/LearningCallable.kt`.
