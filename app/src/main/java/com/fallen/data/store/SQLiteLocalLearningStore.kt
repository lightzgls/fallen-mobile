package com.fallen.data.store

import android.content.Context
import android.text.Html
import com.fallen.core.errors.LearningException
import com.fallen.data.local.learning.*
import com.fallen.domain.model.*
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.LocalLearningStore
import com.fallen.domain.port.VocabularyChange
import com.fallen.domain.port.RemoteMembership
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import org.json.JSONObject
import org.json.JSONArray

/** Persistent, offline learning for bundled dictionary entries. */
class SQLiteLocalLearningStore(
    context: Context,
    owner: String,
    private val clock: () -> Instant = Instant::now,
    private val today: () -> LocalDate = { LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) },
) : LocalLearningStore {
    override val isDemo: Boolean = false
    private val owner = owner.trim().also { require(it.isNotEmpty()) { "Owner is required" } }
    private val database = LocalLearningDatabase(context)

    internal suspend fun cacheDeck(content: SourceContent) = database.transaction(owner) { state ->
        require(content.source.deckId != null && content.source.revisionId != null)
        state.deckSources[positionKey(content.source)] = content
        content.words.forEach { word ->
            if ((state.words[word.id]?.version ?: 0) <= word.version) state.words[word.id] = word
        }
    }

    internal suspend fun hasDeck(source: StudySource): Boolean = database.contains(owner, "deckSources", positionKey(source))

    internal suspend fun deckPosition(source: StudySource): Pair<Boolean, String?> = database.read(owner, "places") {
        val key = positionKey(source)
        (key in it.places) to it.places[key]
    }

    internal suspend fun learnedCount(): Int = database.read(owner, "rememberedDays") { it.rememberedDays.size }
    override suspend fun rememberedHistory(): Map<String, String> = database.read(owner, "rememberedDays") { it.rememberedDays.toMap() }

    internal suspend fun guestProgress(): JSONObject = database.transaction(owner, persist = false) { state ->
        JSONObject().put("remembered", JSONArray().apply {
            state.rememberedDays.filterKeys { !it.startsWith("local:") }.forEach { (id, day) -> put(JSONObject().put("wordId", id).put("day", day)) }
        }).put("positions", JSONArray().apply {
            state.deckSources.forEach { (key, content) ->
                if (key in state.places) put(JSONObject().put("wordSetId", content.source.deckId).put("revisionId", content.source.revisionId)
                    .put("nextWordId", state.places[key] ?: JSONObject.NULL).put("completed", state.places[key] == null))
            }
        })
    }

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
            formattedWord = entry.formattedWord ?: previous.formattedWord,
        )
        val old = state.words[id]
        if (previous == merged && old != null) return@transaction old
        val content = merged.entryText.trim().ifEmpty {
            Html.fromHtml(merged.entryHtml, Html.FROM_HTML_MODE_COMPACT).toString().trim()
        }.ifEmpty { merged.shortMeaning.trim()
        }.ifEmpty { headword }
        val word = merged.formattedWord?.copy(id = id, version = (old?.version ?: 0) + 1) ?: Word(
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

    override suspend fun adoptGuestVocabulary() {
        if (owner == "guest" || owner == "demo") return
        adoptGuestVocabularyFrom("guest")
    }

    internal suspend fun adoptGuestVocabularyFrom(guestOwner: String) {
        require(guestOwner != owner)
        database.transfer(guestOwner, owner) { guest, account ->
            guest.words.forEach { (id, word) ->
                if ((account.words[id]?.version ?: 0) <= word.version) account.words[id] = word
            }
            guest.deckSources.forEach { (key, content) ->
                if (key !in account.places) {
                    account.deckSources[key] = content
                    if (key in guest.places) account.places[key] = guest.places[key]
                    account.placeVersions[key] = (account.placeVersions[key] ?: 0) + 1
                }
            }
            guest.rememberedDays.forEach { (id, day) -> account.rememberedDays.putIfAbsent(id, day) }
            guest.activityDays.forEach { (day, count) -> account.activityDays[day] = (account.activityDays[day] ?: 0) + count }
            guest.memories.forEach { (id, version) -> account.memories[id] = maxOf(version, account.memories[id] ?: 0) }
            for ((id, membership) in guest.memberships) {
                val word = guest.words[id] ?: continue
                if (!membership.active) continue
                val existing = account.memberships[id]
                if (existing?.active != true) {
                    account.memberships[id] = Membership(true, (existing?.version ?: 0) + 1, membership.origin, membership.savedAt)
                    enqueue(account, id, UUID.randomUUID().toString(), true)
                }
                if (word.version >= (account.words[id]?.version ?: 0)) account.words[id] = word
                guest.originals[id]?.let { account.originals.putIfAbsent(id, it) }
                mergeProgress(guest, id, account, id)
                membership.active = false
                membership.version++
                guest.plans.remove(id)
                guest.pendingVocabulary.remove(id)
            }
            guest.deckSources.clear()
            guest.rememberedDays.clear()
            guest.activityDays.clear()
            guest.memories.clear()
            guest.places.clear()
            guest.placeVersions.clear()
        }
    }

    override suspend fun legacySavedEntries() = database.transaction(owner, persist = false) { state ->
        state.originals.entries.mapNotNull { (id, entry) ->
            (id to entry).takeIf { state.memberships[id]?.active == true }
        }
    }

    override suspend fun migrateLegacy(id: String, word: Word) {
        database.transaction(owner) { state ->
            val old = state.memberships[id]?.takeIf { id.startsWith("local:") && it.active } ?: return@transaction
            val current = state.memberships[word.id]
            if (current?.active != true && state.pendingVocabulary[word.id]?.saved != false) {
                state.memberships[word.id] = Membership(true, (current?.version ?: 0) + 1, old.origin, old.savedAt)
                enqueue(state, word.id, UUID.randomUUID().toString(), true)
            }
            if (state.memberships[word.id]?.active == true) mergeProgress(state, id, state, word.id)
            state.plans.remove(id)
            state.rememberedDays.remove(id)
            state.words[word.id] = word
            old.active = false
            old.version++
        }
    }

    private fun mergeProgress(from: LocalLearningState, oldId: String, to: LocalLearningState, newId: String) {
        from.plans[oldId]?.let { plan ->
            val current = to.plans[newId]
            if (current == null || plan.level > current.level || (plan.level == current.level && plan.version > current.version)) {
                to.plans[newId] = plan.copy(cycle = to.nextId("local-cycle"))
            }
        }
        from.memories[oldId]?.let { memory -> to.memories[newId] = maxOf(memory, to.memories[newId] ?: 0) }
        from.rememberedDays[oldId]?.let { day -> to.rememberedDays.putIfAbsent(newId, day) }
        if (from.places[placeKey] == oldId && (from === to || to.places[placeKey] == null)) {
            to.places[placeKey] = newId
            to.placeVersions[placeKey] = (to.placeVersions[placeKey] ?: 0) + 1
        }
    }

    internal suspend fun lastStudyTopicId(): String? =
        database.read(owner, "meta") { it.lastStudyTopicId }
            ?: database.read(owner, "sessions", "sessionItems") { state ->
                state.sessions.values.filter { it.source.isTopic }
                    .maxByOrNull { it.id.substringAfterLast(':').toLongOrNull() ?: 0 }
                    ?.source?.deckId?.removePrefix("topic:")
            }

    internal suspend fun learnedTopicMeaningIds(): Set<String> =
        database.read(owner, "topicMemories") { it.topicMemories.keys.toSet() }

    internal suspend fun offlineTopic(topicId: String): OfflineTopic? =
        database.read(owner, "offlineTopics") { it.offlineTopics[topicId] }

    internal suspend fun pendingOfflineTopicIds(): List<String> =
        database.read(owner, "offlineTopics") { state ->
            state.offlineTopics.filterValues { it.pending.isNotEmpty() }.keys.toList()
        }

    internal suspend fun updateOfflineTopic(topicId: String, update: (OfflineTopic) -> OfflineTopic): OfflineTopic =
        database.transaction(owner) { state ->
            update(state.offlineTopics[topicId] ?: OfflineTopic()).also { state.offlineTopics[topicId] = it }
        }

    internal suspend fun mergeTopicMemories(items: Map<String, TopicMemory>) {
        if (items.isEmpty()) return
        database.transaction(owner) { state ->
            for ((meaningId, remote) in items) {
                val local = state.topicMemories[meaningId]
                state.topicMemories[meaningId] = if (local == null) remote else local.copy(
                    learnedAt = minOf(Instant.parse(local.learnedAt), Instant.parse(remote.learnedAt)).toString(),
                    lastReviewDay = listOfNotNull(local.lastReviewDay, remote.lastReviewDay).maxOrNull(),
                )
            }
        }
    }

    internal suspend fun pendingTopicStudy(): List<TopicStudyEvent> =
        database.read(owner, "pendingTopicStudy") { state ->
            state.pendingTopicStudy.values.sortedBy { Instant.parse(it.occurredAt) }
        }

    internal suspend fun acknowledgeTopicStudy(commandIds: List<String>) {
        database.transaction(owner) { state -> commandIds.forEach(state.pendingTopicStudy::remove) }
    }

    override suspend fun pendingVocabulary() = database.read(owner, "pendingVocabulary") { it.pendingVocabulary.values.toList() }

    override suspend fun acknowledge(change: VocabularyChange, remoteVersion: Int?) {
        database.transaction(owner) { state ->
            if (state.pendingVocabulary[change.id]?.commandId == change.commandId) state.pendingVocabulary.remove(change.id)
            if (remoteVersion == null) state.cloudMemberships.remove(change.id)
            else state.cloudMemberships[change.id] = remoteVersion
        }
    }

    override suspend fun mergeVocabulary(items: List<RemoteMembership>) = database.transaction(owner) { state ->
        var changed = false
        for (item in items) {
            val id = item.id
            if (id in state.pendingVocabulary || item.version < (state.cloudMemberships[id] ?: 0)) continue
            state.cloudMemberships[id] = item.version
            val current = state.memberships[id]
            if (!item.active) {
                if (current?.active == true) {
                    current.active = false
                    current.version++
                    state.plans.remove(id)
                    changed = true
                }
                continue
            }
            item.word?.let { word ->
                val cached = state.words[id]
                if (word != cached && (cached?.version ?: 0) <= word.version) {
                    state.words[id] = word
                    changed = true
                }
            }
            val cloudPlan = item.plan?.let { ReviewPlan(it.level, it.due, it.version, it.cycle) }
            if (current?.active != true) {
                state.memberships[id] = Membership(true, (current?.version ?: 0) + 1, "DICTIONARY")
                state.plans[id] = cloudPlan ?: newPlan(state)
                changed = true
            } else if (cloudPlan != null && cloudPlan.version > 1 && state.plans[id]?.version == 1) {
                state.plans[id] = cloudPlan
                changed = true
            }
        }
        changed
    }

    override suspend fun cacheVocabularyWords(words: List<Word>) {
        database.transaction(owner) { state ->
            for (word in words) {
                if (state.memberships[word.id]?.active == true && (state.words[word.id]?.version ?: 0) <= word.version) {
                    state.words[word.id] = word
                }
            }
        }
    }

    private fun enqueue(state: LocalLearningState, id: String, commandId: String, saved: Boolean) {
        if (!id.startsWith("local:")) state.pendingVocabulary[id] = VocabularyChange(id, commandId, saved)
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
        state.words[id] ?: throw LearningException("WORD_NOT_FOUND")
    }

    override suspend fun connections(word: Word, type: ConnectionType): List<Connection> = emptyList()
    override suspend fun decks(): List<Deck> = emptyList()

    override suspend fun source(source: StudySource): SourceContent = database.transaction(owner, persist = false) { state ->
        content(state, source)
    }

    override suspend fun saved(cursor: String?): SavedPage = database.read(owner, "memberships", "words", "plans") { state ->
        val ids = state.memberships.filterValues { it.active }.keys
            .sortedWith(compareByDescending<String> { state.memberships.getValue(it).savedAt }.thenBy { it })
        val offset = pageOffset(cursor)
        val items = ids.drop(offset).take(30).map { id ->
            SavedWord(id, state.memberships.getValue(id).version, state.words[id], state.words.containsKey(id), state.plans[id]?.level)
        }
        val nextCursor = if (offset + 30 < ids.size) (offset + 30).toString() else null
        SavedPage(items, nextCursor)
    }

    override suspend fun savedCount(): Int = database.read(owner, "memberships") { state ->
        state.memberships.values.count { it.active }
    }

    override suspend fun savedWord(wordId: String): SavedWord? =
        database.readItem(owner, wordId, "memberships", "words", "plans") { state ->
            val membership = state.memberships[wordId]?.takeIf { it.active } ?: return@readItem null
            val word = state.words[wordId]
            SavedWord(wordId, membership.version, word, available = word != null, reviewLevel = state.plans[wordId]?.level)
        }

    override suspend fun savedWordIds(): Set<String> = database.read(owner, "memberships") { state ->
        state.memberships.filterValues { it.active }.keys
    }

    internal suspend fun widgetWord(slot: Long): Word? = database.transaction(owner, persist = false) { state ->
        val words = state.memberships.keys.sorted().mapNotNull { id ->
            state.words[id]?.takeIf { state.memberships[id]?.active == true }
        }
        if (words.isEmpty()) null else words[Math.floorMod(slot, words.size.toLong()).toInt()]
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
            val known = if (word.id.startsWith("local:")) {
                val cached = state.words[word.id] ?: throw LearningException("WORD_NOT_FOUND")
                if (cached.version != word.version) throw LearningException("WORD_VERSION_INVALID")
                cached
            } else {
                val cached = state.words[word.id]
                (cached?.takeIf { it.version > word.version } ?: word).also { state.words[word.id] = it }
            }
            val membership = state.memberships[word.id]
            if (membership?.active == true) return@command SavedWord(word.id, membership.version, known)
            if (origin == "FLASHCARD" && studyId?.startsWith("local-session:") == true) {
                val inSession = studyId?.let(state.sessions::get)?.items?.any { it.word.id == word.id } == true
                if (!inSession) throw LearningException("VALIDATION_FAILED")
            }
            val newMembership = Membership(true, (membership?.version ?: 0) + 1, origin, System.currentTimeMillis())
            state.memberships[word.id] = newMembership
            state.plans[word.id] = newPlan(state)
            enqueue(state, known.id, commandId, true)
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
                removeMembership(state, saved, commandId)
            }
        }
    }

    override suspend fun removeCurrentReviewWord(sessionId: String, saved: SavedWord, commandId: String): StudySession =
        database.transaction(owner) { state ->
            val payload = JSONObject()
                .put("sessionId", sessionId)
                .put("wordId", saved.wordId)
                .put("membershipVersion", saved.membershipVersion)
                .toString()
            command(
                state, commandId, "removeCurrentReviewWord", payload,
                { sessionFromReceipt(state, it) }, { JSONObject().put("sessionId", it.id) },
            ) {
                val session = state.sessions[sessionId] ?: throw LearningException("NOT_FOUND")
                val currentIndex = session.items.indexOfFirst { !it.rated }
                val current = session.items.getOrNull(currentIndex)
                if (!session.srs || session.ended || current?.word?.id != saved.wordId ||
                    current.membershipVersion != saved.membershipVersion
                ) {
                    throw LearningException("CONFLICT")
                }
                removeMembership(state, saved, commandId)
                session.items.removeAt(currentIndex)
                view(session)
            }
        }

    private fun removeMembership(state: LocalLearningState, saved: SavedWord, commandId: String) {
        val membership = state.memberships[saved.wordId] ?: throw LearningException("NOT_FOUND")
        if (!membership.active || membership.version != saved.membershipVersion) throw LearningException("CONFLICT")
        membership.active = false
        membership.version++
        state.plans.remove(saved.wordId)
        enqueue(state, saved.wordId, commandId, false)
    }

    override suspend fun due(): DuePage = database.read(owner, "memberships", "plans", "words", action = ::due)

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
            val session = LocalSession(state.nextId("local-session"), false, source, items)
            state.sessions[session.id] = session
            val key = positionKey(source)
            state.places[key] = items.firstOrNull()?.word?.id
            state.placeVersions[key] = (state.placeVersions[key] ?: 0) + 1
            view(session)
        }
    }

    override suspend fun startTopic(topicId: String, releaseId: String, words: List<Word>): StudySession =
        database.transaction(owner) { state ->
            if (words.isEmpty()) throw LearningException("EMPTY_SOURCE")
            val source = StudySource("topic:$topicId", releaseId)
            state.lastStudyTopicId = topicId
            val items = words.map { word ->
                state.words.putIfAbsent(word.id, word)
                SessionItem(word, membershipVersion = state.memberships[word.id]?.version ?: 0)
            }.toMutableList()
            val session = LocalSession(state.nextId("local-session"), false, source, items)
            state.sessions[session.id] = session
            view(session)
        }

    override suspend fun appendTopicWords(sessionId: String, words: List<Word>): StudySession =
        database.transaction(owner) { state ->
            val session = state.sessions[sessionId] ?: throw LearningException("NOT_FOUND")
            if (!session.source.isTopic || session.ended) throw LearningException("CONFLICT")
            val knownMeanings = session.items.mapNotNullTo(mutableSetOf()) { it.word.meanings.singleOrNull()?.id }
            for (word in words) {
                val meaningId = word.meanings.singleOrNull()?.id ?: continue
                if (!knownMeanings.add(meaningId)) continue
                state.words.putIfAbsent(word.id, word)
                session.items += SessionItem(word, membershipVersion = state.memberships[word.id]?.version ?: 0)
            }
            view(session)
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
            val version = if (session.source.isTopic) session.index else state.placeVersions[positionKey(session.source)] ?: 0
            RatingContext(state.memories[wordId] ?: 0, placeVersion = version)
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
            val item = (if (session.source.isTopic) session.items.getOrNull(session.index)?.takeIf { it.word.id == request.wordId }
                else session.items.firstOrNull { it.word.id == request.wordId }) ?: throw LearningException("NOT_FOUND")
            if (session.ended || item.rated || (state.memories[request.wordId] ?: 0) != request.context.memoryVersion) {
                throw LearningException("CONFLICT")
            }
            val membership = state.memberships[request.wordId]
            if (session.srs) {
                if ((membership?.version ?: 0) != item.membershipVersion) throw LearningException("CONFLICT")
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
                val key = positionKey(session.source)
                val stalePlace = if (session.source.isTopic) request.context.placeVersion != session.index else
                    request.context.placeVersion != state.placeVersions[key] ||
                        state.places[key] != request.wordId || session.items.getOrNull(session.index) !== item
                if (stalePlace) throw LearningException("CONFLICT")
                session.index++
                if (!session.source.isTopic) {
                    state.places[key] = session.items.getOrNull(session.index)?.word?.id
                    state.placeVersions[key] = (state.placeVersions[key] ?: 0) + 1
                }
                if (request.choice == RatingChoice.NOT_REMEMBERED && membership?.active != true) {
                    state.memberships[request.wordId] = Membership(true, (membership?.version ?: 0) + 1, "FLASHCARD", System.currentTimeMillis())
                    state.plans[request.wordId] = newPlan(state)
                    enqueue(state, item.word.id, request.eventId, true)
                }
            }
            item.rated = true
            state.memories[request.wordId] = (state.memories[request.wordId] ?: 0) + 1
            val day = today().toString()
            state.activityDays[day] = (state.activityDays[day] ?: 0) + 1
            if (session.source.isTopic || session.srs) recordTopicRating(state, session, item.word, request, day)
            if (request.choice == RatingChoice.REMEMBERED) {
                state.rememberedDays.putIfAbsent(request.wordId, day)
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

    private fun recordTopicRating(
        state: LocalLearningState,
        session: LocalSession,
        word: Word,
        request: RatingRequest,
        day: String,
    ) {
        val meaningId = word.meanings.singleOrNull()?.id ?: return
        val now = clock()
        val remembered = request.choice == RatingChoice.REMEMBERED
        val previous = state.topicMemories[meaningId]
        val outcome: String
        val memory: TopicMemory
        if (previous == null) {
            if (!remembered) return
            val source = if (session.source.isTopic) session.source else state.sessions.values.lastOrNull { past ->
                past.source.isTopic && past.items.any { it.rated && it.word.meanings.singleOrNull()?.id == meaningId }
            }?.source ?: return
            val topicId = source.deckId.orEmpty().removePrefix("topic:")
            val releaseId = word.releaseId ?: source.revisionId ?: return
            memory = TopicMemory(topicId, releaseId, now.toString())
            outcome = "LEARNED"
        } else {
            if (previous.lastReviewDay?.let { it >= day } == true ||
                now < Instant.parse(previous.learnedAt).plus(Duration.ofDays(1))
            ) return
            memory = previous.copy(lastReviewDay = day)
            outcome = request.choice.name
        }
        state.topicMemories[meaningId] = memory
        state.offlineTopics.toMap().forEach { (topicId, offline) ->
            val level = offline.levels[meaningId]
                ?: offline.pack?.candidates?.firstOrNull { it.word.meanings.singleOrNull()?.id == meaningId }?.level
            if (level != null || offline.words.any { it.meanings.singleOrNull()?.id == meaningId }) {
                val recalls = if (outcome != "LEARNED" && level != null) {
                    mergeTopicRecalls(offline.recalls, listOf(TopicRecall(meaningId, level, LocalDate.parse(day), remembered)))
                } else offline.recalls
                state.offlineTopics[topicId] = offline.copy(learned = offline.learned + meaningId, recalls = recalls)
            }
        }
        if (owner != "guest") {
            state.pendingTopicStudy[request.eventId] = TopicStudyEvent(
                request.eventId, memory.topicId, memory.releaseId, meaningId, now.toString(), outcome,
            )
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
        if (source.deckId != null) {
            val key = positionKey(source)
            val cached = state.deckSources[key] ?: throw LearningException("DECK_NOT_FOUND")
            return cached.copy(nextWordId = state.places[key])
        }
        if (source.revisionId != null) throw LearningException("DECK_NOT_FOUND")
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

    private fun positionKey(source: StudySource) = if (source.deckId == null) placeKey else "deck:${source.deckId}:${source.revisionId}"
}
