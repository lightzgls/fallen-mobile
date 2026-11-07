package com.fallen.data.store

import android.content.Context
import android.text.Html
import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.*
import com.fallen.domain.model.*
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalLearningStore
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.json.JSONObject

/** Persistent, offline learning for bundled dictionary entries. */
class SQLiteLocalLearningStore(
    context: Context,
    owner: String,
    private val today: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) },
) : LocalLearningStore {
    override val isDemo: Boolean = false
    private val owner = owner.trim().also { require(it.isNotEmpty()) { "Owner is required" } }
    private val database = LocalLearningDatabase(context)

    override suspend fun importEntry(entry: LocalDictionaryEntry): Word = database.transaction(owner) { state ->
        val headword = entry.headword.trim()
        if (headword.isEmpty()) throw LearningException("VALIDATION_FAILED")
        val id = localId(entry)
        val previous = state.originals[id]
        val merged = if (previous == null) entry else entry.copy(
            phonetic = entry.phonetic.ifBlank { previous.phonetic },
            shortMeaning = entry.shortMeaning.ifBlank { previous.shortMeaning },
            entryHtml = entry.entryHtml.ifBlank { previous.entryHtml },
            entryText = entry.entryText.ifBlank { previous.entryText },
        )
        val old = state.words[id]
        if (previous == merged && old != null) return@transaction old
        val content = merged.entryText.trim().ifEmpty {
            Html.fromHtml(merged.entryHtml, Html.FROM_HTML_MODE_COMPACT).toString().trim()
        }.ifEmpty { merged.shortMeaning.trim()
        }.ifEmpty { headword }
        val word = Word(
            id = id,
            version = (old?.version ?: 0) + 1,
            spelling = headword,
            phonetic = merged.phonetic,
            meanings = listOf(Meaning("$id:meaning", "", content)),
            speechText = headword,
        )
        state.words[id] = word
        state.originals[id] = merged
        word
    }

    override suspend fun originalEntry(wordId: String): LocalDictionaryEntry? = database.transaction(owner, persist = false) { state ->
        state.originals[wordId]
    }

    override suspend fun search(query: String, cursor: String?, releaseId: String?): WordPage = database.transaction(owner, persist = false) { state ->
        checkRelease(releaseId)
        val text = query.trim()
        if (text.isEmpty()) throw LearningException("VALIDATION_FAILED")
        val matches = state.words.values.filter { word ->
            word.spelling.contains(text, true) || word.meanings.any { meaning ->
                meaning.text.contains(text, true)
            }
        }
        val offset = pageOffset(cursor)
        val nextCursor = if (offset + 20 < matches.size) (offset + 20).toString() else null
        WordPage(matches.drop(offset).take(20), nextCursor)
    }

    override suspend fun word(id: String, releaseId: String?): Word = database.transaction(owner, persist = false) { state ->
        checkRelease(releaseId)
        state.words[id] ?: throw LearningException("WORD_NOT_FOUND")
    }

    override suspend fun connections(word: Word, type: ConnectionType): List<Connection> = emptyList()
    override suspend fun decks(): List<Deck> = emptyList()

    override suspend fun source(source: StudySource): SourceContent = database.transaction(owner, persist = false) { state ->
        content(state, source)
    }

    override suspend fun saved(cursor: String?): SavedPage = database.transaction(owner, persist = false) { state ->
        val ids = state.memberships.filterValues { it.active }.keys.sorted()
        val offset = pageOffset(cursor)
        val items = ids.drop(offset).take(30).map { id ->
            SavedWord(id, state.memberships.getValue(id).version, state.words[id], state.words.containsKey(id))
        }
        val nextCursor = if (offset + 30 < ids.size) (offset + 30).toString() else null
        SavedPage(items, nextCursor)
    }

    override suspend fun savedCount(): Int = database.transaction(owner, persist = false) { state ->
        state.memberships.values.count { it.active }
    }

    override suspend fun save(
        word: Word,
        commandId: String,
        origin: String,
        studyId: String?,
    ): SavedWord = database.transaction(owner) { state ->
        val payload = JSONObject().apply {
            put("id", word.id)
            put("version", word.version)
            put("origin", origin)
            put("studyId", studyId)
            put("releaseId", word.releaseId)
        }.toString()
        command(state, commandId, "saveWord", payload, LocalLearningCodec::readSaved, LocalLearningCodec::saved) {
            val known = state.words[word.id] ?: throw LearningException("WORD_NOT_FOUND")
            if (known.version != word.version) throw LearningException("WORD_VERSION_INVALID")
            checkRelease(word.releaseId)
            val membership = state.memberships[word.id]
            if (membership?.active == true) return@command SavedWord(word.id, membership.version, known)
            if (origin == "FLASHCARD") {
                val inSession = studyId?.let(state.sessions::get)?.items?.any { it.word.id == word.id } == true
                if (!inSession) throw LearningException("VALIDATION_FAILED")
            }
            val newMembership = Membership(true, (membership?.version ?: 0) + 1, origin)
            state.memberships[word.id] = newMembership
            state.plans[word.id] = newPlan(state)
            SavedWord(word.id, newMembership.version, known)
        }
    }

    override suspend fun remove(saved: SavedWord, commandId: String) {
        database.transaction(owner) { state ->
            val payload = JSONObject()
                .put("wordId", saved.wordId)
                .put("membershipVersion", saved.membershipVersion)
                .toString()
            command(state, commandId, "removeWord", payload, { Unit }, { JSONObject() }) {
                val membership = state.memberships[saved.wordId] ?: throw LearningException("NOT_FOUND")
                if (!membership.active || membership.version != saved.membershipVersion) throw LearningException("CONFLICT")
                membership.active = false
                membership.version++
                state.plans.remove(saved.wordId)
                Unit
            }
        }
    }

    override suspend fun due(): DuePage = database.transaction(owner, persist = false) { state -> due(state) }

    override suspend fun start(
        source: StudySource,
        mode: String,
        wordId: String?,
        commandId: String,
    ): StudySession = database.transaction(owner) { state ->
        val payload = JSONObject().apply {
            put("deckId", source.deckId)
            put("revisionId", source.revisionId)
            put("mode", mode)
            put("wordId", wordId)
        }.toString()
        command(
            state, commandId, "startStudy", payload,
            decode = { receipt -> sessionFromReceipt(state, receipt) },
            encode = { result -> JSONObject().put("sessionId", result.id) },
        ) {
            val content = content(state, source)
            if (content.words.isEmpty()) throw LearningException("EMPTY_SOURCE")
            val index = when (mode) {
                "START_OVER" -> 0
                "FROM_WORD" -> content.words.indexOfFirst { it.id == wordId }
                    .takeIf { it >= 0 } ?: throw LearningException("CONFLICT")
                "CONTINUE" -> content.words.indexOfFirst { it.id == content.nextWordId }
                    .takeIf { it >= 0 } ?: 0
                else -> throw LearningException("VALIDATION_FAILED")
            }
            val items = content.words.drop(index).map { word ->
                SessionItem(word, membershipVersion = state.memberships[word.id]?.version ?: 0)
            }.toMutableList()
            val session = LocalSession(state.nextId("local-session"), false, StudySource(), items)
            state.sessions[session.id] = session
            state.places[placeKey] = items.firstOrNull()?.word?.id
            state.placeVersions[placeKey] = (state.placeVersions[placeKey] ?: 0) + 1
            view(session)
        }
    }

    override suspend fun startReview(commandId: String): StudySession = database.transaction(owner) { state ->
        command(
            state, commandId, "startReview", "{}",
            decode = { receipt -> sessionFromReceipt(state, receipt) },
            encode = { result -> JSONObject().put("sessionId", result.id) },
        ) {
            val dueWords = due(state).items
            if (dueWords.isEmpty()) throw LearningException("EMPTY_SOURCE")
            val items = dueWords.map { dueWord ->
                SessionItem(
                    word = dueWord.word,
                    plan = ReviewPlan(dueWord.level, dueWord.dueDate, dueWord.planVersion, dueWord.cycleId),
                    membershipVersion = dueWord.membershipVersion,
                )
            }.toMutableList()
            val session = LocalSession(state.nextId("local-session"), true, StudySource(), items)
            state.sessions[session.id] = session
            view(session)
        }
    }

    override suspend fun ratingContext(sessionId: String, wordId: String): RatingContext = database.transaction(owner, persist = false) { state ->
        val session = state.sessions[sessionId] ?: throw LearningException("NOT_FOUND")
        val item = session.items.firstOrNull { it.word.id == wordId } ?: throw LearningException("NOT_FOUND")
        if (session.srs) {
            val plan = item.plan ?: throw LearningException("CONFLICT")
            RatingContext(
                memoryVersion = state.memories[wordId] ?: 0,
                planVersion = plan.version,
                cycleId = plan.cycle,
                membershipVersion = item.membershipVersion,
            )
        } else {
            RatingContext(state.memories[wordId] ?: 0, placeVersion = state.placeVersions[placeKey] ?: 0)
        }
    }

    override suspend fun rate(request: RatingRequest): RatingReceipt = database.transaction(owner) { state ->
        val payload = JSONObject().apply {
            put("sessionId", request.sessionId)
            put("wordId", request.wordId)
            put("choice", request.choice.name)
            put("memoryVersion", request.context.memoryVersion)
            put("placeVersion", request.context.placeVersion)
            put("planVersion", request.context.planVersion)
            put("cycleId", request.context.cycleId)
            put("membershipVersion", request.context.membershipVersion)
        }.toString()
        command(state, request.eventId, "saveRating", payload, LocalLearningCodec::readRating, LocalLearningCodec::rating) {
            val session = state.sessions[request.sessionId] ?: throw LearningException("NOT_FOUND")
            val item = session.items.firstOrNull { it.word.id == request.wordId } ?: throw LearningException("NOT_FOUND")
            if (session.ended || item.rated || (state.memories[request.wordId] ?: 0) != request.context.memoryVersion) {
                throw LearningException("CONFLICT")
            }
            val membership = state.memberships[request.wordId]
            if ((membership?.version ?: 0) != item.membershipVersion) throw LearningException("CONFLICT")
            if (session.srs) {
                val pinned = item.plan ?: throw LearningException("CONFLICT")
                val current = state.plans[request.wordId] ?: throw LearningException("CONFLICT")
                val stalePlan = current.version != pinned.version || current.cycle != pinned.cycle
                val staleContext = current.version != request.context.planVersion ||
                    current.cycle != request.context.cycleId ||
                    request.context.membershipVersion != item.membershipVersion
                if (membership?.active != true || stalePlan || staleContext || current.due > today().toString()) {
                    throw LearningException("CONFLICT")
                }
                current.level = LocalReviewSchedule.nextLevel(current.level, request.choice)
                current.due = LocalReviewSchedule.dueDate(today(), current.level).toString()
                current.version++
            } else {
                val stalePlace = request.context.placeVersion != state.placeVersions[placeKey] ||
                    state.places[placeKey] != request.wordId ||
                    session.items.getOrNull(session.index) !== item
                if (stalePlace) throw LearningException("CONFLICT")
                session.index++
                state.places[placeKey] = session.items.getOrNull(session.index)?.word?.id
                state.placeVersions[placeKey] = (state.placeVersions[placeKey] ?: 0) + 1
                if (request.choice == RatingChoice.NOT_REMEMBERED && membership?.active != true) {
                    state.memberships[request.wordId] = Membership(true, (membership?.version ?: 0) + 1, "FLASHCARD")
                    state.plans[request.wordId] = newPlan(state)
                }
            }
            item.rated = true
            state.memories[request.wordId] = (state.memories[request.wordId] ?: 0) + 1
            if (request.choice == RatingChoice.REMEMBERED) {
                session.remembered++
            } else {
                session.forgotten++
                session.forgottenIds += request.wordId
            }
            val next = if (session.srs) {
                session.items.firstOrNull { !it.rated }?.word?.id
            } else {
                session.items.getOrNull(session.index)?.word?.id
            }
            RatingReceipt(session.items.all { it.rated }, next)
        }
    }

    override suspend fun end(sessionId: String, commandId: String): StudyResult = database.transaction(owner) { state ->
        val payload = JSONObject().put("sessionId", sessionId).toString()
        command(state, commandId, "endStudy", payload, LocalLearningCodec::readResult, LocalLearningCodec::result) {
            val session = state.sessions[sessionId] ?: throw LearningException("NOT_FOUND")
            session.ended = true
            StudyResult(
                sessionId = session.id,
                planned = session.items.size,
                rated = session.items.count { it.rated },
                remembered = session.remembered,
                notRemembered = session.forgotten,
                unrated = session.items.count { !it.rated },
                forgottenWordIds = session.forgottenIds.toList(),
            )
        }
    }

    private fun content(state: LocalLearningState, source: StudySource): SourceContent {
        if (source.deckId != null || source.revisionId != null) throw LearningException("DECK_NOT_FOUND")
        val words = state.memberships.filterValues { it.active }.keys.sorted().mapNotNull(state.words::get)
        return SourceContent(StudySource(), words, state.places[placeKey])
    }

    private fun due(state: LocalLearningState): DuePage {
        val day = today().toString()
        val items = state.plans.mapNotNull { (id, plan) ->
            val membership = state.memberships[id]
            if (plan.due > day || membership?.active != true) {
                null
            } else {
                state.words[id]?.let { word ->
                    DueWord(word, plan.due, plan.level, plan.version, plan.cycle, membership.version)
                }
            }
        }.sortedWith(compareBy({ it.dueDate }, { it.word.id }))
        return DuePage(items, day)
    }

    private fun view(session: LocalSession) = StudySession(
        id = session.id,
        srs = session.srs,
        source = session.source,
        words = session.items.map { it.word },
    )

    private fun sessionFromReceipt(state: LocalLearningState, receipt: JSONObject): StudySession {
        val session = state.sessions[receipt.getString("sessionId")] ?: throw LearningException("CONFLICT")
        return view(session)
    }

    private fun newPlan(state: LocalLearningState) = ReviewPlan(
        level = 1,
        due = LocalReviewSchedule.dueDate(today(), 1).toString(),
        version = 1,
        cycle = state.nextId("local-cycle"),
    )

    private fun <T> command(
        state: LocalLearningState,
        id: String,
        kind: String,
        payload: String,
        decode: (JSONObject) -> T,
        encode: (T) -> JSONObject,
        action: () -> T,
    ): T {
        if (id.isBlank()) throw LearningException("VALIDATION_FAILED")
        val previous = state.receipts[id]
        if (previous != null) {
            if (previous.kind != kind || previous.payload != payload) {
                throw LearningException("CONFLICT", "Command ID was already used with a different request")
            }
            return decode(JSONObject(previous.result))
        }
        val result = action()
        state.receipts[id] = CommandReceipt(kind, payload, encode(result).toString())
        return result
    }

    private fun checkRelease(releaseId: String?) {
        if (releaseId != null) throw LearningException("RELEASE_UNAVAILABLE")
    }
    private fun pageOffset(cursor: String?): Int = if (cursor == null) {
        0
    } else {
        cursor.toIntOrNull()?.takeIf { it >= 0 } ?: throw LearningException("VALIDATION_FAILED")
    }

    private fun localId(entry: LocalDictionaryEntry): String {
        val key = "${entry.direction.name}:${entry.headword.trim().lowercase(Locale.ROOT)}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return "local:" + bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private companion object { const val placeKey = "vocabulary" }
}
