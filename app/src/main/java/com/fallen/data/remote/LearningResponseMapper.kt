package com.fallen.data.remote

import com.fallen.core.asMap
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.ConnectionType
import com.fallen.domain.model.DictionarySection
import com.fallen.domain.model.Meaning
import com.fallen.domain.model.MeaningExample
import com.fallen.domain.model.RelatedWordGroup
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import com.fallen.domain.model.WordForm
import com.fallen.domain.model.WordLevel

/** Pure callable DTO mapping. No Firebase types or side effects are allowed here. */
internal object LearningResponseMapper {
    private fun meanings(raw: Any?): List<Meaning> = (raw as? List<*>).orEmpty().map { item ->
            val meaning = item.asMap()
            Meaning(
                id = meaning.string("id", meaning.string("meaningId")),
                partOfSpeech = meaning.string("partOfSpeech"),
                text = meaning.string("definition", meaning.string("text")),
                example = meaning.string("example"),
                translation = meaning.string("exampleTranslation", meaning.string("translation")),
                image = meaning.string("imageUrl", meaning.string("image")).ifEmpty {
                    meaning.string("imageAssetId").takeIf { it.isNotEmpty() }?.let { "asset://$it" }
                },
                examples = (meaning["examples"] as? List<*>).orEmpty().map { value ->
                    val example = value.asMap()
                    MeaningExample(example.string("text"), example.string("translation"))
                },
                englishGlosses = (meaning["englishGlosses"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            )
    }

    fun word(raw: Map<String, Any?>): Word {
        val id = raw.string("wordId", raw.string("id"))
        val spelling = raw.string("spelling")
        if (id.isEmpty() || spelling.isEmpty()) throw LearningException("INVALID_RESPONSE", "Word identity or spelling is missing")
        val image = raw.string("imageUrl").ifEmpty { raw.string("image") }.ifEmpty {
            raw.string("imageAssetId").takeIf { it.isNotEmpty() }?.let { "asset://$it" }
        }
        val version = raw.number("version", raw.number("wordVersion", 0))
        if (version < 1) throw LearningException("INVALID_RESPONSE", "Dictionary word version is missing or invalid")
        return Word(
            id = id,
            version = version,
            spelling = spelling,
            phonetic = raw.string("phonetic", raw.string("pronunciation")),
            meanings = meanings(raw["meanings"]),
            releaseId = raw.string("releaseId").ifEmpty { null },
            image = image,
            speechText = raw.string("speechText", raw.obj("speech").string("text")).ifEmpty { spelling },
            englishMeanings = meanings(raw["englishMeanings"]),
            forms = (raw["forms"] as? List<*>).orEmpty().map { value ->
                val form = value.asMap()
                WordForm(form.string("label"), form.string("spelling"), form.string("phonetic"))
            },
            level = WordLevel.parse(raw["cefr"] as? String),
            usageNotes = (raw["usageNotes"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            references = (raw["references"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            supplements = (raw["supplements"] as? List<*>).orEmpty().map { item ->
                val section = item.asMap()
                DictionarySection(section.string("title"), section.string("text"))
            },
            related = ConnectionType.entries.mapNotNull { type ->
                val groups = (raw.obj("related")[type.name] as? List<*>).orEmpty().mapNotNull { item ->
                    val group = item.asMap()
                    group.string("text").takeIf { it.isNotBlank() }?.let { RelatedWordGroup(group.string("label"), it) }
                }
                groups.takeIf { it.isNotEmpty() }?.let { type to it }
            }.toMap(),
        )
    }

    fun source(raw: Map<String, Any?>): StudySource = when (raw.string("sourceType")) {
        "SYSTEM_DECK" -> {
            val deckId = raw.string("wordSetId")
            val revisionId = raw.string("revisionId")
            if (deckId.isEmpty() || revisionId.isEmpty()) throw LearningException("INVALID_RESPONSE", "Pinned deck source is missing its deck or revision")
            StudySource(deckId, revisionId)
        }
        "PERSONAL_VOCABULARY" -> {
            if (raw.containsKey("wordSetId") || raw.containsKey("revisionId")) throw LearningException("INVALID_RESPONSE", "Personal vocabulary source contains deck fields")
            StudySource()
        }
        else -> throw LearningException("INVALID_RESPONSE", "Unknown study source type")
    }

    fun sourcePayload(source: StudySource): Map<String, Any?> = buildMap {
        if (source.deckId == null) put("sourceType", "PERSONAL_VOCABULARY") else {
            put("sourceType", "SYSTEM_DECK")
            put("wordSetId", source.deckId)
            source.revisionId?.let { put("revisionId", it) }
        }
    }

    /** Apply immutable revision row overrides after decoding the pinned lexical snapshot. */
    fun applyEntry(word: Word, entry: Map<String, Any?>): Word {
        if (entry.isEmpty()) return word
        val focusMeaningId = entry.string("focusMeaningId")
        val meanings = if (focusMeaningId.isEmpty()) word.meanings else word.meanings.filter { it.id == focusMeaningId }
        val example = entry.string("example")
        val exampleTranslation = entry.string("exampleTranslation")
        val entryImageId = entry.string("imageAssetId")
        return word.copy(meanings = meanings.mapIndexed { index, meaning ->
            if ((focusMeaningId.isNotEmpty() && meaning.id == focusMeaningId) || (focusMeaningId.isEmpty() && index == 0)) {
                meaning.copy(
                    example = example.ifEmpty { meaning.example },
                    translation = exampleTranslation.ifEmpty { meaning.translation },
                    image = entryImageId.takeIf { it.isNotEmpty() }?.let { "asset://$it" } ?: meaning.image,
                )
            } else meaning
        })
    }

    private fun Map<String, Any?>.string(key: String, fallback: String = ""): String = this[key] as? String ?: fallback
    private fun Map<String, Any?>.number(key: String, fallback: Int = 0): Int = (this[key] as? Number)?.toInt() ?: fallback
    private fun Map<String, Any?>.obj(key: String): Map<String, Any?> = this[key].asMap()
}
