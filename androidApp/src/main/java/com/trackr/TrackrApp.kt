package com.trackr

import android.app.Application
import android.util.Log
import com.trackr.core.data.repository.DefaultFavoritesRepository
import com.trackr.core.data.repository.SearchHistoryRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.domain.platform.MapSdkInitializer
import com.trackr.data.local.StorageBackend
import com.trackr.data.remote.amap.AmapSdkKeySync
import com.trackr.di.AppScopeQualifier
import com.trackr.di.appModules
import com.trackr.ui.perf.TrackrLayoutTracing
import com.trackr.widget.FavoritesShortcutWidgetSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.android.getKoin
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin

class TrackrApp : Application() {

    override fun onCreate() {
        super.onCreate()
        TrackrLayoutTracing.enabled = BuildConfig.ENABLE_LAYOUT_TRACE

        // 网络客户端、数据源、存储和仓库由 Koin 懒构建。startKoin 只登记定义，不触发磁盘 I/O
        startKoinOnce()

        val foregroundState = AppForegroundState()
        registerActivityLifecycleCallbacks(foregroundState)

        // 纯内存记录构建时 Key，不触碰高德 SDK；隐私说明同意后按需初始化。
        get<MapSdkInitializer>().configureBuiltInKeys(BuildConfig.AMAP_ANDROID_KEY, BuildConfig.AMAP_WEB_KEY)

        // 避免在 Application.onCreate 主线程串行 runBlocking 读盘：
        // 在后台 IO 线程池并行预热存储与核心仓库，与 MainActivity / DecorView / Compose 创建重叠执行；
        // 定时提醒仓库（IScheduledReminderRepository）与路线分组包装器改为首次使用时按需加载。
        val koin = getKoin()
        koin.get<CoroutineScope>(AppScopeQualifier).launch(Dispatchers.IO) {
            try {
                val storage = koin.get<StorageBackend>()
                if (storage.amapKeys.privacyConsent.value == true) {
                    runCatching { koin.get<MapSdkInitializer>().initialize(storage.amapKeys.androidKey.value) }
                }
                koin.get<AmapSdkKeySync>().start()
                // 并发预读设置/搜索历史与收藏 7 张表，随后初始化核心仓库直接命中内存缓存
                storage.preloadCoreStores()
                val favorites = koin.get<DefaultFavoritesRepository>()
                val settings = koin.get<SettingsRepository>()
                koin.get<SearchHistoryRepository>()
                // 收藏真变了才同步桌面快捷方式和小组件
                koin.get<FavoritesShortcutWidgetSync>().start()
                LauncherIconSync(this@TrackrApp).observe(settings, favorites, foregroundState.inForeground)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.w(TAG, "启动后台预热异常（将由首次访问按需加载兜底）", e)
            }
        }
    }

    private fun startKoinOnce() {
        // 生产环境每个进程只会走一次；Robolectric 每个用例都新建 Application，而 Koin 的全局容器跨用例保留，先停掉旧的
        if (GlobalContext.getOrNull() != null) stopKoin()
        startKoin {
            androidContext(this@TrackrApp)
            modules(appModules)
        }
    }

    private companion object {
        const val TAG = "TrackrApp"
    }
}
