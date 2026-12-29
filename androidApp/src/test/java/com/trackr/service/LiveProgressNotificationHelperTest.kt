package com.trackr.service

import android.app.Application
import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import com.trackr.core.model.BoardChoice
import com.trackr.core.model.BoardOption
import com.trackr.core.model.LegPhase
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.WatchLine
import com.trackr.core.model.WatchedLine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LiveProgressNotificationHelperTest {

    private lateinit var context: Application

    /** App 启动时 Koin 建好的实例 */
    private val liveNotifier: LiveProgressNotifier get() = GlobalContext.get().get()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        liveNotifier.liveNotificationEnabledProvider = { true }
    }

    @After
    fun tearDown() {
        liveNotifier.resetLiveNotificationEnabledProvider()
    }

    @Test
    fun collidingSessionHashes_keepNotificationActionsSeparate() {
        // 连完整 hash 都相同，不能靠扩大 requestCode 的位数解决。
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val state = TrackingSessionState(isActive = true, lineName = "59路")
        val first = liveNotifier.buildNotification(context, state, sessionId = "Aa")
        val second = liveNotifier.buildNotification(context, state, sessionId = "BB")

        first.actions.forEach { action ->
            val intent = shadowOf(action.actionIntent).savedIntent
            if (intent.component?.className != TrackingActionReceiver::class.java.name) return@forEach
            val other = second.actions.first { it.title == action.title }
            assertNotEquals(action.actionIntent, other.actionIntent)
            assertEquals("Aa", intent.getStringExtra(TrackingActionReceiver.EXTRA_SESSION_ID))
            assertEquals("BB", shadowOf(other.actionIntent).savedIntent.getStringExtra(TrackingActionReceiver.EXTRA_SESSION_ID))
        }
        val refreshed = liveNotifier.buildNotification(context, state, sessionId = "Aa")
        assertEquals(first.actions.map { it.actionIntent }, refreshed.actions.map { it.actionIntent })
    }

    @Test
    fun collidingWatchLineHashes_keepStopActionsSeparate() {
        val state = watchWaitingState()
        val first = liveNotifier.buildNotification(context, state, sessionId = "watch", watchLineId = "Aa")
        val second = liveNotifier.buildNotification(context, state, sessionId = "watch", watchLineId = "BB")
        val firstStop = first.actions.first { it.title.toString().contains("结束") }.actionIntent
        val secondStop = second.actions.first { it.title.toString().contains("结束") }.actionIntent

        assertNotEquals(firstStop, secondStop)
        assertEquals("Aa", shadowOf(firstStop).savedIntent.getStringExtra(TrackingActionReceiver.EXTRA_WATCH_LINE_ID))
        assertEquals("BB", shadowOf(secondStop).savedIntent.getStringExtra(TrackingActionReceiver.EXTRA_WATCH_LINE_ID))
    }

    @Test
    fun testCalculateCurrentProgress_isMonotonicWithRemainingStops() {
        val baseSession = TrackingSessionState(
            isActive = true,
            lineName = "788",
            targetStopName = "珞雄路雄楚大道",
            targetOrder = 11,
            startTrackingOrder = 6
        )

        // 追踪区间：第 6 → 第 11 站，共 5 个站间，maxProgress = 500
        val remainingStops = listOf(4, 3, 2, 1, 0)
        val progresses = remainingStops.map { remaining ->
            liveNotifier.calculateCurrentProgress(
                baseSession.copy(
                    currentBusOrder = 11 - remaining,
                    currentBusProgress = 0.5f,
                    stopsRemaining = remaining
                )
            )
        }

        progresses.zipWithNext().forEach { (previous, next) ->
            assertTrue("剩余站数减少时进度必须单调递增：$progresses", next > previous)
        }
        // 剩 4 站：completed = 5 - (4 + 0.5) = 0.5 → 50/500
        assertEquals(50, progresses.first())
        // 剩 0 站：completed = 5 - 0.5 = 4.5 → 450/500
        assertEquals(450, progresses.last())
    }

    // ---------------- 分组换乘两阶段 ----------------

    private fun waitingState() = TrackingSessionState(
        isActive = true,
        lineName = "B612",
        targetStopName = "深大北门",
        targetOrder = 9,
        boardStopName = "科技园",
        boardStopOrder = 5,
        startTrackingOrder = 2,
        currentBusOrder = 3,
        currentBusProgress = 1.0f,
        stopsRemaining = 2,
        etaSeconds = 240,
        legPhase = LegPhase.WAITING_BOARD,
        currentLegIndex = 0,
        totalLegs = 2
    )

    private fun onBoardState() = waitingState().copy(
        legPhase = LegPhase.ON_BOARD,
        startTrackingOrder = 5,
        currentBusOrder = 7,
        currentBusProgress = 1.0f,
        stopsRemaining = 2,
        etaSeconds = 300
    )

    @Test
    fun buildTexts_pinnedSingleBus_saysWhichBusAndGetOff() {
        // issue #52：只追一辆车到下车站
        val pinned = TrackingSessionState(
            isActive = true,
            lineName = "614路",
            endStopName = "猴屿乡政府站",
            targetStopName = "长乐职专站",
            targetOrder = 23,
            stopsRemaining = 3,
            etaSeconds = 600,
            legPhase = LegPhase.SINGLE,
            pinnedBusId = "bus-2",
            pinnedPlate = "闽A06303D"
        )
        assertEquals("只追 闽A06303D · 第23站", liveNotifier.buildTexts(pinned).subText)
        val arrived = liveNotifier.buildTexts(pinned.copy(stopsRemaining = 0, isBusArrivedAtStop = true, etaSeconds = 0))
        assertEquals("长乐职专站：到站了，请下车", arrived.content)
        // 不指定车时照旧
        assertEquals("候车追踪 · 第23站", liveNotifier.buildTexts(pinned.copy(pinnedBusId = null)).subText)
    }

    @Test
    fun notificationActions_byPhase() {
        val waiting = liveNotifier.notificationActions(waitingState())
        assertEquals(listOf("我已上车", "提前2站提醒", "结束"), waiting.map { it.label })
        assertEquals(TrackingActionReceiver.ACTION_CONFIRM_BOARDED, waiting.first().intentAction)

        val onBoard = liveNotifier.notificationActions(onBoardState())
        assertEquals(listOf("跳到下一程", "结束"), onBoard.map { it.label })
        assertEquals(TrackingActionReceiver.ACTION_NEXT_LEG, onBoard.first().intentAction)

        val onBoardLast = liveNotifier.notificationActions(onBoardState().copy(currentLegIndex = 1))
        assertEquals(listOf("结束"), onBoardLast.map { it.label })

        val single = liveNotifier.notificationActions(TrackingSessionState(isActive = true))
        assertEquals(listOf("提前2站提醒(切换)", "结束追踪"), single.map { it.label })
    }

    @Test
    fun buildNotification_onBoard_keepsProgressStyleAndPhaseActions() {
        val notification = liveNotifier.buildNotification(context, onBoardState(), nextLineName = "M492")
        assertEquals("还有 2 站在 深大北门 下车", notification.extras.getCharSequence("android.title")?.toString())
        assertEquals("第 1/2 程 · 乘车", notification.extras.getCharSequence("android.subText")?.toString())
        assertEquals(listOf("跳到下一程", "结束"), notification.actions.map { it.title.toString() })
        assertEquals(400, notification.extras.getInt("android.progressMax"))
        assertEquals(200, notification.extras.getInt("android.progress"))
    }

    // ---------------------------------------------------------------- 一起等

    private fun watched(id: String, name: String, eta: Int = -1, stops: Int = -1, busId: String? = "b-$id", arrived: Boolean = false) =
        WatchedLine(
            line = WatchLine(lineId = id, lineName = name, stopOrder = 5),
            busId = busId,
            stopsRemaining = stops,
            etaSeconds = eta,
            isArrived = arrived,
            hasData = true
        )

    private fun watchWaitingState() = TrackingSessionState(
        isActive = true,
        lineId = "L1",
        lineName = "325",
        legPhase = LegPhase.WAITING_BOARD,
        boardStopOrder = 5,
        boardStopName = "科技园站",
        targetStopName = "科技园站",
        targetOrder = 5,
        startTrackingOrder = 2,
        currentBusId = "b-L1",
        currentBusOrder = 3,
        stopsRemaining = 2,
        etaSeconds = 240
    )

    private val threeLines = LiveProgressNotifier.WatchNotice(
        lines = listOf(
            watched("L1", "325", eta = 240, stops = 2),
            watched("L2", "M194", eta = 540, stops = 4),
            watched("L3", "19", eta = 900, stops = 7)
        ),
        boardChoice = null
    )

    @Test
    fun watchTogether_actions_transitCodeOpensApp_otherButtonsBroadcast() {
        val waiting = liveNotifier.watchNotificationActions(watchWaitingState())
        assertEquals(TrackingActionReceiver.ACTION_CONFIRM_BOARDED, waiting[0].intentAction)
        assertTrue(waiting[1].opensTransitCode)
        assertEquals(TrackingActionReceiver.ACTION_STOP_TRACKING, waiting[2].intentAction)

        val riding = liveNotifier.watchNotificationActions(watchWaitingState().copy(legPhase = LegPhase.ON_BOARD))
        assertEquals(listOf("乘车码", "结束"), riding.map { it.label })

        val notification = liveNotifier.buildNotification(context, watchWaitingState(), watch = threeLines)
        val transitCode = notification.actions[1].actionIntent
        val intent = org.robolectric.Shadows.shadowOf(transitCode).savedIntent
        // 发送 trackr://transit-code 链接，显式指向 MainActivity
        assertEquals(android.content.Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.dataString, intent.dataString.orEmpty().startsWith("trackr://transit-code?provider="))
        assertEquals("com.trackr.MainActivity", intent.component?.className)
        assertTrue(org.robolectric.Shadows.shadowOf(transitCode).isActivityIntent)
    }

    @Test
    fun watchTogether_boardChoice_tapOpensChooseBoardedBusLink() {
        val pending = LiveProgressNotifier.WatchNotice(
            lines = threeLines.lines,
            boardChoice = BoardChoice(
                options = listOf(
                    BoardOption(lineId = "L1", lineName = "325", busId = "a"),
                    BoardOption(lineId = "L2", lineName = "M194", busId = "b")
                ),
                sinceMillis = 0L
            ),
            sessionId = "s-1"
        )
        val notification = liveNotifier.buildNotification(context, watchWaitingState(), watch = pending)
        val tap = org.robolectric.Shadows.shadowOf(notification.contentIntent).savedIntent
        assertEquals(android.content.Intent.ACTION_VIEW, tap.action)
        assertEquals("trackr://tracking/board?session=s-1", tap.dataString)
        assertEquals("com.trackr.MainActivity", tap.component?.className)

        // 没有待选：点通知照旧只拉起 App，不带链接
        val plain = liveNotifier.buildNotification(context, watchWaitingState(), watch = threeLines.copy(sessionId = "s-1"))
        assertNull(org.robolectric.Shadows.shadowOf(plain.contentIntent).savedIntent.data)
    }

    // 锁屏可见性：直接建实例测试不同开关组合
    private fun notifierWithLockScreen(setting: () -> Boolean) = LiveProgressNotifier(
        liveNotificationSetting = { true },
        nextLegLineNameOf = { null },
        showOnLockScreenSetting = setting
    )

    @Test
    fun buildNotification_lockScreenOff_isPrivateWithRedactedPublicVersion() {
        val notification = notifierWithLockScreen { false }.buildNotification(context, onBoardState(), nextLineName = "M492")
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)

        val public = notification.publicVersion
        assertNotNull(public)
        val title = public!!.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        assertEquals("追客 · 追踪中", title)
        assertNull(public.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertTrue(public.actions.isNullOrEmpty())
        // 完整版照旧
        assertEquals("还有 2 站在 深大北门 下车", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
    }
}
