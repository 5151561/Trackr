package com.trackr.baselineprofile

import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.regex.Pattern

/** 仅由 scripts/motion-probe.sh 显式运行。测量控件可见延迟，帧统计独立取同一进程的增量。 */
class MotionProbe {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val device by lazy { UiDevice.getInstance(instrumentation) }
    private val pkg: String by lazy {
        args.getString("targetPkg")?.takeIf { it.isNotBlank() } ?: targetPackage
    }
    private fun text(pattern: String) = By.pkg(pkg).text(Pattern.compile(pattern))
    private fun desc(label: String) = By.pkg(pkg).desc(label)
    private fun now() = SystemClock.elapsedRealtime()
    private fun report(result: String) = instrumentation.sendStatus(2, Bundle().apply { putString("motion", result) })

    private fun find(selector: BySelector, timeout: Long = 3500): UiObject2? {
        val deadline = now() + timeout
        do {
            device.findObject(selector)?.let { return it }
            SystemClock.sleep(16)
        } while (now() < deadline)
        return null
    }

    private fun requireNode(selector: BySelector): UiObject2 =
        checkNotNull(find(selector)) { "未找到控件 $selector，请检查前台页面和实时车辆" }

    private fun measure(expected: BySelector, action: () -> Unit): Long {
        val start = now()
        action()
        requireNode(expected)
        val elapsed = now() - start
        // 控件出现后留出退场时间，避免下一次点击被 dropUnlessResumed 丢弃。
        SystemClock.sleep(400)
        return elapsed
    }

    private fun frames(): Pair<String, List<Int>> {
        val lines = device.executeShellCommand("dumpsys gfxinfo $pkg").lines()
        val values = listOf("Total frames rendered:", "Janky frames:", "Number Slow UI thread:").map { label ->
            lines.first { it.startsWith(label) }.substringAfter(':').trim().substringBefore(' ').toInt()
        }
        val histogram = lines.first { it.startsWith("HISTOGRAM:") }.substringAfter(": ")
            .trim().split(" ").filter(String::isNotEmpty).flatMap {
                listOf(it.substringBefore("ms=").toInt(), it.substringAfter("ms=").toInt())
            }
        return lines.first { it.startsWith("Stats since:") } to (values + histogram)
    }

    private fun series(name: String, rounds: Int, operation: () -> Pair<Long, Long>) {
        repeat(2) { operation() }
        val (epoch, before) = frames()
        val samples = List(rounds) { operation() }
        val (end, after) = frames()
        check(epoch == end) { "进程或帧计数已重置，结果无效" }
        val (count, jank, slow) = after.zip(before) { a, b -> a - b }
        check(count > 0)
        val buckets = after.drop(3).chunked(2).mapIndexed { i, (ms, n) -> ms to n - before[4 + 2 * i] }
        fun percentile(p: Int): Int {
            var seen = 0
            return buckets.first { seen += it.second; seen * 100 >= count * p }.first
        }
        report("$name frames=$count jank=$jank slowUI=$slow p95=${percentile(95)} p99=${percentile(99)} " +
            "forwardMs=${samples.joinToString(",") { it.first.toString() }} " +
            "backMs=${samples.joinToString(",") { it.second.toString() }}")
    }

    @Test
    fun probe() {
        val line = args.getString("motionLine").orEmpty()
        assumeTrue(line.isNotBlank())
        val rounds = args.getString("rounds")!!.toInt().also { require(it in 1..50) }
        val config = Configurator.getInstance()
        val idle = config.waitForIdleTimeout
        config.waitForIdleTimeout = 0
        try {
            val badge = By.pkg(pkg).text(line)
            val home = desc("换城市")
            val detail = desc("换向")
            val list = text("ALL [0-9]+ BUSES.*|全线 .*辆车在途.*")
            val vehicle = desc("查看单车跟随")
            val following = text("BUS FOLLOW.*|单车跟随 · .*")
            requireNode(home)
            val w = device.displayWidth
            val h = device.displayHeight
            fun swipe(down: Boolean): Long {
                requireNode(home)
                val from = if (down) h * 3 / 4 else h / 3
                val to = if (down) h / 3 else h * 3 / 4
                val start = SystemClock.uptimeMillis()
                val event = instrumentation.uiAutomation.executeAndWaitForEvent(
                    { check(device.swipe(w / 2, from, w / 2, to, 42)) },
                    { it.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && it.packageName == pkg },
                    1500,
                )
                SystemClock.sleep(350)
                return event.eventTime - start
            }
            val scenarios = args.getString("scenarios")!!.split(",")
            if ("scroll" in scenarios) series("scroll", rounds) {
                swipe(true) to swipe(false)
            }
            fun openLine(): Long {
                for (page in 0..4) {
                    val item = find(badge, 100)
                    if (item != null) {
                        val point = item.visibleCenter
                        if (point.y in h / 7..h * 6 / 7) {
                            return measure(detail) { check(device.click(point.x, point.y)) }
                        }
                    }
                    if (page < 4) swipe(item == null || item.visibleCenter.y > h / 2)
                }
                error("首页未找到可点击的线路，请先让目标收藏可见")
            }
            if ("line" in scenarios) series("line", rounds) {
                openLine() to measure(home) { check(device.pressBack()) }
            }
            if ("line_expired" in scenarios) series("line_expired", rounds) {
                // 等待超过 LINE_DETAIL_CACHE_TTL_MS (2000ms)，稳定命中「仅静态缓存 + 实时返回展开」路径
                SystemClock.sleep(2300)
                openLine() to measure(home) { check(device.pressBack()) }
            }
            if ("panel" in scenarios) {
                openLine()
                val button = requireNode(list).visibleCenter
                measure(vehicle) { check(device.click(button.x, button.y)) }
                series("panel", rounds) {
                    val row = requireNode(vehicle).visibleCenter
                    measure(following) { check(device.click(row.x, row.y)) } to
                        measure(vehicle) { check(device.pressBack()) }
                }
                measure(list) { check(device.pressBack()) }
                measure(home) { check(device.pressBack()) }
            }
        } finally {
            config.waitForIdleTimeout = idle
        }
    }
}
