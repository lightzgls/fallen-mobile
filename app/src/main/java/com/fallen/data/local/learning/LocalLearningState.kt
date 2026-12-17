package com.fallen.data.local.learning

import com.fallen.domain.model.*
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.VocabularyChange
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** JSON encoding for individual SQLite records and command results. */
internal object LocalLearningCodec {
    fun encode(state: LocalLearningState): String = JSONObject().apply {
        put("serial", state.serial)
        state.lastStudyTopicId?.let { put("lastStudyTopicId", it) }
        put("deckSources", map(state.deckSources) { content -> JSONObject().put("source", source(content.source)).put("words", JSONArray().apply { content.words.forEach { put(word(it)) } }) })
        put("rememberedDays", map(state.rememberedDays) { it })
        put("activityDays", map(state.activityDays) { it })
        put("words", map(state.words) { word(it) })
        put("originals", map(state.originals) { entry(it) })
        put("memberships", map(state.memberships) { membership ->
            JSONObject()
                .put("active", membership.active)
                .put("version", membership.version)
                .put("origin", membership.origin)
                .put("savedAt", membership.savedAt)
        })
        put("plans", map(state.plans) { plan(it) })
        put("sessions", map(state.sessions) { session(it) })
        put("memories", map(state.memories) { it })
        put("places", map(state.places) { it ?: JSONObject.NULL })
        put("placeVersions", map(state.placeVersions) { it })
        put("receipts", map(state.receipts) { receipt ->
            JSONObject()
                .put("kind", receipt.kind)
                .put("payload", receipt.payload)
                .put("result", receipt.result)
        })
        put("offlineTopics", map(state.offlineTopics, ::offlineTopic))
        put("topicMemories", map(state.topicMemories) { memory ->
            JSONObject().put("topicId", memory.topicId).put("releaseId", memory.releaseId)
                .put("learnedAt", memory.learnedAt).put("lastReviewDay", memory.lastReviewDay)
        })
        put("pendingTopicStudy", map(state.pendingTopicStudy) { event ->
            JSONObject()
                .put("topicId", event.topicId)
                .put("releaseId", event.releaseId)
                .put("meaningId", event.meaningId)
                .put("occurredAt", event.occurredAt)
                .put("outcome", event.outcome)
        })
        put("cloudMemberships", map(state.cloudMemberships) { it })
        put("pendingVocabulary", map(state.pendingVocabulary) { change ->
            JSONObject().put("commandId", change.commandId).put("saved", change.saved)
        })
    }.toString()

