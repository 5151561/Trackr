package com.trackr.di

import android.util.Log
import com.trackr.core.data.local.FavoritesStore
import com.trackr.core.data.local.LineStopsCache
import com.trackr.core.data.local.ReminderStore
import com.trackr.core.data.local.SerialWriter
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.provider.TransitProviderCoordinator
import com.trackr.core.data.repository.AmapKeyRepository
import com.trackr.core.data.repository.DefaultFavoritesRepository
import com.trackr.core.data.repository.DefaultLocationRepository
import com.trackr.core.data.repository.DefaultRealtimeRepository
import com.trackr.core.data.repository.DefaultSearchHistoryRepository
import com.trackr.core.data.repository.DefaultSettingsRepository
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.LocationRepository
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SearchHistoryRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.DefaultTrackingRepository
import com.trackr.core.data.repository.TrackingRepository
import com.trackr.core.data.repository.UserLocationStore
import com.trackr.core.domain.platform.AppUpdateInstaller
import com.trackr.core.domain.platform.LocationSource
import com.trackr.core.domain.platform.MonotonicClock
import com.trackr.core.domain.platform.ReminderAlarms
import com.trackr.core.domain.platform.TrackingController
import com.trackr.core.domain.platform.UpdateChecker
import com.trackr.core.domain.tracking.TrackingEngine
import com.trackr.core.network.provider.custom.CustomTransitProvider
import com.trackr.core.network.provider.rule.DelegatingCustomTransitProvider
import com.trackr.core.network.provider.rule.HttpRuleUrlFetcher
import com.trackr.core.network.provider.rule.RuleBasedTransitProvider
import com.trackr.core.network.provider.rule.RuleUrlFetcher
import com.trackr.core.network.remote.amap.AmapTransitApiClient
import com.trackr.core.network.remote.common.createRuleHttpClient
import com.trackr.core.network.remote.common.createTrackrHttpClient
import com.trackr.app.di.trackrModules
import com.trackr.data.local.StorageBackend
import com.trackr.data.location.AndroidLocationSource
import com.trackr.data.location.AndroidMonotonicClock
import com.trackr.data.remote.amap.AmapSdkKeySync
import com.trackr.data.remote.update.AndroidAppUpdateInstaller
import com.trackr.data.remote.update.GithubUpdateChecker
import com.trackr.data.repository.AndroidGeocoder
import com.trackr.data.repository.IRouteGroupRepository
import com.trackr.data.repository.IScheduledReminderRepository
import com.trackr.data.repository.RouteGroupRepository
import com.trackr.data.repository.ScheduledReminderRepository
import com.trackr.service.AndroidTrackingController
import com.trackr.service.ArrivalAlertNotifier
import com.trackr.service.LiveProgressNotifier
import com.trackr.util.ReminderAlarmScheduler
import com.trackr.util.ReminderScheduleState
import com.trackr.widget.BusStopWidgetUpdater
import com.trackr.widget.FavoritesShortcutWidgetSync
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose
import kotlin.time.Clock

/** 应用级协程作用域的限定名：活得和进程一样久，接收器、小组件、收藏同步都用它 */
val AppScopeQualifier = named("app")

/** 本地 JSON 规则数据源专用 HttpClient（双层禁重定向） */
val RuleHttpClientQualifier = named("rule_http")

/** 设置与搜索历史共享的串行写盘器限定名 */
val TransitWriterQualifier = named("transit_writer")

/** 启动时一次性读出的设置与搜索历史快照限定名 */
val TransitSnapshotQualifier = named("transit_snapshot")

/**
 * 应用级依赖。
 *
 * 网络客户端、数据源与仓库由 Koin 统一构建。
 * TrackrApp.onCreate 在后台 IO 协程预热 [StorageBackend]、收藏与设置仓库，其余按首次访问惰性创建。
 */
