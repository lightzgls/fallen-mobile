package com.fallen.data.local.dictionary

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/** Installs the optional packaged dictionary into app-private storage without changing its bytes. */
internal object LocalDictionaryAsset {
    private const val ASSET_PATH = "dictionary/kala-9.5.2.sqlite"
    private const val DIRECTORY_NAME = "local-dictionary"
    private const val DATABASE_NAME = "kala-9.5.2.sqlite"

    fun materialize(context: Context): File? {
        val directory = File(context.noBackupFilesDir, DIRECTORY_NAME)
        val target = File(directory, DATABASE_NAME)
        if (target.isFile && target.length() > 0L) return target
        if (target.exists() && !target.delete()) {
            throw java.io.IOException("Could not replace an incomplete local dictionary file")
        }

        val temporary = File(directory, "$DATABASE_NAME.tmp")
        try {
            val input = try {
                context.assets.open(ASSET_PATH)
            } catch (_: java.io.FileNotFoundException) {
                deleteTemporaryOrThrow(temporary)
                return null
            }
            input.use {
                if (!directory.isDirectory && !directory.mkdirs()) {
                    throw java.io.IOException("Could not create local dictionary storage")
                }
                FileOutputStream(temporary).use { output ->
                    it.copyTo(output)
                    output.fd.sync()
                }
            }
        } catch (failure: Throwable) {
            deleteTemporary(temporary, failure)
            throw failure
        }

        if (!temporary.renameTo(target)) {
            val failure = java.io.IOException("Could not install the local dictionary asset")
            deleteTemporary(temporary, failure)
            throw failure
        }
        return target
    }

    private fun deleteTemporaryOrThrow(temporary: File) {
        if (temporary.exists() && !temporary.delete()) {
            throw java.io.IOException("Could not remove a stale local dictionary copy")
        }
    }

    private fun deleteTemporary(temporary: File, failure: Throwable) {
        if (temporary.exists() && !temporary.delete()) {
            failure.addSuppressed(java.io.IOException("Could not remove the temporary dictionary copy"))
        }
    }
}