    fun decode(json: String?): LocalLearningState {
        val state = LocalLearningState()
        if (json == null) return state
        val source = JSONObject(json)
        state.serial = source.optLong("serial")
        state.lastStudyTopicId = source.optString("lastStudyTopicId").takeIf(String::isNotBlank)
        values(source.optJSONObject("deckSources")) { key, value ->
            val obj = value as JSONObject
            val words = mutableListOf<Word>()
            array(obj.optJSONArray("words")) { words += readWord(it) }
            state.deckSources[key] = SourceContent(readSource(obj.getJSONObject("source")), words)
        }
        values(source.optJSONObject("rememberedDays")) { key, value -> state.rememberedDays[key] = value as String }
        values(source.optJSONObject("activityDays")) { key, value -> state.activityDays[key] = (value as Number).toInt() }
        values(source.optJSONObject("words")) { key, value ->
            state.words[key] = readWord(value as JSONObject)
        }
        values(source.optJSONObject("originals")) { key, value ->
            state.originals[key] = readEntry(value as JSONObject)
        }
        values(source.optJSONObject("memberships")) { key, value ->
            val obj = value as JSONObject
            state.memberships[key] = Membership(
                active = obj.getBoolean("active"),
                version = obj.getInt("version"),
                origin = obj.optString("origin"),
                savedAt = obj.optLong("savedAt"),
            )
        }
        values(source.optJSONObject("plans")) { key, value ->
            state.plans[key] = readPlan(value as JSONObject)
        }
        values(source.optJSONObject("sessions")) { key, value ->
            state.sessions[key] = readSession(value as JSONObject)
        }
        values(source.optJSONObject("memories")) { key, value ->
            state.memories[key] = (value as Number).toInt()
        }
        values(source.optJSONObject("places")) { key, value ->
            state.places[key] = if (value == JSONObject.NULL) null else value as String
        }
        values(source.optJSONObject("placeVersions")) { key, value ->
            state.placeVersions[key] = (value as Number).toInt()
        }
        values(source.optJSONObject("receipts")) { key, value ->
            val obj = value as JSONObject
            state.receipts[key] = CommandReceipt(
                kind = obj.getString("kind"),
                payload = obj.getString("payload"),
                result = obj.getString("result"),
            )
        }
        values(source.optJSONObject("cloudMemberships")) { key, value ->
            state.cloudMemberships[key] = (value as Number).toInt()
        }
        values(source.optJSONObject("pendingVocabulary")) { key, value ->
            val obj = value as JSONObject
            state.pendingVocabulary[key] = VocabularyChange(key, obj.getString("commandId"), obj.getBoolean("saved"))
        }
        values(source.optJSONObject("offlineTopics")) { key, value -> state.offlineTopics[key] = readOfflineTopic(value as JSONObject) }
        values(source.optJSONObject("topicMemories")) { meaningId, value ->
            val row = value as JSONObject
            state.topicMemories[meaningId] = TopicMemory(
                row.getString("topicId"), row.getString("releaseId"), row.getString("learnedAt"),
                row.optString("lastReviewDay").takeIf(String::isNotBlank),
            )
        }
        values(source.optJSONObject("pendingTopicStudy")) { commandId, value ->
            val event = value as JSONObject
            state.pendingTopicStudy[commandId] = TopicStudyEvent(
                commandId, event.getString("topicId"), event.getString("releaseId"),
                event.getString("meaningId"), event.getString("occurredAt"), event.optString("outcome", "LEARNED"),
            )
        }
        return state
    }

    private fun offlineTopic(value: OfflineTopic) = JSONObject().apply {
        value.pack?.let { pack ->
            put("pack", JSONObject()
                .put("releaseId", pack.releaseId)
                .put("cachedAtMillis", pack.cachedAtMillis)
                .put("includesHarder", pack.includesHarder)
                .put("recentSearchOrder", JSONArray(pack.recentSearchOrder))
                .put("indexedMeaningCount", pack.indexedMeaningCount)
                .put("candidates", JSONArray().apply {
                    pack.candidates.forEach { candidate ->
                        put(JSONObject().put("word", word(candidate.word))
                            .put("scores", JSONObject(candidate.scores)).put("level", candidate.level.name))
                    }
                }))
        }
        put("words", JSONArray().apply { value.words.forEach { put(word(it)) } })
        put("learned", JSONArray(value.learned.toList()))
        put("pending", JSONArray(value.pending.toList()))
        put("hasSyncedCollection", value.hasSyncedCollection)
        put("levels", JSONObject(value.levels.mapValues { it.value.name }))
        put("recalls", JSONArray().apply {
            value.recalls.forEach { recall ->
                put(JSONObject().put("meaningId", recall.meaningId).put("level", recall.level.name)
                    .put("day", recall.day.toString()).put("remembered", recall.remembered))
            }
        })
    }

