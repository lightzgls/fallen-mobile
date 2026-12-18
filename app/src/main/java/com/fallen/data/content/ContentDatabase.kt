package com.fallen.data.content

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.domain.model.Word
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The content SQLite a build ships: words, related words, topics and game synonyms. */
internal interface ContentBundle {
    /** The content's SHA-256, or null when this build carries none. */
    fun sha256(): String?
    fun open(): InputStream
}

/** The file `tools/build-offline.ps1` writes to `.local/offline/assets` (see docs/offline.md). */
internal class AssetContentBundle(context: Context) : ContentBundle {
    private val assets = context.applicationContext.assets

    override fun sha256(): String? = try {
        assets.open("content.sha256").bufferedReader().use { it.readText() }.trim()
    } catch (_: IOException) {
        null
    }

    override fun open(): InputStream = assets.open("content.sqlite")
}

/**
 * Everything the app teaches from, in one read-only file. It holds nothing about the learner, so a
 * new build simply replaces it. [read] gives null when this build ships no content.
 */
internal class ContentDatabase(
    private val context: Context,
    private val bundle: ContentBundle = AssetContentBundle(context),
    private val directory: File = context.noBackupFilesDir,
) : AutoCloseable {
    private var opened = false
    private var database: SQLiteDatabase? = null
    private var releaseId = ""

    suspend fun <T> read(block: Reader.() -> T): T? = withContext(Dispatchers.IO) {
        open()?.let { Reader(it, releaseId).block() }
    }

    /** Copies the content in if needed, so the first screen that reads it does not wait. */
    suspend fun prepare() = withContext(Dispatchers.IO) { open() != null }

    @Synchronized
    override fun close() {
        database?.close()
        database = null
        opened = false
    }

    @Synchronized
    private fun open(): SQLiteDatabase? {
        if (opened) return database
        opened = true // One attempt per process: a failed copy is not repeated on every read.
        database = try {
            install()?.let { SQLiteDatabase.openDatabase(it.path, null, SQLiteDatabase.OPEN_READONLY) }
        } catch (error: Exception) {
            Log.e(TAG, "Bundled content is not usable", error)
            null
        }
        releaseId = database?.run { rawQuery("SELECT id FROM release", null).use { if (it.moveToFirst()) it.getString(0) else "" } }.orEmpty()
        return database
    }

    private fun install(): File? {
        val hash = bundle.sha256() ?: return null
        val current = File(directory, "$PREFIX${hash.take(16)}.db")
        val older = directory.listFiles { file -> file.name.startsWith(PREFIX) && file != current }.orEmpty()
        if (!current.isFile) {
            try {
                copy(hash, current)
            } catch (error: Exception) {
                // For example a full disk: the content of the last build still teaches.
                val previous = older.filter { it.extension == "db" }.maxByOrNull(File::lastModified) ?: throw error
                Log.w(TAG, "Could not install the new content; keeping the previous one", error)
                return previous
            }
        }
        older.forEach(File::delete)
        removeLegacyCopies()
        return current
    }

    private fun copy(hash: String, target: File) {
        val temporary = File(directory, "${PREFIX}new.tmp")
        temporary.delete()
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(bundle.open(), digest).use { input -> temporary.outputStream().use { input.copyTo(it, 1 shl 16) } }
            check(digest.digest().joinToString("") { "%02x".format(it) } == hash) { "Bundled content checksum mismatch" }
            check(temporary.renameTo(target)) { "Could not install the bundled content" }
        } finally {
            temporary.delete()
        }
    }

    /** Earlier builds kept the dictionary twice: a downloaded release and an unpacked kala.pack. */
    private fun removeLegacyCopies() {
        context.deleteDatabase("fallen-published-dictionary.db")
        context.getDatabasePath("fallen-published-dictionary.db.bundle").delete()
        context.noBackupFilesDir.listFiles { file -> file.name == "kala.tmp" || file.name.startsWith("kala-") }?.forEach(File::delete)
    }

    class Reader(private val db: SQLiteDatabase, val releaseId: String) {
        fun <T> rows(sql: String, vararg args: String, map: (Cursor) -> T): List<T> =
            db.rawQuery(sql, args).use { rows -> buildList { while (rows.moveToNext()) add(map(rows)) } }

        fun <T> first(sql: String, vararg args: String, map: (Cursor) -> T): T? =
            db.rawQuery(sql, args).use { rows -> if (rows.moveToFirst()) map(rows) else null }

        /** Runs [visit] on each row until it returns false. */
        fun scan(sql: String, vararg args: String, visit: (Cursor) -> Boolean) =
            db.rawQuery(sql, args).use { rows -> while (rows.moveToNext() && visit(rows)) Unit }

        fun word(number: Long): Word? = first("SELECT payload FROM word WHERE number = ?", number.toString(), map = ::decode)
        fun word(id: String): Word? = first("SELECT payload FROM word WHERE id = ?", id, map = ::decode)

        private fun decode(row: Cursor) = LocalLearningCodec.readWord(JSONObject(row.getString(0))).copy(releaseId = releaseId)
    }

    companion object {
        private const val TAG = "fallEN"
        private const val PREFIX = "content-"
        private val whitespace = Regex("\\s+")
        private val marks = Regex("\\p{Mn}+")

        /** The key the spellings in `lookup` are stored under; tools/offline/pack-content.py uses the same rule. */
        fun normalize(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFKC).trim().replace(whitespace, " ").lowercase(Locale.ROOT)

        /** A [normalize]d text without Vietnamese marks: "hạnh phúc" becomes "hanh phuc". */
        fun fold(text: String): String = Normalizer.normalize(text.replace('đ', 'd'), Normalizer.Form.NFD).replace(marks, "")
    }
}
