package com.fallen.app

/** Where the app reads its data from. */
internal enum class AppMode {
    /** The developer picker shown when the build sets showEnvironmentPicker. */
    CHOOSE,
    /** Bundled sample data, no backend. */
    DEMO,
    /** Firebase (the emulator in debug builds), signed in or as a guest. */
    FIREBASE,
}