    private fun readOfflineTopic(source: JSONObject): OfflineTopic {
        val pack = source.optJSONObject("pack")?.let { row ->
            val candidates = buildList {
                array(row.optJSONArray("candidates")) { item ->
                    val scores = item.getJSONObject("scores")
                    add(OfflineTopicCandidate(readWord(item.getJSONObject("word")),
                        scores.keys().asSequence().associateWith(scores::getDouble),
                        TopicLevel.parse(item.optString("level")) ?: TopicLevel.A1))
                }
            }
            val order = row.optJSONArray("recentSearchOrder")
            OfflineTopicPack(
                row.getString("releaseId"), row.getLong("cachedAtMillis"), candidates,
                row.optBoolean("includesHarder"),
                order?.let { ids -> List(ids.length()) { ids.getString(it) } }.orEmpty(),
                row.optInt("indexedMeaningCount"),
            )
        }
        val words = buildList { array(source.optJSONArray("words")) { add(readWord(it)) } }
        fun ids(field: String) = source.getJSONArray(field).let { array ->
            List(array.length()) { array.getString(it) }.toSet()
        }
        val recalls = buildList {
            array(source.optJSONArray("recalls")) { row ->
                val level = TopicLevel.parse(row.getString("level")) ?: return@array
                add(TopicRecall(row.getString("meaningId"), level, LocalDate.parse(row.getString("day")), row.getBoolean("remembered")))
            }
        }
        val levels = buildMap<String, TopicLevel> {
            val stored = source.optJSONObject("levels") ?: return@buildMap
            for (id in stored.keys()) {
                TopicLevel.parse(stored.optString(id))?.let { put(id, it) }
            }
        }
        return OfflineTopic(pack, words, ids("learned"), ids("pending"), source.optBoolean("hasSyncedCollection"), recalls, levels)
    }

    private fun <T> map(source: Map<String, T>, encode: (T) -> Any): JSONObject = JSONObject().apply {
        source.forEach { (key, value) ->
            put(key, encode(value))
        }
    }
    private fun values(source: JSONObject?, consume: (String, Any) -> Unit) {
        if (source == null) return
        source.keys().forEach { key ->
            consume(key, source.get(key))
        }
    }
    private fun array(source: JSONArray?, consume: (JSONObject) -> Unit) {
        if (source != null) {
            for (index in 0 until source.length()) {
                consume(source.getJSONObject(index))
            }
        }
    }
    fun word(value: Word): JSONObject = JSONObject().apply {
        put("id", value.id)
        put("version", value.version)
        put("spelling", value.spelling)
        put("phonetic", value.phonetic)
        put("releaseId", value.releaseId ?: JSONObject.NULL)
        put("image", value.image ?: JSONObject.NULL)
        put("speechText", value.speechText)
        put("englishMeanings", wordMeanings(value.englishMeanings))
        put("forms", JSONArray().apply { value.forms.forEach { put(JSONObject().put("label", it.label).put("spelling", it.spelling).put("phonetic", it.phonetic)) } })
        put("usageNotes", JSONArray(value.usageNotes))
        put("references", JSONArray(value.references))
        put("supplements", JSONArray().apply {
            value.supplements.forEach { put(JSONObject().put("title", it.title).put("text", it.text)) }
        })
        put("related", JSONObject().apply {
            value.related.forEach { (type, groups) ->
                put(type.name, JSONArray().apply {
                    groups.forEach { group -> put(JSONObject().put("label", group.label).put("text", group.text)) }
                })
            }
        })
        put("meanings", wordMeanings(value.meanings))
    }

    private fun wordMeanings(meanings: List<Meaning>) = JSONArray().apply {
            meanings.forEach { meaning ->
                put(JSONObject().apply {
                    put("id", meaning.id)
                    put("partOfSpeech", meaning.partOfSpeech)
                    put("text", meaning.text)
                    put("example", meaning.example)
                    put("translation", meaning.translation)
                    put("image", meaning.image ?: JSONObject.NULL)
                    put("englishGlosses", JSONArray(meaning.englishGlosses))
                    put("examples", JSONArray().apply {
                        meaning.examples.forEach { put(JSONObject().put("text", it.text).put("translation", it.translation)) }
                    })
                })
            }
    }

