package com.trackr.core.model

import kotlinx.serialization.Serializable

/**
 * Trackr 全量数据备份文档（JSON v1）。
 *
 * 用于换机转移或本地存档：覆盖数据源配置（当前源与已保存规则）、收藏与分组（线路/车、站点、多段路线及排序）、
 * 定时提醒、当前城市与界面/出行偏好。高德 Key 绑定签名且属于个人凭据，不包含在备份中。
 */
@Serializable
data class TrackrBackup(
    val format: String = FORMAT_ID,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = 0L,
    val appVersion: String? = null,
    val dataSource: CustomSourceConfig? = null,
    val selectedCity: TransitCity? = null,
    val favorites: TrackrFavoritesBackup? = null,
    val reminders: List<ScheduledReminder>? = null,
    val preferences: TrackrPreferencesBackup? = null,
) {
    companion object {
        const val FORMAT_ID = "trackr-backup"
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

/** 收藏合一备份快照：分组 + 车（站+线）+ 站点 + 路线 + 合一排序与分组索引 */
@Serializable
data class TrackrFavoritesBackup(
    val groups: List<FavoriteGroup> = emptyList(),
    val stops: List<FavoriteStationLine> = emptyList(),
    val stations: List<FavoriteStation> = emptyList(),
    val routes: List<TransitGroup> = emptyList(),
    val items: List<FavoriteItemRecord> = emptyList(),
) {
    val totalFavoritesCount: Int
        get() = stops.size + stations.size + routes.size
}

/** 界面与出行偏好备份（不含高德 Key 等平台敏感凭据） */
@Serializable
data class TrackrPreferencesBackup(
    val preferredTransitCodeProvider: TransitCodeProvider? = null,
    val showTransitCodeButton: Boolean? = null,
    val autoStopAfterBoarding: Boolean? = null,
    val voiceAlerts: Boolean? = null,
    val sortLinesByArrival: Boolean? = null,
    val favoritesCurrentCityOnly: Boolean? = null,
    val nearbyStopsCount: Int? = null,
    val isLiveNotificationEnabled: Boolean? = null,
    val showOnLockScreen: Boolean? = null,
    val alertThresholdStops: Int? = null,
    val uiMode: String? = null,
    val railMode: String? = null,
    val themeMode: String? = null,
    val themeColors: ThemeColors? = null,
    val customColorThemes: CustomColorThemeLibrary? = null,
    val uxProfile: UxProfile? = null,
)
