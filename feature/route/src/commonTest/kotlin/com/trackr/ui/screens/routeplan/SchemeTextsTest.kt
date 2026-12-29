package com.trackr.ui.screens.routeplan

import com.trackr.core.model.AmapTransitSchemeResult
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.GroupTrackingSessionState
import com.trackr.core.model.LegPhase
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import kotlin.test.Test
import kotlin.test.assertEquals

/** 规划页纯函数：方案标签选法、文案、分段条、追踪状态条 */
class SchemeTextsTest {

    private fun scheme(
        id: String,
        minutes: Int,
        transfers: Int,
        walk: Int,
        lineNames: List<String> = listOf("1路")
    ): AmapTransitSchemeResult {
        val legs = lineNames.mapIndexed { index, name ->
            TransitLeg(
                legIndex = index,
                fromStopName = "站$index",
                toStopName = "站${index + 1}",
                candidateLines = listOf(CandidateLine(cityId = "0755", lineId = "amap_$name", lineName = name)),
                walkingDistanceMeters = if (index == 0) 0 else 80
            )
        }
        return AmapTransitSchemeResult(
            title = id,
            durationMinutes = minutes,
            walkingMeters = walk,
            costYuan = "4.0",
            transferCount = transfers,
            group = TransitGroup(id = id, name = id, legs = legs)
        )
    }

    @Test
    fun pickSchemeTabs_threeDistinctWinners_getFixedNames() {
        val tabs = pickSchemeTabs(
            listOf(
                scheme("a", 32, 1, 820),
                scheme("b", 38, 0, 640),
                scheme("c", 35, 1, 260),
                scheme("d", 36, 1, 1100)
            )
        )
        assertEquals(listOf("最快", "少换乘", "少走路"), tabs.map { it.label })
        assertEquals(listOf("a", "b", "c"), tabs.map { it.scheme.group.id })
    }

    @Test
    fun pickSchemeTabs_tiesPreferFasterThenEarlier() {
        // 换乘平手取更快的 b；步行平手且时长平手取靠前的 a
        val tabs = pickSchemeTabs(
            listOf(
                scheme("a", 30, 1, 300),
                scheme("b", 28, 1, 300)
            )
        )
        assertEquals(listOf("最快 · 少换乘 · 少走路", "备选"), tabs.map { it.label })
        assertEquals(listOf("b", "a"), tabs.map { it.scheme.group.id })
    }

    private fun trackingSession(phase: LegPhase, stops: Int, eta: Int) = GroupTrackingSessionState(
        groupId = "s0",
        activeLegIndex = 0,
        totalLegs = 2,
        trackingSessionState = TrackingSessionState(
            isActive = true,
            legPhase = phase,
            stopsRemaining = stops,
            etaSeconds = eta,
            currentLegIndex = 0,
            totalLegs = 2
        )
    )

    @Test
    fun trackingStatusText_byPhase() {
        assertEquals("第 1/2 程 · 等车 · 4 分钟", trackingStatusText(trackingSession(LegPhase.WAITING_BOARD, 2, 240)))
        assertEquals("第 1/2 程 · 乘车 · 2 站后下车", trackingStatusText(trackingSession(LegPhase.ON_BOARD, 2, 300)))
        assertEquals(LegPhase.ON_BOARD, trackingPhaseOf(trackingSession(LegPhase.ON_BOARD, 2, 300)))
    }
}
