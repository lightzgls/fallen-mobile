package com.fallen.presentation.features.survival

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
import com.fallen.presentation.theme.FallenTheme
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.ceil

class SurvivalV4CounterBenchmark {
    @Test fun measuresTheGuardCounterattackWithTheRealAndroidClock() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("survivalV4Benchmark") == "true")
        check(ValueAnimator.areAnimatorsEnabled()) { "The benchmark needs Android animations enabled." }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val metricsThread = HandlerThread("survival-counter-frames").apply { start() }
        try {
            val engine = ScriptedEngine(counterattack())
            val meaning = "Chuyến đi"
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
                                SurvivalV4ForEngine(
                                    engine,
                                    silentSpeech,
                                    owner = "counter-benchmark",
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
        }
    }

    /** A guarded attack that R05 and E04 strike back at, the busiest turn on screen. */
    private fun counterattack() = object : RunScript {
        private val waiting = mapOf(
            "id" to "counter", "version" to 1, "status" to "BATTLE",
            "encounter" to mapOf("number" to 2, "stage" to 1, "enemy" to "GOBLIN", "background" to "FOREST"),
            "heroHp" to 80, "heroMaxHp" to 100, "energy" to 1, "maxEnergy" to 5, "tokens" to 0, "wins" to 1,
            "answers" to 4, "correct" to 4, "rest" to false,
            "combat" to mapOf(
                "enemyHp" to 20, "enemyMaxHp" to 32, "enemyShieldHp" to 0, "intent" to "ATTACK", "guardAvailable" to true, "action" to "GUARD",
            ),
            "question" to mapOf(
                "id" to "q1", "kind" to "MEANING", "prompt" to "journey", "letters" to emptyList<String>(),
                "options" to listOf("Sân ga", "Chuyến đi", "Hành khách", "Lịch trình"),
            ),
        )

        override suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> = when (name) {
            "getRun" -> mapOf("run" to waiting)
            "answerSurvivalV4" -> waiting - "question" + mapOf(
                "version" to 2, "answers" to 5, "correct" to 5, "energy" to 2,
                "combat" to mapOf(
                    "enemyHp" to 3, "enemyMaxHp" to 32, "enemyShieldHp" to 0, "intent" to "REST", "guardAvailable" to true,
                ),
                "feedback" to mapOf(
                    "correct" to true, "solution" to "Chuyến đi",
                    "events" to listOf(
                        mapOf("type" to "GuardCastSuccess"),
                        mapOf("type" to "EnemyIntentResolve", "kind" to "ATTACK", "change" to 0),
                        mapOf("type" to "BlockSuccess", "preventedDamage" to 6),
                        mapOf("type" to "EnergyGained", "amount" to 1),
                        mapOf("type" to "CounterHit", "upgradeId" to "R05", "damage" to 8, "shieldDamage" to 0),
                        mapOf("type" to "CounterHit", "upgradeId" to "E04", "damage" to 9, "shieldDamage" to 0),
                    ),
                ),
            )
            else -> error("Unexpected command $name")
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
