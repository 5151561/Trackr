package com.trackr.data.repository

import android.content.Context
import android.util.Log
import com.trackr.core.data.local.FavoritesStore
import com.trackr.core.data.repository.DefaultFavoritesRepository
import com.trackr.core.data.repository.DefaultRouteGroupRepository
import com.trackr.data.local.SharedPrefsFavoritesStore
import com.trackr.data.local.SharedPrefsRouteGroupStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.EmptyCoroutineContext

/** Android 负责存储初始化与错误日志，路线读写统一委托给共享仓库。 */
class RouteGroupRepository(favorites: DefaultFavoritesRepository) :
    IRouteGroupRepository by DefaultRouteGroupRepository(favorites) {

    /** 旧存储（SharedPreferences `trackr_prefs` + `trackr_route_groups`）；现有测试用 */
    constructor(context: Context, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) :
        this(SharedPrefsFavoritesStore(context), ioDispatcher)

    /**
     * 用给定的存储自己建一个收藏仓库（测试里传 RoomFavoritesStore）。
     * 和旧版一样在调用线程上读一次，之后的改动才走 [ioDispatcher]；这样传 StandardTestDispatcher 也不会卡住。
     */
    constructor(store: FavoritesStore, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) :
        this(openFavoritesLoadingInline(store, ioDispatcher))

    companion object {
        private const val TAG = "FavoritesRepository"

        /** 旧存储里损坏 JSON 的备份 key 后缀（实现在 [SharedPrefsRouteGroupStore]） */
        internal const val CORRUPT_BACKUP_SUFFIX = SharedPrefsRouteGroupStore.CORRUPT_BACKUP_SUFFIX

        /** 同步读一次存储建好收藏仓库（读盘在 [ioDispatcher] 上，调用线程等它做完）；写盘失败记日志。应用里用这个 */
        fun openFavorites(
            store: FavoritesStore,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO
        ): DefaultFavoritesRepository = runBlocking {
            DefaultFavoritesRepository.create(store, ioDispatcher)
        }.withLogging()

        /** 读盘在调用线程上做（runBlocking 自己的事件循环），之后的改动走 [ioDispatcher] */
        private fun openFavoritesLoadingInline(
            store: FavoritesStore,
            ioDispatcher: CoroutineDispatcher
        ): DefaultFavoritesRepository = runBlocking {
            DefaultFavoritesRepository.create(store, ioDispatcher, loadContext = EmptyCoroutineContext)
        }.withLogging()

        private fun DefaultFavoritesRepository.withLogging() = apply {
            onWriteError = { Log.e(TAG, "Failed to persist favorites", it) }
        }
    }
}
