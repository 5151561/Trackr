package com.trackr.baselineprofile

import android.content.Intent
import android.net.Uri
import android.view.accessibility.AccessibilityEvent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/**
 * 关键旅程：① 冷启动到首页；② 首页滚动；③ 打开线路详情（含车辆列表与单车跟随）；④ 切到「我的」。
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
private val HOME_READY = By.desc("换城市")
private val ME_READY = By.text("长辈版")
private val LINE_DETAIL_READY = By.desc("定时提醒")
private val BUS_LIST_ENTRY = By.text(Pattern.compile("ALL [0-9]+ BUSES.*|全线 .*辆车在途.*"))
private val BUS_FOLLOW_ROW = By.desc("查看单车跟随")
private val BUS_FOLLOW_READY = By.text(Pattern.compile("BUS FOLLOW.*|单车跟随 · .*"))

/** ① 启动并等首页内容出现；首次安装时先点掉隐私说明。 */
internal fun MacrobenchmarkScope.startAndWaitForHome() {
    pressHome()
    startActivityAndWait()
    acceptPrivacyIfShown()
    requireNode(HOME_READY)
}

/** 首次启动的隐私说明与定位/通知权限引导弹窗。 */
internal fun MacrobenchmarkScope.acceptPrivacyIfShown() {
    repeat(3) {
        val button = device.findObject(PRIVACY_ACCEPT) ?: device.findObject(ONBOARDING_SKIP) ?: return
        button.click()
        device.waitForIdle()
    }
}

private fun MacrobenchmarkScope.requireNode(selector: BySelector): UiObject2 =
    checkNotNull(device.wait(Until.findObject(selector), UI_TIMEOUT_MS)) { "基准无效，未到达目标控件 $selector" }

/** ② 只接受目标应用的纵向滚动事件。fling 的布尔值只表示能否继续滚动。 */
internal fun MacrobenchmarkScope.scrollHome(required: Boolean = true) {
    val list = device.findObjects(By.pkg(targetPackage).scrollable(true)).maxByOrNull { it.visibleBounds.height() }
    if (list == null) {
        check(!required) { "基准无效，首页没有可滚动列表" }
        return
    }
    list.setGestureMargin(device.displayWidth / 5)
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    repeat(2) {
        for (direction in listOf(Direction.DOWN, Direction.UP)) {
            if (required) {
                try {
                    val bounds = list.visibleBounds
                    val top = bounds.top + bounds.height() / 4
                    val bottom = bounds.bottom - bounds.height() / 4
                    val down = direction == Direction.DOWN
                    // 不嵌套 UiObject2.fling 自己的事件等待，否则外层可能收不到滚动事件。
                    automation.executeAndWaitForEvent(
                        {
                            check(device.swipe(bounds.centerX(), if (down) bottom else top,
                                bounds.centerX(), if (down) top else bottom, 15))
                        },
                        { event ->
                            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
                                event.packageName == targetPackage &&
                                (if (down) event.scrollDeltaY > 0 else event.scrollDeltaY < 0)
                        },
                        UI_TIMEOUT_MS,
                    )
                } catch (error: java.util.concurrent.TimeoutException) {
                    throw AssertionError("基准无效，未检测到首页纵向滚动 $direction", error)
                }
            } else {
                list.fling(direction)
            }
            device.waitForIdle()
        }
    }
    if (required) requireNode(HOME_READY)
}

/** ③ “定时提醒”在选中候车站后出现，单向线路也有这个入口。 */
internal fun MacrobenchmarkScope.openLineDetail() {
    requireNode(HOME_READY)
    val link = lineLink
    if (link != null) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .setClassName(targetPackage, "com.trackr.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivityAndWait(intent)
    } else {
        val name = checkNotNull(lineNameArg) { "基准无效，请提供 lineName 或 lineLink" }
        val selector = By.pkg(targetPackage).text(name)
        if (!device.wait(Until.hasObject(selector), 3_000L)) {
            device.findObject(By.pkg(targetPackage).scrollable(true))?.scroll(Direction.DOWN, 0.6f)
        }
        requireNode(selector).click()
    }
    requireNode(LINE_DETAIL_READY)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.openVehicleList() {
    requireNode(BUS_LIST_ENTRY).click()
    requireNode(BUS_FOLLOW_ROW)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.followVehicleAndBack() {
    requireNode(BUS_FOLLOW_ROW).click()
    requireNode(BUS_FOLLOW_READY)
    device.waitForIdle()
    check(device.pressBack())
    requireNode(BUS_FOLLOW_ROW)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.returnToHome() {
    check(device.pressBack())
    requireNode(HOME_READY)
    device.waitForIdle()
}

/** 单车跟随只测列表和跟随之间的切换，下一轮在计时前检查起点。 */
internal fun MacrobenchmarkScope.prepareVehicleList() {
    if (device.hasObject(BUS_FOLLOW_ROW)) return
    startAndWaitForHome()
    openLineDetail()
    openVehicleList()
}

/** Profile 生成可缺少线路或车辆，严格的基准测试不走这条分支。 */
internal fun MacrobenchmarkScope.openLineDetailAndPanels() {
    if (lineLink == null && lineNameArg == null) return
    try {
        openLineDetail()
        openVehicleList()
        followVehicleAndBack()
    } catch (_: IllegalStateException) {
        // 当前样本不可用，仍然采集首页与其他页签。
    }
    repeat(3) {
        if (device.hasObject(HOME_READY)) return
        device.pressBack()
        device.waitForIdle()
    }
}

/** ④ 页签本身一直可见，必须用页面内容确认切换。 */
internal fun MacrobenchmarkScope.switchToMeAndBack(required: Boolean = true) {
    if (!required && !device.hasObject(TAB_ME)) return
    requireNode(TAB_ME).click()
    if (required) requireNode(ME_READY)
    device.waitForIdle()
    requireNode(TAB_HOME).click()
    requireNode(HOME_READY)
    device.waitForIdle()
}
