package com.fallen.presentation.features.topics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.data.store.LearningTopic
import com.fallen.data.store.TopicLesson
import com.fallen.data.store.TopicStore
import com.fallen.data.store.topicMeaningId
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.decks.DeckDetailHero
import com.fallen.presentation.features.decks.DeckWordRow
import com.fallen.presentation.features.decks.DeckWordsHeading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun ColumnScope.TopicsScreen(
    store: TopicStore,
    interests: List<String>,
    signedIn: Boolean,
    onLegacyDecks: () -> Unit,
    open: (LearningTopic) -> Unit,
) {
    var topics by remember(store) { mutableStateOf<List<LearningTopic>?>(null) }
    var failed by remember(store) { mutableStateOf(false) }
    var retry by remember(store) { mutableIntStateOf(0) }
    LaunchedEffect(store, retry, interests, signedIn) {
        failed = false
        if (topics == null) topics = store.cachedTopics()
        try {
            val catalog = withTimeoutOrNull(12_000) { store.topics(interests, signedIn) }
            if (catalog == null) failed = true else topics = catalog
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    Header("Chủ đề")
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val catalog = topics
        if (catalog.isNullOrEmpty()) {
            when {
                failed -> ErrorText("Chưa tải được chủ đề.") { retry++ }
                catalog == null -> CenterLoading()
                else -> EmptyState("Chưa có chủ đề", "Hãy quay lại sau.")
            }
            if (failed || catalog != null) OutlineButton("Mở bộ từ", onClick = onLegacyDecks)
        } else {
            val (favorites, others) = catalog.partition { it.id in interests }
            if (favorites.isNotEmpty()) {
                Text("Theo sở thích của bạn", color = Ink, style = MaterialTheme.typography.titleMedium)
                favorites.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { topic -> TopicTile(topic, Modifier.weight(1f), open) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (others.isNotEmpty()) {
                Text(if (favorites.isEmpty()) "Khám phá chủ đề" else "Chủ đề khác", color = Ink,
                    style = MaterialTheme.typography.titleMedium)
                Surface(Modifier.fillMaxWidth(), color = White, shape = MaterialTheme.shapes.medium) {
                    Column {
                        others.forEachIndexed { index, topic ->
                            if (index > 0) HorizontalDivider(color = Rule)
                            TopicRow(topic, open)
                        }
                    }
                }
            }
            if (failed) ErrorText("Đang hiển thị danh sách đã lưu.") { retry++ }
        }
    }
}

@Composable
private fun TopicTile(topic: LearningTopic, modifier: Modifier, open: (LearningTopic) -> Unit) {
    Surface({ open(topic) }, modifier.testTag("topic_${topic.id}"), shape = MaterialTheme.shapes.medium, color = White) {
        Column {
            TopicPhoto(topic, Modifier.fillMaxWidth().aspectRatio(1.6f))
            Column(Modifier.padding(12.dp)) {
                Text(topic.title, color = Ink, style = MaterialTheme.typography.titleSmall)
                topicDescription(topic.id)?.let {
                    Text(it, color = Muted, style = MaterialTheme.typography.bodySmall, minLines = 2)
                }
            }
        }
    }
}

@Composable
private fun TopicRow(topic: LearningTopic, open: (LearningTopic) -> Unit) {
    Surface({ open(topic) }, Modifier.fillMaxWidth().testTag("topic_${topic.id}"), color = White) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            TopicPhoto(topic, Modifier.size(54.dp, 45.dp).clip(MaterialTheme.shapes.extraSmall))
            Column(Modifier.weight(1f)) {
                Text(topic.title, color = Ink, style = MaterialTheme.typography.titleSmall)
                topicDescription(topic.id)?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
            }
            FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Muted)
        }
    }
}

