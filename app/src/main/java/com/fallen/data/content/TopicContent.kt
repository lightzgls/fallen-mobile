package com.fallen.data.content

import com.fallen.data.database.LocalLearningCodec
import com.fallen.data.database.OfflineTopicCandidate
import com.fallen.data.database.OfflineTopicPack
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLevel
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordLevel
import com.fallen.domain.port.WordLevelSource
import org.json.JSONArray
import org.json.JSONObject

/**
 * One ranking out of the [neighbours] of several words, the latest word first. A neighbour scores by its place in each
 * list, so one that is close to two words passes the others, and an older word counts a little less.
 */
internal fun blendNeighbours(neighbours: List<List<Long>>): List<Long> {
    val scores = linkedMapOf<Long, Double>()
    neighbours.forEachIndexed { age, list ->
        list.forEachIndexed { place, number -> scores[number] = (scores[number] ?: 0.0) + 1.0 / (5 + place + age) }
    }
    return scores.entries.sortedByDescending { it.value }.map { it.key }
}

/** The topics and topic senses a lesson is picked from. */
internal interface TopicSenses {
    suspend fun topics(): List<LearningTopic>

    /** Topics the senses of recently looked-up words are filed under, most common first. */
    suspend fun topicsOf(queries: List<String>): List<String>

    /**
     * Candidates for a lesson on [topic], best first: the learner's recent [queries], then each level's
     * words closest to the topic. Null when this build ships no content.
     */
    suspend fun pack(topic: String, queries: List<String>, excluded: Set<String>): OfflineTopicPack?

    /** The sense [ids] this content does not count as words of [topic]; none when this build ships no content. */
    suspend fun offTopic(topic: String, ids: Collection<String>): Set<String> = emptySet()

    /** The words of these sense ids, each with that meaning alone; ids this content does not have are left out. */
    suspend fun senses(ids: Collection<String>): Map<String, Word>
}

/**
 * The topics of the bundled content and the word senses filed under them. tools/offline/rank-topics.py stores the
 * senses that fit a topic best first with review 0; the automatic labels it could not confirm have review 1.
 */
internal class TopicContent(private val content: ContentDatabase) : TopicSenses, WordLevelSource {
    /** The catalog never changes while the app runs. */
    @Volatile
    private var catalog = emptyList<LearningTopic>()

    override suspend fun topics(): List<LearningTopic> = catalog.ifEmpty {
        content.read {
            rows("SELECT id, title FROM topic ORDER BY rowid") { LearningTopic(it.getString(0), it.getString(1)) }
        }.orEmpty().also { catalog = it }
    }

    override suspend fun pack(topic: String, queries: List<String>, excluded: Set<String>): OfflineTopicPack? = content.read {
        val candidates = linkedMapOf<String, OfflineTopicCandidate>()
        fun collect(filter: String, args: List<String>, count: Int) {
            val target = candidates.size + count
            scan(
                "SELECT id, level, word FROM sense WHERE topic = ? AND review = 0 AND $filter ORDER BY rowid",
                topic, *args.toTypedArray(),
            ) { row ->
                val id = row.getString(0)
                val level = TopicLevel.parse(row.getString(1))
                if (id !in excluded && id !in candidates && level != null) {
                    sense(row.getLong(2), id)?.let { word ->
                        candidates[id] = OfflineTopicCandidate(word.copy(level = WordLevel.parse(level.name)), level)
                    }
                }
                candidates.size < target
            }
        }
        val keys = queries.take(MAX_QUERIES).map(ContentDatabase::normalize).distinct()
        if (keys.isNotEmpty()) {
            collect("word IN (SELECT word FROM lookup WHERE kind = 0 AND key IN (${keys.joinToString { "?" }}))", keys, 48)
        }
        TopicLevel.entries.forEach { collect("level = ?", listOf(it.name), 40) }
        OfflineTopicPack(releaseId, candidates.values.toList())
    }

    override suspend fun levels(meaningIds: Set<String>): Map<String, WordLevel> =
        if (meaningIds.isEmpty()) emptyMap() else content.read {
            buildMap {
                meaningIds.forEach { id ->
                    first("SELECT level FROM sense WHERE id = ? LIMIT 1", id) { WordLevel.parse(it.getString(0)) }?.let { put(id, it) }
                }
            }
        }.orEmpty()