val appModule: Module = module {
    // Ktor（OkHttp 引擎）：总超时 20 秒，连接 12 秒、读 15 秒、写 12 秒，和原来的 OkHttpClient 一样
    single<HttpClient> { createTrackrHttpClient() } onClose { it?.close() }
    single<HttpClient>(RuleHttpClientQualifier) { createRuleHttpClient() } onClose { it?.close() }
    single<RuleUrlFetcher> { HttpRuleUrlFetcher(get(RuleHttpClientQualifier)) }
    // 数据源：Trackr 不内置任何第三方数据源，支持标准协议 v1 与本地声明式 JSON 规则两种用户自行接入模式。
    // 配置每次请求时现读，改完立即生效；SettingsRepository 依赖协调器，所以这里用 lambda 延迟取，避免循环依赖。
    single {
        val koin = getKoin()
        CustomTransitProvider(get()) { koin.get<SettingsRepository>().customSource.value }
    }
    single {
        val koin = getKoin()
        RuleBasedTransitProvider(get(RuleHttpClientQualifier)) { koin.get<SettingsRepository>().customSource.value }
    }
    single {
        val koin = getKoin()
        DelegatingCustomTransitProvider(get(), get()) { koin.get<SettingsRepository>().customSource.value }
    }
    single { TransitProviderCoordinator(get<DelegatingCustomTransitProvider>()) }
    single { AmapTransitApiClient(get()) }

    // 本地存储：按 USE_NEW_STORE 选新（Room + DataStore，打开时先导入旧数据）或旧（SharedPreferences）
    single { StorageBackend.open(androidContext(), get(AppScopeQualifier)) } onClose { it?.close() }
    single<TransitLocalStore> { get<StorageBackend>().transitStore }
    single<FavoritesStore> { get<StorageBackend>().favoritesStore }
    single<ReminderStore> { get<StorageBackend>().reminderStore }
    single<ReminderScheduleState> { get<StorageBackend>().reminderScheduleState }
    single<AmapKeyRepository> { get<StorageBackend>().amapKeys }
    // 线路站表磁盘缓存（只用于先显示）
    single<LineStopsCache> { get<StorageBackend>().lineStopsCache }

    // 设置、搜索历史、收藏与实时查询均直接复用 :core:data 实现
    single(TransitWriterQualifier) {
        SerialWriter(get(AppScopeQualifier)).apply {
            onError = { Log.e("TransitSettings", "Failed to persist transit settings", it) }
        }
    }
    single<TransitLocalSnapshot>(TransitSnapshotQualifier) { runBlocking { get<TransitLocalStore>().load() } }
    single<SettingsRepository> {
        DefaultSettingsRepository.create(
            store = get(),
            writer = get(TransitWriterQualifier),
            initial = get(TransitSnapshotQualifier)
        )
    }
    single<SearchHistoryRepository> {
        DefaultSearchHistoryRepository.create(
            store = get(),
            writer = get(TransitWriterQualifier),
            initial = get<TransitLocalSnapshot>(TransitSnapshotQualifier).searchHistory
        )
    }
    // 收藏合一：唯一一份，RouteGroupRepository 也转调它
    single<DefaultFavoritesRepository> {
        RouteGroupRepository.openFavorites(get<FavoritesStore>()).apply {
            val koin = getKoin()
            onRouteRemoved = { routeId ->
                koin.get<IScheduledReminderRepository>().removeRemindersForRoute(routeId)
            }
        }
    }
    single<FavoritesRepository> { get<DefaultFavoritesRepository>() }
    single<RealtimeRepository> {
        DefaultRealtimeRepository(
            coordinator = get(),
            settings = get(),
            favoritesRepository = get(),
            searchHistory = get(),
            userLocation = { get<UserLocationStore>().userLocation.value },
            geocoder = AndroidGeocoder(androidContext()),
            fetchScope = get(AppScopeQualifier)
        )
    }
    single<IScheduledReminderRepository> {
        ScheduledReminderRepository(store = get(), alarms = get())
    }
    single<IRouteGroupRepository> {
        RouteGroupRepository(favorites = get<DefaultFavoritesRepository>())
    }

    // 应用级作用域：SupervisorJob，一个任务失败不影响别的；Koin 关闭时取消
    single<CoroutineScope>(AppScopeQualifier) { CoroutineScope(SupervisorJob() + Dispatchers.Default) } onClose { it?.cancel() }

    // 收藏真变了才同步桌面快捷方式和小组件
    single { FavoritesShortcutWidgetSync(androidContext(), get(), get(AppScopeQualifier)) }
    // 桌面小组件取数：所有实例共用一次请求，走 RealtimeRepository 的合并缓存
    single { BusStopWidgetUpdater(favoritesRepository = get(), realtime = get()) }

    // 追踪通知与强提醒组件（单例）
    single {
        val settings = get<SettingsRepository>()
        LiveProgressNotifier(
            settings = settings,
            liveNotificationSetting = { settings.isLiveNotificationEnabled.value },
            nextLegLineNameOf = { legIndex ->
                get<TrackingRepository>().session.value?.let { TrackingEngine.nextLegLineName(it, legIndex) }
            },
            showOnLockScreenSetting = { settings.showOnLockScreen.value },
            transitCodeProviderSetting = { settings.preferredTransitCodeProvider.value }
        )
    }
    single {
        val settings = get<SettingsRepository>()
        ArrivalAlertNotifier(
            liveProgressNotifier = get(),
            // 强提醒的锁屏可见性跟常驻通知共用同一份设置
            showOnLockScreenSetting = { settings.showOnLockScreen.value }
        )
    }
    single<ReminderAlarms> { ReminderAlarmScheduler(androidContext(), get()) }

    // 追踪会话的唯一数据源：UI、通知动作、追踪服务都读写它
    single<TrackingRepository> {
        DefaultTrackingRepository(
            store = get<StorageBackend>().trackingSessionStore,
            scope = get(AppScopeQualifier),
            clock = get(),
            monotonicClock = get()
        )
    }

    // 时钟：墙钟（写进会话的时刻）和单调时钟（定位年龄）
    single<Clock> { Clock.System }
    single<MonotonicClock> { AndroidMonotonicClock }

    // 平台能力：ViewModel 不再直接拿 Context
    single<LocationSource> { AndroidLocationSource(androidContext()) }
    single<LocationRepository> { DefaultLocationRepository(source = get(), clock = get()) }
    // 冷启动接续要等仓库读盘完成，用应用级作用域（AppScopeQualifier），不能阻塞 onStart
    single<TrackingController> {
        val settings = get<SettingsRepository>()
        AndroidTrackingController(
            androidContext(),
            get(),
            get(),
            alertThresholdStops = { settings.alertThresholdStops.value },
            appScope = get(AppScopeQualifier)
        )
    }
    // AmapSdkKeyApplier（把 Key 注入高德 SDK）随 SDK 封装提供于 :feature:route 的 routeAndroidModule
    // 用户修改 Android Key 后重新注入 SDK
    single { AmapSdkKeySync(get(), get(), get(AppScopeQualifier)) }

    // 每次检查更新按需创建（factory）
    factory<UpdateChecker> { GithubUpdateChecker(get()) }
    // 应用内更新：下载安装包并调系统安装器，用自己的 HttpClient（不限下载总时长）
    single<AppUpdateInstaller> { AndroidAppUpdateInstaller(androidContext()) } onClose {
        (it as? AndroidAppUpdateInstaller)?.close()
    }
}

/**
 * 启动时装载的全部 Koin 模块；`KoinGraphVerifyTest` 逐个校验。
 * 各功能模块的 ViewModel 定义在 `:composeApp` 的 [trackrModules]，页面所需的 Android 能力由 [platformBridgeModule] 提供。
 */
val appModules: List<Module> = listOf(appModule, platformBridgeModule) + trackrModules