@Composable
internal fun ColumnScope.TopicDetailScreen(
    store: TopicStore,
    topic: LearningTopic,
    level: String?,
    interests: List<String>,
    signedIn: Boolean,
    busy: Boolean,
    studyError: String?,
    audioError: String?,
    onBack: () -> Unit,
    onWord: (Word) -> Unit,
    onPlay: (Word) -> Unit,
    study: (TopicLesson, Int) -> Unit,
) {
    var lesson by remember(store, topic.id) { mutableStateOf<TopicLesson?>(null) }
    var loading by remember(store, topic.id) { mutableStateOf(true) }
    var failure by remember(store, topic.id) { mutableStateOf<String?>(null) }
    var retry by remember(store, topic.id) { mutableIntStateOf(0) }
    var requesting by remember(store, topic.id) { mutableStateOf(false) }
    var actionError by remember(store, topic.id) { mutableStateOf<String?>(null) }
    var exhausted by remember(store, topic.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val offlineRevision by store.offlineRevision.collectAsState()
    LaunchedEffect(store, topic.id, level, offlineRevision) {
        store.cachedOfflineCollection(topic.id, level)?.let { lesson = it }
    }
    LaunchedEffect(store, topic.id, level, interests, signedIn, retry) {
        failure = null
        loading = true
        if (lesson == null) lesson = store.cachedOfflineCollection(topic.id, level) ?: store.cachedLesson(topic.id)
        try {
            val fresh = withTimeoutOrNull(12_000) { store.collection(topic.id, level, interests, signedIn) }
            if (fresh == null) failure = "Chưa tải được từ gợi ý." else lesson = fresh
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = if ((e as? LearningException)?.code == "RELEASE_UNAVAILABLE") {
                "Từ vựng cho chủ đề này chưa sẵn sàng."
            } else "Chưa tải được từ gợi ý."
        } finally {
            loading = false
        }
        if (lesson != null) {
            try {
                withTimeoutOrNull(12_000) { store.syncOfflineTopic(topic.id, signedIn, pull = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline study can use the last downloaded pack.
            }
        }
    }
    val displayed = lesson
    val words = displayed?.words.orEmpty()
    val learned = displayed?.learnedMeaningIds.orEmpty()
    val remaining = words.filterNot { it.topicMeaningId in learned }
    val learnedWords = words.filter { it.topicMeaningId in learned }
    val canReview = exhausted && remaining.isEmpty() && learnedWords.isNotEmpty()
    fun studyMore() {
        scope.launch {
            requesting = true
            actionError = null
            try {
                val batch = withTimeoutOrNull(12_000) {
                    store.lesson(topic.id, level, interests, signedIn, refreshPackIfEmpty = true)
                }
                    ?: throw LearningException("DEADLINE_EXCEEDED")
                exhausted = batch.words.isEmpty()
                if (!exhausted) study(batch, 0)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = "Chưa tải được từ mới."
            } finally {
                requesting = false
            }
        }
    }
    var showAll by rememberSaveable(topic.id) { mutableStateOf(false) }
    Header("Chủ đề", onBack)
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DeckDetailHero(Deck(topic.id, displayed?.releaseId.orEmpty(), topic.title,
                description = topicDescription(topic.id).orEmpty(), topic = "Từ vựng",
                image = topicImage(topic.id), count = words.size)) {
                if (displayed != null) {
                    Text("Gợi ý cho trình độ ${displayed.level}", color = Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (displayed != null && words.isNotEmpty()) {
            item {
                ActionButton(
                    when {
                        canReview -> "Ôn lại từ đã học"
                        remaining.isEmpty() -> "Học thêm từ"
                        else -> "Học ngay"
                    },
                    Modifier.testTag("start_topic"), enabled = !busy && !requesting,
                    onClick = {
                        when {
                            canReview -> study(displayed.copy(words = learnedWords, reviewOnly = true), 0)
                            remaining.isEmpty() -> studyMore()
                            else -> study(displayed.copy(words = remaining), 0)
                        }
                    },
                )
            }
            if (!canReview && learnedWords.isNotEmpty()) item {
                TextButton(
                    onClick = { study(displayed.copy(words = learnedWords, reviewOnly = true), 0) },
                    enabled = !busy && !requesting,
                ) { Text("Ôn lại từ đã học") }
            }
            if (canReview) item {
                Text("Bạn đã học hết các từ phù hợp hiện có.", color = Muted,
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = ::studyMore, enabled = !requesting) { Text("Kiểm tra từ mới") }
            } else if (exhausted && remaining.isEmpty()) item {
                Text("Chưa có thêm từ phù hợp.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            item { DeckWordsHeading("Từ vựng của bạn", displayed.total) }
            itemsIndexed(if (showAll) words else words.take(3)) { index, word ->
                DeckWordRow(word, { onWord(word) }, { onPlay(word) }, { if (!busy) study(displayed, index) })
            }
            if (words.size > 3) item {
                OutlineButton(if (showAll) "Thu gọn" else "Xem danh sách từ",
                    modifier = Modifier.testTag("deck_words_toggle"), onClick = { showAll = !showAll })
                }
        } else if (displayed != null) {
            item { EmptyState("Chưa có từ gợi ý", "Hãy thử một chủ đề khác.") }
        }
        if ((loading && displayed == null) || busy || requesting) item { CenterLoading() }
        actionError?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        failure?.let { item { ErrorText(if (displayed != null) "Đang hiển thị bài đã lưu." else it) { retry++ } } }
        studyError?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        audioError?.let { item { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) } }
    }
}

@Composable
private fun TopicPhoto(topic: LearningTopic, modifier: Modifier) {
    Asset(topicImage(topic.id), modifier, scale = ContentScale.Crop)
}

private fun topicImage(id: String): String = when (id) {
    "food", "daily", "travel", "camping", "work" -> "topic-$id.jpg"
    else -> "topic-daily.jpg"
}

private fun topicDescription(id: String): String? = when (id) {
    "food" -> "Gọi món, hỏi giá và thanh toán"
    "daily" -> "Thói quen và việc nhà"
    "travel" -> "Mua vé và tìm đường"
    "camping" -> "Chuẩn bị đồ và dựng lều"
    "work" -> "Họp và lên lịch làm việc"
    else -> null
}
