package com.fallen.data.preferences

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.fallen.data.database.LearnerDataChanges
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * One DataStore Preferences file, for settings and small per-learner documents.
 *
 * The file is read once and then served from memory: a caller that asks before that read finishes
 * waits for it, as SharedPreferences did, so the graph [preload]s the files the first screen needs.
 * [edit] changes memory at once and writes the whole file in order on a background writer; [commit]
 * also waits for the disk. The first open moves the SharedPreferences file of the same name into it.
 */
internal class PreferencesFile private constructor(context: Context, private val name: String) {
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        migrations = listOf(SharedPreferencesMigration(context, name)),
        produceFile = { context.preferencesDataStoreFile(name) },
    )
    private val lock = Any()
    private val loaded = lazy { runBlocking(Dispatchers.IO) { store.data.first() } }
    private var current: Preferences? = null
    private var lastWrite: Deferred<Unit>? = null

    private val snapshot: Preferences
        get() = synchronized(lock) { current ?: loaded.value.also { current = it } }

    val keys: Set<String> get() = snapshot.asMap().keys.mapTo(mutableSetOf()) { it.name }

    fun string(key: String): String? = snapshot[stringPreferencesKey(key)]
    fun boolean(key: String, default: Boolean): Boolean = snapshot[booleanPreferencesKey(key)] ?: default
    fun int(key: String, default: Int): Int = snapshot[intPreferencesKey(key)] ?: default
    fun stringSet(key: String): Set<String> = snapshot[stringSetPreferencesKey(key)].orEmpty()
    fun contains(key: String): Boolean = key in keys

    /** Changes memory now and the file soon after; a crash before then loses only this change. */
    fun edit(change: Editor.() -> Unit) {
        write(change)
    }

    /** Like [edit], but returns only once the change is on disk, and throws if it could not be written. */
    suspend fun commit(change: Editor.() -> Unit) = write(change).await()

    /** Reads the file in the background, so the first read on the main thread finds it in memory. */
    fun preload() {
        writer.launch { snapshot }
    }

    private fun write(change: Editor.() -> Unit): Deferred<Unit> = synchronized(lock) {
        val next = snapshot.toMutablePreferences().also { Editor(it).change() }.toPreferences()
        current = next
        LearnerDataChanges.mark()
        writer.async {
            try {
                store.updateData { next }
                Unit
            } catch (error: Exception) {
                Log.w(TAG, "Could not write $name", error)
                throw error
            }
        }.also { lastWrite = it }
    }

    /** Waits for every write so far, for tests that reopen what they wrote. */
    suspend fun awaitWrites() {
        synchronized(lock) { lastWrite }?.let { runCatching { it.await() } }
    }

    class Editor internal constructor(private val values: MutablePreferences) {
        fun put(key: String, value: String?) {
            if (value == null) remove(key) else values[stringPreferencesKey(key)] = value
        }
        fun put(key: String, value: Boolean) { values[booleanPreferencesKey(key)] = value }
        fun put(key: String, value: Int) { values[intPreferencesKey(key)] = value }
        fun put(key: String, value: Set<String>) { values[stringSetPreferencesKey(key)] = value }
        /** Keys compare by name, so this removes [key] whatever type it holds. */
        fun remove(key: String) { values.remove(stringPreferencesKey(key)) }
        fun clear() = values.clear()
    }

    companion object {
        private const val TAG = "PreferencesFile"
        private val files = ConcurrentHashMap<String, PreferencesFile>()

        /** DataStore allows one instance per file in a process, so every caller shares this one. */
        fun get(context: Context, name: String): PreferencesFile =
            files.computeIfAbsent(name) { PreferencesFile(context.applicationContext, name) }
    }
}
