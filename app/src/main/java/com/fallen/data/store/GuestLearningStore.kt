package com.fallen.data.store

import android.content.Context
import com.fallen.domain.model.*
import com.fallen.domain.store.LearningStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Public content comes from the catalog; every guest learning mutation stays on this device. */
internal class GuestLearningStore(
    context: Context,
    internal val catalog: FirebaseLearningStore,
    private val device: SQLiteLocalLearningStore,
) : LearningStore by device {
    private val prefs = context.getSharedPreferences("guest_catalog", Context.MODE_PRIVATE)
    override suspend fun search(query: String, cursor: String?, releaseId: String?) = catalog.search(query, cursor, releaseId)
    override suspend fun quickLookup(query: String) = catalog.quickLookup(query)
    override suspend fun word(id: String, releaseId: String?) = if (id.startsWith("local:")) device.word(id) else catalog.word(id, releaseId)
    override suspend fun connections(word: Word, type: ConnectionType) = if (word.id.startsWith("local:")) emptyList() else catalog.connections(word, type)

    override suspend fun cachedDecks(): List<Deck>? = withContext(Dispatchers.IO) {
        val cached = prefs.getString("decks", null) ?: return@withContext null
        try {
            val rows = JSONArray(cached)
            (0 until rows.length()).map { i -> rows.getJSONObject(i).let {
                Deck(it.getString("id"), it.getString("revision"), it.getString("name"), it.optString("description"), it.optString("topic"), it.optString("image").takeUnless { value -> value == "null" || value.isBlank() }, it.optInt("count"))
            } }
        } catch (_: JSONException) {
            null
        }
    }

    override suspend fun decks(): List<Deck> = try {
        val decks = catalog.decks()
        withContext(Dispatchers.IO) {
            prefs.edit().putString("decks", JSONArray().apply { decks.forEach { deck ->
                put(JSONObject().put("id", deck.id).put("revision", deck.revisionId).put("name", deck.name).put("topic", deck.topic).put("description", deck.description).put("image", deck.image ?: JSONObject.NULL).put("count", deck.count))
            } }.toString()).apply()
        }
        decks
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Exception) {
        cachedDecks() ?: throw error
    }

    override suspend fun gameDecks(): List<Deck> = try {
        catalog.gameDecks()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        cachedDecks() ?: throw error
    }

    override suspend fun source(source: StudySource): SourceContent {
        if (source.deckId == null) return device.source(source)
        if (!device.hasDeck(source)) device.cacheDeck(catalog.publicSource(source))
        return device.source(source)
    }

    override suspend fun deckProgress(deck: Deck): DeckProgress {
        val source = StudySource(deck.id, deck.revisionId)
        if (!device.hasDeck(source)) return DeckProgress(0, deck.count)
        val content = device.source(source)
        val position = device.deckPosition(source)
        return DeckProgress(if (position.first && position.second == null) content.words.size else content.words.indexOfFirst { it.id == position.second }.coerceAtLeast(0), content.words.size)
    }

    override suspend fun start(source: StudySource, mode: String, wordId: String?, commandId: String): StudySession {
        this.source(source)
        return device.start(source, mode, wordId, commandId)
    }
}
