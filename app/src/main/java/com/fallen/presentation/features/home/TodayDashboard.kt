package com.fallen.presentation.features.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fallen.presentation.components.*
import com.fallen.core.errors.LearningException
import com.fallen.data.remote.callable.LearningCallable
import com.fallen.data.remote.callable.asMap
import com.fallen.domain.model.Deck
import com.fallen.domain.store.DeckReader
import com.fallen.presentation.features.stats.StatsStore
import java.time.LocalDate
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
internal fun TodayDashboard(
    store: TodayStore,
    onReview: () -> Unit,
    openDeck: (Deck) -> Unit,
    onMatch: () -> Unit,
    onListen: () -> Unit,
    onStatistics: (LocalDate) -> Unit,
    onDiscover: (() -> Unit)? = null,
) {
    var data by remember(store) { mutableStateOf<Dashboard?>(null) }
    var error by remember(store) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, retry) {
        error = null
        try {
            data = store.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = if ((failure as? LearningException)?.code in setOf("UNAVAILABLE", "DEADLINE_EXCEEDED")) {
                "Chưa kết nối được. Bạn vẫn có thể tra cứu trên thiết bị."
            } else {
                "Chưa tải được lịch ôn tập hôm nay."
            }
        }
    }

    val dashboard = data
    val failure = error
    when {
        dashboard != null -> DashboardContent(dashboard, onReview, openDeck, onMatch, onListen, onDiscover) {
            onStatistics(dashboard.date)
        }
        failure != null -> {
            ErrorText(failure) { retry++ }
            onDiscover?.let { TodayDiscover(it) }
        }
        else -> FallenCard {
            Text("Đang tải lịch ôn tập", color = Muted, style = MaterialTheme.typography.bodyMedium)
            CenterLoading()
        }
    }
}

@Composable
private fun DashboardContent(
    data: Dashboard,
    onReview: () -> Unit,
    openDeck: (Deck) -> Unit,
    onMatch: () -> Unit,
    onListen: () -> Unit,
    onDiscover: (() -> Unit)?,
    onStatistics: () -> Unit,
) {
    val latest = data.recent.firstOrNull()
    when {
        data.due > 0 -> TodayHero("Ôn tập hôm nay", "Từ đến hạn", "Bắt đầu ôn", onReview, count = data.due)
        latest != null -> TodayHero("Bộ học gần đây", latest.name, "Tiếp tục học", { openDeck(latest) }, supporting = "${latest.count} từ")
        onDiscover != null -> TodayDiscover(onDiscover, "Bạn đã ôn hết từ đến hạn hôm nay.")
        else -> TodayHero("Ôn tập hôm nay", "Đã ôn hết từ đến hạn", "Xem lịch ôn", onReview)
    }
    if (latest != null && data.due > 0) {
        SectionHeading("Tiếp tục học")
        StudyShortcut(latest.name, AppIcon.Decks, "${latest.count} từ") { openDeck(latest) }
    }
    SectionHeading("Luyện tập")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FeatureTile("Nối nghĩa", AppIcon.Match, Modifier.weight(1f), onClick = onMatch)
        FeatureTile("Nghe điền từ", AppIcon.Listen, Modifier.weight(1f), onClick = onListen)
    }
    StudyShortcut("Thống kê", AppIcon.Stats, "${data.streak} ngày học liên tiếp", onStatistics)
}

@Composable
internal fun TodayDiscover(onDiscover: () -> Unit, supporting: String? = null) {
    TodayHero("Học từ vựng", "Chọn bộ từ", "Khám phá bộ từ", onDiscover, supporting = supporting)
}

@Composable
private fun TodayHero(
    label: String,
    title: String,
    action: String,
    onClick: () -> Unit,
    count: Int? = null,
    supporting: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    FallenCard(color = colors.primaryContainer) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
                if (count != null) {
                    Text(count.toString(), color = colors.onPrimaryContainer, style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.SemiBold)
                }
                Text(title, Modifier.semantics { heading() }, color = colors.onPrimaryContainer,
                    style = if (count == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium)
            }
            if (LocalDensity.current.fontScale < 1.4f) CardMotif(Modifier.size(96.dp))
        }
        if (supporting != null) Text(supporting, color = colors.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
        ActionButton(action, Modifier.padding(top = 6.dp), onClick = onClick)
    }
}

@Composable
private fun CardMotif(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val line = colors.onPrimaryContainer.copy(alpha = 0.24f)
    Canvas(modifier) {
        val sheet = Size(size.width * 0.52f, size.height * 0.66f)
        val origin = Offset((size.width - sheet.width) / 2, (size.height - sheet.height) / 2)
        val corner = CornerRadius(10.dp.toPx())
        rotate(16f) {
            val offset = origin + Offset(6.dp.toPx(), 1.dp.toPx())
            drawRoundRect(colors.primary.copy(alpha = 0.10f), offset, sheet, corner)
            drawRoundRect(line, offset, sheet, corner, style = Stroke(1.dp.toPx()))
        }
        rotate(-12f) {
            drawRoundRect(colors.surface, origin, sheet, corner)
            drawRoundRect(line, origin, sheet, corner, style = Stroke(1.dp.toPx()))
            drawCircle(colors.tertiaryContainer, 8.dp.toPx(), origin + Offset(17.dp.toPx(), 17.dp.toPx()))
            drawLine(line, origin + Offset(sheet.width * 0.22f, sheet.height * 0.60f),
                origin + Offset(sheet.width * 0.78f, sheet.height * 0.60f), strokeWidth = 2.dp.toPx())
            drawLine(line, origin + Offset(sheet.width * 0.22f, sheet.height * 0.75f),
                origin + Offset(sheet.width * 0.60f, sheet.height * 0.75f), strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun StudyShortcut(title: String, icon: AppIcon, subtitle: String, onClick: () -> Unit) {
    FallenCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(Tint, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                FallenIcon(icon, Modifier.size(22.dp), tint = Primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Ink, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Muted)
        }
    }
}
