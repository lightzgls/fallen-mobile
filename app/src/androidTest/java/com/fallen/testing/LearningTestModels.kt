package com.fallen.testing

import com.fallen.data.content.TopicSenses
import com.fallen.data.database.OfflineTopicCandidate
import com.fallen.data.database.OfflineTopicPack
import com.fallen.data.sample.DemoLearningStore
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.LearningStore
import com.fallen.domain.port.LocalLearningStore
import com.fallen.presentation.features.vocabulary.SavedWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The sample words, for tests that are not about the dictionary. */
internal val testDictionary: DictionaryReader = DemoLearningStore()

/** The saved words a feature view model shares in the app, for tests that build one view model alone. */
internal fun testSavedWords(store: LearningStore, owner: String, local: LocalLearningStore? = null) =
    SavedWords(store, local, testDictionary, null, owner, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

/** One-meaning words as content of [topic], best first; [level] gives each word's level. Other topics have the same words under other ids. */
internal class TestTopicSenses(
    ids: List<String>,
    private val topic: LearningTopic = LearningTopic("food", "Ăn uống"),
    private val offTopic: Set<String> = emptySet(),
    private val level: (String) -> TopicLevel = { TopicLevel.A1 },
) : TopicSenses {
    private val candidates = ids.map { id -> candidate(id, level(id)) }

    override suspend fun topics() = listOf(topic)
    override suspend fun topicsOf(queries: List<String>) = emptyList<String>()
    override suspend fun pack(topic: String, queries: List<String>, excluded: Set<String>): OfflineTopicPack {
        val own = if (topic == this.topic.id) candidates else candidates.map { candidate("$topic-${it.word.id}", it.level) }
        return OfflineTopicPack(RELEASE, own.filter { it.word.id !in excluded })
    }

    override suspend fun offTopic(topic: String, ids: Collection<String>) = ids.filterTo(mutableSetOf()) { it in offTopic }

    override suspend fun senses(ids: Collection<String>) =
        candidates.filter { it.word.id in ids }.associate { it.word.id to it.word }

    private fun candidate(id: String, level: TopicLevel) = OfflineTopicCandidate(
        Word(id, 1, id, meanings = listOf(Meaning(id, "noun", id)), releaseId = RELEASE, speechText = id), level,
    )

    companion object {
        const val RELEASE = "test-release"
    }
}
