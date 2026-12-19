package com.fallen.data.learner

import android.content.Context
import com.fallen.data.local.PreferencesFile
import com.fallen.data.store.SQLiteLocalLearningStore
import com.fallen.domain.model.Deck
import com.fallen.domain.model.DeckProgress
import com.fallen.domain.model.SourceContent
import com.fallen.domain.model.StudySession
import com.fallen.domain.model.StudySource
import com.fallen.domain.port.LearningStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Where published decks are downloaded from. */
internal interface DeckDownloads {
    suspend fun decks(): List<Deck>
    suspend fun publicSource(source: StudySource): SourceContent
}

/**
 * One learner's saved words, reviews and deck study, all kept on this device. Published decks are
 * extra content: their list and words are downloaded once and studied here afterwards.
 */
internal class DeviceLearningStore(
    context: Context,
    private val downloads: DeckDownloads,
    private val device: SQLiteLocalLearningStore,
) : LearningStore by device {
    private val prefs = PreferencesFile.get(context, "guest_catalog")

    override suspend fun decks(): List<Deck> = withContext(Dispatchers.IO) {
        val cached = prefs.string(DECKS) ?: return@withContext emptyList()
        try {
            val rows = JSONArray(cached)
            List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                Deck(
                    id = row.getString("id"),
                    revisionId = row.getString("revision"),
                    name = row.getString("name"),
                    description = row.optString("description"),
                    topic = row.optString("topic"),
                    image = row.optString("image").takeUnless { it == "null" || it.isBlank() },
                    count = row.optInt("count"),
                )
            }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    /** The decks whose words are here already, so they can be used without a download. */
    suspend fun downloadedDecks(): List<Deck> = decks().filter { device.hasDeck(StudySource(it.id, it.revisionId)) }

    override suspend fun refreshDecks(): List<Deck> {
        val decks = downloads.decks()
        val rows = JSONArray()
        decks.forEach { deck ->
            rows.put(
                JSONObject().put("id", deck.id).put("revision", deck.revisionId).put("name", deck.name).put("topic", deck.topic)
                    .put("description", deck.description).put("image", deck.image ?: JSONObject.NULL).put("count", deck.count),
            )
        }
        prefs.edit { put(DECKS, rows.toString()) }
        return decks
    }

    override suspend fun source(source: StudySource): SourceContent {
        if (source.deckId != null && !device.hasDeck(source)) device.cacheDeck(downloads.publicSource(source))
        return device.source(source)
    }

    override suspend fun deckProgress(deck: Deck): DeckProgress {
        val source = StudySource(deck.id, deck.revisionId)
        if (!device.hasDeck(source)) return DeckProgress(0, deck.count)
        val words = device.source(source).words
        val (started, nextWordId) = device.deckPosition(source)
        val finished = started && nextWordId == null
        return DeckProgress(if (finished) words.size else words.indexOfFirst { it.id == nextWordId }.coerceAtLeast(0), words.size)
    }

    override suspend fun start(source: StudySource, mode: String, wordId: String?, commandId: String): StudySession {
        this.source(source)
        return device.start(source, mode, wordId, commandId)
    }

    private companion object {
        const val DECKS = "decks"
    }
}
