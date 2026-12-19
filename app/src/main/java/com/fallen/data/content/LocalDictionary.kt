package com.fallen.data.content

import com.fallen.data.content.ContentDatabase.Companion.fold
import com.fallen.data.content.ContentDatabase.Companion.normalize
import com.fallen.domain.model.Word
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.data.sample.SampleDictionary

/** Looks words up in the bundled content, or in the sample words when the build ships none. */
internal class LocalDictionary(private val content: ContentDatabase) : DictionaryReader {
    override suspend fun search(query: String): List<Word> {
        val key = normalize(query)
        if (key.isEmpty()) return emptyList()
        return content.read {
            val found = LinkedHashSet(exact(key))
            // Marks mean the learner typed Vietnamese.
            if (fold(key) != key) found += vietnamese(key)
            found += prefixed("SELECT DISTINCT word FROM lookup WHERE kind = 0 AND key >= ? AND key < ? ORDER BY word LIMIT $LIMIT", key)
            if (found.size < LIMIT) found += vietnamese(key)
            found.take(LIMIT).mapNotNull { word(it) }
        } ?: sample(key)
    }

    override suspend fun suggest(query: String): List<Word> {
        val key = normalize(query)
        if (key.length !in 3..24 || key.any { it !in 'a'..'z' }) return emptyList()
        return content.read {
            misspellings(key).chunked(MAX_ARGUMENTS).flatMap { keys ->
                numbers("SELECT word FROM lookup WHERE kind = 0 AND key IN (${keys.joinToString(",") { "?" }})", *keys.toTypedArray())
            }.distinct().sorted().take(SUGGESTIONS).mapNotNull { word(it) }
        }.orEmpty()
    }

    override suspend fun word(id: String): Word? =
        if (content.prepare()) content.read { word(id) } else SampleDictionary.byId[id]

    override suspend fun entry(term: String): Word? =
        if (content.prepare()) content.read { exact(normalize(term)).firstOrNull()?.let { word(it) } } else super.entry(term)

    override suspend fun resolveLegacy(entry: LocalDictionaryEntry): Word? {
        if (entry.direction != DictionaryDirection.ENGLISH_VIETNAMESE) return null
        return content.read {
            numbers("SELECT word FROM lookup WHERE kind = 1 AND key = ? LIMIT 2", normalize("av:${entry.headword}")).singleOrNull()?.let { word(it) }
        }
    }

    private fun sample(key: String): List<Word> = SampleDictionary.words.mapNotNull { word ->
        val keys = (SampleDictionary.aliases[word.id].orEmpty() + word.spelling).map(::normalize)
        val rank = when {
            key in keys -> 0
            keys.any { it.startsWith(key) } -> 1
            word.meanings.any { key in normalize(it.text) } -> 2
            else -> return@mapNotNull null
        }
        rank to word
    }.sortedWith(compareBy({ it.first }, { it.second.spelling })).take(LIMIT).map { it.second }

    private fun ContentDatabase.Reader.numbers(sql: String, vararg args: String) = rows(sql, *args) { it.getLong(0) }

    private fun ContentDatabase.Reader.exact(key: String) =
        numbers("SELECT word FROM lookup WHERE kind = 0 AND key = ? ORDER BY word", key)

    private fun ContentDatabase.Reader.prefixed(sql: String, key: String) = numbers(sql, key, key + LAST)

    /** English words for a Vietnamese phrase. Marks must agree when the learner typed them. */
    private fun ContentDatabase.Reader.vietnamese(key: String): List<Long> {
        val plain = fold(key)
        val exact = if (plain == key) {
            numbers("SELECT word FROM vietnamese WHERE key = ? GROUP BY word ORDER BY MIN(rank), word LIMIT $LIMIT", plain)
        } else {
            numbers("SELECT word FROM vietnamese WHERE key = ? AND phrase = ? GROUP BY word ORDER BY MIN(rank), word LIMIT $LIMIT", plain, key)
        }
        if (exact.isNotEmpty() || plain.length < 3) return exact
        // "hạnh phuc" or an unfinished phrase: compare without marks.
        return prefixed("SELECT word FROM vietnamese WHERE key >= ? AND key < ? GROUP BY word ORDER BY MIN(rank), word LIMIT $LIMIT", plain)
    }

    internal companion object {
        private const val LIMIT = 30
        private const val SUGGESTIONS = 8
        /** SQLite's default cap on bound arguments is 999. */
        private const val MAX_ARGUMENTS = 900
        /** Sorts after every character a key contains. */
        private const val LAST = "\uFFFF"

        /** Every string one typing slip from [word]: a letter missing, extra, wrong, or swapped with the next. */
        fun misspellings(word: String): List<String> = buildSet {
            for (index in 0..word.length) {
                val start = word.substring(0, index)
                val rest = word.substring(index)
                for (letter in 'a'..'z') {
                    add(start + letter + rest)
                    if (rest.isNotEmpty()) add(start + letter + rest.drop(1))
                }
                if (rest.isNotEmpty()) add(start + rest.drop(1))
                if (rest.length > 1) add(start + rest[1] + rest[0] + rest.drop(2))
            }
            remove(word)
        }.toList()
    }
}
