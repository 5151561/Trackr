package com.trackr.ui.screens.me

import com.trackr.core.domain.platform.BoardingTraceLog
import com.trackr.core.domain.platform.LocationSource
import com.trackr.core.model.UiMode
import com.trackr.core.testing.FakeAmapKeyRepository
import com.trackr.core.testing.FakeLocationSource
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.MainDispatcherHolder
import com.trackr.ui.platform.LiveUpdateAccess
import com.trackr.ui.platform.LiveUpdateStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MeViewModelTest {

    private val main = MainDispatcherHolder()

    private lateinit var settings: FakeSettingsRepository
    private lateinit var amapKeys: FakeAmapKeyRepository
    private lateinit var notices: MeNotices
    private lateinit var liveUpdate: FakeLiveUpdateAccess

    @BeforeTest
    fun setup() {
        main.install()
        settings = FakeSettingsRepository()
        amapKeys = FakeAmapKeyRepository()
        notices = MeNotices()
        liveUpdate = FakeLiveUpdateAccess()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun createViewModel(
        liveUpdateAccess: LiveUpdateAccess? = liveUpdate,
        versionName: String? = "0.0.3",
        boardingTrace: BoardingTraceLog? = null,
        locationSource: LocationSource? = null
    ) = MeViewModel(
        settings = settings,
        amapKeys = amapKeys,
        notices = notices,
        liveUpdateAccess = liveUpdateAccess,
        versionName = versionName,
        boardingTrace = boardingTrace,
        locationSource = locationSource
    )

    /** 假的判定记录：[shareResult] 是分享面板开没开成 */
    private class FakeBoardingTraceLog(var shareResult: Boolean) : BoardingTraceLog {
        var shares = 0
        override fun record(line: String) = Unit
        override suspend fun share(): Boolean {
            shares++
            return shareResult
        }
    }

    @Test
    fun exportBoardingTrace_rowOnlyWhenPlatformHasLog_andTellsUserWhenEmpty() = runTest(main.dispatcher) {
        // 平台没有判定记录（iOS）：不显示那一行
        assertFalse(createViewModel().uiState.value.canExportBoardingTrace)

        val trace = FakeBoardingTraceLog(shareResult = false)
        val viewModel = createViewModel(boardingTrace = trace)
        assertTrue(viewModel.uiState.value.canExportBoardingTrace)

        // 还没有记录：提示一句
        viewModel.onEvent(MeEvent.ExportBoardingTrace)
        testScheduler.advanceUntilIdle()
        assertEquals(1, trace.shares)
        assertEquals(listOf(NO_BOARDING_TRACE_MESSAGE), viewModel.uiState.value.userMessages.map { it.text })

        // 分享面板开了：不再提示
        viewModel.onEvent(MeEvent.MessageShown(viewModel.uiState.value.userMessages.single().id))
        trace.shareResult = true
        viewModel.onEvent(MeEvent.ExportBoardingTrace)
        testScheduler.advanceUntilIdle()
        assertEquals(2, trace.shares)
        assertTrue(viewModel.uiState.value.userMessages.isEmpty())
    }

    @Test
    fun elderSwitch_writesUiMode_andStateFollows() = runTest(main.dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(MeEvent.SetElderMode(true))
        testScheduler.advanceUntilIdle()
        assertEquals(UiMode.Elder, settings.uiMode.value)
        assertTrue(viewModel.uiState.value.elderMode)

        viewModel.onEvent(MeEvent.SetElderMode(false))
        testScheduler.advanceUntilIdle()
        assertEquals(UiMode.Standard, settings.uiMode.value)
        assertFalse(viewModel.uiState.value.elderMode)
    }

    @Test
    fun autoStopAfterBoarding_switchWritesSetting_andDefaultsOn() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        // 默认开：这本来才是该有的行为（issue #32）
        assertTrue(viewModel.uiState.value.autoStopAfterBoarding)

        viewModel.onEvent(MeEvent.SetAutoStopAfterBoarding(false))
        testScheduler.advanceUntilIdle()
        assertFalse(settings.autoStopAfterBoarding.value)
        assertFalse(viewModel.uiState.value.autoStopAfterBoarding)

        viewModel.onEvent(MeEvent.SetAutoStopAfterBoarding(true))
        testScheduler.advanceUntilIdle()
        assertTrue(settings.autoStopAfterBoarding.value)
        assertTrue(viewModel.uiState.value.autoStopAfterBoarding)
    }

    @Test
    fun backgroundLocation_reflectsPermission_hidesWhenAutoStopOff_andRefreshesOnResume() = runTest(main.dispatcher) {
        val location = FakeLocationSource(precisePermission = true).apply { backgroundPermission = false }
        val viewModel = createViewModel(locationSource = location)
        assertEquals(false, viewModel.uiState.value.backgroundLocationGranted)

        // 关掉「上车后自动结束追踪」后隐藏这一行
        viewModel.onEvent(MeEvent.SetAutoStopAfterBoarding(false))
        testScheduler.advanceUntilIdle()
        assertNull(viewModel.uiState.value.backgroundLocationGranted)

        // 重新打开，并在系统设置授予「始终允许」后回到页面刷新为 true
        viewModel.onEvent(MeEvent.SetAutoStopAfterBoarding(true))
        testScheduler.advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.backgroundLocationGranted)

        location.backgroundPermission = true
        viewModel.onScreenResumed()
        testScheduler.advanceUntilIdle()
        assertEquals(true, viewModel.uiState.value.backgroundLocationGranted)
    }

    @Test
    fun liveNotification_andLockScreen_toggle() = runTest(main.dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(MeEvent.SetShowOnLockScreen(false))
        testScheduler.advanceUntilIdle()
        assertFalse(settings.showOnLockScreen.value)
        assertFalse(viewModel.uiState.value.showOnLockScreen)

        viewModel.onEvent(MeEvent.SetLiveNotificationEnabled(false))
        testScheduler.advanceUntilIdle()
        assertFalse(settings.isLiveNotificationEnabled.value)
        assertFalse(viewModel.uiState.value.isLiveNotificationEnabled)

        viewModel.onEvent(MeEvent.SetLiveNotificationEnabled(true))
        viewModel.onEvent(MeEvent.SetShowOnLockScreen(true))
        testScheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isLiveNotificationEnabled)
        assertTrue(viewModel.uiState.value.showOnLockScreen)
    }

    @Test
    fun liveUpdate_openSettings_andRecheckOnResume() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        testScheduler.advanceUntilIdle()

        viewModel.onEvent(MeEvent.OpenLiveUpdateSettings)
        assertEquals(1, liveUpdate.openCount)

        // 用户在系统设置里开了，回到前台重查
        liveUpdate.current = LiveUpdateStatus(supported = true, allowed = true)
        viewModel.onScreenResumed()
        testScheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.liveUpdate!!.allowed)
    }

    @Test
    fun noticesFromChildPages_showOnceThenConsumed() = runTest(main.dispatcher) {
        val viewModel = createViewModel()
        notices.post("提醒已保存：工作日 07:50 · 325")
        testScheduler.advanceUntilIdle()

        val message = viewModel.uiState.value.userMessages.single()
        assertEquals("提醒已保存：工作日 07:50 · 325", message.text)

        viewModel.onEvent(MeEvent.MessageShown(message.id))
        testScheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.userMessages.isEmpty())
    }
}

/** 实时活动通知的 Fake：默认小米、未开权限 */
class FakeLiveUpdateAccess(
    var current: LiveUpdateStatus = LiveUpdateStatus(supported = true, allowed = false)
) : LiveUpdateAccess {
    var openCount: Int = 0
        private set

    override fun status(): LiveUpdateStatus = current

    override fun openSettings() {
        openCount++
    }
}
