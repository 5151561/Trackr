package com.trackr.app.di

import com.trackr.core.data.local.LocalMigrationFlags
import com.trackr.core.data.repository.HomeCoordinates
import com.trackr.core.data.repository.RoutePlanRepository
import com.trackr.core.data.route.DefaultRoutePlanRepository
import com.trackr.core.data.route.FavoriteGroupSelection
import com.trackr.core.data.route.FavoritesGroupDataFix
import com.trackr.core.data.route.RouteAlignmentService
import com.trackr.core.data.route.RouteGroupSaver
import com.trackr.feature.bus.busModule
import com.trackr.feature.datasource.dataSourceModule
import com.trackr.feature.favorites.favoritesModule
import com.trackr.feature.line.lineModule
import com.trackr.feature.me.meModule
import com.trackr.feature.reminders.remindersModule
import com.trackr.feature.route.routeModule
import com.trackr.feature.search.searchModule
import com.trackr.feature.stop.stopModule
import com.trackr.feature.theme.themeModule
import com.trackr.ui.screens.me.MeNotices
import com.trackr.app.AppShellViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * 路线规划 / 收藏共用的数据层对象（都是 `single`）：
 * 对齐备忘、算路 / 输入提示缓存跟着进程，规划页、路线、编辑收藏共用一份。
 * 迁移版本号 [LocalMigrationFlags] 由平台层提供（Android：存在设置里）。
 */
val routeDataModule: Module = module {
    single { RouteAlignmentService(settings = get(), realtime = get(), coordinator = get()) }
    single<RoutePlanRepository> { DefaultRoutePlanRepository(gateway = get(), alignment = get(), coordinator = get()) }
    single { FavoriteGroupSelection() }
    // 首页当前坐标，供搜索使用
    single { HomeCoordinates() }
    single { RouteGroupSaver(groupRepository = get(), alignment = get(), selection = get()) }
    single { FavoritesGroupDataFix(groupRepository = get(), alignment = get(), migrationFlags = get()) }
}

/** 根级壳状态（界面模式、字号提示、跨页一次性提示）；TrackrRoot 在 Activity 级取 */
val appShellModule: Module = module {
    viewModel { AppShellViewModel(settings = get()) }
    // 编辑页保存 / 删除后的提示交给「我的」/「定时」/「数据源」/「主题」等页显示
    single { MeNotices() }
}

/** 平台 UI 注入：Android Material 底栏、iOS UIKit 底栏。 */
expect val platformUiModule: Module

/** 各平台额外的 feature 模块（Android：高德 SDK 通道等） */
internal expect val platformFeatureModules: List<Module>

/** `:composeApp` 组装的全部功能模块；平台入口（Android 的 TrackrApp）把它们和自己的平台模块一起交给 Koin */
val trackrModules: List<Module>
    get() = listOf(
        routeDataModule,
        appShellModule,
        busModule,
        searchModule,
        stopModule,
        lineModule,
        routeModule,
        favoritesModule,
        meModule,
        remindersModule,
        dataSourceModule,
        themeModule,
    ) + platformFeatureModules
