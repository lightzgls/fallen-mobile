package com.fallen.data.game

import com.fallen.data.preferences.PreferencesFile
import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebView
import com.fallen.core.errors.LearningException
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.content.TopicContent
import com.fallen.domain.port.DictionaryReader
import com.fallen.data.database.LocalLearningCodec
import com.fallen.data.learner.TopicStore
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
import com.fallen.domain.model.SurvivalMode
import com.fallen.domain.model.SurvivalRewards
import com.fallen.domain.model.SurvivalRun
import com.fallen.domain.model.SurvivalVocabularyWord

/** Runs both Survival modes with the bundled rules (endless.js) and the words on the device. */
internal class ScriptSurvivalEngine(
    private val context: Context,
    private val owner: String,
    private val topics: TopicStore?,
    private val dictionary: DictionaryReader,
    private val content: TopicContent,
) : SurvivalEngine {
    private val preferences = PreferencesFile.get(context, SurvivalSaves.FILE)
    private var engine: WebView? = null
    private var script: String? = null
    private var batch: Pair<String, Int>? = null
    private var pool = JSONArray()
    override val record get() = preferences.int(SurvivalSaves.recordKey(owner), 0)

    override fun close() {
        engine?.destroy()
        engine = null
    }

    private fun runKey(mode: SurvivalMode) = if (mode == SurvivalMode.ENDLESS) SurvivalSaves.endlessKey(owner) else SurvivalSaves.journeyKey(owner)
    private val bossKey get() = SurvivalSaves.bossKey(owner)

    private fun saved(mode: SurvivalMode) = preferences.string(runKey(mode))?.let(::JSONObject)

    override suspend fun vocabulary(runId: String): List<SurvivalVocabularyWord> = withContext(Dispatchers.IO) {
        val run = saved(SurvivalMode.ENDLESS)?.takeIf { it.getString("id") == runId }
        val words = run?.optJSONObject("lastVocabulary")?.optJSONArray("words") ?: return@withContext emptyList()
        List(words.length()) { index ->
            val item = words.getJSONObject(index)
            val word = dictionary.word(item.getString("wordId")) ?: return@List null
            SurvivalVocabularyWord(word, item.getString("senseId"), item.getBoolean("primary"), false)
        }.filterNotNull()
    }

    private suspend fun vocabularyPool(state: JSONObject, mode: SurvivalMode): JSONArray {
        val key = state.getString("id") to state.getInt("answers") / 12
        if (key == batch) return pool
        val profile = LocalLearnerProfileStore(context).read(owner)
        val interests = profile.selectedTopicIds.ifEmpty { content.topics().map { it.id }.ifEmpty { throw LearningException("EMPTY_SOURCE") } }
        val topic = interests[(state.getInt("answers") / 12) % interests.size]
        // Journey practises the learner's own words; topic words fill up a small collection.
        val own = if (mode == SurvivalMode.JOURNEY) topics?.savedWords(limit = 60).orEmpty() else emptyList()
        val ranked = if (own.size >= journeyMinimumWords) own
        else (own + topics?.playWords(topic, profile.level?.code, studied = 5, fresh = 28).orEmpty()).distinctBy { it.id }
        val pool = JSONArray()
        for (word in ranked) pool.put(JSONObject().put("word", LocalLearningCodec.word(word)))
        content.addChallenges(pool, state.optJSONArray("misses") ?: JSONArray())
        this.pool = pool
        batch = key
        return pool
    }

    override suspend fun rewards(runId: String): SurvivalRewards? = withContext(Dispatchers.IO) {
        val run = saved(SurvivalMode.JOURNEY)?.takeIf { it.getString("id") == runId } ?: throw LearningException("SESSION_NOT_FOUND")
        run.optJSONObject("rewards")?.let { SurvivalRewards(it.optBoolean("firstBossDefeated")) }
    }

    override suspend fun execute(
        command: String,
        prior: SurvivalRun?,
        input: Map<String, Any?>,
        mode: SurvivalMode,
    ): Map<String, Any?>? = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val state = saved(mode)
                if (command == "resume" && state == null) return@withLock null
                val data = JSONObject().put("command", command).put("input", JSONObject(input + ("mode" to mode.name)))
                    .put("run", state).put("record", record).put("version", prior?.version)
                    .put("bossDefeatedBefore", preferences.boolean(bossKey, false))
                if (command == "startSurvival") {
                    data.put("id", "offline-" + UUID.randomUUID())
                } else {
                    data.put("id", prior?.id)
                }
                if (command == "chooseSurvivalAction") {
                    data.put("words", vocabularyPool(checkNotNull(state), mode))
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
                        put(SurvivalSaves.recordKey(owner), best)
                        if (run.optJSONObject("rewards") != null) put(bossKey, true)
                    }
                }
                result.getJSONObject("view").toValues()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: LearningException) {
                throw error
            } catch (error: Exception) {
                Log.e("SurvivalEngine", "A turn failed", error)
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
    }
}
