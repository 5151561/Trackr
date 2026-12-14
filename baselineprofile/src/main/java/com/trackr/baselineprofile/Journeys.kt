package com.trackr.baselineprofile

import android.content.Intent
import android.net.Uri
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/**
 * 关键旅程（重构计划 §4.6）：① 冷启动到首页；② 首页滚动；③ 打开线路详情（含车辆列表与单车跟随）；④ 切到「我的」。
 * Baseline Profile 生成器和 Macrobenchmark 共用。
 *
 * 元素按界面文字/语义找（同时兼容标准版「公交 / 我的」与 Dashboard「BUS / ME」），不改应用业务代码。
 */

/** 被测应用包名；`baselineprofile` 插件会传 `targetAppId`，没传时用正式包名。 */
internal val targetPackage: String
    get() = InstrumentationRegistry.getArguments().getString("targetAppId")
        ?: "com.github.u5151561.trackr"

/**
 * 旅程 ③ 要打开的线路：`trackr://line/{cityId}/{lineId}?source=...`（DeepLinkUris.line 的格式）。
 * 跑的时候用 `-Pandroid.testInstrumentationRunnerArguments.lineLink=trackr://line/...` 传入。
 */
private val lineLink: String?
    get() = InstrumentationRegistry.getArguments().getString("lineLink")?.takeIf { it.isNotBlank() }

/**
 * 旅程 ③ 也可通过首页可见收藏线路名打开（例如 `-Pandroid.testInstrumentationRunnerArguments.lineName=331夜班`）。
 */
internal val lineNameArg: String?
    get() = InstrumentationRegistry.getArguments().getString("lineName")?.takeIf { it.isNotBlank() }

private const val UI_TIMEOUT_MS = 5_000L

private val TAB_HOME = By.text(Pattern.compile("公交|BUS"))
private val TAB_ME = By.text(Pattern.compile("我的|ME"))
private val PRIVACY_ACCEPT = By.text("同意并继续")
private val ONBOARDING_SKIP = By.text(Pattern.compile("暂不授权|以后再说|暂不开启"))
private val LINE_DETAIL_READY = By.desc("换向")
private val BUS_LIST_ENTRY = By.text(Pattern.compile("ALL [0-9]+ BUSES.*|全线 .*辆车在途.*"))
private val BUS_FOLLOW_ROW = By.desc("查看单车跟随")
private val BUS_FOLLOW_READY = By.text(Pattern.compile("BUS FOLLOW.*|单车跟随 · .*"))

/** ① 冷启动并等首页底栏出来；首次安装时先点掉隐私说明。 */
internal fun MacrobenchmarkScope.startAndWaitForHome() {
    pressHome()
    startActivityAndWait()
    acceptPrivacyIfShown()
    device.wait(Until.hasObject(TAB_HOME), UI_TIMEOUT_MS)
}

/** 首次启动的隐私说明与定位/通知权限引导弹窗。 */
internal fun MacrobenchmarkScope.acceptPrivacyIfShown() {
    repeat(3) {
        val button = device.findObject(PRIVACY_ACCEPT) ?: device.findObject(ONBOARDING_SKIP) ?: return
        button.click()
        device.waitForIdle()
    }
}

/** ② 首页列表来回甩两次；没收藏、列表不可滚时什么都不做。 */
internal fun MacrobenchmarkScope.scrollHome() {
    val list = device.findObject(By.scrollable(true)) ?: return
    // 留出边距，别从屏幕边缘起手触发返回手势
    list.setGestureMargin(device.displayWidth / 5)
    repeat(2) {
        list.fling(Direction.DOWN)
        device.waitForIdle()
        list.fling(Direction.UP)
        device.waitForIdle()
    }
}

/**
 * ③ 打开线路详情（优先 deep link，其次首页按 [lineNameArg] 点击），
 * 并尽量遍历全部车辆与单车跟随面板，最后退回首页。
 */
internal fun MacrobenchmarkScope.openLineDetailAndPanels() {
    val link = lineLink
    val name = lineNameArg
    val opened = when {
        link != null -> {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
                .setClassName(targetPackage, "com.trackr.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivityAndWait(intent)
            device.wait(Until.hasObject(LINE_DETAIL_READY), UI_TIMEOUT_MS) ||
                device.wait(Until.hasObject(By.desc("车辆")), 1_500L)
        }
        name != null -> {
            val selector = By.pkg(targetPackage).text(name)
            var badge = device.wait(Until.findObject(selector), 3_000L)
            if (badge == null) {
                val list = device.findObject(By.scrollable(true))
                if (list != null) {
                    list.setGestureMargin(device.displayWidth / 5)
                    list.scroll(Direction.DOWN, 0.6f)
                    device.waitForIdle()
                }
                badge = device.wait(Until.findObject(selector), 2_000L)
            }
            if (badge == null) return
            badge.click()
            device.wait(Until.hasObject(LINE_DETAIL_READY), UI_TIMEOUT_MS)
        }
        else -> return
    }
    if (!opened) return

    // 尝试展开全部车辆 → 进入单车跟随 → 逐级返回
    val busListBtn = device.findObject(BUS_LIST_ENTRY)
    if (busListBtn != null) {
        busListBtn.click()
        if (device.wait(Until.hasObject(BUS_FOLLOW_ROW), 2_500L)) {
            device.findObject(BUS_FOLLOW_ROW)?.click()
            if (device.wait(Until.hasObject(BUS_FOLLOW_READY), 2_500L)) {
                device.pressBack()
                device.wait(Until.hasObject(BUS_FOLLOW_ROW), 2_500L)
            }
            device.pressBack()
            device.wait(Until.hasObject(BUS_LIST_ENTRY), 2_500L)
        }
    }

    device.pressBack()
    device.wait(Until.hasObject(TAB_HOME), UI_TIMEOUT_MS)
}

/** ④ 点底栏「我的」，等页面出来，再点回「公交」。 */
internal fun MacrobenchmarkScope.switchToMeAndBack() {
    device.findObject(TAB_ME)?.click() ?: return
    device.waitForIdle()
    device.findObject(TAB_HOME)?.click()
    device.waitForIdle()
}
