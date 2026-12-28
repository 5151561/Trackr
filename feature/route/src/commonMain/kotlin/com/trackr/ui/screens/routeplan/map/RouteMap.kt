package com.trackr.ui.screens.routeplan.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.model.AmapBusStopItem
import com.trackr.core.model.AmapTransitSchemeResult
import com.trackr.core.model.GeoPoint

/** 地图要的数据；点都已经是 GCJ-02 */
data class RouteMapState(
    /** 方案标签对应的方案：选中的画粗彩线，其余画细灰线 */
    val schemes: List<AmapTransitSchemeResult> = emptyList(),
    val selectedIndex: Int = 0,
    /** 当前定位（GCJ-02）；没有方案时用来取景，并用于计算公交站距离；null 表示还没定位 */
    val myLocation: GeoPoint? = null,
    /** 当前城市中心（GCJ-02）；定位不可用时的取景兜底，null 时相机不动 */
    val cityCenter: GeoPoint? = null,
    /** 用户填的高德 Android Key（地图 SDK 用）；只有 Web Key 时为 null */
    val androidKey: String? = null,
    /** 高德周边检索到的公交站（GCJ-02），无方案时以常驻标签显示在地图上 */
    val nearbyBusStops: List<AmapBusStopItem> = emptyList(),
    /** 当前在地图上选中的公交站 ID，用于高亮对应常驻标签 */
    val selectedBusStopId: String? = null
)

/** 这个平台有没有地图实现：Android 走高德 SDK；iOS 在宿主注册 `IosRouteMapBridge` 时走原生高德 SDK */
expect val isRouteMapSupported: Boolean

/** 测试和平台实现共用的「不画地图」底色区的 testTag */
const val ROUTE_PLAN_NO_MAP_TAG = "route_plan_no_map"

/**
 * 规划页的全屏地图（含回到定位按钮、底图加载失败浮层、高德周边公交站常驻标签）。
 * Android：高德 3D 地图（`AndroidView`，实例由 Activity 级 `AmapMapSession` 托管，随 Activity 暂停 / 恢复）；
 * 地图建不出来时只画底色区。iOS：宿主注册 `IosRouteMapBridge` 且有 iOS Key 并同意隐私时托管原生高德地图，否则只画底色区。
 *
 * @param bottomInset 底部方案面板的实时高度；回到定位按钮贴着它的上沿，跟着面板一起上下移动
 * @param onCameraIdle 地图拖动 / 缩放停稳后回调（中心点 GCJ-02 与当前缩放级别），供刷新视野内高德公交站
 * @param onBusStopClick 点击地图上的公交站常驻标签时回调
 */
@Composable
expect fun RouteMap(
    state: RouteMapState,
    modifier: Modifier = Modifier,
    bottomInset: () -> Dp = { 0.dp },
    onCameraIdle: (center: GeoPoint, zoom: Float) -> Unit = { _, _ -> },
    onBusStopClick: (AmapBusStopItem) -> Unit = {}
)
