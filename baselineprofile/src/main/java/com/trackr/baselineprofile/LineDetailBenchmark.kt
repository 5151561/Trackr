package com.trackr.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 线路详情、单车跟随独立 Macrobenchmark（记录 frameDurationCpuMs / frameOverrunMs）：
 *
 *   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.trackr.baselineprofile.LineDetailBenchmark \
 *     -Pandroid.testInstrumentationRunnerArguments.lineName=331夜班
 *
 * 对比未预编译（CompilationMode.None）与 Baseline Profile 预编译两种构建状态。
 */
@RunWith(AndroidJUnit4::class)
class LineDetailBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun lineDetailCompilationNone() = measureLineDetail(CompilationMode.None())

    @Test
    fun lineDetailBaselineProfile() =
        measureLineDetail(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require))

    @Test
    fun followCompilationNone() = measureLineDetail(CompilationMode.None(), follow = true)

    @Test
    fun followBaselineProfile() =
        measureLineDetail(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require), follow = true)

    private fun measureLineDetail(compilationMode: CompilationMode, follow: Boolean = false) = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode,
        startupMode = null,
        iterations = ITERATIONS,
        setupBlock = {
            if (follow) prepareVehicleList() else startAndWaitForHome()
        },
    ) {
        if (follow) {
            followVehicleAndBack()
        } else {
            openLineDetail()
            returnToHome()
        }
    }

    private companion object {
        const val ITERATIONS = 5
    }
}
