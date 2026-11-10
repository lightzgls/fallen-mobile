package com.fallen.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.widget.RemoteViews
import com.fallen.R
import com.fallen.app.MainActivity
import com.fallen.app.di.LearningGraph
import com.fallen.data.local.Appearance
import com.fallen.domain.model.Word
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

private data class WidgetWord(val id: String, val word: String, val part: String, val meaning: String)

class StudyWidget : AppWidgetProvider() {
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
        val owner = runCatching { graph.auth().currentUser?.uid }.getOrNull()
        val cache = context.getSharedPreferences("study_widget", Context.MODE_PRIVATE)
        val dark = when (prefs.appearance) {
            Appearance.DARK -> true
            Appearance.LIGHT -> false
            Appearance.SYSTEM ->
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        if (owner == null) {
            cache.edit().clear().apply()
            manager.updateAppWidget(ids, views(context, dark, null, "Đăng nhập để xem từ"))
            return
        }

        val cached = cache.getString("word", null)?.let { decode(it, owner) }
        if (cached == null) manager.updateAppWidget(ids, views(context, dark, owner, "Đang tải từ…"))
        val slot = System.currentTimeMillis() / (prefs.widgetMinutes.coerceAtLeast(30) * 60_000L)
        val result = try {
            withTimeoutOrNull(7_000) {
                val local = graph.localLearning(owner).widgetWord(slot)
                if (local != null) {
                    listOf(local)
                } else {
                    graph.firebase().saved().items.mapNotNull { it.word }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (graph.auth().currentUser?.uid != owner) return
        val next = result?.takeIf(List<Word>::isNotEmpty)?.let { words -> words[(slot % words.size).toInt()] }
        val word = next?.let { WidgetWord(it.id, it.spelling, it.meanings.firstOrNull()?.partOfSpeech.orEmpty(), it.meanings.firstOrNull()?.text.orEmpty()) }
        when {
            result == null && cached != null ->
                manager.updateAppWidget(ids, views(context, dark, owner, "Dữ liệu gần nhất", cached))
            result == null ->
                manager.updateAppWidget(ids, views(context, dark, owner, "Chưa tải được từ"))
            word == null -> {
                cache.edit().clear().apply()
                manager.updateAppWidget(ids, views(context, dark, owner, "Kho từ còn trống"))
            }
            else -> {
                val data = JSONObject().put("owner", owner).put("id", word.id)
                    .put("word", word.word).put("part", word.part).put("meaning", word.meaning)
                cache.edit().putString("word", data.toString()).apply()
                manager.updateAppWidget(ids, views(context, dark, owner, "Chạm để xem chi tiết", word))
            }
        }
    }

    private fun decode(value: String, owner: String): WidgetWord? = runCatching {
        val json = JSONObject(value)
        if (json.getString("owner") != owner) return null
        WidgetWord(json.getString("id"), json.getString("word"), json.getString("part"), json.getString("meaning"))
    }.getOrNull()

    private fun views(context: Context, dark: Boolean, owner: String?, status: String, word: WidgetWord? = null): RemoteViews {
        val foreground = if (dark) Color.rgb(229, 236, 250) else Color.rgb(33, 49, 77)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.WIDGET, true)
            .putExtra(MainActivity.WORD, word?.id)
            .putExtra(MainActivity.OWNER, owner)
        val open = PendingIntent.getActivity(context, 9, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return RemoteViews(context.packageName, R.layout.study_widget).apply {
            setInt(R.id.widget_root, "setBackgroundResource", if (dark) R.drawable.widget_dark else R.drawable.widget_light)
            setTextViewText(R.id.widget_word, word?.word ?: status)
            setTextViewText(R.id.widget_meaning, word?.let { listOf(it.part, it.meaning).filter(String::isNotBlank).joinToString(" · ") }.orEmpty())
            setTextViewText(R.id.widget_status, if (word == null) "Mở fallEN" else status)
            listOf(R.id.widget_title, R.id.widget_word, R.id.widget_meaning, R.id.widget_status).forEach {
                setTextColor(it, foreground)
            }
            setOnClickPendingIntent(R.id.widget_root, open)
        }
    }

    companion object {
        internal fun refresh(context: Context) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StudyWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(Intent(context, StudyWidget::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}
