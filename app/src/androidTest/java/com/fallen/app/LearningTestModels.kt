package com.fallen.app

import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalLearningStore
import com.fallen.presentation.features.learning.SavedWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The saved words a feature view model shares in the app, for tests that build one view model alone. */
internal fun testSavedWords(store: LearningStore, owner: String, local: LocalLearningStore? = null) =
    SavedWords(store, local, null, owner, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
