package com.fallen.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.fallen.R
import com.fallen.app.MainActivity
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.Appearance
import com.fallen.domain.port.DictionaryDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

internal data class WidgetPalette(
    val foreground: Int,
    val secondary: Int,
    val accent: Int,
    val rule: Int,
)

internal fun widgetPalette(dark: Boolean): WidgetPalette = if (dark) {
    WidgetPalette(
        foreground = Color.rgb(245, 242, 235),
        secondary = Color.rgb(181, 195, 216),
        accent = Color.rgb(167, 185, 255),
        rule = Color.rgb(67, 85, 112),
    )
} else {
    WidgetPalette(
        foreground = Color.rgb(26, 41, 68),
        secondary = Color.rgb(83, 97, 122),
        accent = Color.rgb(48, 75, 196),
        rule = Color.rgb(228, 223, 214),
    )
}

class StudyWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> refresh(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, manager, intArrayOf(appWidgetId))
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                update(context, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val graph = LearningGraph.get(context)
        val prefs = graph.preferences.state.value
        val owner = runCatching { graph.auth().currentUser?.uid }.getOrNull() ?: "guest"
        val cache = context.getSharedPreferences("study_widget", Context.MODE_PRIVATE)
        val dark = when (prefs.appearance) {
            Appearance.DARK -> true
            Appearance.LIGHT -> false
            Appearance.SYSTEM ->
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        val dueCount = try {
            graph.localLearning(owner).due().items.size
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if ((graph.auth().currentUser?.uid ?: "guest") != owner) return
        val cached = cache.getString("word", null)?.let { decode(it, owner) }
        if (cached == null) updateWidgets(context, manager, ids, dark, owner, dueCount, "Đang tải từ…")
        else updateWidgets(context, manager, ids, dark, owner, dueCount, "Xem từ ↗", cached)
        val slot = System.currentTimeMillis() / (prefs.widgetMinutes.coerceAtLeast(30) * 60_000L)
        val result = try {
            withTimeoutOrNull(7_000) {
                val local = graph.localLearning(owner).widgetWord(slot)
                if (local != null) {
                    listOf(local)
                } else if (owner != "guest") {
                    graph.firebase().saved().items.mapNotNull { it.word }
                } else emptyList()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if ((graph.auth().currentUser?.uid ?: "guest") != owner) return
        val next = result?.takeIf { it.isNotEmpty() }?.let { words -> words[(slot % words.size).toInt()] }
        val word = next?.let { saved ->
            val bundled = try {
                withTimeoutOrNull(2_000) {
                    graph.bundledDictionary?.entry(DictionaryDirection.ENGLISH_VIETNAMESE, saved.spelling)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val detailed = bundled?.formattedWord?.takeIf {
                bundled.headword.equals(saved.spelling, ignoreCase = true) && it.meanings.any { meaning -> meaning.text.isNotBlank() }
            }
            (detailed ?: saved).toWidgetWord().copy(id = saved.id)
        }
        when {
            result == null && cached != null ->
                updateWidgets(context, manager, ids, dark, owner, dueCount, "Dữ liệu gần nhất", cached)
            result == null ->
                updateWidgets(context, manager, ids, dark, owner, dueCount, "Chưa tải được từ")
            word == null -> {
                cache.edit().clear().apply()
                updateWidgets(context, manager, ids, dark, owner, dueCount, "Kho từ còn trống")
            }
            else -> {
                val data = JSONObject().put("owner", owner).put("id", word.id)
                    .put("word", word.word)
                    .put("meanings", JSONArray().apply { word.meanings.forEach { put(JSONObject().put("part", it.part).put("text", it.text)) } })
                    .put("example", word.example).put("translation", word.translation)
                cache.edit().putString("word", data.toString()).apply()
                updateWidgets(context, manager, ids, dark, owner, dueCount, "Xem từ ↗", word)
            }
        }
    }

    private fun decode(value: String, owner: String): WidgetWord? = runCatching {
        val json = JSONObject(value)
        if (json.getString("owner") != owner) return null
        val stored = json.optJSONArray("meanings")
        val meanings = if (stored != null) (0 until stored.length()).map { i ->
            val item = stored.getJSONObject(i)
            WidgetMeaning(item.optString("part"), item.optString("text"))
        } else listOf(WidgetMeaning(json.optString("part"), json.optString("meaning")))
        WidgetWord(json.getString("id"), json.getString("word"), meanings, json.optString("example"), json.optString("translation"))
    }.getOrNull()

    private fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray, dark: Boolean, owner: String?, dueCount: Int?, status: String, word: WidgetWord? = null) {
        ids.forEach { id ->
            val options = manager.getAppWidgetOptions(id)
            val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
            val height = options.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val width = options.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            val layout = selectWidgetLayout(width, height)
            manager.updateAppWidget(id, buildWidgetViews(context, dark, owner, status, word, layout, height, dueCount))
        }
    }

    companion object {
        internal fun selectWidgetLayout(widthDp: Int, heightDp: Int): Int = when {
            heightDp < 80 || widthDp < 110 -> R.layout.study_widget_tiny
            heightDp < 140 -> R.layout.study_widget_compact
            else -> R.layout.study_widget
        }

        internal fun buildWidgetViews(
            context: Context,
            dark: Boolean,
            owner: String?,
            status: String,
            word: WidgetWord?,
            layout: Int,
            height: Int,
            dueCount: Int? = null,
        ): RemoteViews {
            val palette = widgetPalette(dark)
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.WIDGET, true)
                .putExtra(MainActivity.WORD, word?.id)
                .putExtra(MainActivity.OWNER, owner)
            val open = PendingIntent.getActivity(context, 9, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return RemoteViews(context.packageName, layout).apply {
                setInt(R.id.widget_root, "setBackgroundResource", if (dark) R.drawable.widget_dark else R.drawable.widget_light)
                setTextViewText(R.id.widget_word, word?.word ?: status)
                setInt(R.id.widget_word, "setMaxLines", if (word == null) 2 else 1)
                setTextViewText(R.id.widget_meaning, word?.firstMeaning.orEmpty())
                setTextViewText(R.id.widget_status, if (word == null) "Mở fallEN ↗" else if (status == "Dữ liệu gần nhất") status else "Xem từ ↗")
                setTextColor(R.id.widget_word, palette.foreground)
                setTextColor(R.id.widget_meaning, palette.secondary)
                val due = dueCount?.takeIf { it > 0 }
                setTextViewText(R.id.widget_label, if (due == null) "Từ đã lưu" else "$due từ đến hạn")
                setTextColor(R.id.widget_label, if (due == null) palette.secondary else palette.accent)
                setTextColor(R.id.widget_title, palette.accent)
                setTextColor(R.id.widget_status, palette.accent)
                setInt(R.id.widget_rule, "setBackgroundColor", palette.rule)
                if (layout == R.layout.study_widget) {
                    val extra = word?.additionalContent()?.takeIf { height >= 200 }
                    setViewVisibility(R.id.widget_extra_label, if (extra == null) View.GONE else View.VISIBLE)
                    setViewVisibility(R.id.widget_extra_text, if (extra == null) View.GONE else View.VISIBLE)
                    setTextViewText(R.id.widget_extra_label, extra?.first.orEmpty())
                    setTextViewText(R.id.widget_extra_text, extra?.second.orEmpty())
                    setInt(R.id.widget_extra_text, "setMaxLines", ((height - 150) / 18).coerceIn(2, 16))
                    setTextColor(R.id.widget_extra_label, palette.accent)
                    setTextColor(R.id.widget_extra_text, palette.secondary)
                }
                setOnClickPendingIntent(R.id.widget_root, open)
            }
        }

        internal fun refresh(context: Context) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StudyWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, StudyWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
}