    override suspend fun topicsOf(queries: List<String>): List<String> = content.read {
        val keys = queries.take(MAX_QUERIES).map(ContentDatabase::normalize).distinct()
        if (keys.isEmpty()) return@read emptyList()
        rows(
            "SELECT topic FROM sense WHERE word IN (SELECT word FROM lookup WHERE kind = 0 AND key IN (${keys.joinToString { "?" }})) " +
                "GROUP BY topic ORDER BY SUM(review = 0) DESC, COUNT(DISTINCT word) DESC, COUNT(*) DESC",
            *keys.toTypedArray(),
        ) { it.getString(0) }
    }.orEmpty()

    override suspend fun offTopic(topic: String, ids: Collection<String>): Set<String> = content.read {
        ids.filterTo(mutableSetOf()) { id ->
            first("SELECT 1 FROM sense WHERE id = ? AND topic = ? AND review = 0", id, topic) { true } == null
        }
    }.orEmpty()

    /**
     * Topic words closest in meaning to the words spelled [spellings], most relevant first. The closeness is that of
     * the E5 vectors, worked out when the content was built. Each word leads with the meaning its topic teaches.
     */
    suspend fun similar(spellings: List<String>, count: Int, accept: (Word) -> Boolean): List<Word> = content.read {
        val keys = spellings.map(ContentDatabase::normalize).distinct()
        val neighbours = keys.map { key ->
            first("SELECT others FROM near WHERE word = (SELECT MIN(word) FROM lookup WHERE kind = 0 AND key = ?)", key) { it.getString(0) }
                ?.split(',')?.map(String::toLong).orEmpty()
        }
        blendNeighbours(neighbours).asSequence().mapNotNull { number ->
            val word = word(number)?.takeIf { ContentDatabase.normalize(it.spelling) !in keys && accept(it) } ?: return@mapNotNull null
            val taught = first("SELECT id FROM sense WHERE word = ? AND review = 0 ORDER BY rowid LIMIT 1", number.toString()) { it.getString(0) }
            word.copy(meanings = word.meanings.sortedByDescending { it.id == taught })
        }.take(count).toList()
    }.orEmpty()

    override suspend fun senses(ids: Collection<String>): Map<String, Word> =
        if (ids.isEmpty()) emptyMap() else content.read {
            buildMap { ids.forEach { id -> sense(id)?.let { put(id, it) } } }
        }.orEmpty()

    /** Adds words missed earlier in a Survival run, a few synonym pairs and easy senses with an example to [pool]. */
    suspend fun addChallenges(pool: JSONArray, misses: JSONArray) {
        content.read {
            fun add(id: String, target: String? = null) {
                val row = JSONObject().put("word", LocalLearningCodec.word(sense(id) ?: return))
                if (target != null) {
                    val other = sense(target) ?: return
                    row.put("target", JSONObject().put("wordId", other.id).put("senseId", target))
                }
                pool.put(row)
            }
            for (index in 0 until misses.length()) {
                val id = misses.getJSONObject(index).getString("senseId")
                val other = first("SELECT other FROM synonym WHERE id = ? LIMIT 1", id) { it.getString(0) }
                add(id, other)
                if (other != null) add(other, id)
            }
            rows("SELECT id, other FROM synonym ORDER BY random() LIMIT 5") { it.getString(0) to it.getString(1) }
                .forEach { (id, other) ->
                    add(id, other)
                    add(other, id)
                }
            rows("SELECT id FROM sense WHERE example = 1 AND level IN ('A1','A2') ORDER BY random() LIMIT 10") { it.getString(0) }
                .forEach { add(it) }
        }
    }

    private fun ContentDatabase.Reader.sense(id: String): Word? =
        first("SELECT word FROM sense WHERE id = ? LIMIT 1", id) { it.getLong(0) }?.let { sense(it, id) }

    private fun ContentDatabase.Reader.sense(number: Long, id: String): Word? {
        val word = word(number) ?: return null
        return word.copy(meanings = listOf(word.meanings.find { it.id == id } ?: return null))
    }

    private companion object {
        const val MAX_QUERIES = 12
    }
}
