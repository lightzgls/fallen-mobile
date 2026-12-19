package com.fallen.data.remote

import com.fallen.data.remote.callable.LearningCallable
import com.fallen.domain.model.StudySource
import com.fallen.domain.model.Word
import java.net.URI
import kotlinx.coroutines.CancellationException

private const val ASSET = "asset://"

/** Turns the image ids in backend content into addresses a screen can load. */
internal class PublicImages(private val callable: LearningCallable, private val emulatorHost: String?) {
    /** The address of [assetId], or null when it cannot be had now. [context] names the content that shows it. */
    suspend fun url(assetId: String, context: Map<String, Any?>): String? = try {
        val url = callable.call("getPublicImageAsset", mapOf("assetId" to assetId) + context)["url"] as? String ?: ""
        val uri = URI(url)
        when {
            uri.scheme == "https" -> url
            emulatorHost != null && uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1") && uri.port == 9199 ->
                "http://$emulatorHost:9199${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
            else -> null
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    suspend fun resolve(word: Word, source: StudySource? = null): Word {
        val context = buildMap {
            put("wordId", word.id)
            if (source?.deckId != null && source.revisionId != null) {
                put("wordSetId", source.deckId)
                put("revisionId", source.revisionId)
            } else {
                put("wordVersion", word.version)
                word.releaseId?.let { put("releaseId", it) }
            }
        }
        suspend fun resolve(image: String?): String? =
            if (image?.startsWith(ASSET) == true) url(image.removePrefix(ASSET), context) ?: image else image
        return word.copy(meanings = word.meanings.map { it.copy(image = resolve(it.image)) }, image = resolve(word.image))
    }
}
