package com.trackr.feature.route

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.ui.screens.routedetail.RouteDetailViewModel
import com.trackr.ui.screens.routeedit.RouteEditViewModel
import com.trackr.ui.screens.routeplan.RoutePlanViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * 路线规划页签、路线详情与自定义路线编辑的导航入口（`:composeApp` 组装）。
 * 三个页面都在 commonMain；entry 使用 expect / actual，Android 的 actual 文件另带高德 SDK 的 Koin 模块 `routeAndroidModule`。
 */
expect fun EntryProviderScope<NavKey>.routeEntries(navigator: TrackrNavigator)

/**
 * 路线规划、路线详情（追踪 / 实时到站）与路线编辑的 Koin 定义。
 * [RoutePlanViewModel] 与 [RouteDetailViewModel] 为应用级共享实例（规划页和路线详情页共用 [RouteDetailViewModel]），[RouteEditViewModel] 为 entry 级实例。
 */
val routeModule = module {
    viewModel {
        RoutePlanViewModel(
            routePlan = get(),
            settings = get(),
            realtime = get(),
            userLocationStore = get(),
            groupRepository = get(),
            groupSaver = get(),
            amapKeys = get(),
            locationRepository = get()
        )
    }
    viewModel {
        RouteDetailViewModel(
            groupRepository = get(),
            settings = get(),
            realtime = get(),
            alignment = get(),
            trackingRepository = get(),
            trackingController = get(),
            reminderRepository = get()
        )
    }
    viewModel { params ->
        val rawId: String = params.getOrNull<String>().orEmpty()
        RouteEditViewModel(
            editingGroupId = rawId.ifBlank { null },
            groupRepository = get(),
            favoritesRepository = get(),
            realtime = get(),
            settings = get(),
            userLocationStore = get()
        )
    }
}
