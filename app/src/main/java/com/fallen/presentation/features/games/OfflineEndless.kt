package com.fallen.presentation.features.games

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import com.fallen.core.errors.LearningException
import com.fallen.data.local.LocalLearnerProfileStore
import com.fallen.data.local.dictionary.OfflineKala
import com.fallen.data.local.learning.LocalLearningCodec
import com.fallen.data.store.TopicStore
import com.fallen.domain.port.HistoryStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.resume

internal class OfflineEndless(
    private val context: Context,
    private val owner: String,
    private val history: HistoryStore?,
    private val topics: TopicStore?,
) {
    private val preferences = context.getSharedPreferences("endless_offline", Context.MODE_PRIVATE)
    private var engine: WebView? = null
    private var script: String? = null
    private var batch: Pair<String, Int>? = null
    private var pool = JSONArray()
    val record get() = preferences.getInt("record:$owner", 0)
    val available by lazy { "endless.js" in context.assets.list("").orEmpty() && "kala.sha256" in context.assets.list("").orEmpty() }

    fun close() {
        engine?.destroy()
        engine = null
    }

    private fun saved() = preferences.getString("run:$owner", null)?.let(::JSONObject)

    suspend fun vocabulary(id: String): List<V4VocabularyWord> = withContext(Dispatchers.IO) {
        val run = saved()?.takeIf { it.getString("id") == id }
        val words = run?.optJSONObject("lastVocabulary")?.optJSONArray("words") ?: return@withContext emptyList()
        val kala = OfflineKala.open(context) ?: return@withContext emptyList()
        List(words.length()) { index ->
            val item = words.getJSONObject(index)
            val word = kala.word(item.getString("wordId")) ?: return@List null
            V4VocabularyWord(word, item.getString("senseId"), item.getBoolean("primary"), false)
        }.filterNotNull()
    }

    private suspend fun vocabularyPool(kala: OfflineKala, state: JSONObject): JSONArray {
        val key = state.getString("id") to state.getInt("answers") / 12
        if (key == batch) return pool
        val profile = LocalLearnerProfileStore(context).read(owner)
        val queries = history?.recentQueries(owner).orEmpty()
        val interests = profile.selectedTopicIds.ifEmpty { kala.topics().map { it.first } }
        val topic = interests[(state.getInt("answers") / 12) % interests.size]
        val ranked = topics?.battleWords(kala, topic, profile.level?.code, queries).orEmpty()
        val pool = JSONArray()
        for (word in ranked) pool.put(JSONObject().put("word", LocalLearningCodec.word(word)))
        kala.addChallenges(pool, state.optJSONArray("misses") ?: JSONArray())
        this.pool = pool
        batch = key
        return pool
    }

    suspend fun execute(
        command: String,
        prior: V4Run? = null,
        input: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?>? = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val state = saved()
                if (command == "resume" && state == null) return@withLock null
                val data = JSONObject().put("command", command).put("input", JSONObject(input))
                    .put("run", state).put("record", record).put("version", prior?.version)
                if (command == "startSurvivalV4") {
                    data.put("id", "offline-" + UUID.randomUUID())
                } else {
                    data.put("id", prior?.id)
                }
                if (command == "chooseSurvivalV4Action") {
                    val kala = OfflineKala.open(context) ?: throw LearningException("EMPTY_SOURCE")
                    data.put("words", vocabularyPool(kala, checkNotNull(state)))
                }
                val js = script ?: context.assets.open("endless.js").bufferedReader().use { it.readText() }
                    .also { script = it }
                val result = JSONObject(evaluate(js, data.toString()))
                if (result.has("error")) throw LearningException(result.getString("error"))
                val run = result.getJSONObject("run")
                if (command != "resume") {
                    val best = run.optJSONObject("endlessResult")?.optInt("record") ?: record
                    check(preferences.edit().putString("run:$owner", run.toString()).putInt("record:$owner", best).commit())
                }
                result.getJSONObject("view").toValues()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: LearningException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("OfflineEndless", "Local turn failed", error)
                throw LearningException("UNAVAILABLE")
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun evaluate(script: String, data: String): String = withContext(Dispatchers.Main) {
        val source = if (engine == null) "$script\n" else ""
        val browser = engine ?: WebView(context).apply {
            settings.blockNetworkLoads = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptEnabled = true
        }.also { engine = it }
        withTimeoutOrNull(8000) {
            suspendCancellableCoroutine<String> { callback ->
                browser.evaluateJavascript("${source}Endless.execute($data)") { if (callback.isActive) callback.resume(it ?: "null") }
            }
        } ?: throw LearningException("UNAVAILABLE")
    }

    private fun JSONObject.toValues(): Map<String, Any?> = keys().asSequence().associateWith { unpack(get(it)) }

    private fun unpack(value: Any?): Any? = when (value) {
        JSONObject.NULL -> null
        is JSONObject -> value.toValues()
        is JSONArray -> List(value.length()) { unpack(value.get(it)) }
        else -> value
    }

    private companion object {
        val lock = Mutex()
    }
}
