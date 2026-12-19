package com.fallen.platform.media

import android.content.ContentResolver
import android.net.Uri
import com.fallen.core.errors.LearningException
import com.fallen.domain.model.AvatarDraft
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val maxBytes = 5 * 1024 * 1024
private val allowedTypes = setOf("image/jpeg", "image/png", "image/webp")

/** Reads a picked image into memory, rejecting other types and files over 5 MB. */
internal suspend fun readAvatar(resolver: ContentResolver, uri: Uri): AvatarDraft = withContext(Dispatchers.IO) {
    val mime = resolver.getType(uri)
    if (mime !in allowedTypes) throw LearningException("AVATAR_TYPE")
    val stream = resolver.openInputStream(uri) ?: throw LearningException("AVATAR_UNAVAILABLE")
    val output = ByteArrayOutputStream()
    stream.use {
        val buffer = ByteArray(8192)
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            if (output.size() + count > maxBytes) throw LearningException("AVATAR_SIZE")
            output.write(buffer, 0, count)
        }
    }
    if (output.size() == 0) throw LearningException("AVATAR_UNAVAILABLE")
    AvatarDraft(output.toByteArray(), checkNotNull(mime))
}
