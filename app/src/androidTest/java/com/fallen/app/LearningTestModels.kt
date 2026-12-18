package com.fallen.app

import android.content.Context
import com.fallen.data.content.ContentBundle
import com.fallen.data.content.ContentDatabase
import com.fallen.data.content.TopicContent
import com.fallen.data.store.DemoLearningStore
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalLearningStore
import com.fallen.presentation.features.learning.SavedWords
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The sample words, for tests that are not about the dictionary. */
internal val testDictionary: DictionaryReader = DemoLearningStore()

/** The saved words a feature view model shares in the app, for tests that build one view model alone. */
internal fun testSavedWords(store: LearningStore, owner: String, local: LocalLearningStore? = null) =
    SavedWords(store, local, testDictionary, null, owner, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

/** A build without bundled content, so topics come from the test's own backend. */
internal fun noTopicContent(context: Context) = TopicContent(ContentDatabase(context, object : ContentBundle {
    override fun sha256() = null
    override fun open() = throw IOException("No content")
}))
