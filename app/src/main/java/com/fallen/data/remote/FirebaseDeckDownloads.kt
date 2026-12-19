package com.fallen.data.remote

import com.fallen.core.errors.LearningException
import com.fallen.data.learner.DeckDownloads
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Deck
import com.fallen.domain.model.SourceContent
import com.fallen.domain.model.StudySource

/** Published decks, which anyone may download. */
internal class FirebaseDeckDownloads(private val callable: LearningCallable, private val images: PublicImages) : DeckDownloads {
    override suspend fun decks(): List<Deck> = rows(callable.call("getPublishedDecks", emptyMap()), "items").map { row ->
        val id = row.text("id").ifEmpty { row.text("wordSetId") }
        val revision = row.text("publishedRevisionId")
        if (id.isEmpty() || revision.isEmpty()) {
            throw LearningException("INVALID_RESPONSE", "Published deck is missing its id or published revision")
        }
        val cover = row.text("coverImageAssetId")
        Deck(
            id = id,
            revisionId = revision,
            name = row.text("name"),
            description = row.text("description"),
            topic = row.text("topic"),
            image = if (cover.isEmpty()) row.text("imageUrl").ifEmpty { null }
            else images.url(cover, mapOf("wordSetId" to id, "revisionId" to revision)) ?: "asset://$cover",
            count = (row["wordCount"] as? Number ?: row["count"] as? Number)?.toInt() ?: 0,
        )
    }

    override suspend fun publicSource(source: StudySource): SourceContent {
        val response = callable.call("getPublicDeckSource", mapOf("source" to LearningResponseMapper.sourcePayload(source)))
        val pinned = LearningResponseMapper.source(response["source"].asMap())
        val words = rows(response, "words").map { row ->
            val word = LearningResponseMapper.word(row["word"].asMap())
            images.resolve(LearningResponseMapper.applyEntry(word, row["entry"].asMap()), pinned)
        }
        return SourceContent(pinned, words, null)
    }

    private fun rows(response: Map<String, Any?>, name: String) = (response[name] as? List<*>).orEmpty().map { it.asMap() }
    private fun Map<String, Any?>.text(name: String) = this[name] as? String ?: ""
}
