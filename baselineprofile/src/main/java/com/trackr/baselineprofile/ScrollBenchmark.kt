package com.trackr.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 首页滚动、切页独立基准（记录 frameDurationCpuMs P90），对比不预编译和带 Baseline Profile 两种情况：
 *
 *   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.trackr.baselineprofile.ScrollBenchmark
 *
 * 首页必须可以纵向滚动。切页基准独立运行。
 */
@RunWith(AndroidJUnit4::class)
class ScrollBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun scrollCompilationNone() = measure(CompilationMode.None()) { scrollHome() }

    @Test
    fun scrollBaselineProfile() =
        measure(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require)) { scrollHome() }

    @Test
    fun tabsCompilationNone() = measure(CompilationMode.None()) { switchToMeAndBack() }

    @Test
    fun tabsBaselineProfile() =
        measure(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require)) { switchToMeAndBack() }

    private fun measure(compilationMode: CompilationMode, journey: MacrobenchmarkScope.() -> Unit) = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode,
        startupMode = StartupMode.WARM,
        iterations = ITERATIONS,
        // 启动不计入帧耗时：在 setupBlock 里启动到首页
        setupBlock = { startAndWaitForHome() },
        measureBlock = journey,
    )

    private companion object {
        const val ITERATIONS = 10
    }
}
