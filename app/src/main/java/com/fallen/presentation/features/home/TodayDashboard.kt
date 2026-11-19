package com.fallen.presentation.features.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Deck
import com.fallen.domain.store.DeckReader
import com.fallen.presentation.features.stats.StatsStore
import com.fallen.presentation.features.stats.TodayStats
import java.time.LocalDate
import com.fallen.presentation.components.OutlineButton
import com.fallen.presentation.components.DisclosureSection
import com.fallen.presentation.components.Primary
import com.fallen.presentation.components.Radius
import com.fallen.presentation.components.Tint
import kotlinx.coroutines.CancellationException

internal data class Dashboard(
    val date: LocalDate,
    val due: Int,
    val activities: Int,
    val streak: Int,
    val remembered: Int,
    val matchBest: Int,
    val listenBest: Int,
    val recent: List<Deck>,
)

internal class TodayStore(private val callable: LearningCallable, private val decks: DeckReader) {
    val stats = StatsStore(callable)

    internal suspend fun load(): Dashboard {
        val response = callable.call("getDashboard", emptyMap())
        val recent = (response["recentSets"] as? List<*>).orEmpty().mapNotNull { it.asMap()["wordSetId"] as? String }
        val available = if (recent.isEmpty()) emptyMap() else try {
            decks.decks().associateBy(Deck::id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: LearningException) {
            emptyMap()
        }
        return Dashboard(
            date = LocalDate.parse(response["asOfDay"] as? String ?: throw LearningException("INVALID_RESPONSE")),
            due = response.number("dueCount"),
            activities = (response["today"].asMap()["totalCount"] as? Number)?.toInt() ?: 0,
            streak = response.number("studyStreak"),
            remembered = response.number("learnedCount"),
            matchBest = response.number("matchBest"),
            listenBest = response.number("listenBest"),
            recent = recent.mapNotNull(available::get),
        )
    }

    private fun Map<String, Any?>.number(field: String) =
        (get(field) as? Number)?.toInt() ?: throw LearningException("INVALID_RESPONSE")
}

@Composable
internal fun TodayDashboard(store: TodayStore, onReview: () -> Unit, openDeck: (Deck) -> Unit, onMatch: () -> Unit, onListen: () -> Unit) {
    var data by remember(store) { mutableStateOf<Dashboard?>(null) }
    var error by remember(store) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, retry) {
        error = false
        try {
            data = store.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }

    val dashboard = data
    when {
        dashboard != null -> DashboardContent(dashboard, store.stats, onReview, openDeck, onMatch, onListen)
        error -> {
            Text("Chưa tải được dữ liệu hôm nay.", color = MaterialTheme.colorScheme.error)
            OutlinedButton({ retry++ }) { Text("Thử lại") }
        }
        else -> LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun DashboardContent(data: Dashboard, stats: StatsStore, onReview: () -> Unit, openDeck: (Deck) -> Unit, onMatch: () -> Unit, onListen: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = Radius, colors = CardDefaults.cardColors(containerColor = Tint), border = BorderStroke(1.dp, Primary.copy(alpha = 0.15f))) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(data.due.toString(), style = MaterialTheme.typography.headlineMedium, color = Primary)
                Text("Từ đến hạn ôn", style = MaterialTheme.typography.bodyMedium)
            }
            Button(onReview, enabled = data.due > 0, shape = Radius, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (data.due > 0) "Ôn nhanh" else "Đã ôn hết")
            }
        }
    }
    if (data.recent.isNotEmpty()) {
        Text("Học tiếp", style = MaterialTheme.typography.titleMedium)
        val latest = data.recent.first()
        OutlineButton(latest.name, onClick = { openDeck(latest) })
        if (data.recent.size > 1) DisclosureSection("Các bộ đã học gần đây") {
            data.recent.drop(1).forEach { deck -> OutlineButton(deck.name, onClick = { openDeck(deck) }) }
        }
    }
    DisclosureSection("Hoạt động hôm nay") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TodayCount(data.activities.toString(), "Hoạt động", Modifier.weight(1f))
            TodayCount("${data.streak} ngày", "Chuỗi ngày hiện tại", Modifier.weight(1f))
            TodayCount(data.remembered.toString(), "Từ từng ghi nhớ", Modifier.weight(1f))
        }
        TodayStats(stats, data.date)
    }
    DisclosureSection("Luyện tập") {
        OutlineButton("Nối nghĩa · Kỷ lục ${data.matchBest}", onClick = onMatch)
        OutlineButton("Nghe điền từ · Kỷ lục ${data.listenBest}", onClick = onListen)
    }
}

@Composable
private fun TodayCount(value: String, title: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
