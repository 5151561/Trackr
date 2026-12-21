package com.trackr.core.data.repository

import kotlinx.coroutines.flow.StateFlow

/**
 * 首页定位写入的最近坐标（WGS-84），站点详情 / 搜索 / 规划页「我的位置」没传坐标时用。
 *
 * 独立于 [LocationRepository.latest]（那个追踪时也会更新，含义更宽）；Android 上由 `ITransitRepository` 适配，
 * 仅由首页定位写入。
 */
interface UserLocationStore {
    val userLocation: StateFlow<Pair<Double, Double>?>

    fun updateUserLocation(lat: Double, lng: Double)
}
