package com.fallen.presentation.features.topics

import androidx.compose.ui.res.stringResource
import com.fallen.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fallen.core.errors.LearningException
import com.fallen.presentation.theme.LocalStudyPreferences
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.TopicLesson
import com.fallen.domain.model.topicMeaningId
import com.fallen.domain.model.Deck
import com.fallen.domain.model.Word
import com.fallen.presentation.components.*
import com.fallen.presentation.features.decks.DeckDetailHero
import com.fallen.presentation.features.decks.DeckWordRow
import com.fallen.presentation.features.decks.DeckWordsHeading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.fallen.domain.port.TopicRepository
import com.fallen.presentation.theme.Ink
import com.fallen.presentation.theme.Muted
import com.fallen.presentation.theme.Primary
import com.fallen.presentation.theme.Rule
import com.fallen.presentation.theme.White
import com.fallen.presentation.theme.SurfaceLow
import com.fallen.presentation.theme.Radius

@Composable
internal fun ColumnScope.TopicsScreen(
    store: TopicRepository,
    interests: List<String>,
    signedIn: Boolean,
    onLegacyDecks: () -> Unit,
    open: (LearningTopic) -> Unit,
) {
    var topics by remember(store) { mutableStateOf<List<LearningTopic>?>(null) }
    var loading by remember(store) { mutableStateOf(true) }
    var failed by remember(store) { mutableStateOf(false) }
    var retry by remember(store) { mutableIntStateOf(0) }
    LaunchedEffect(store, retry, interests, signedIn) {
        failed = false
        loading = true
        if (topics == null) topics = store.cachedTopics()
        try {
            val catalog = withTimeoutOrNull(12_000) { store.topics(interests, signedIn) }
            if (catalog == null) failed = true else topics = catalog
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    TopicsContent(
        catalog = topics,
        loading = loading,
        failed = failed,
        interests = interests,
        onRetry = { retry++ },
        onLegacyDecks = onLegacyDecks,
        open = open,
    )
}

@Composable
internal fun ColumnScope.TopicsContent(
    catalog: List<LearningTopic>?,
    loading: Boolean,
    failed: Boolean,
    interests: List<String>,
    onRetry: () -> Unit,
    onLegacyDecks: () -> Unit,
    open: (LearningTopic) -> Unit,
) {
    Header(
        title = "Chủ đề",
        trailing = catalog?.takeIf { it.isNotEmpty() }?.let { list ->
            { StatusPill("${list.size} chủ đề", tone = StatusTone.NEUTRAL) }
        },
    )
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when {
            maxWidth / scale >= 600.dp -> 3
            maxWidth / scale >= 288.dp -> 2
            else -> 1
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (catalog.isNullOrEmpty()) {
                when {
                    failed -> {
                        item { ErrorText("Chưa tải được chủ đề.", retry = onRetry) }
                        item { OutlineButton("Mở bộ từ", onClick = onLegacyDecks) }
                    }
                    loading || catalog == null -> {
                        item {
                            LearningListLoading("Đang tải chủ đề")
                        }
                    }
                    else -> {
                        item {
                            EmptyState(
                                title = "Chưa có chủ đề",
                                subtitle = "Hãy quay lại sau hoặc mở danh sách bộ từ sẵn có.",
                                icon = AppIcon.Decks,
                                actionLabel = "Mở bộ từ",
                                onAction = onLegacyDecks,
                            )
                        }
                    }
                }
            } else {
                if (loading) {
                    item {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                            color = Primary,
                            trackColor = Rule,
                        )
                    }
                }
                if (failed) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().testTag("topics_offline_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.dang_dung_ban_da_luu),
                                Modifier.weight(1f),
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            androidx.compose.material3.TextButton(
                                onClick = onRetry,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(stringResource(R.string.thu_lai)) }
                        }
                    }
                }
                val (favorites, others) = catalog.partition { it.id in interests }
                if (favorites.isNotEmpty()) {
                    item { SectionHeading("Theo sở thích của bạn") }
                    val favoriteRows = favorites.chunked(columns)
                    itemsIndexed(favoriteRows, key = { idx, row -> "fav_${idx}_${row.first().id}" }) { _, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { topic ->
                                TopicTile(topic, Modifier.weight(1f).fillMaxHeight(), row.size == 1, open)
                            }
                            if (row.size > 1) repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (others.isNotEmpty()) {
                    item { SectionHeading(if (favorites.isEmpty()) "Khám phá chủ đề" else "Chủ đề khác") }
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = White,
                            shape = Radius,
                            border = BorderStroke(1.dp, Rule),
                        ) {
                            Column {
                                others.forEachIndexed { index, topic ->
                                    if (index > 0) HorizontalDivider(color = Rule)
                                    TopicRow(topic, open)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicTile(topic: LearningTopic, modifier: Modifier, wide: Boolean, open: (LearningTopic) -> Unit) {
    Surface(
        onClick = { open(topic) },
        modifier = modifier.testTag("topic_${topic.id}"),
        shape = MaterialTheme.shapes.medium,
        color = White,
        border = BorderStroke(1.dp, Rule),
    ) {
        Column(Modifier.fillMaxWidth()) {
            TopicPhoto(topic, Modifier.fillMaxWidth().aspectRatio(if (wide) 2.35f else 1.45f))
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    topic.title,
                    color = Ink,
                    style = MaterialTheme.typography.titleSmall,
                )
                topicDescription(topic.id)?.let { desc ->
                    Text(
                        desc,
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        minLines = if (wide) 1 else 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopicRow(topic: LearningTopic, open: (LearningTopic) -> Unit) {
    Surface(
        onClick = { open(topic) },
        modifier = Modifier.fillMaxWidth().testTag("topic_${topic.id}"),
        color = White,
    ) {
        Row(
            Modifier.heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopicPhoto(topic, Modifier.size(64.dp, 56.dp).clip(MaterialTheme.shapes.small))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    topic.title,
                    color = Ink,
                    style = MaterialTheme.typography.titleSmall,
                )
                topicDescription(topic.id)?.let { desc ->
                    Text(
                        desc,
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FallenIcon(AppIcon.Next, Modifier.size(18.dp), tint = Muted)
        }
    }
}

@Composable
internal fun ColumnScope.TopicDetailScreen(
    store: TopicRepository,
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
            store.refreshCollection(topic.id, signedIn)
        }
    }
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
    TopicDetailContent(
        topic = topic,
        displayed = lesson,
        loading = loading,
        busy = busy,
        requesting = requesting,
        exhausted = exhausted,
        failure = failure,
        actionError = actionError,
        studyError = studyError,
        audioError = audioError,
        onBack = onBack,
        onRetry = { retry++ },
        onStudyMore = ::studyMore,
        onWord = onWord,
        onPlay = onPlay,
        study = study,
    )
}

@Composable
internal fun ColumnScope.TopicDetailContent(
    topic: LearningTopic,
    displayed: TopicLesson?,
    loading: Boolean,
    busy: Boolean,
    requesting: Boolean,
    exhausted: Boolean,
    failure: String?,
    actionError: String?,
    studyError: String?,
    audioError: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStudyMore: () -> Unit,
    onWord: (Word) -> Unit,
    onPlay: (Word) -> Unit,
    study: (TopicLesson, Int) -> Unit,
) {
    val reduceMotion = LocalStudyPreferences.current.reduceMotion
    val words = displayed?.words.orEmpty()
    val learned = displayed?.learnedMeaningIds.orEmpty()
    val remaining = words.filterNot { it.topicMeaningId in learned }
    val learnedWords = words.filter { it.topicMeaningId in learned }
    val canReview = exhausted && remaining.isEmpty() && learnedWords.isNotEmpty()
    var showAll by rememberSaveable(topic.id) { mutableStateOf(false) }

    Header("Chủ đề", onBack)
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("topic_detail_list"),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DeckDetailHero(
                Deck(
                    id = topic.id,
                    revisionId = displayed?.releaseId.orEmpty(),
                    name = topic.title,
                    description = topicDescription(topic.id).orEmpty(),
                    topic = "Từ vựng",
                    image = topicImage(topic.id),
                    count = words.size,
                ),
            ) {
                if (displayed != null) {
                    TopicHeroFooter(displayed.level, learnedWords.size, words.size, reduceMotion)
                }
            }
        }
        failure?.let { err ->
            item {
                if (displayed != null) {
                    StatusBanner(
                        message = "Bản đã lưu",
                        tone = StatusTone.WARNING,
                        actionLabel = "Thử lại",
                        onAction = onRetry,
                        modifier = Modifier.testTag("topic_offline_banner"),
                    )
                } else {
                    ErrorText(err, retry = onRetry)
                }
            }
        }
        if (loading && displayed == null) {
            item { CenterLoading() }
        }
        if (displayed != null && words.isNotEmpty()) {
            item {
                ActionButton(
                    label = when {
                        canReview -> "Ôn lại từ đã học"
                        remaining.isEmpty() -> "Học thêm từ"
                        else -> "Học ngay"
                    },
                    modifier = Modifier.testTag("start_topic"),
                    enabled = !busy && !requesting,
                    loading = busy || requesting,
                    onClick = {
                        when {
                            canReview -> study(displayed.copy(words = learnedWords, reviewOnly = true), 0)
                            remaining.isEmpty() -> onStudyMore()
                            else -> study(displayed.copy(words = remaining), 0)
                        }
                    },
                )
            }
            if (!canReview && learnedWords.isNotEmpty()) {
                item {
                    OutlineButton(
                        label = "Ôn lại từ đã học",
                        modifier = Modifier.testTag("review_topic_learned"),
                        enabled = !busy && !requesting,
                        onClick = { study(displayed.copy(words = learnedWords, reviewOnly = true), 0) },
                    )
                }
            }
            if (canReview) {
                item {
                    StatusBanner(
                        message = "Bạn đã học hết các từ phù hợp hiện có.",
                        tone = StatusTone.INFO,
                        actionLabel = "Kiểm tra từ mới",
                        onAction = if (!busy && !requesting) onStudyMore else null,
                        modifier = Modifier.testTag("topic_check_more_banner"),
                    )
                }
            } else if (exhausted && remaining.isEmpty()) {
                item {
                    StatusBanner(
                        message = "Chưa có thêm từ phù hợp.",
                        tone = StatusTone.INFO,
                    )
                }
            }
            actionError?.let { err ->
                item { ErrorText(err, retry = if (!requesting) onStudyMore else null) }
            }
            studyError?.let { err ->
                item { ErrorText(err) }
            }
            audioError?.let { err ->
                item {
                    StatusBanner(
                        message = err,
                        tone = StatusTone.WARNING,
                        modifier = Modifier.testTag("topic_audio_error"),
                    )
                }
            }
            item { DeckWordsHeading("Từ vựng của bạn", displayed.total) }
            val visibleWords = if (showAll) words else words.take(3)
            itemsIndexed(
                visibleWords,
                key = { index, word -> "${word.id}:${word.meanings.firstOrNull()?.id ?: index}:$index" },
            ) { index, word ->
                DeckWordRow(
                    word = word,
                    onOpen = { onWord(word) },
                    onPlay = { onPlay(word) },
                    onStudy = { if (!busy && !requesting) study(displayed, index) },
                    showDivider = index < visibleWords.lastIndex,
                    studyEnabled = !busy && !requesting,
                )
            }
            if (words.size > 3) {
                item {
                    OutlineButton(
                        label = if (showAll) "Thu gọn" else "Xem danh sách từ",
                        modifier = Modifier.testTag("deck_words_toggle"),
                        onClick = { showAll = !showAll },
                    )
                }
            }
        } else if (displayed != null) {
            actionError?.let { err ->
                item { ErrorText(err, retry = if (!requesting) onStudyMore else null) }
            }
            studyError?.let { err ->
                item { ErrorText(err) }
            }
            item {
                EmptyState(
                    title = "Chưa có từ gợi ý",
                    subtitle = "Hãy thử một chủ đề khác hoặc tải lại.",
                    icon = AppIcon.Decks,
                    actionLabel = "Tải lại",
                    onAction = onRetry,
                )
            }
        }
    }
}

@Composable
private fun TopicHeroFooter(level: String, learnedCount: Int, totalCount: Int, reduceMotion: Boolean) {
    val fraction = if (totalCount > 0) (learnedCount.toFloat() / totalCount).coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (reduceMotion) snap() else tween(260),
        label = "topic_progress",
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusPill("Trình độ $level", tone = StatusTone.INFO)
            if (totalCount > 0) {
                StatusPill(
                    "$learnedCount/$totalCount từ đã học",
                    tone = if (learnedCount >= totalCount) StatusTone.SUCCESS else StatusTone.NEUTRAL,
                    icon = if (learnedCount >= totalCount) AppIcon.Check else null,
                )
            }
        }
        if (totalCount > 0) {
            LinearProgressIndicator(
                progress = { animatedFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = Primary,
                trackColor = Rule,
            )
        }
    }
}

@Composable
private fun TopicPhoto(topic: LearningTopic, modifier: Modifier) {
    Asset(
        filename = topicImage(topic.id),
        modifier = modifier.background(SurfaceLow),
        scale = ContentScale.Crop,
        fallback = {
            Box(
                Modifier.fillMaxSize().background(SurfaceLow),
                contentAlignment = Alignment.Center,
            ) {
                FallenIcon(AppIcon.Decks, Modifier.size(28.dp), tint = Primary)
            }
        },
    )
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
