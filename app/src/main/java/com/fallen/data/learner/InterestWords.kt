package com.fallen.data.learner

import com.fallen.domain.model.Word

private const val MAX_SEEDS = 12
private const val MAX_SIMILAR = 16

/**
 * Words the learner has not saved or learned but may like: words close in meaning to the ones looked up and saved
 * lately, in turn with words of the topics they chose.
 */
internal class InterestWords(
    private val recentQueries: suspend (owner: String) -> List<String>,
    private val savedWords: suspend (owner: String) -> List<Word>,
    private val learnedMeanings: suspend (owner: String) -> Set<String>,
    private val similar: suspend (spellings: List<String>, count: Int, accept: (Word) -> Boolean) -> List<Word>,
    private val topicWords: suspend (owner: String) -> List<Pair<String, String>>,
    private val word: suspend (id: String) -> Word?,
) {
    suspend fun words(owner: String): List<Word> {
        val queries = recentQueries(owner)
        val saved = savedWords(owner)
        val learned = learnedMeanings(owner)
        val known = (queries + saved.map(Word::spelling)).mapTo(mutableSetOf(), ::lookupKey)
        fun isNew(candidate: Word) = lookupKey(candidate.spelling) !in known && candidate.meanings.none { it.id in learned }

        // Lookups and saved words take turns as well, so one long list does not hide the other.
        val seeds = alternate(queries, saved.map(Word::spelling)).distinctBy(::lookupKey).take(MAX_SEEDS)
        val close = if (seeds.isEmpty()) emptyList() else similar(seeds, MAX_SIMILAR, ::isNew)
        val fromTopics = topicWords(owner).mapNotNull { (id, meaningId) ->
            word(id)?.takeIf(::isNew)?.let { found -> found.copy(meanings = found.meanings.sortedByDescending { it.id == meaningId }) }
        }
        return alternate(close, fromTopics).distinctBy { lookupKey(it.spelling) }
    }
}

private fun <T> alternate(first: List<T>, second: List<T>): List<T> =
    (0 until maxOf(first.size, second.size)).flatMap { listOfNotNull(first.getOrNull(it), second.getOrNull(it)) }
