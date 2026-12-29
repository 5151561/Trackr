package com.trackr.service.vendor

import android.app.Application
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.trackr.core.model.LegPhase
import com.trackr.core.model.TrackingSessionState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class XiaomiFocusAdapterTest {

    private lateinit var context: Application

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testBuildJsonPayload_inTransitState() {
        val state = TrackingSessionState(
            isActive = true,
            lineName = "37路",
            endStopName = "扬子江路",
            targetStopName = "文博城",
            targetOrder = 10,
            startTrackingOrder = 1,
            currentBusOrder = 7,
            currentBusProgress = 0.5f,
            stopsRemaining = 3,
            etaSeconds = 360,
            statusSummary = "正在在途追踪"
        )

        val jsonString = XiaomiFocusAdapter.buildJsonPayload(state)
        assertTrue("JSON 字节大小必须小于 3072 字节", jsonString.toByteArray(Charsets.UTF_8).size <= XiaomiFocusAdapter.MAX_JSON_BYTES)

        val root = JSONObject(jsonString)
        assertTrue(root.has("param_v2"))
        val paramV2 = root.getJSONObject("param_v2")

        assertEquals(1, paramV2.getInt("protocol"))
        assertEquals("bus", paramV2.getString("type"))
        assertTrue(paramV2.getBoolean("updatable"))

        val capsule = paramV2.getJSONObject("capsule")
        assertEquals("剩3站", capsule.getString("text"))
        assertEquals(0, capsule.getInt("status"))

        val baseInfo = paramV2.getJSONObject("baseInfo")
        assertTrue(baseInfo.getString("title").contains("37路"))
        assertTrue(baseInfo.getString("content").contains("文博城"))

        val progress = paramV2.getJSONObject("progress")
        assertEquals(900, progress.getInt("max"))
        assertEquals(550, progress.getInt("current"))
    }

    @Test
    fun testAttachFocusParams_injectsExtraKey() {
        val state = TrackingSessionState(
            isActive = true,
            lineName = "1路",
            targetStopName = "人民广场",
            stopsRemaining = 2,
            targetOrder = 8
        )

        val builder = NotificationCompat.Builder(context, "test_channel")
        XiaomiFocusAdapter.attachFocusParams(builder, state)

        val extraJson = builder.extras.getString(XiaomiFocusAdapter.EXTRA_KEY)
        assertNotNull("extras 中必须包含 miui.focus.param", extraJson)

        val root = JSONObject(extraJson!!)
        assertTrue(root.has("param_v2"))
        assertEquals("剩2站", root.getJSONObject("param_v2").getJSONObject("capsule").getString("text"))
    }

    @Test
    fun testBuildCancelPayload_requestsFocusNotificationCancellation() {
        val paramV2 = JSONObject(XiaomiFocusAdapter.buildCancelPayload()).getJSONObject("param_v2")

        assertEquals(1, paramV2.getInt("protocol"))
        assertTrue(paramV2.getBoolean("cancel"))
    }

    @Test
    fun testFocusProtocolVersion_missingKeyMeansNoFeature() {
        // MIUI 13 / 14 没有这个键 —— 只能当「没这功能」，不能当「用户没开」
        assertEquals(0, XiaomiFocusAdapter.focusProtocolVersion(context))
    }

    @Test
    fun testBuildJsonPayload_groupPhases_useStageTexts() {
        val waiting = TrackingSessionState(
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
        val waitingV2 = JSONObject(XiaomiFocusAdapter.buildJsonPayload(waiting)).getJSONObject("param_v2")
        assertEquals("B612 2站", waitingV2.getJSONObject("capsule").getString("text"))
        // 等车标题和常驻通知同一套 ArrivalText：分钟为主
        assertEquals("B612 4 分钟到 科技园", waitingV2.getJSONObject("baseInfo").getString("title"))
        assertEquals("第 1/2 程 · 等车", waitingV2.getJSONObject("baseInfo").getString("subTitle"))
        // 等车区间 2 → 5
        assertEquals(300, waitingV2.getJSONObject("progress").getInt("max"))

        val onBoard = waiting.copy(legPhase = LegPhase.ON_BOARD, startTrackingOrder = 5, currentBusOrder = 7, etaSeconds = 300)
        val onBoardV2 = JSONObject(XiaomiFocusAdapter.buildJsonPayload(onBoard, nextLineName = "M492")).getJSONObject("param_v2")
        assertEquals("2站下车", onBoardV2.getJSONObject("capsule").getString("text"))
        assertEquals("还有 2 站在 深大北门 下车", onBoardV2.getJSONObject("baseInfo").getString("title"))
        assertTrue(onBoardV2.getJSONObject("baseInfo").getString("content").contains("下车后换乘 M492"))
        // 乘车区间 5 → 9
        assertEquals(400, onBoardV2.getJSONObject("progress").getInt("max"))
    }
}