    private fun readMeanings(source: JSONArray?): List<Meaning> {
        val meanings = mutableListOf<Meaning>()
        array(source) { meaning ->
            meanings += Meaning(
                id = meaning.getString("id"),
                partOfSpeech = meaning.optString("partOfSpeech"),
                text = meaning.getString("text"),
                example = meaning.optString("example"),
                translation = meaning.optString("translation"),
                image = nullableString(meaning, "image"),
                examples = buildList {
                    array(meaning.optJSONArray("examples")) { add(MeaningExample(it.optString("text"), it.optString("translation"))) }
                },
                englishGlosses = strings(meaning.optJSONArray("englishGlosses")),
            )
        }
        return meanings
    }

    private fun strings(source: JSONArray?) = if (source == null) emptyList() else (0 until source.length()).map { source.getString(it) }

    fun readWord(obj: JSONObject): Word {
        return Word(
            id = obj.getString("id"),
            version = obj.getInt("version"),
            spelling = obj.getString("spelling"),
            phonetic = obj.optString("phonetic"),
            meanings = readMeanings(obj.optJSONArray("meanings")),
            englishMeanings = readMeanings(obj.optJSONArray("englishMeanings")),
            forms = buildList { array(obj.optJSONArray("forms")) { add(WordForm(it.getString("label"), it.getString("spelling"), it.optString("phonetic"))) } },
            usageNotes = strings(obj.optJSONArray("usageNotes")),
            references = strings(obj.optJSONArray("references")),
            releaseId = nullableString(obj, "releaseId"),
            image = nullableString(obj, "image"),
            speechText = obj.optString("speechText", obj.getString("spelling")),
            supplements = buildList {
                array(obj.optJSONArray("supplements")) { add(DictionarySection(it.optString("title"), it.optString("text"))) }
            },
            related = buildMap {
                ConnectionType.entries.forEach { type ->
                    val groups = mutableListOf<RelatedWordGroup>()
                    array(obj.optJSONObject("related")?.optJSONArray(type.name)) { group ->
                        val text = group.optString("text")
                        if (text.isNotBlank()) groups += RelatedWordGroup(group.optString("label"), text)
                    }
                    if (groups.isNotEmpty()) put(type, groups)
                }
            },
        )
    }

    fun entry(value: LocalDictionaryEntry): JSONObject = JSONObject().apply {
        put("direction", value.direction.name)
        put("headword", value.headword)
        put("phonetic", value.phonetic)
        put("shortMeaning", value.shortMeaning)
        put("entryHtml", value.entryHtml)
        put("entryText", value.entryText)
        value.formattedWord?.let { put("formattedWord", word(it)) }
    }

    fun readEntry(obj: JSONObject) = LocalDictionaryEntry(
        direction = DictionaryDirection.valueOf(obj.getString("direction")),
        headword = obj.getString("headword"),
        formattedWord = obj.optJSONObject("formattedWord")?.let(::readWord),
        phonetic = obj.optString("phonetic"),
        shortMeaning = obj.optString("shortMeaning"),
        entryHtml = obj.optString("entryHtml"),
        entryText = obj.optString("entryText"),
    )

    fun plan(value: ReviewPlan): JSONObject = JSONObject().apply {
        put("level", value.level)
        put("due", value.due)
        put("version", value.version)
        put("cycle", value.cycle)
    }

    fun readPlan(obj: JSONObject) = ReviewPlan(
        level = obj.getInt("level"),
        due = obj.getString("due"),
        version = obj.getInt("version"),
        cycle = obj.getString("cycle"),
    )

    fun source(value: StudySource): JSONObject = JSONObject().apply {
        put("deckId", value.deckId ?: JSONObject.NULL)
        put("revisionId", value.revisionId ?: JSONObject.NULL)
    }

