package com.trackr.feature.bus.home

import com.trackr.core.model.VisualStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.LiveBus
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.TrackingLegParams
import com.trackr.core.model.TrackingSession
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.UxProfile
import com.trackr.core.model.WatchLine
import com.trackr.core.model.WatchedLine
import com.trackr.ui.components.transitcode.TRANSIT_CODE_FAB_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 公交首页（无状态 Screen）：标题是城市名、没有乘车码卡、悬浮按钮、收藏合一 + chips、追踪卡（含一起等）、附近站 */
@RunWith(RobolectricTestRunner::class)
class BusHomeScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<BusHomeEvent>()

    private val shenzhen = TransitCity(cityId = "051", cityName = "深圳", province = "广东")

    private val fav = FavoriteStationLine(
        id = "f1",
        cityId = "051",
        cityName = "深圳",
        lineId = "l325",
        lineName = "325",
        startStop = "白石洲",
        endStop = "科技园",
        targetStopId = "s1",
        targetStopName = "科技园站",
        targetOrder = 5
    )

    private fun watchSession(lineCount: Int): TrackingSession {
        val lines = (1..lineCount).map { i -> WatchLine(lineId = "w$i", lineName = "L$i", stopOrder = 5) }
        val watched = lines.mapIndexed { i, line ->
            WatchedLine(line = line, busId = "b$i", stopsRemaining = i + 1, etaSeconds = (i + 1) * 120, hasData = true)
        }
        val target = TrackingTarget.WatchTogether(cityId = "051", stopId = "s1", stopName = "科技园站", lines = lines)
        return TrackingSession(
            sessionId = "x",
            generation = 1,
            target = target,
            leg = TrackingLegParams(cityId = "051", lineId = "w1", lineName = "L1"),
            state = TrackingSessionState(isActive = true, cityId = "051", lineId = "w1", lineName = "L1", targetOrder = 5),
            watchedLines = watched
        )
    }

    private fun stateOf(
        session: TrackingSession? = null,
        withFavorites: Boolean = true,
        groups: List<FavoriteGroup> = emptyList(),
        nearbyLineName: String = "19",
        favGroupId: String? = null
    ): BusHomeUiState {
        val nearby = NearbyStop(
            stopId = "n1",
            name = "高新园站",
            distanceMeters = 120,
            lines = listOf(
                NearbyStopLineStatus(
                    line = BusLineDirection(lineId = "l19", name = nearbyLineName, startStop = "西丽", endStop = "蛇口港"),
                    targetOrder = 6,
                    targetStopId = "n1",
                    targetStopName = "高新园站",
                    approachingBuses = listOf(LiveBus(busId = "b", plateOrFleetNo = "", order = 2, etaSeconds = 540))
                )
            )
        )
        val raw = BusHomeUiState(
            currentCity = shenzhen,
            favorites = if (withFavorites) listOf(fav) else emptyList(),
            favoriteItems = if (withFavorites) listOf(FavoriteItem.Stop(fav, groupId = favGroupId, sortOrder = 0)) else emptyList(),
            favoriteGroups = groups,
            trackingSessions = listOfNotNull(session),
            nearbyStops = listOf(nearby)
        )
        return BusHomeMapper.derive(BusHomeUiState(), raw)
    }

    private fun setContent(state: BusHomeUiState) {
        composeTestRule.setContent {
            TrackrTheme {
                BusHomeScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    fun mixedFavorites_showStaleTimeAndFailedItemExactlyOnce() {
        val station = FavoriteItem.Station(FavoriteStation(id = "x", cityId = "051", stopName = "南站", stopId = "s9"), null, 1)
        val base = stateOf()
        val raw = base.copy(
            favoriteItems = base.favoriteItems + station,
            nearbyStops = emptyList(),
            favoritesRealtime = mapOf(fav.id to base.nearbyStops.single()),
            favoriteFailures = mapOf(fav.id to "已过期 · 07:58", station.key to "更新失败")
        )
        val state = BusHomeMapper.derive(base, raw)
        val bento = UxProfile.NothingOs
        val classic = UxProfile.MaterialDefault
        val profile = mutableStateOf(bento)
        composeTestRule.setContent {
            TrackrTheme(uxProfile = profile.value) { BusHomeScreen(state, { events += it }) }
        }
        for ((style, eta) in listOf(bento to "9 MIN", classic to "9 分钟")) {
            composeTestRule.runOnIdle { profile.value = style }
            composeTestRule.onNodeWithText(eta, useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("已过期 · 07:58", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("更新失败", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("正在查车…").assertDoesNotExist()
            composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(station.key)).performClick()
            assertEquals("s9", (events.last() as BusHomeEvent.OpenStop).target.stopId)
        }
    }

    @Test
    fun favoriteStation_showsOneRow_withFirstLines_andOpensStop() {
        val station = FavoriteStation(
            id = "051_LEGACY_SOURCE_科技园站", cityId = "051", stopName = "科技园站", stopId = "s1", physicalStId = "p1",
            platformLabel = "往北"
        )
        val item = FavoriteItem.Station(station, groupId = null, sortOrder = 0)
        fun status(name: String, eta: Int) = NearbyStopLineStatus(
            line = BusLineDirection(lineId = "l$name", name = name, startStop = "A", endStop = "B"),
            targetOrder = 5, targetStopId = "s1", targetStopName = "科技园站",
            approachingBuses = listOf(LiveBus(busId = "b$name", plateOrFleetNo = "", order = 4, etaSeconds = eta))
        )
        val raw = BusHomeUiState(
            currentCity = shenzhen,
            favoriteItems = listOf(item),
            favoritesRealtime = mapOf(item.key to NearbyStop(stopId = "s1", name = "科技园站", lines = listOf(status("325", 240), status("19", 120))))
        )
        setContent(BusHomeMapper.derive(BusHomeUiState(), raw))

        composeTestRule.onNodeWithText("科技园站 · 往北").assertIsDisplayed()
        composeTestRule.onNodeWithText("19 2 分", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("2 条线").assertIsDisplayed()

        composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(item.key)).performClick()
        val open = events.filterIsInstance<BusHomeEvent.OpenStop>().single().target
        assertEquals("s1", open.stopId)
        assertEquals("p1", open.physicalStId)
    }

    @Test
    fun titleIsCityName_noTransitCodeCard_fabOpensTransitCode() {
        setContent(stateOf())
        composeTestRule.onNodeWithText("设置").assertDoesNotExist()

        composeTestRule.onNodeWithText("深圳").assertIsDisplayed()
        composeTestRule.onNodeWithText("支付宝乘车码").assertDoesNotExist()
        composeTestRule.onNodeWithText("车在路上").assertDoesNotExist()

        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.TransitCodeClicked), events)

        composeTestRule.onNodeWithTag(BusHomeTags.CITY_TITLE).performClick()
        assertEquals(BusHomeEvent.OpenCityPicker, events.last())
    }

    @Test
    fun favoriteRow_showsBoardStopAndDirection_clickOpensLine_editOpensEditor() {
        setContent(stateOf())

        composeTestRule.onNodeWithText("科技园站上车").assertIsDisplayed()
        composeTestRule.onNodeWithText("→ 科技园").assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f1")).performClick()
        val open = events.last() as BusHomeEvent.OpenLine
        assertEquals("l325", open.target.lineId)
        assertEquals(5, open.target.targetOrder)

        composeTestRule.onNodeWithTag(BusHomeTags.EDIT_FAVORITES).performClick()
        assertEquals(BusHomeEvent.EditFavorites, events.last())
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun watchTogether_oneCardPerLine_eachOpensItsOwnLine() {
        setContent(stateOf(session = watchSession(lineCount = 3)))

        composeTestRule.onNodeWithText("追踪 L1 · 科技园站").assertIsDisplayed()
        composeTestRule.onNodeWithText("追踪 L3 · 科技园站").assertIsDisplayed()

        // 第二张卡点进去是 L2 的线路页
        composeTestRule.onAllNodesWithTag(BusHomeTags.TRACKING_CARD)[1].performClick()
        val opened = events.last() as BusHomeEvent.OpenLine
        assertEquals("w2", opened.target.lineId)
        assertEquals("L2", opened.target.lineName)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun watchTogether_stopOnlyRemovesThatLine() {
        setContent(stateOf(session = watchSession(lineCount = 3)))

        val stops = composeTestRule.onAllNodesWithTag(BusHomeTags.STOP_TRACKING)
        assertEquals(3, stops.fetchSemanticsNodes().size)
        stops[0].performClick()
        assertEquals(BusHomeEvent.StopTracking("x", "w1"), events.last())
    }

    @Test
    fun nearbyStop_lineRowOpensLine_headerOpensStop() {
        setContent(stateOf())

        composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToNode(hasText("→ 蛇口港"))
        composeTestRule.onNodeWithText("120米 · 1 条线").assertIsDisplayed()
        composeTestRule.onNodeWithText("→ 蛇口港").performClick()
        val line = events.last() as BusHomeEvent.OpenLine
        assertEquals("l19", line.target.lineId)
        assertEquals("n1", line.target.stopId)

        composeTestRule.onNodeWithText("高新园站").performClick()
        val stop = events.last() as BusHomeEvent.OpenStop
        assertEquals("n1", stop.target.stopId)
        assertTrue(events.none { it is BusHomeEvent.Refresh })
    }

    /** issue #34：三种定位失败原因各说各的话，按钮各去各的地方 */
    @Test
    fun locationIssue_showsOwnMessage_andButtonGoesToTheRightPlace() {
        setContent(stateOf().copy(locationIssue = LocationIssue.ServiceDisabled))

        composeTestRule.onNodeWithText("手机定位服务未开启，附近用的是上次位置").assertIsDisplayed()
        composeTestRule.onNodeWithText("去开启").performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.OpenLocationSettings), events)
    }

    @Test
    fun locationIssue_permissionMissing_goesToAppSettings() {
        setContent(stateOf().copy(locationIssue = LocationIssue.PermissionMissing))

        composeTestRule.onNodeWithText("没有定位权限，附近用的是上次位置").assertIsDisplayed()
        composeTestRule.onNodeWithText("去授权").performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.OpenAppSettings), events)
    }

    @Test
    fun locationIssue_unavailable_stillOffersRelocate() {
        setContent(stateOf().copy(locationIssue = LocationIssue.Unavailable))

        composeTestRule.onNodeWithText("定位不可用，已保留当前位置").assertIsDisplayed()
        composeTestRule.onNodeWithText("重新定位").performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.RetryLocation), events)
    }

    @Test
    fun favorites_collapsesOverFourItems_andExpandsOnToggle() {
        val items = (1..6).map { i ->
            val stop = fav.copy(id = "f$i", lineId = "l$i", lineName = "L$i", targetStopName = "站$i")
            FavoriteItem.Stop(stop, groupId = null, sortOrder = i)
        }
        val collapsed = BusHomeMapper.derive(
            BusHomeUiState(),
            BusHomeUiState(currentCity = shenzhen, favoriteItems = items, isFavoritesExpanded = false)
        )
        val stateHolder = mutableStateOf(collapsed)
        composeTestRule.setContent {
            TrackrTheme {
                BusHomeScreen(state = stateHolder.value, onEvent = { events += it })
            }
        }

        // 默认只显示前 4 条 + 底部展开按钮
        composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(items[0].key)).assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToNode(hasText("展开全部（还有 2 条）"))
        composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(items[3].key)).assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithTag(BusHomeTags.favoriteRow(items[4].key)).fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("展开全部（还有 2 条）").assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.FAVORITES_EXPAND_TOGGLE).performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.ToggleFavoritesExpanded), events)

        // 展开后全部 6 条可见，按钮变为「收起」
        stateHolder.value = collapsed.copy(isFavoritesExpanded = true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToNode(hasText("收起"))
        composeTestRule.onNodeWithText("收起").assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToNode(hasText("站6上车"))
        composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(items[5].key)).assertIsDisplayed()
    }

    @Test
    fun favorites_cityEmpty_showsFallbackActionToShowAllCities() {
        val bjFav = fav.copy(id = "f_bj", cityId = "001", cityName = "北京", lineName = "1路")
        val state = BusHomeMapper.derive(
            BusHomeUiState(),
            BusHomeUiState(
                currentCity = shenzhen,
                favoriteItems = listOf(FavoriteItem.Stop(bjFav, groupId = null, sortOrder = 0)),
                favoritesCurrentCityOnly = true
            )
        )
        setContent(state)

        composeTestRule.onNodeWithText("当前城市还没有收藏").assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.FAVORITES_SHOW_ALL_CITIES).assertIsDisplayed().performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.SetFavoritesCurrentCityOnly(false)), events)
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun bento_longLineName_keepsEntireArrivalTimeAtLargeFontSizes() {
        val state = stateOf(withFavorites = false, nearbyLineName = "盘龙大观园旅游专线")
        val eta = state.nearbyCards.first().lines.first().arrival.readout()
        val scale = mutableStateOf(1f)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                TrackrTheme(uxProfile = UxProfile.NothingOs) {
                    BusHomeScreen(state = state, onEvent = {})
                }
            }
        }
        for (fontScale in listOf(1f, 2f)) {
            composeTestRule.runOnIdle { scale.value = fontScale }
            composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToNode(hasText(eta))
            val layouts = mutableListOf<TextLayoutResult>()
            composeTestRule.onNodeWithText(eta, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val message = "字号倍率 $fontScale 下应完整显示 $eta"
            assertFalse(message, layout.didOverflowHeight)
            assertEquals(message, eta.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
            for (line in 0 until layout.lineCount) {
                assertFalse(message, layout.isLineEllipsized(line))
                assertTrue(message, layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f)
            }
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun dashboard_mixedFavoritesAndSingleNearby_matchTheArtboard() {
        val raw = stateOf()
        val station = FavoriteItem.Station(
            FavoriteStation(id = "s", cityId = "051", stopName = "科技园", stopId = "s1"),
            groupId = null, sortOrder = 2
        )
        val route = FavoriteItem.Route(
            TransitGroup("r", "家 → 公司"), groupId = null, sortOrder = 1
        )
        val state = BusHomeMapper.derive(raw, raw.copy(favoriteItems = raw.favoriteItems + route + station))
        val showCode = mutableStateOf(true)
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                BusHomeScreen(state.copy(showTransitCodeButton = showCode.value), { events += it })
            }
        }
        fun bounds(tag: String) = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val line = bounds(BusHomeTags.favoriteRow("stop_f1"))
        val journey = bounds(BusHomeTags.favoriteRow(route.key))
        val whole = bounds(BusHomeTags.favoriteRow(station.key))
        val nearby = bounds(BusHomeTags.nearbyStop(state.nearbyCards.single().key))
        assertEquals(16f, line.left.value, 1f)
        assertEquals(12f, (journey.left - line.right).value, 1f)
        assertEquals(line.top, journey.top)
        assertEquals(line.bottom, journey.bottom)
        for (row in listOf(whole, nearby)) {
            assertEquals(line.left, row.left)
            assertEquals(journey.right, row.right)
        }
        assertTrue(whole.top > line.bottom)
        assertTrue(nearby.top > whole.bottom)
        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).performClick()
        assertEquals(BusHomeEvent.TransitCodeClicked, events.last())
        composeTestRule.onNodeWithTag(BusHomeTags.NEAREST).performClick()
        assertEquals(BusHomeEvent.OpenStop(state.nearbyCards.single().open), events.last())
        composeTestRule.onNodeWithTag(BusHomeTags.SEARCH).performClick()
        assertEquals(BusHomeEvent.OpenSearch, events.last())
        composeTestRule.onNodeWithTag(BusHomeTags.LOCATE).performClick()
        assertEquals(BusHomeEvent.RetryLocation, events.last())
        composeTestRule.runOnIdle { showCode.value = false }
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertDoesNotExist()
        assertEquals(whole.right, bounds(BusHomeTags.NEAREST).right)
        assertEquals(whole.left, bounds(BusHomeTags.NEAREST).left)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun changingColumnCount_keepsScrolledFavoriteVisibleInBothDirections() {
        val state = BusHomeUiState(
            isFavoritesExpanded = true,
            favoriteRows = (1..70).map { FavoriteRowUi.Route("route_$it", "$it", "路线$it", "测试") }
        )
        val profile = mutableStateOf(UxProfile.MaterialDefault)
        val showHome = mutableStateOf(true)
        composeTestRule.setContent {
            val holder = rememberSaveableStateHolder()
            TrackrTheme(uxProfile = profile.value) {
                if (showHome.value) {
                    holder.SaveableStateProvider("home") { BusHomeScreen(state = state, onEvent = {}) }
                }
            }
        }

        fun checkSwitch(route: Int, target: UxProfile, leaveHome: Boolean = false) {
            // 收藏标题占第 0 项，路线编号从 1 开始。
            composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToIndex(route)
            val favorite = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("route_$route"))
            favorite.assertIsDisplayed()
            if (leaveHome) composeTestRule.runOnIdle { showHome.value = false }
            composeTestRule.runOnIdle { profile.value = target }
            if (leaveHome) composeTestRule.runOnIdle { showHome.value = true }
            favorite.assertIsDisplayed()
        }

        checkSwitch(16, UxProfile.NothingOs)
        checkSwitch(29, UxProfile.MaterialDefault)
        checkSwitch(42, UxProfile.NothingOs, leaveHome = true)
        checkSwitch(19, UxProfile.MaterialDefault, leaveHome = true)
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun mixedCollections_renderRealTemplatesAcrossPresets() {
        val raw = stateOf()
        val route = FavoriteItem.Route(TransitGroup("r", "家 → 公司"), null, 1)
        val state = BusHomeMapper.derive(raw, raw.copy(favoriteItems = raw.favoriteItems + route))
        val profile = mutableStateOf(UxProfile.NothingOs.copy(paletteOverride = VisualStyle.Material))
        val scale = mutableStateOf(1f)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                TrackrTheme(uxProfile = profile.value) { BusHomeScreen(state, { events += it }) }
            }
        }
        fun bounds(text: String) = composeTestRule.onNodeWithText(text, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        fun row(key: String) = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(key))
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertIsDisplayed()
        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertDoesNotExist()
        assertTrue(bounds("BUS").top < bounds("科技园站").top)
        assertTrue(bounds("ROUTE").top < bounds("家 → 公司").top)
        assertEquals(row("stop_f1").getUnclippedBoundsInRoot().top, row(route.key).getUnclippedBoundsInRoot().top)
        composeTestRule.onNodeWithText("1 LINE", substring = true).assertIsDisplayed()
        row(route.key).performClick()
        assertEquals(BusHomeEvent.OpenRoute("r"), events.single())
        composeTestRule.runOnIdle { scale.value = 1.35f }
        assertTrue(row("stop_f1").getUnclippedBoundsInRoot().bottom < row(route.key).getUnclippedBoundsInRoot().top)
        assertTrue(bounds("BUS").top < bounds("科技园站").top)
        composeTestRule.runOnIdle {
            scale.value = 1f
            profile.value = UxProfile.MaterialDefault.copy(paletteOverride = VisualStyle.Nothing)
        }
        composeTestRule.onNodeWithText("BUS", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("ROUTE", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("1 LINE", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertDoesNotExist()
        assertTrue(row("stop_f1").getUnclippedBoundsInRoot().bottom < row(route.key).getUnclippedBoundsInRoot().top)
        row(route.key).performClick()
        assertEquals(listOf(BusHomeEvent.OpenRoute("r"), BusHomeEvent.OpenRoute("r")), events)
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    fun mixedHeaderAndActions_keepExactlyOneEntryForEachEnabledAction() {
        val state = stateOf()
        val profile = mutableStateOf(UxProfile.MaterialDefault)
        val enabled = mutableStateOf(true)
        composeTestRule.setContent {
            TrackrTheme(uxProfile = profile.value) {
                BusHomeScreen(state.copy(showTransitCodeButton = enabled.value), { events += it })
            }
        }
        for (preset in listOf(UxProfile.MaterialDefault, UxProfile.NothingOs)) {
            val inline = preset == UxProfile.NothingOs
            composeTestRule.runOnIdle {
                events.clear()
                enabled.value = true
                profile.value = preset
            }
            if (inline) {
                composeTestRule.onNodeWithTag(BusHomeTags.NEAREST).assertIsDisplayed()
            } else {
                composeTestRule.onNodeWithTag(BusHomeTags.NEAREST).assertDoesNotExist()
            }
            composeTestRule.onNodeWithTag("btn_home_create_route").performClick()
            composeTestRule.onNodeWithTag(BusHomeTags.SEARCH).performClick()
            composeTestRule.onNodeWithTag(if (inline) TRANSIT_CODE_FAB_TAG else BusHomeTags.QUICK_PAY).assertDoesNotExist()
            composeTestRule.onNodeWithTag(if (inline) BusHomeTags.QUICK_PAY else TRANSIT_CODE_FAB_TAG).performClick()
            assertEquals(listOf(BusHomeEvent.CreateRoute, BusHomeEvent.OpenSearch, BusHomeEvent.TransitCodeClicked), events)
            composeTestRule.runOnIdle { enabled.value = false }
            composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertDoesNotExist()
            composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertDoesNotExist()
        }
    }
}
