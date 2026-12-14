package com.fallen.data.store

import com.fallen.data.remote.callable.CommandReceipts
import com.fallen.data.remote.callable.FirebaseLearningCallable
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.data.remote.dto.SaveRatingReceiptDto
import com.fallen.data.remote.dto.SaveRatingRequestDto
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import com.fallen.domain.model.*
import com.fallen.domain.store.*
import com.fallen.domain.port.DictionaryChange
import com.fallen.domain.port.DictionaryChanges
import com.fallen.domain.port.VocabularyChange
import com.fallen.domain.port.RemoteMembership
import com.fallen.domain.port.RemoteReviewPlan
import com.fallen.domain.port.RemoteVocabularyPage
import com.fallen.core.errors.LearningException
import java.net.URI

/** Firebase callable adapter. Commands retain their caller supplied id and exact request across retries. */
class FirebaseLearningStore internal constructor(
    internal val callable: LearningCallable,
    private val emulatorHost: String?,
) : LearningStore {
    constructor(functions: FirebaseFunctions, emulatorHost: String? = null) :
        this(FirebaseLearningCallable(functions), emulatorHost)

    override val isDemo = false
    private val commands = CommandReceipts(callable)

    private suspend fun call(name: String, payload: Map<String, Any?> = emptyMap()) = callable.call(name, payload)
    private fun Map<String, Any?>.obj(key: String) = this[key].asMap()
    private fun Map<String, Any?>.string(key: String, fallback: String = "") = this[key] as? String ?: fallback
    private fun Map<String, Any?>.integer(key: String, fallback: Int = 0) = (this[key] as? Number)?.toInt() ?: fallback
    private fun Map<String, Any?>.boolean(key: String, fallback: Boolean = false) = this[key] as? Boolean ?: fallback
    private fun Map<String, Any?>.list(key: String) = this[key] as? List<*> ?: emptyList<Any?>()

    suspend fun dictionaryChanges(base: String?, release: String?, cursor: String?): DictionaryChanges {
        val result = call("getOfflineDictionary", buildMap {
            base?.let { put("base", it) }
            release?.let { put("releaseId", it) }
            cursor?.let { put("cursor", it) }
        })
        val releaseId = result.string("releaseId").ifBlank { throw LearningException("INVALID_RESPONSE") }
        val changes = result["changes"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return DictionaryChanges(releaseId, result.string("cursor").ifBlank { null }, changes.map { value ->
            val row = value.asMap()
            val id = row.string("wordId").ifBlank { throw LearningException("INVALID_RESPONSE") }
            if (row.boolean("removed")) DictionaryChange(id, null) else {
                val raw = row.obj("word")
                val word = LearningResponseMapper.word(raw)
                if (word.id != id) throw LearningException("INVALID_RESPONSE")
                DictionaryChange(id, word, raw.list("otherSpellings").filterIsInstance<String>(),
                    raw.list("dictionaryRefs").map { it.asMap().string("sourceEntryId") }.filter { it.startsWith("av:") })
            }
        })
    }

    private suspend fun hydrate(ref: Map<String, Any?>, releaseId: String?): Word {
        val id = ref.string("wordId", ref.string("id")); val version = ref.integer("wordVersion", ref.integer("version", 0))
        if (id.isEmpty() || version < 1) throw LearningException("INVALID_RESPONSE", "Pinned word reference is missing its identity or version")
        val raw = call("getWordVersion", buildMap { put("wordId", id); put("wordVersion", version); if (releaseId != null) put("releaseId", releaseId) })
        return resolveWordAssets(LearningResponseMapper.word(raw))
    }
    private suspend fun resolveAsset(assetId: String, context: Map<String, Any?>): String? = try {
        val result = call("getPublicImageAsset", mapOf("assetId" to assetId) + context)
        val url = result.string("url")
        val uri = URI(url)
        when {
            uri.scheme == "https" -> url
            emulatorHost != null && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == 9199 ->
                "http://$emulatorHost:9199${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
            else -> null
        }
    } catch (error: CancellationException) { throw error }
      catch (_: Exception) { null }
    private suspend fun resolveWordAssets(word: Word, source: StudySource? = null): Word {
        val release = word.releaseId
        val context = buildMap {
            put("wordId", word.id)
            if (source?.deckId != null && source.revisionId != null) {
                put("wordSetId", source.deckId)
                put("revisionId", source.revisionId)
            } else {
                put("wordVersion", word.version)
                release?.let { put("releaseId", it) }
            }
        }
        val meanings = word.meanings.map { meaning ->
            val assetId = meaning.image?.removePrefix("asset://")?.takeIf { meaning.image?.startsWith("asset://") == true }
            if (assetId == null) meaning else meaning.copy(image = resolveAsset(assetId, context) ?: meaning.image)
        }
        val wordAsset = word.image?.removePrefix("asset://")?.takeIf { word.image.startsWith("asset://") }
        return word.copy(meanings = meanings, image = if (wordAsset == null) word.image else resolveAsset(wordAsset, context) ?: word.image)
    }
    override suspend fun quickLookup(query: String): WordPage = search(query)

    override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage {
        val result = call("findWords", buildMap { put("query", query); put("pageSize", 20); cursor?.let { put("cursor", it) }; releaseId?.let { put("releaseId", it) } })
        val release = result.string("releaseId").ifEmpty { null }
        val items = result.list("items").map { row -> resolveWordAssets(LearningResponseMapper.word(row.asMap()).copy(releaseId = release)) }
        return WordPage(items, result.string("cursor").ifEmpty { null }, release)
    }
    override suspend fun word(id: String, releaseId: String?): Word = resolveWordAssets(LearningResponseMapper.word(call("getWord", buildMap { put("wordId", id); releaseId?.let { put("releaseId", it) } })))
    override suspend fun connections(word: Word, type: ConnectionType): List<Connection> {
        val release = word.releaseId ?: throw LearningException("VALIDATION_FAILED", "Connections require a pinned dictionary release")
        val result = call("findConnections", mapOf("wordId" to word.id, "wordVersion" to word.version, "releaseId" to release, "type" to type.name))
        return result.list("items").map { item -> val row = item.asMap(); Connection(resolveWordAssets(LearningResponseMapper.word(row.obj("targetWord"))), row.string("sourceMeaningId").ifEmpty { null }) }
    }
    override suspend fun decks(): List<Deck> = publishedDecks(forGames = false)

    override suspend fun gameDecks(): List<Deck> = publishedDecks(forGames = true)

    private suspend fun publishedDecks(forGames: Boolean): List<Deck> {
        val response = call("getPublishedDecks")
        val gameTopics = if (forGames) response["gameTopics"] as? List<*> else null
        return (gameTopics?.takeIf { it.isNotEmpty() } ?: response.list("items")).map { publishedDeck(it) }
    }

    private suspend fun publishedDeck(item: Any?): Deck {
        val deckData = item.asMap()
        val deckId = deckData.string("id", deckData.string("wordSetId"))
        val publishedRevisionId = deckData.string("publishedRevisionId")
        if (deckId.isEmpty() || publishedRevisionId.isEmpty()) throw LearningException("INVALID_RESPONSE", "Published deck is missing its id or published revision")
        val coverAssetId = deckData.string("coverImageAssetId")
        val coverImage = if (coverAssetId.isNotEmpty()) {
            resolveAsset(coverAssetId, mapOf("wordSetId" to deckId, "revisionId" to publishedRevisionId)) ?: "asset://$coverAssetId"
        } else deckData.string("imageUrl").ifEmpty { null }
        return Deck(
            id = deckId,
            revisionId = publishedRevisionId,
            name = deckData.string("name"),
            description = deckData.string("description"),
            topic = deckData.string("topic"),
            image = coverImage,
            count = deckData.integer("wordCount", deckData.integer("count")),
        )
    }
    override suspend fun deckProgress(deck: Deck): DeckProgress {
        // Read source references without hydrating every word and its image for the shelf.
        val response = call("getStudySource", mapOf("source" to LearningResponseMapper.sourcePayload(StudySource(deck.id, deck.revisionId))))
        val refs = response.list("wordRefs").ifEmpty { response.list("words") }
        val bookmark = response.obj("bookmark")
        val position = if (bookmark.boolean("completed")) refs.size else
            refs.indexOfFirst { it.asMap().string("wordId") == bookmark.string("nextWordId") }.coerceAtLeast(0)
        return DeckProgress(position, refs.size)
    }
    override suspend fun source(source: StudySource): SourceContent {
        val response = call("getStudySource", mapOf("source" to LearningResponseMapper.sourcePayload(source)))
        return decodeSource(response)
    }
    internal suspend fun publicSource(source: StudySource): SourceContent = decodeSource(
        call("getPublicDeckSource", mapOf("source" to LearningResponseMapper.sourcePayload(source))))

    internal suspend fun previewWords(source: StudySource): List<Word> {
        val response = call("getStudySource", mapOf("source" to LearningResponseMapper.sourcePayload(source)))
        return decodeSource(response, limit = 2).words
    }

    private suspend fun decodeSource(response: Map<String, Any?>, limit: Int = Int.MAX_VALUE): SourceContent {
        val pinned = LearningResponseMapper.source(response.obj("source"))
        val release = response.string("releaseId").ifEmpty { null }
        val sourceRows = response.list("words").associateBy { sourceWordValue ->
            sourceWordValue.asMap().string("wordId")
        }
        val refs = response.list("wordRefs").take(limit).map { it.asMap() }
        val words = if (refs.isNotEmpty()) {
            refs.map { wordReference ->
                val sourceRow = sourceRows[wordReference.string("wordId")]?.asMap() ?: emptyMap()
                val embeddedWord = sourceRow.obj("word")
                if (embeddedWord.isNotEmpty()) {
                    val word = LearningResponseMapper.word(embeddedWord)
                    val wordWithEntry = LearningResponseMapper.applyEntry(word, sourceRow.obj("entry"))
                    resolveWordAssets(wordWithEntry, pinned)
                } else {
                    hydrate(wordReference, release)
                }
            }
        } else {
            response.list("words").take(limit).map { sourceWordData ->
                val sourceWord = sourceWordData.asMap()
                val embeddedWord = sourceWord.obj("word")
                if (embeddedWord.isNotEmpty()) {
                    val word = LearningResponseMapper.word(embeddedWord)
                    val wordWithEntry = LearningResponseMapper.applyEntry(word, sourceWord.obj("entry"))
                    resolveWordAssets(wordWithEntry, pinned)
                } else {
                    LearningResponseMapper.word(sourceWord)
                }
            }
        }
        val bookmark = response.obj("bookmark")
        return SourceContent(pinned, words, bookmark.string("nextWordId").ifEmpty { null })
    }
    override suspend fun saved(cursor: String?): SavedPage {
        val response = call(
            "getSavedWords",
            buildMap {
                put("pageSize", 30)
                cursor?.let { put("cursor", it) }
            },
        )
        return savedPage(response)
    }

    suspend fun syncSaved(owner: String, cursor: String?): RemoteVocabularyPage {
        val response = call("syncVocabulary", buildMap {
            put("action", "list")
            put("owner", owner)
            cursor?.let { put("cursor", it) }
        })
        val items = response["items"] as? List<*> ?: throw LearningException("INVALID_RESPONSE")
        return RemoteVocabularyPage(items.map { value ->
            val row = value.asMap()
            val id = row.string("wordId")
            val version = row.integer("membershipVersion")
            val active = row["active"] as? Boolean ?: throw LearningException("INVALID_RESPONSE")
            if (id.isBlank() || version < 1) throw LearningException("INVALID_RESPONSE")
            val word = row.obj("word").takeIf { it.isNotEmpty() }?.let { resolveWordAssets(LearningResponseMapper.word(it)) }
            val plan = row.obj("plan").takeIf { it.isNotEmpty() }?.let {
                RemoteReviewPlan(it.integer("level"), it.string("dueDate"), it.integer("version"), it.string("cycleId"))
            }
            RemoteMembership(id, version, active, word, plan)
        }, response.string("cursor").ifBlank { null })
    }

    suspend fun sendVocabularyChange(owner: String, change: VocabularyChange): Int? {
        val result = call("syncVocabulary", mapOf("owner" to owner, "action" to if (change.saved) "save" else "remove",
            "wordId" to change.id, "commandId" to change.commandId))
        if (!change.saved) return null
        return result.obj("savedWord").integer("membershipVersion").takeIf { it > 0 }
            ?: throw LearningException("INVALID_RESPONSE")
    }

    private suspend fun savedPage(response: Map<String, Any?>): SavedPage {
        val items = response.list("items").map { savedWordValue ->
            val savedWordData = savedWordValue.asMap()
            val word = savedWordData["word"]?.let { wordValue ->
                resolveWordAssets(LearningResponseMapper.word(wordValue.asMap()))
            }
            SavedWord(
                wordId = savedWordData.string("wordId"),
                membershipVersion = savedWordData.integer("membershipVersion"),
                word = word,
                available = savedWordData.boolean("available", word != null),
                reviewLevel = savedWordData.obj("plan").integer("level").takeIf { it in 1..5 },
            )
        }
        return SavedPage(items, response.string("cursor").ifEmpty { null })
    }
    override suspend fun savedCount() = call("getSavedWordCount").integer("count")

    private suspend fun <T> command(commandId: String, operation: String, payload: Map<String, Any?>, commandField: String = "commandId", parse: suspend (Map<String, Any?>) -> T): T =
        parse(commands.submit(operation, commandId, payload, commandField))
    private fun mapSaved(response: Map<String, Any?>, fallback: Word? = null): SavedWord {
        val savedWordData = response.obj("savedWord").ifEmpty { response }
        return SavedWord(
            wordId = savedWordData.string("wordId", fallback?.id.orEmpty()),
            membershipVersion = savedWordData.integer("membershipVersion"),
            word = fallback,
            available = savedWordData.boolean("active", true),
        )
    }
    override suspend fun save(word: Word, commandId: String, origin: String, studyId: String?): SavedWord {
        val payload = buildMap { put("wordId", word.id); put("source", origin); word.releaseId?.let { put("releaseId", it) }; studyId?.let { put("studyId", it) } }
        return command(commandId, "saveWord", payload) { mapSaved(it, word) }
    }
    override suspend fun remove(saved: SavedWord, commandId: String) {
        command(commandId, "removeWord", mapOf("wordId" to saved.wordId, "expectedMembershipVersion" to saved.membershipVersion)) { Unit }
    }
    override suspend fun due(): DuePage {
        val response = call("getDueWords")
        val dueWords = response.list("items").map { dueWordValue ->
            val dueWordData = dueWordValue.asMap()
            val planData = dueWordData.obj("plan")
            val word = resolveWordAssets(LearningResponseMapper.word(dueWordData.obj("word")))
            DueWord(
                word = word,
                dueDate = planData.string("dueDate"),
                level = planData.integer("level"),
                planVersion = planData.integer("version"),
                cycleId = planData.string("cycleId"),
                membershipVersion = dueWordData.integer("membershipVersion"),
            )
        }
        return DuePage(dueWords, response.string("asOfDay"))
    }
    private suspend fun studyFrom(response: Map<String, Any?>, srs: Boolean, fallback: StudySource? = null): StudySession {
        val pinnedSource = LearningResponseMapper.source(response.obj("source")).let { if (it == StudySource() && fallback != null) fallback else it }
        val refs = response.list("plannedWords").map { it.asMap() }
        val content = if (srs) null else source(pinnedSource)
        val words = refs.map { ref ->
            val id = ref.string("wordId"); val version = ref.integer("wordVersion")
            content?.words?.firstOrNull { it.id == id && it.version == version } ?: hydrate(ref, content?.words?.firstOrNull { it.id == id }?.releaseId)
        }
        val sessionId = response.string("id")
        if (sessionId.isEmpty() || words.isEmpty()) throw LearningException("INVALID_RESPONSE", "Study receipt is missing its session or planned words")
        return StudySession(sessionId, srs, pinnedSource, words)
    }
    override suspend fun start(source: StudySource, mode: String, wordId: String?, commandId: String): StudySession {
        val payload = buildMap { put("source", LearningResponseMapper.sourcePayload(source)); put("startMode", mode); wordId?.let { put("startWordId", it) } }
        return command(commandId, "startStudy", payload) { studyFrom(it, false, source) }
    }
    override suspend fun startReview(commandId: String): StudySession {
        return command(commandId, "startReview", emptyMap()) { studyFrom(it, true) }
    }
    override suspend fun ratingContext(sessionId: String, wordId: String): RatingContext {
        val response = call("getRatingContext", mapOf("sessionId" to sessionId, "wordId" to wordId))
        return RatingContext(response.integer("memoryVersion"), (response["placeVersion"] as? Number)?.toInt(), (response["planVersion"] as? Number)?.toInt(), response.string("cycleId").ifEmpty { null }, (response["membershipVersion"] as? Number)?.toInt())
    }
    override suspend fun rate(request: RatingRequest): RatingReceipt {
        val dto = SaveRatingRequestDto.from(request)
        return command(dto.eventId, "saveRating", dto.commandPayload(), commandField = "eventId") { SaveRatingReceiptDto.toDomain(it) }
    }
    override suspend fun end(sessionId: String, commandId: String): StudyResult = command(commandId, "endStudy", mapOf("sessionId" to sessionId)) { response ->
        val ratings = response.list("ratings").map { it.asMap() }
        StudyResult(response.string("sessionId", sessionId), response.integer("plannedCardCount"), response.integer("ratedCount"), response.integer("rememberedCount"), response.integer("notRememberedCount"), response.integer("unratedCount"), ratings.filter { it.string("choice") == "NOT_REMEMBERED" }.map { it.string("wordId") })
    }
}