    fun readSource(obj: JSONObject) = StudySource(
        deckId = nullableString(obj, "deckId"),
        revisionId = nullableString(obj, "revisionId"),
    )
    fun session(value: LocalSession): JSONObject = JSONObject().apply {
        put("id", value.id)
        put("srs", value.srs)
        put("source", source(value.source))
        put("index", value.index)
        put("remembered", value.remembered)
        put("forgotten", value.forgotten)
        put("ended", value.ended)
        put("forgottenIds", JSONArray(value.forgottenIds))
        put("items", JSONArray().apply {
            value.items.forEach { item ->
                put(JSONObject().apply {
                    put("word", word(item.word))
                    put("plan", item.plan?.let(::plan) ?: JSONObject.NULL)
                    put("membershipVersion", item.membershipVersion)
                    put("rated", item.rated)
                })
            }
        })
    }

    fun readSession(obj: JSONObject): LocalSession {
        val items = mutableListOf<SessionItem>()
        array(obj.getJSONArray("items")) { item ->
            items += SessionItem(
                word = readWord(item.getJSONObject("word")),
                plan = item.optJSONObject("plan")?.let(::readPlan),
                membershipVersion = item.optInt("membershipVersion"),
                rated = item.optBoolean("rated"),
            )
        }
        val forgottenIds = mutableListOf<String>()
        val forgottenArray = obj.optJSONArray("forgottenIds") ?: JSONArray()
        for (index in 0 until forgottenArray.length()) {
            forgottenIds += forgottenArray.getString(index)
        }
        return LocalSession(
            id = obj.getString("id"),
            srs = obj.getBoolean("srs"),
            source = readSource(obj.getJSONObject("source")),
            items = items,
            index = obj.optInt("index"),
            remembered = obj.optInt("remembered"),
            forgotten = obj.optInt("forgotten"),
            ended = obj.optBoolean("ended"),
            forgottenIds = forgottenIds,
        )
    }

    fun saved(value: SavedWord): JSONObject = JSONObject().apply {
        put("wordId", value.wordId)
        put("membershipVersion", value.membershipVersion)
        put("word", value.word?.let(::word) ?: JSONObject.NULL)
        put("available", value.available)
    }

    fun readSaved(obj: JSONObject) = SavedWord(
        wordId = obj.getString("wordId"),
        membershipVersion = obj.getInt("membershipVersion"),
        word = obj.optJSONObject("word")?.let(::readWord),
        available = obj.optBoolean("available", true),
    )

    fun rating(value: RatingReceipt): JSONObject = JSONObject().apply {
        put("completed", value.completed)
        put("nextWordId", value.nextWordId ?: JSONObject.NULL)
    }

    fun readRating(obj: JSONObject) = RatingReceipt(
        completed = obj.getBoolean("completed"),
        nextWordId = nullableString(obj, "nextWordId"),
    )

    fun result(value: StudyResult): JSONObject = JSONObject().apply {
        put("sessionId", value.sessionId)
        put("planned", value.planned)
        put("rated", value.rated)
        put("remembered", value.remembered)
        put("notRemembered", value.notRemembered)
        put("unrated", value.unrated)
        put("forgottenWordIds", JSONArray(value.forgottenWordIds))
    }

    fun readResult(obj: JSONObject): StudyResult {
        val forgotten = mutableListOf<String>()
        val forgottenArray = obj.getJSONArray("forgottenWordIds")
        for (index in 0 until forgottenArray.length()) {
            forgotten += forgottenArray.getString(index)
        }
        return StudyResult(
            sessionId = obj.getString("sessionId"),
            planned = obj.getInt("planned"),
            rated = obj.getInt("rated"),
            remembered = obj.getInt("remembered"),
            notRemembered = obj.getInt("notRemembered"),
            unrated = obj.getInt("unrated"),
            forgottenWordIds = forgotten,
        )
    }

    private fun nullableString(obj: JSONObject, key: String): String? =
        if (obj.isNull(key)) null else obj.optString(key).takeIf { it.isNotEmpty() }
}
