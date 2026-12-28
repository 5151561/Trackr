package com.trackr.feature.bus.home

import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.GroupColor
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
import com.trackr.ui.components.sort.LineSortToggleTags
import com.trackr.ui.components.transitcode.TRANSIT_CODE_FAB_TAG
import com.trackr.ui.bottombar.LocalBottomBarHeight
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
    fun transitCodeFab_tracksPlatformBarHeight_withoutFixedMaterialClearance() {
        val height = mutableStateOf(80.dp)
        composeTestRule.setContent {
            TrackrTheme {
                CompositionLocalProvider(LocalBottomBarHeight provides height.value) {
                    BusHomeScreen(state = stateOf(), onEvent = {})
                }
            }
        }
        val fab = composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG)
        val materialBottom = fab.getUnclippedBoundsInRoot().bottom
        composeTestRule.runOnIdle { height.value = 49.dp }
        val nativeBottom = fab.getUnclippedBoundsInRoot().bottom
        assertEquals(31f, (nativeBottom - materialBottom).value, 0.5f)
        composeTestRule.runOnIdle { height.value = 0.dp }
        assertEquals(49f, (fab.getUnclippedBoundsInRoot().bottom - nativeBottom).value, 0.5f)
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
        val bento = UxProfile.MaterialDefault.copy(components = mapOf(ComponentSlot.Favorites to ComponentStyle.Bento))
        val classic = UxProfile.NothingOs.copy(components = mapOf(ComponentSlot.Favorites to ComponentStyle.Classic))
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
    @Config(qualifiers = "w390dp-h926dp")
    fun bentoFavoriteStop_firstFailureShowsWarningInsteadOfMetricText() {
        val base = stateOf()
        val raw = base.copy(
            nearbyStops = emptyList(),
            favoritesRealtime = emptyMap(),
            favoriteFailures = mapOf(fav.id to "更新失败")
        )
        val state = BusHomeMapper.derive(base, raw)
        val bento = UxProfile.MaterialDefault.copy(components = mapOf(ComponentSlot.Favorites to ComponentStyle.Bento))
        composeTestRule.setContent {
            TrackrTheme(uxProfile = bento) { BusHomeScreen(state, { events += it }) }
        }
        composeTestRule.onNodeWithText("--", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("更新失败", useUnmergedTree = true).assertIsDisplayed()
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
    fun favoriteStation_notFound_saysSo() {
        val station = FavoriteStation(id = "x", cityId = "051", stopName = "改道站", stopId = "s9")
        val item = FavoriteItem.Station(station, groupId = null, sortOrder = 0)
        val raw = BusHomeUiState(
            currentCity = shenzhen,
            favoriteItems = listOf(item),
            favoritesRealtime = mapOf(item.key to NearbyStop(stopId = "s9", name = "改道站"))
        )
        setContent(BusHomeMapper.derive(BusHomeUiState(), raw))

        composeTestRule.onNodeWithText("改道站").assertIsDisplayed()
        composeTestRule.onNodeWithText("这个站暂时查不到，可能临时改道").assertIsDisplayed()
    }

    @Test
    fun standardHome_hasNoSettingsButton() {
        // 「设置」只在长辈版首页（ElderBusHomeScreen）；标准版从底部「我的」页签进
        setContent(stateOf())
        composeTestRule.onNodeWithText("设置").assertDoesNotExist()
    }

    @Test
    fun titleIsCityName_noTransitCodeCard_fabOpensTransitCode() {
        setContent(stateOf())

        composeTestRule.onNodeWithText("深圳").assertIsDisplayed()
        composeTestRule.onNodeWithText("支付宝乘车码").assertDoesNotExist()
        composeTestRule.onNodeWithText("车在路上").assertDoesNotExist()

        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.TransitCodeClicked), events)

        composeTestRule.onNodeWithTag(BusHomeTags.CITY_TITLE).performClick()
        assertEquals(BusHomeEvent.OpenCityPicker, events.last())
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    fun cityAndSearch_shareSingleTopBarRow_andHandleLongCityName() {
        val longCity = TransitCity(cityId = "999", cityName = "黔西南布依族苗族自治州", province = "贵州")
        val city = mutableStateOf(shenzhen)
        composeTestRule.setContent {
            TrackrTheme {
                BusHomeScreen(state = stateOf().copy(currentCity = city.value), onEvent = { events += it })
            }
        }

        val cityBounds = composeTestRule.onNodeWithTag(BusHomeTags.CITY_TITLE).getUnclippedBoundsInRoot()
        val searchBounds = composeTestRule.onNodeWithTag(BusHomeTags.SEARCH).getUnclippedBoundsInRoot()
        assertTrue("搜索框应在城市按钮右侧：city=$cityBounds search=$searchBounds", searchBounds.left >= cityBounds.right)
        assertTrue("城市按钮与搜索框应在同一行：city=$cityBounds search=$searchBounds", cityBounds.top < searchBounds.bottom && searchBounds.top < cityBounds.bottom)

        composeTestRule.onNodeWithTag(BusHomeTags.SEARCH).performClick()
        assertEquals(BusHomeEvent.OpenSearch, events.last())

        // 长城市名应截断，不把搜索框挤没
        composeTestRule.runOnIdle { city.value = longCity }
        val longCityBounds = composeTestRule.onNodeWithTag(BusHomeTags.CITY_TITLE).getUnclippedBoundsInRoot()
        val longSearchBounds = composeTestRule.onNodeWithTag(BusHomeTags.SEARCH).getUnclippedBoundsInRoot()
        assertTrue("长城市名下搜索框仍应保留足够宽度：$longSearchBounds", (longSearchBounds.right - longSearchBounds.left) >= 160.dp)
        assertTrue("长城市名下仍应在同一行：city=$longCityBounds search=$longSearchBounds", longCityBounds.top < longSearchBounds.bottom && longSearchBounds.top < longCityBounds.bottom)
    }

    @Test
    fun transitCodeButton_hiddenWhenTurnedOff() {
        setContent(stateOf().copy(showTransitCodeButton = false))

        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertDoesNotExist()
        // 其他内容照常：城市名、收藏都在
        composeTestRule.onNodeWithText("深圳").assertIsDisplayed()
        composeTestRule.onNodeWithText("科技园站上车").assertIsDisplayed()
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
    fun groupChips_onlyWhenGroupsExist_andSendSelection() {
        setContent(stateOf(groups = listOf(FavoriteGroup(id = "g1", name = "上班"))))

        composeTestRule.onNodeWithText("全部").assertIsDisplayed()
        composeTestRule.onNodeWithText("上班").performClick()
        assertEquals(BusHomeEvent.SelectGroup("g1"), events.last())
    }

    @Test
    fun groupColor_stripeOnCard_dotOnChip() {
        val colored = FavoriteGroup(id = "g1", name = "上班", color = GroupColor.Preset.BLUE)
        val plain = FavoriteGroup(id = "g2", name = "回家")
        setContent(stateOf(groups = listOf(colored, plain), favGroupId = "g1"))

        val cardTag = BusHomeTags.favoriteRow("stop_f1")
        composeTestRule.onNodeWithTag(BusHomeTags.accentStripe(cardTag), useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag(BusHomeTags.groupChipDot("g1"), useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag(BusHomeTags.groupChipDot("g2"), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun groupWithoutColor_noStripe() {
        setContent(stateOf(groups = listOf(FavoriteGroup(id = "g1", name = "上班")), favGroupId = "g1"))

        val cardTag = BusHomeTags.favoriteRow("stop_f1")
        composeTestRule.onNodeWithTag(cardTag).assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.accentStripe(cardTag), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun noFavorites_showsOneLineHint_noEditButton() {
        setContent(stateOf(withFavorites = false))

        composeTestRule.onNodeWithText("在线路页点 ☆，常坐的车会出现在这里").assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.EDIT_FAVORITES).assertDoesNotExist()
        composeTestRule.onNodeWithText("全部").assertDoesNotExist()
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
    fun nearbyStop_longLineName_keepsDirectionAndArrival() {
        // 长线路名占满自己那一行后省略，不能把终点方向压没；到站信息在第二行，靠右对齐
        setContent(stateOf(nearbyLineName = "盘龙大观园河西旅游专线"))

        composeTestRule.onNodeWithTag(BusHomeTags.LIST).performScrollToNode(hasText("→ 蛇口港"))
        val row = composeTestRule.onNodeWithText("→ 蛇口港").fetchSemanticsNode()
        val direction = composeTestRule.onNodeWithText("→ 蛇口港", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode()
        val directionWidth = with(composeTestRule.density) { direction.boundsInRoot.width.toDp() }
        assertTrue("终点方向被线路名挤没了：$directionWidth", directionWidth > 60.dp)
        composeTestRule.onNodeWithText("盘龙大观园河西旅游专线").assertIsDisplayed()

        val arrival = composeTestRule.onAllNodes(hasText("分钟", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .single { it.boundsInRoot.top >= direction.boundsInRoot.bottom }
        assertTrue("到站时间没在第二行", arrival.boundsInRoot.top >= direction.boundsInRoot.bottom)
        val small = composeTestRule.onNodeWithText("还有 4 站", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode()
        val gap = with(composeTestRule.density) { (row.boundsInRoot.right - small.boundsInRoot.right).toDp() }
        assertTrue("第二行没右对齐，右边还空 $gap", gap < 24.dp)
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
    @Config(qualifiers = "w390dp-h926dp")
    fun cityLines_belowNearby_collapsedToThree_andExpandsOnToggle() {
        val lines = (1..5).map { i ->
            CityLineUi(
                key = "C$i",
                lineName = "C$i 路",
                startStop = "起点$i",
                endStop = "终点$i",
                isBidirectional = true,
                open = LineTarget(
                    cityId = "051",
                    lineId = "c$i",
                    targetOrder = 1,
                    stopId = "",
                    source = DataSourceType.CUSTOM,
                    lineName = "C$i 路"
                )
            )
        }
        setContent(stateOf(withFavorites = false).copy(cityLines = lines))

        // 排在「附近」下面
        val list = composeTestRule.onNodeWithTag(BusHomeTags.LIST)
        list.performScrollToNode(hasTestTag(BusHomeTags.NEARBY_HEADER))
        val nearbyTop = composeTestRule.onNodeWithTag(BusHomeTags.NEARBY_HEADER).getUnclippedBoundsInRoot().top
        val cityLinesTop = composeTestRule.onNodeWithText("本城线路", substring = true).getUnclippedBoundsInRoot().top
        assertTrue(cityLinesTop > nearbyTop)

        // 默认只显示 3 条 + 展开按钮
        list.performScrollToNode(hasText("展开全部（还有 2 条）"))
        composeTestRule.onNodeWithText("C3 路").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("C4 路").fetchSemanticsNodes().size)

        // 展开后 5 条都在，按钮变成「收起」
        composeTestRule.onNodeWithTag(BusHomeTags.CITY_LINES_EXPAND_TOGGLE).performClick()
        list.performScrollToNode(hasText("C5 路"))
        composeTestRule.onNodeWithText("C5 路").assertIsDisplayed()
        list.performScrollToNode(hasText("收起"))
        composeTestRule.onNodeWithText("收起").assertIsDisplayed()
        // 点开本城线路不发页面事件（界面自己记着）
        assertTrue(events.none { it is BusHomeEvent.ToggleFavoritesExpanded })
    }

    @Test
    fun favorites_cityFilter_hiddenWhenAllInCurrentCity_shownWhenCrossCity() {
        val stateHolder = mutableStateOf(stateOf())
        composeTestRule.setContent {
            TrackrTheme {
                BusHomeScreen(state = stateHolder.value, onEvent = { events += it })
            }
        }

        // 全为本市收藏时不显示城市筛选
        assertEquals(0, composeTestRule.onAllNodesWithTag(BusHomeTags.FAVORITES_CITY_FILTER_TRIGGER).fetchSemanticsNodes().size)

        // 加入一条外地收藏后显示「全部城市 ▾」，点开选「仅本市」
        val bjFav = fav.copy(id = "f_bj", cityId = "001", cityName = "北京", lineName = "1路")
        stateHolder.value = BusHomeMapper.derive(
            BusHomeUiState(),
            BusHomeUiState(
                currentCity = shenzhen,
                favoriteItems = listOf(
                    FavoriteItem.Stop(fav, groupId = null, sortOrder = 0),
                    FavoriteItem.Stop(bjFav, groupId = null, sortOrder = 1)
                )
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(BusHomeTags.FAVORITES_CITY_FILTER_TRIGGER).assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag(BusHomeTags.FAVORITES_CITY_FILTER_CURRENT).performClick()
        assertEquals(listOf<BusHomeEvent>(BusHomeEvent.SetFavoritesCurrentCityOnly(true)), events)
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
    fun nearby_emptyLines_hidesPlaceholderAndOpensStop() {
        val emptyStop = NearbyStop(
            stopId = "s_empty",
            name = "安柄村",
            distanceMeters = 2100,
            lines = emptyList()
        )
        val state = BusHomeMapper.derive(
            BusHomeUiState(),
            BusHomeUiState(
                currentCity = shenzhen,
                nearbyStops = listOf(emptyStop)
            )
        )
        setContent(state)

        composeTestRule.onNodeWithText("安柄村").assertIsDisplayed().performClick()
        assertEquals(0, composeTestRule.onAllNodesWithText("正在查车…").fetchSemanticsNodes().size)
        val openStop = events.single() as BusHomeEvent.OpenStop
        assertEquals("s_empty", openStop.target.stopId)
        assertEquals("安柄村", openStop.target.stopName)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun dashboard_favoritesUseTwoColumns_nearbyStopsAlwaysSpanBothColumns() {
        val fav1 = fav.copy(id = "f1", lineName = "325", targetStopName = "盘龙大观园河西生态科技园总站一号口")
        val fav2 = fav.copy(id = "f2", lineId = "l19", lineName = "M194", targetStopName = "高新南环路公交总站")
        val fav3 = fav.copy(id = "f3", lineId = "l81", lineName = "81路", targetStopName = "前海梦工场北区站")
        val nearby1 = NearbyStop(
            stopId = "ns1",
            name = "深圳湾生态科技园南区公交总站",
            distanceMeters = 80,
            lines = listOf(
                NearbyStopLineStatus(
                    line = BusLineDirection(lineId = "l101", name = "盘龙大观园旅游专线", startStop = "西丽", endStop = "蛇口港总站"),
                    targetOrder = 3,
                    targetStopId = "ns1",
                    targetStopName = "深圳湾生态科技园南区公交总站",
                    approachingBuses = listOf(LiveBus(busId = "b1", plateOrFleetNo = "", order = 2, etaSeconds = 180))
                )
            )
        )
        val nearby2 = NearbyStop(stopId = "ns2", name = "白石洲①", distanceMeters = 150, lines = emptyList())
        val nearby3 = NearbyStop(stopId = "ns3", name = "世界之窗总站", distanceMeters = 260, lines = emptyList())
        val state = BusHomeMapper.derive(
            BusHomeUiState(),
            BusHomeUiState(
                currentCity = shenzhen,
                favorites = listOf(fav1, fav2, fav3),
                favoriteItems = listOf(
                    FavoriteItem.Stop(fav1, groupId = null, sortOrder = 0),
                    FavoriteItem.Stop(fav2, groupId = null, sortOrder = 1),
                    FavoriteItem.Stop(fav3, groupId = null, sortOrder = 2),
                ),
                nearbyStops = listOf(nearby1, nearby2, nearby3),
            )
        )

        val profileState = mutableStateOf(UxProfile.NothingOs)
        composeTestRule.setContent {
            TrackrTheme(uxProfile = profileState.value) {
                BusHomeScreen(state = state, onEvent = { events += it })
            }
        }
        composeTestRule.waitForIdle()

        // Bento 双列：前两张收藏卡在同一行（top 相同、第二张在第一张右侧），奇数第三张在下一行左对齐
        val b1 = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f1")).getUnclippedBoundsInRoot()
        val b2 = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f2")).getUnclippedBoundsInRoot()
        val b3 = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f3")).getUnclippedBoundsInRoot()
        assertEquals(b1.top.value, b2.top.value, 1f)
        assertTrue("第二张磁贴应在第一张右侧", b2.left > b1.right)
        assertTrue("奇数第三张磁贴应在下一行", b3.top > b1.top)
        assertEquals(b1.left.value, b3.left.value, 1f)

        // 点击第三张收藏磁贴触发事件
        composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f3")).performClick()
        val openFav = events.last() as BusHomeEvent.OpenLine
        assertEquals("l81", openFav.target.lineId)

        // 附近每个站都应通栏，站头与线路仍可分别点击。
        val k1 = state.nearbyCards[0].key
        val k2 = state.nearbyCards[1].key
        val k3 = state.nearbyCards[2].key
        composeTestRule.onNodeWithTag(BusHomeTags.LIST)
            .performScrollToNode(androidx.compose.ui.test.hasTestTag(BusHomeTags.nearbyStop(k3)))
        composeTestRule.waitForIdle()
        val n1 = composeTestRule.onNodeWithTag(BusHomeTags.nearbyStop(k1)).getUnclippedBoundsInRoot()
        val n2 = composeTestRule.onNodeWithTag(BusHomeTags.nearbyStop(k2)).getUnclippedBoundsInRoot()
        val n3 = composeTestRule.onNodeWithTag(BusHomeTags.nearbyStop(k3)).getUnclippedBoundsInRoot()
        for (station in listOf(n1, n2, n3)) {
            assertEquals(b1.left.value, station.left.value, 1f)
            assertEquals(b2.right.value, station.right.value, 1f)
        }
        assertTrue(n2.top >= n1.bottom)
        assertTrue(n3.top >= n2.bottom)

        composeTestRule.onNodeWithText("盘龙大观园旅游专线").performClick()
        assertEquals("l101", (events.last() as BusHomeEvent.OpenLine).target.lineId)
        composeTestRule.onNodeWithText("世界之窗总站").performClick()
        assertEquals("ns3", (events.last() as BusHomeEvent.OpenStop).target.stopId)

        // 切回 Material 单列：前两张收藏卡变为上下单列堆叠
        profileState.value = UxProfile.MaterialDefault
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(BusHomeTags.LIST)
            .performScrollToNode(androidx.compose.ui.test.hasTestTag(BusHomeTags.favoriteRow("stop_f1")))
        composeTestRule.waitForIdle()
        val s1 = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f1")).getUnclippedBoundsInRoot()
        val s2 = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("stop_f2")).getUnclippedBoundsInRoot()
        assertTrue("切回单列后第二张卡应在第一张下方", s2.top >= s1.bottom)
        assertEquals(s1.left.value, s2.left.value, 1f)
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
    fun themeSwitch_updatesColumnsAndThemeActions() {
        val raw = stateOf()
        val second = FavoriteItem.Stop(fav.copy(id = "f2"), groupId = null, sortOrder = 1)
        val state = BusHomeMapper.derive(raw, raw.copy(favoriteItems = raw.favoriteItems + second))
        val profile = mutableStateOf(UxProfile.MaterialDefault)
        composeTestRule.setContent {
            TrackrTheme(uxProfile = profile.value) {
                BusHomeScreen(state, { events += it })
            }
        }
        fun tile(id: String) = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(id)).getUnclippedBoundsInRoot()
        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertDoesNotExist()
        assertTrue(tile("stop_f1").bottom < tile(second.key).top)
        composeTestRule.runOnIdle {
            profile.value = UxProfile.NothingOs
        }
        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertIsDisplayed()
        assertEquals(tile("stop_f1").top, tile(second.key).top)
        composeTestRule.onNodeWithTag(LineSortToggleTags.TRIGGER).performClick()
        composeTestRule.onNodeWithTag(LineSortToggleTags.BY_ARRIVAL).performClick()
        assertEquals(BusHomeEvent.SetNearbySortByArrival(true), events.last())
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
    @Config(qualifiers = "w360dp-h640dp")
    fun dashboardFavorites_reorderingUpdatesTilePositionsCleanly() {
        val first = FavoriteRowUi.Route("route_a", "a", "路线A", "1路")
        val second = FavoriteRowUi.Route("route_b", "b", "路线B", "2路")
        val state = mutableStateOf(
            BusHomeUiState(
                isFavoritesExpanded = true,
                favoriteRows = listOf(first, second),
            )
        )
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                BusHomeScreen(state = state.value, onEvent = {})
            }
        }
        val leftBefore = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("route_a")).getUnclippedBoundsInRoot().left
        val rightBefore = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("route_b")).getUnclippedBoundsInRoot().left
        assertTrue(leftBefore < rightBefore)

        composeTestRule.runOnIdle {
            state.value = state.value.copy(favoriteRows = listOf(second, first))
        }
        composeTestRule.waitForIdle()
        val aAfter = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("route_a")).getUnclippedBoundsInRoot().left
        val bAfter = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow("route_b")).getUnclippedBoundsInRoot().left
        assertTrue("重排后 route_b 应在左侧，实际 b=$bAfter, a=$aAfter", bAfter < aAfter)
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    fun dashboardWatchTogether_rendersHeroPlusTwoColumnMiniTiles() {
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                BusHomeScreen(state = stateOf(session = watchSession(lineCount = 3)), onEvent = { events += it })
            }
        }
        composeTestRule.onNodeWithText("WATCHING 3 · 科技园站").assertIsDisplayed()
        val cards = composeTestRule.onAllNodesWithTag(BusHomeTags.TRACKING_CARD)
        assertEquals(3, cards.fetchSemanticsNodes().size)
        // 其余两张小磁贴应并排在两列（同一行 y 接近、左列 < 右列）
        val miniLeft = cards[1].getUnclippedBoundsInRoot()
        val miniRight = cards[2].getUnclippedBoundsInRoot()
        assertTrue("第二、三张应分列左右，实际 left=$miniLeft right=$miniRight", miniLeft.left < miniRight.left)

        // 主卡 END 结束整组一起等，小磁贴 × 只移出对应线路
        val stops = composeTestRule.onAllNodesWithTag(BusHomeTags.STOP_TRACKING)
        stops[0].performClick()
        assertEquals(BusHomeEvent.StopTracking("x", null), events.last())
        stops[1].performClick()
        assertEquals(BusHomeEvent.StopTracking("x", "w2"), events.last())
    }

    @Test
    @Config(qualifiers = "w390dp-h926dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun mixedCollections_renderRealTemplatesAcrossPresets() {
        val raw = stateOf()
        val route = FavoriteItem.Route(TransitGroup("r", "家 → 公司"), null, 1)
        val state = BusHomeMapper.derive(raw, raw.copy(favoriteItems = raw.favoriteItems + route))
        val profile = mutableStateOf(UxProfile.MaterialDefault.copy(
            components = mapOf(ComponentSlot.Favorites to ComponentStyle.Bento)))
        val scale = mutableStateOf(1f)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                TrackrTheme(uxProfile = profile.value) { BusHomeScreen(state, { events += it }) }
            }
        }
        fun bounds(text: String) = composeTestRule.onNodeWithText(text, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        fun row(key: String) = composeTestRule.onNodeWithTag(BusHomeTags.favoriteRow(key))
        composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertIsDisplayed()
        assertTrue(bounds("BUS").top < bounds("科技园站").top)
        assertTrue(bounds("ROUTE").top < bounds("家 → 公司").top)
        assertEquals(row("stop_f1").getUnclippedBoundsInRoot().top, row(route.key).getUnclippedBoundsInRoot().top)
        composeTestRule.onNodeWithText("1 LINE", substring = true).assertDoesNotExist()
        row(route.key).performClick()
        assertEquals(BusHomeEvent.OpenRoute("r"), events.single())
        composeTestRule.runOnIdle { scale.value = 1.35f }
        assertTrue(row("stop_f1").getUnclippedBoundsInRoot().bottom < row(route.key).getUnclippedBoundsInRoot().top)
        assertTrue(bounds("BUS").top < bounds("科技园站").top)
        composeTestRule.runOnIdle {
            scale.value = 1f
            profile.value = UxProfile.NothingOs.copy(components = mapOf(ComponentSlot.Favorites to ComponentStyle.Classic))
        }
        composeTestRule.onNodeWithText("BUS", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("ROUTE", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("1 LINE", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertIsDisplayed()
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
        for (header in ComponentStyle.entries) for (code in ComponentStyle.entries) {
            composeTestRule.runOnIdle {
                events.clear()
                enabled.value = true
                profile.value = UxProfile(components = mapOf(
                    ComponentSlot.HomeHeader to header,
                    ComponentSlot.TransitCode to code,
                    ComponentSlot.QuickActions to ComponentStyle.Classic,
                    ComponentSlot.Favorites to if (header == ComponentStyle.Classic) ComponentStyle.Bento else ComponentStyle.Classic,
                ))
            }
            composeTestRule.onNodeWithTag(BusHomeTags.NEAREST).assertDoesNotExist()
            composeTestRule.onNodeWithTag("btn_home_create_route").performClick()
            composeTestRule.onNodeWithTag(BusHomeTags.SEARCH).performClick()
            val inline = code == ComponentStyle.Bento
            composeTestRule.onNodeWithTag(if (inline) TRANSIT_CODE_FAB_TAG else BusHomeTags.QUICK_PAY).assertDoesNotExist()
            composeTestRule.onNodeWithTag(if (inline) BusHomeTags.QUICK_PAY else TRANSIT_CODE_FAB_TAG).performClick()
            assertEquals(listOf(BusHomeEvent.CreateRoute, BusHomeEvent.OpenSearch, BusHomeEvent.TransitCodeClicked), events)
            composeTestRule.runOnIdle { enabled.value = false }
            composeTestRule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertDoesNotExist()
            composeTestRule.onNodeWithTag(BusHomeTags.QUICK_PAY).assertDoesNotExist()
        }
    }
}
