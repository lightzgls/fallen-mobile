package com.fallen.data.local.learning

import com.fallen.domain.model.*
import com.fallen.domain.port.DictionaryDirection
import com.fallen.domain.port.LocalDictionaryEntry
import com.fallen.domain.port.VocabularyChange
import org.json.JSONArray
import org.json.JSONObject

/** JSON encoding for individual SQLite records and command results. */
internal object LocalLearningCodec {
    fun encode(state: LocalLearningState): String = JSONObject().apply {
        put("serial", state.serial)
        put("words", map(state.words) { word(it) })
        put("originals", map(state.originals) { entry(it) })
        put("memberships", map(state.memberships) { membership ->
            JSONObject()
                .put("active", membership.active)
                .put("version", membership.version)
                .put("origin", membership.origin)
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
        return state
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
        put("meanings", JSONArray().apply {
            value.meanings.forEach { meaning ->
                put(JSONObject().apply {
                    put("id", meaning.id)
                    put("partOfSpeech", meaning.partOfSpeech)
                    put("text", meaning.text)
                    put("example", meaning.example)
                    put("translation", meaning.translation)
                    put("image", meaning.image ?: JSONObject.NULL)
                })
            }
        })
    }

    fun readWord(obj: JSONObject): Word {
        val meanings = mutableListOf<Meaning>()
        array(obj.optJSONArray("meanings")) { meaning ->
            meanings += Meaning(
                id = meaning.getString("id"),
                partOfSpeech = meaning.optString("partOfSpeech"),
                text = meaning.getString("text"),
                example = meaning.optString("example"),
                translation = meaning.optString("translation"),
                image = nullableString(meaning, "image"),
            )
        }
        return Word(
            id = obj.getString("id"),
            version = obj.getInt("version"),
            spelling = obj.getString("spelling"),
            phonetic = obj.optString("phonetic"),
            meanings = meanings,
            releaseId = nullableString(obj, "releaseId"),
            image = nullableString(obj, "image"),
            speechText = obj.optString("speechText", obj.getString("spelling")),
        )
    }

    fun entry(value: LocalDictionaryEntry): JSONObject = JSONObject().apply {
        put("direction", value.direction.name)
        put("headword", value.headword)
        put("phonetic", value.phonetic)
        put("shortMeaning", value.shortMeaning)
        put("entryHtml", value.entryHtml)
        put("entryText", value.entryText)
    }

    fun readEntry(obj: JSONObject) = LocalDictionaryEntry(
        direction = DictionaryDirection.valueOf(obj.getString("direction")),
        headword = obj.getString("headword"),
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
