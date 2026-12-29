package com.trackr.core.testing

import com.trackr.core.data.local.FavoritesSnapshot
import com.trackr.core.data.local.FavoritesStore
import com.trackr.core.data.local.FavoritesWrite
import com.trackr.core.data.local.LocalMigrationFlags
import com.trackr.core.data.repository.AmapRouteGateway
import com.trackr.core.data.repository.DefaultFavoritesRepository
import com.trackr.core.data.repository.DefaultRouteGroupRepository
import com.trackr.core.model.AmapTipItem
import com.trackr.core.model.AmapTransitSchemeResult
import com.trackr.data.repository.IRouteGroupRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/*
 * 路线 / 收藏分组相关的 Fake（供 commonTest 使用，同样转调 DefaultFavoritesRepository）。
 */

/**
 * [FavoritesStore] 的内存实现：按 [FavoritesWrite] 的约定合并（null 的部分不动、给了的整份替换、[FavoritesWrite.itemUpdates] 按 key 改或补）。
 * [writes] 记下每次写入。
 */
class InMemoryFavoritesStore(initial: FavoritesSnapshot = FavoritesSnapshot()) : FavoritesStore {
    var snapshot: FavoritesSnapshot = initial
        private set

    val writes: MutableList<FavoritesWrite> = mutableListOf()

    override suspend fun load(): FavoritesSnapshot = snapshot

    override suspend fun write(change: FavoritesWrite) {
        writes += change
        var items = change.items ?: snapshot.items
        if (change.itemUpdates.isNotEmpty()) {
            val merged = items.orEmpty().toMutableList()
            for (update in change.itemUpdates) {
                val index = merged.indexOfFirst { it.key == update.key }
                if (index >= 0) merged[index] = update else merged += update
            }
            items = merged
        }
        snapshot = FavoritesSnapshot(
            stops = change.stops ?: snapshot.stops,
            routes = change.routes ?: snapshot.routes,
            groups = change.groups ?: snapshot.groups,
            items = items,
            groupsInitialized = snapshot.groupsInitialized || change.markGroupsInitialized,
            stations = change.stations ?: snapshot.stations
        )
    }
}

/**
 * [IRouteGroupRepository] 的内存实现，逻辑全部转调真实的 [DefaultFavoritesRepository]（和 :androidApp 的
 * RouteGroupRepository 一样），所以默认分组 commute / home、删分组清 customGroupId、saveOrConvertTemporaryGroup、
 * addCandidateLineToLeg 等行为和应用里一致。
 *
 * 和 RouteGroupRepository(store, ioDispatcher) 一样：构造时在调用线程上读一次存储，之后的改动走 [ioDispatcher]
 * （测试传 `MainDispatcherHolder.dispatcher`，改动要推进调度器才落地，和原测试一样）。
 */
class InMemoryRouteGroupRepository private constructor(
    val store: InMemoryFavoritesStore,
    val favorites: DefaultFavoritesRepository,
) : IRouteGroupRepository by DefaultRouteGroupRepository(favorites) {
    constructor(
        ioDispatcher: CoroutineDispatcher,
        store: InMemoryFavoritesStore = InMemoryFavoritesStore(),
    ) : this(store, runInline {
        DefaultFavoritesRepository.create(store, ioDispatcher, loadContext = EmptyCoroutineContext)
    })

    private companion object {
        /**
         * 在调用线程上把 [block] 跑完（内存存储不会挂起，读盘又在 EmptyCoroutineContext 上），
         * 代替 commonMain 里没有的 runBlocking；万一挂起了直接报错，不会悄悄拿到半成品。
         */
        fun <T> runInline(block: suspend () -> T): T {
            var outcome: Result<T>? = null
            block.startCoroutine(Continuation(EmptyCoroutineContext) { outcome = it })
            return checkNotNull(outcome) { "InMemoryRouteGroupRepository: 建仓库时挂起了" }.getOrThrow()
        }
    }
}

/** 高德通道替身：记录请求，不发真实 HTTP / SDK 调用 */
class FakeAmapRouteGateway : AmapRouteGateway {
    data class PlanCall(
        val originLngLat: String,
        val destLngLat: String,
        val destName: String,
        val cityd: String?,
        val cityName: String = ""
    )

    var configured = true
    val tipQueries = mutableListOf<String>()
    var tipsProvider: (String) -> List<AmapTipItem> = { kw ->
        listOf(AmapTipItem(name = "${kw}站", location = "120.100000,30.200000"))
    }
    val planCalls = mutableListOf<PlanCall>()
    var planDelayMs = 0L
    var planResult: (PlanCall) -> List<AmapTransitSchemeResult> = { emptyList() }

    override fun isConfigured(): Boolean = configured

    override suspend fun searchTips(
        keyword: String,
        cityName: String,
        location: String?
    ): Result<List<AmapTipItem>> {
        tipQueries += keyword
        return Result.success(tipsProvider(keyword))
    }

    override suspend fun planTransit(
        originLngLat: String,
        destinationLngLat: String,
        originName: String,
        destName: String,
        cityName: String,
        cityd: String?
    ): Result<List<AmapTransitSchemeResult>> {
        val call = PlanCall(originLngLat, destinationLngLat, destName, cityd, cityName)
        planCalls += call
        if (planDelayMs > 0) delay(planDelayMs)
        return Result.success(planResult(call))
    }
}

/** 收藏页一次性数据修复的版本号，存在内存里 */
class FakeLocalMigrationFlags(var version: Int = 0) : LocalMigrationFlags {
    override suspend fun favoritesGroupMigrationVersion(): Int = version

    override suspend fun setFavoritesGroupMigrationVersion(version: Int) {
        this.version = version
    }
}
