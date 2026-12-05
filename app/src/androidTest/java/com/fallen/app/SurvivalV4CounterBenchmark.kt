package com.fallen.app

import android.animation.ValueAnimator
import android.app.UiAutomation
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fallen.BuildConfig
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.store.awaitResult
import com.fallen.presentation.features.games.SurvivalV4Screen
import com.fallen.presentation.features.games.SurvivalV4Store
import com.fallen.presentation.features.games.SurvivalWriteJournal
import com.fallen.presentation.theme.FallenTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.ceil

class SurvivalV4CounterBenchmark {
    @Test fun measuresTheGuardCounterattackWithTheRealAndroidClock() {
        val args = InstrumentationRegistry.getArguments()
        val email = args.getString("survivalV4CounterEmail")
        val password = args.getString("survivalV4CounterPassword")
        assumeTrue(email != null && password != null)
        check(BuildConfig.USE_FIREBASE_EMULATORS && BuildConfig.FIREBASE_PROJECT_ID == "demo-fallen")
        check(ValueAnimator.areAnimatorsEnabled()) { "The benchmark needs Android animations enabled." }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val options = FirebaseOptions.Builder()
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setApplicationId("1:1234567890:android:321abc456def7890")
            .setApiKey("AIza" + "0".repeat(35))
            .build()
        val app = FirebaseApp.initializeApp(context, options, "survival-counter-${UUID.randomUUID()}")
        val auth = FirebaseAuth.getInstance(app)
        val metricsThread = HandlerThread("survival-counter-frames").apply { start() }
        try {
            val host = "127.0.0.1"
            auth.useEmulator(host, 9099)
            val functions = FirebaseFunctions.getInstance(app, "asia-southeast1").apply { useEmulator(host, 5001) }
            val learning = FirebaseLearningStore(functions, host)
            val owner = firebase {
                val signedIn = auth.signInWithEmailAndPassword(checkNotNull(email), checkNotNull(password)).awaitResult()
                checkNotNull(signedIn.user?.uid)
            }
            val journal = SurvivalWriteJournal(context, "v4:$owner")
            val store = SurvivalV4Store(learning.callable, journal)
            val pending = firebase { checkNotNull(store.latest()) }
            val question = checkNotNull(pending.question)
            val meaning = firebase {
                learning.search(question.prompt).items.single { it.spelling == question.prompt }.meanings.first().text
            }
            check(meaning in question.options)
            val frames = ConcurrentLinkedQueue<Frame>()
            val phases = listOf(
                "UI wait" to FrameMetrics.UNKNOWN_DELAY_DURATION,
                "layout" to FrameMetrics.LAYOUT_MEASURE_DURATION,
                "draw" to FrameMetrics.DRAW_DURATION,
                "sync" to FrameMetrics.SYNC_DURATION,
                "issue" to FrameMetrics.COMMAND_ISSUE_DURATION,
                "swap" to FrameMetrics.SWAP_BUFFERS_DURATION,
            ) + if (Build.VERSION.SDK_INT >= 31) listOf("GPU" to FrameMetrics.GPU_DURATION) else emptyList()
            val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
                frames.add(Frame(
                    metrics.getMetric(FrameMetrics.VSYNC_TIMESTAMP),
                    metrics.getMetric(FrameMetrics.TOTAL_DURATION),
                    dropped,
                    LongArray(phases.size) { metrics.getMetric(phases[it].second) },
                    if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else -1,
                ))
            }
            var refreshRate = 0f
            val automation = instrumentation.uiAutomation
            val measuredInterval = CompletableFuture<LongRange>()
            val (idleInterval, playbackInterval) = ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    refreshRate = checkNotNull(activity.window.decorView.display).refreshRate
                    activity.window.addOnFrameMetricsAvailableListener(listener, Handler(metricsThread.looper))
                    activity.setContent {
                        FallenTheme {
                            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                                SurvivalV4Screen(
                                    learning,
                                    silentSpeech,
                                    owner,
                                    onAnimationMeasured = { start, end -> measuredInterval.complete(start..end) },
                                ) {}
                            }
                        }
                    }
                }
                try {
                    val answer = awaitNode(automation, meaning, scroll = true)
                    val button = generateSequence(answer) { it.parent }.first { it.isClickable }
                    SystemClock.sleep(300)
                    val idleStart = System.nanoTime()
                    SystemClock.sleep(1_000)
                    val idleEnd = System.nanoTime()
                    assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                    val animation = measuredInterval.get(10, TimeUnit.SECONDS)
                    SystemClock.sleep(100)
                    (idleStart..idleEnd) to animation
                } finally {
                    scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener) }
                }
            }
            val completed = firebase { checkNotNull(store.latest()) }
            assertEquals(pending.answers + 1, completed.answers)
            assertEquals(pending.version + 1, completed.version)
            val feedback = checkNotNull(completed.feedback)
            assertTrue(feedback.correct)
            check(feedback.events.filter { it.type == "CounterHit" }.map { it.upgradeId } == listOf("R05", "E04"))
            check(checkNotNull(completed.combat).enemyHp == 3.0)

            val reports = frames.filter { it.vsync in playbackInterval && it.duration > 0 }
            val observed = reports.groupBy { it.vsync }.values.map { group -> group.maxBy { it.duration } }.sortedBy { it.vsync }
            val times = observed.map { it.vsync }
            check(times.size >= 8) { "Only ${times.size} frame timestamps in the playback window." }
            val span = (times.last() - times.first()) / 1e9
            val p95 = p95Millis(observed.map { it.duration })
            val slowGaps = times.zipWithNext().count { (first, second) -> (second - first) / 1e6 > 1500 / refreshRate }
            val idleFrames = frames.asSequence().filter { it.vsync in idleInterval && it.duration > 0 }
                .map { it.vsync }.distinct().count()
            val summary = String.format(
                Locale.ROOT,
                "V4 counter: %s, %.2f Hz; %d idle frames in 1 s; %d combat frames over %.3f s, %.1f FPS by actual vsync; render P95 %.2f ms; %d long gaps, %d dropped metric reports.",
                Build.MODEL, refreshRate, idleFrames, times.size, span, (times.size - 1) / span,
                p95, slowGaps, reports.sumOf { it.dropped },
            )
            val phaseSummary = phases.mapIndexedNotNull { index, (name, _) ->
                val samples = observed.map { it.phases[index] }.filter { it >= 0 }
                if (samples.isEmpty()) null else String.format(Locale.ROOT, "%s %.2f ms", name, p95Millis(samples))
            }
            val deadlines = observed.filter { it.deadline > 0 }
            val deadlineSummary = if (deadlines.isEmpty()) "" else
                " Deadline missed: ${deadlines.count { it.duration >= it.deadline }}/${deadlines.size} frames."
            instrumentation.sendStatus(2, Bundle().apply {
                putString("stream", "\n$summary\nPhase P95: ${phaseSummary.joinToString(", ")}.$deadlineSummary\n")
            })
        } finally {
            metricsThread.quitSafely()
            auth.signOut()
            app.delete()
        }
    }

    private data class Frame(val vsync: Long, val duration: Long, val dropped: Int, val phases: LongArray, val deadline: Long)

    private fun p95Millis(samples: List<Long>) = samples.sorted()[ceil(samples.size * .95).toInt() - 1] / 1e6

    private fun awaitNode(automation: UiAutomation, text: String, scroll: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 10_000
        var nextScroll = SystemClock.uptimeMillis() + 2_000
        while (SystemClock.uptimeMillis() < deadline) {
            automation.findNode { it.isVisibleToUser && it.text?.toString() == text }?.let { return it }
            if (scroll && SystemClock.uptimeMillis() >= nextScroll) {
                automation.findNode { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                nextScroll += 1_000
            }
            SystemClock.sleep(12)
        }
        error("Could not find visible text: $text")
    }

    private fun UiAutomation.findNode(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (matches(node)) return node
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(::find)?.let { return it }
            }
            return null
        }
        return rootInActiveWindow?.let(::find)
    }

    private fun <T> firebase(action: suspend () -> T) = runBlocking { withTimeout(20_000) { action() } }
}
