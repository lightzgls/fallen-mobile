package com.fallen.debug

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.fallen.BuildConfig
import com.fallen.app.MainActivity
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.learning.*
import com.fallen.data.local.Appearance
import com.fallen.data.mapper.LearningResponseMapper
import com.fallen.domain.port.DictionaryDirection
import com.fallen.presentation.theme.StudyTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** Emulator-only fixture loader. This activity and its assets do not exist in release builds. */
class SampleDataActivity : ComponentActivity() {
    private var status by mutableStateOf("Chọn dữ liệu mẫu")
    private var busy by mutableStateOf(false)
    private val graph get() = LearningGraph.get(this)
    private val fixture by lazy { JSONObject(assets.open("sample-data/device.json").bufferedReader().use { it.readText() }) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(BuildConfig.USE_FIREBASE_EMULATORS && BuildConfig.FIREBASE_PROJECT_ID == "demo-fallen")
        setContent { StudyTheme {
            Surface { Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Dữ liệu mẫu · local", style = MaterialTheme.typography.headlineSmall)
                Text(status)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                fixture.getJSONArray("profiles").objects().forEach { profile ->
                    Button(onClick = { load(profile.getString("key"), false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(profile.getString("email"))
                    }
                }
                OutlinedButton(onClick = { load("guest", false) }, enabled = !busy) { Text("Khách · từ trên thiết bị") }
                Text("Kịch bản kiểm tra", style = MaterialTheme.typography.titleMedium)
                SampleScenarioCallable.scenarios.forEach { (key, label) ->
                    OutlinedButton(onClick = {
                        getSharedPreferences("sample_scenarios", MODE_PRIVATE).edit().putString("mode", key).apply()
                        openApp()
                    }, enabled = !busy) { Text(label) }
                }
                OutlinedButton(onClick = { openApp() }, enabled = !busy) { Text("Mở ứng dụng") }
            } }
        } }
        intent.getStringExtra("profile")?.let { load(it, intent.getBooleanExtra("reset", false)) }
        intent.getStringExtra("scenario")?.let {
            require(it in SampleScenarioCallable.scenarios)
            getSharedPreferences("sample_scenarios", MODE_PRIVATE).edit().putString("mode", it).commit()
            openApp()
        }
    }

    private fun load(key: String, reset: Boolean) {
        if (busy) return
        busy = true
        getSharedPreferences("sample_data", MODE_PRIVATE).edit().putString("last_result", "LOADING:$key").commit()
        lifecycleScope.launch {
            try {
                status = "Đang nạp tài khoản và từ điển…"
                getSharedPreferences("sample_scenarios", MODE_PRIVATE).edit().putString("mode", "live").commit()
                val profile = fixture.getJSONArray("profiles").objects().firstOrNull { it.optString("key") == key }
                require(key == "guest" || profile != null)
                val owner = profile?.getString("uid") ?: "guest"
                if (key == "guest") graph.auth().signOut() else {
                    graph.account.signIn(profile!!.getString("email"), "Local-demo-2026!")
                }
                val marker = getSharedPreferences("sample_data", MODE_PRIVATE)
                if (reset || marker.getString(owner, null) != fixture.getString("asOfDay")) {
                    val local = graph.localLearning(owner)
                    if (key != "guest") {
                        graph.offlineSync(owner).updateDictionary()
                        graph.offlineSync(owner).updateVocabulary()
                    }
                    val words = fixture.getJSONArray("words").objects().map { LearningResponseMapper.word(it.map()) }
                    LocalLearningDatabase(this@SampleDataActivity).removeOwner(owner)
                    val today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                    val saved = profile?.getInt("saved") ?: 0
                    val due = profile?.getInt("due") ?: 0
                    LocalLearningDatabase(this@SampleDataActivity).transaction(owner) { state ->
                        state.serial = 100_000
                        words.forEach { state.words[it.id] = it }
                        words.take(saved).forEachIndexed { index, word ->
                            state.memberships[word.id] = Membership(true, 1, "DICTIONARY")
                            val offset = if (index < due) {
                                if (key == "returning") -1-index%21 else if (index < 6) -1-index%7 else 0
                            } else 1+index%30
                            state.plans[word.id] = ReviewPlan(1+index%5, today.plusDays(offset.toLong()).toString(), 2, "sample-cycle-$owner-$index")
                            state.cloudMemberships[word.id] = 1
                        }
                        words.take(profile?.getInt("learned") ?: 0).forEach { state.memories[it.id] = 2 }
                        if (saved > 3) {
                            state.places["vocabulary"] = words[3].id
                            state.placeVersions["vocabulary"] = 1
                        }
                    }
                    graph.history.clear(owner)
                    if (key != "new") words.take(if (key == "stress") 35 else 8).forEach { graph.history.record(owner, it) }
                    // Rich KALA entries stay available offline in history, including optional lexical fields.
                    if (key in setOf("active", "stress", "guest")) {
                        for (spelling in listOf("complete", "photosynthesis", "serendipity", "electricity")) {
                            graph.bundledDictionary?.entry(DictionaryDirection.ENGLISH_VIETNAMESE, spelling)?.let { entry ->
                                val word = local.importEntry(entry)
                                graph.history.record(owner, word)
                                if (key == "guest") local.save(word, "sample-guest-${word.id}")
                            }
                        }
                    }
                    graph.preferences.update { it.copy(appearance = Appearance.SYSTEM, autoRead = false, reduceMotion = false) }
                    if (profile != null) {
                        check(local.savedCount() == saved) { "Saved-word fixture count differs for $key" }
                        check(local.due().items.size == due) { "Due-word fixture count differs for $key" }
                    }
                    check(graph.history.list(owner).size <= 30)
                    marker.edit().putString(owner, fixture.getString("asOfDay")).commit()
                }
                getSharedPreferences("sample_data", MODE_PRIVATE).edit().putString("last_result", "OK:$key").commit()
                status = "Đã nạp $key"
                intent.getStringExtra("after_scenario")?.let { scenario ->
                    require(scenario in SampleScenarioCallable.scenarios)
                    getSharedPreferences("sample_scenarios", MODE_PRIVATE).edit().putString("mode", scenario).commit()
                }
                openApp()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = "Nạp dữ liệu thất bại: ${error.message}"
                getSharedPreferences("sample_data", MODE_PRIVATE).edit().putString("last_result", "FAILED:${error.message}").commit()
            } finally { busy = false }
        }
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.map(): Map<String, Any?> = keys().asSequence().associateWith { key ->
    when (val value = get(key)) {
        JSONObject.NULL -> null
        is JSONObject -> value.map()
        is JSONArray -> (0 until value.length()).map { index ->
            val item = value.get(index)
            if (item is JSONObject) item.map() else item
        }
        else -> value
    }
}
