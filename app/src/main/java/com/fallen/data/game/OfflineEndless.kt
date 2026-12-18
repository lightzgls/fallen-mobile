package com.fallen.data.game

import com.fallen.data.local.PreferencesFile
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
import com.fallen.domain.model.V4Mode
import com.fallen.domain.model.V4Rewards
import com.fallen.domain.model.V4Summary
import com.fallen.domain.model.V4Run
import com.fallen.domain.model.V4VocabularyWord

/**
 * Runs Survival V4 on the device with the bundled rules (endless.js) and the KALA pack.
 * Endless works for every learner; Journey runs here only for guests. Each mode keeps its own saved run.
 */
internal class OfflineEndless(
    private val context: Context,
    private val owner: String,
    private val history: HistoryStore?,
    private val topics: TopicStore?,
) {
    private val preferences = PreferencesFile.get(context, "endless_offline")
    private var engine: WebView? = null
    private var script: String? = null
    private var batch: Pair<String, Int>? = null
    private var pool = JSONArray()
    val record get() = preferences.int("record:$owner", 0)
    val available by lazy { bundled(context) }

    fun close() {
        engine?.destroy()
        engine = null
    }

    private fun runKey(mode: V4Mode) = if (mode == V4Mode.ENDLESS) "run:$owner" else "journey:$owner"
    private val bossKey get() = "journeyBoss:$owner"

    private fun saved(mode: V4Mode) = preferences.string(runKey(mode))?.let(::JSONObject)

    suspend fun vocabulary(id: String): List<V4VocabularyWord> = withContext(Dispatchers.IO) {
        val run = saved(V4Mode.ENDLESS)?.takeIf { it.getString("id") == id }
        val words = run?.optJSONObject("lastVocabulary")?.optJSONArray("words") ?: return@withContext emptyList()
        val kala = OfflineKala.open(context) ?: return@withContext emptyList()
        List(words.length()) { index ->
            val item = words.getJSONObject(index)
            val word = kala.word(item.getString("wordId")) ?: return@List null
            V4VocabularyWord(word, item.getString("senseId"), item.getBoolean("primary"), false)
        }.filterNotNull()
    }

    private suspend fun vocabularyPool(kala: OfflineKala, state: JSONObject, mode: V4Mode): JSONArray {
        val key = state.getString("id") to state.getInt("answers") / 12
        if (key == batch) return pool
        val profile = LocalLearnerProfileStore(context).read(owner)
        val queries = history?.recentQueries(owner).orEmpty()
        val interests = profile.selectedTopicIds.ifEmpty { kala.topics().map { it.first } }
        val topic = interests[(state.getInt("answers") / 12) % interests.size]
        // Journey practises the learner's own words, as it does online; KALA topic words fill a small store.
        val own = if (mode == V4Mode.JOURNEY) topics?.savedBattleWords().orEmpty() else emptyList()
        val ranked = if (own.size >= journeyMinimumWords) own
        else (own + topics?.battleWords(kala, topic, profile.level?.code, queries).orEmpty()).distinctBy { it.id }
        val pool = JSONArray()
        for (word in ranked) pool.put(JSONObject().put("word", LocalLearningCodec.word(word)))
        kala.addChallenges(pool, state.optJSONArray("misses") ?: JSONArray())
        this.pool = pool
        batch = key
        return pool
    }

    suspend fun summary(runId: String): V4Summary = withContext(Dispatchers.IO) {
        val run = saved(V4Mode.JOURNEY)?.takeIf { it.getString("id") == runId }
            ?: saved(V4Mode.ENDLESS)?.takeIf { it.getString("id") == runId }
            ?: throw LearningException("SESSION_NOT_FOUND")
        val rewards = run.optJSONObject("rewards")?.let { V4Rewards(it.optBoolean("firstBossDefeated")) }
        V4Summary(emptyList(), run.optString("status") == "WON" && run.optInt("wins") >= 12, rewards)
    }

    suspend fun execute(
        command: String,
        prior: V4Run? = null,
        input: Map<String, Any?> = emptyMap(),
        mode: V4Mode = prior?.mode ?: if (input["mode"] == V4Mode.ENDLESS.name) V4Mode.ENDLESS else V4Mode.JOURNEY,
    ): Map<String, Any?>? = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val state = saved(mode)
                if (command == "resume" && state == null) return@withLock null
                val data = JSONObject().put("command", command).put("input", JSONObject(input))
                    .put("run", state).put("record", record).put("version", prior?.version)
                    .put("bossDefeatedBefore", preferences.boolean(bossKey, false))
                if (command == "startSurvivalV4") {
                    data.put("id", "offline-" + UUID.randomUUID())
                } else {
                    data.put("id", prior?.id)
                }
                if (command == "chooseSurvivalV4Action") {
                    val kala = OfflineKala.open(context) ?: throw LearningException("EMPTY_SOURCE")
                    data.put("words", vocabularyPool(kala, checkNotNull(state), mode))
                }
                val js = script ?: context.assets.open("endless.js").bufferedReader().use { it.readText() }
                    .also { script = it }
                val result = JSONObject(evaluate(js, data.toString()))
                if (result.has("error")) throw LearningException(result.getString("error"))
                val run = result.getJSONObject("run")
                if (command != "resume") {
                    val best = run.optJSONObject("endlessResult")?.optInt("record") ?: record
                    preferences.commit {
                        put(runKey(mode), run.toString())
                        put("record:$owner", best)
                        if (run.optJSONObject("rewards") != null) put(bossKey, true)
                    }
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

    companion object {
        private val lock = Mutex()
        private const val journeyMinimumWords = 12

        /** Whether this build ships the offline rules and the KALA pack. */
        fun bundled(context: Context): Boolean =
            context.assets.list("").orEmpty().let { "endless.js" in it && "kala.sha256" in it }
    }
}
