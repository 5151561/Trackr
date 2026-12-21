package com.trackr.core.model

import kotlinx.serialization.Serializable

/**
 * 高德地图 Web 服务数据模型
 */

@Serializable
data class AmapTipItem(
    val name: String,
    val district: String = "",
    val address: String = "",
    val location: String = "", // "lng,lat"
    /** 区县级 adcode（6 位），用于判断起终点是否跨城；拿不到时为空 */
    val adcode: String = ""
)

/**
 * 高德周边检索返回的公交站点（坐标为 GCJ-02）。
 * 用于路线规划页地图常驻显示公交站与距当前位置距离。
 */
@Serializable
data class AmapBusStopItem(
    val id: String,
    val name: String,
    val point: GeoPoint,
    /** 途经线路摘要（高德返回通常为分号分隔，如 "1路;12路"），可能为空 */
    val linesSummary: String = "",
    /** 区县级 adcode（6 位），用于设为起终点时保留跨城信息 */
    val adcode: String = ""
)

@Serializable
data class AmapTransitSchemeResult(
    val title: String,
    val durationMinutes: Int,
    val walkingMeters: Int,
    val costYuan: String,
    val transferCount: Int,
    val group: TransitGroup,
    /** 用户选择的出发地 POI 坐标（GCJ-02），用于起点 marker；无则回落到首段上车站 */
    val originPoint: GeoPoint? = null,
    /** 用户选择的目的地 POI 坐标（GCJ-02），用于终点 marker；无则回落到末段下车站 */
    val destinationPoint: GeoPoint? = null,
    /** 最后一段（末站 -> 目的地 POI）的步行轨迹（GCJ-02） */
    val finalWalkPath: List<GeoPoint> = emptyList()
)
