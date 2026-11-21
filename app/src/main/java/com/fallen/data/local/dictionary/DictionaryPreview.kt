package com.fallen.data.local.dictionary

import android.content.Context
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.domain.model.Word
import org.json.JSONArray
import org.json.JSONObject

/** Local manifest review; the asset is included only in an explicitly requested debug build. */
internal data class DictionaryPreview(
    val releaseId: String,
    val words: List<Word>,
    val aliases: Map<String, List<String>>,
) {
    companion object {
        fun load(context: Context): DictionaryPreview {
            val manifest = context.assets.open("dictionary/preview.json").bufferedReader(Charsets.UTF_8).use {
                JSONObject(it.readText())
            }
            val release = manifest.getString("releaseId")
            val entries = manifest.getJSONArray("words")
            val words = mutableListOf<Word>()
            val aliases = mutableMapOf<String, List<String>>()
            for (index in 0 until entries.length()) {
                val entry = entries.getJSONObject(index)
                if (!entry.optBoolean("active", true)) continue
                val word = LearningResponseMapper.word(entry.toMap()).copy(releaseId = release)
                require(word.meanings.isNotEmpty()) { "Preview word has no meanings: ${word.spelling}" }
                words += word
                val spellings = entry.optJSONArray("otherSpellings") ?: JSONArray()
                aliases[word.id] = (0 until spellings.length()).map { spellings.getString(it) }
            }
            require(words.isNotEmpty()) { "Preview manifest has no active words" }
            require(words.map { it.id }.distinct().size == words.size) { "Duplicate preview word IDs" }
            return DictionaryPreview(release, words, aliases)
        }

        private fun JSONObject.toMap(): Map<String, Any?> = keys().asSequence().associateWith { key ->
            decode(get(key))
        }

        private fun decode(value: Any?): Any? = when (value) {
            JSONObject.NULL -> null
            is JSONObject -> value.toMap()
            is JSONArray -> (0 until value.length()).map { decode(value.get(it)) }
            else -> value
        }
    }
}
