package com.trackr.ui.screens.favoritesedit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.route.FavoriteGroupSelection
import com.trackr.core.data.route.FavoritesGroupDataFix
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.GroupColor
import com.trackr.ui.components.message.HostMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

/**
 * 编辑收藏：分组和收藏都在这一页管 —— 拖动排序、改名、删除、改分组。
 *
 * 读收藏合一仓库的 [FavoritesRepository.favoriteItems]，和首页「收藏」是同一份数据、同一个顺序、同一套分组。
 *
 * 进这一页时执行一次分组数据修复（[FavoritesGroupDataFix]）。
 */
@OptIn(ExperimentalAtomicApi::class)
class FavoritesEditViewModel(
    private val favorites: FavoritesRepository,
    /** 和规划页「存入收藏」共用的选中分组：编辑页不再筛选分组，但离开时要清掉，免得带上看不见的分组 */
    private val selection: FavoriteGroupSelection,
    /** 一次性数据修复；为 null 时不修（测试用） */
    private val dataFix: FavoritesGroupDataFix? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val enableAutoMigration: Boolean = true
) : ViewModel() {

    /** 收藏合一列表：车 + 站 + 路线，顺序就是首页「收藏」看到的顺序 */
    val items: StateFlow<List<FavoriteItem>> = favorites.favoriteItems

    val favoriteGroups: StateFlow<List<FavoriteGroup>> = favorites.favoriteGroups

    private val lastMessageId = AtomicLong(0L)
    private val _userMessages = MutableStateFlow<List<HostMessage>>(emptyList())

    /** 一次性提示（保存/删除失败等），显示完调用 [onMessageShown] */
    val userMessages: StateFlow<List<HostMessage>> = _userMessages.asStateFlow()

    fun onMessageShown(key: Any) {
        _userMessages.update { list -> list.filterNot { it.key == key } }
    }

    private fun postMessage(text: String) {
        val msg = HostMessage(key = lastMessageId.incrementAndFetch(), text = text)
        _userMessages.update { it + msg }
    }

    init {
        if (enableAutoMigration) {
            runDataMigrationIfNeeded()
        }
    }

    /**
     * 一次性数据迁移：补齐通勤分组归属、为通勤路线补返程（见 [FavoritesGroupDataFix]），只执行一次。
     * 合成线路的实时对齐不在此处持久化，交由路线的实时刷新在运行时完成。
     */
    fun runDataMigrationIfNeeded(): Job = viewModelScope.launch(ioDispatcher) {
        suspendRunCatching { dataFix?.runIfNeeded() }
            .onFailure { postMessage("保存失败，请重试") }
    }

    // ---- 分组 ----

    fun createFavoriteGroup(name: String, color: GroupColor? = null) {
        viewModelScope.launch {
            suspendRunCatching { favorites.createGroup(name, color) }
                .onFailure { postMessage("保存失败，请重试") }
        }
    }

    /** 改分组颜色（issue #38），null = 不设颜色；首页收藏卡片左边的色条跟着变 */
    fun setFavoriteGroupColor(groupId: String, color: GroupColor?) {
        viewModelScope.launch {
            suspendRunCatching { favorites.setGroupColor(groupId, color) }
                .onFailure { postMessage("保存失败，请重试") }
        }
    }

    fun renameFavoriteGroup(groupId: String, newName: String) {
        viewModelScope.launch {
            suspendRunCatching { favorites.renameGroup(groupId, newName) }
                .onFailure { postMessage("保存失败，请重试") }
        }
    }

    /** 删分组不删收藏：组里的车、站和路线都变成「不分组」（仓库一个事务里做完） */
    fun deleteFavoriteGroup(groupId: String) {
        viewModelScope.launch {
            suspendRunCatching { favorites.deleteGroup(groupId) }
                .onSuccess {
                    if (selection.selectedFavoriteGroupId.value == groupId) {
                        selection.select(null)
                    }
                }
                .onFailure { postMessage("删除失败，请重试") }
        }
    }

    fun reorderFavoriteGroups(groupIds: List<String>) {
        viewModelScope.launch {
            suspendRunCatching { favorites.reorderGroups(groupIds) }
                .onFailure { postMessage("保存失败，请重试") }
        }
    }

    // ---- 收藏（车 + 站 + 路线） ----

    /**
     * 拖动排序：只传这一页列表的 [FavoriteItem.key]，按新先后占回它们原来的位置。
     * 车、站和路线在一列里，所以这一列排出来就是首页的顺序。
     */
    fun moveItems(keys: List<String>) {
        if (keys.size < 2) return
        viewModelScope.launch {
            suspendRunCatching { favorites.move(keys) }
                .onFailure { postMessage("保存失败，请重试") }
        }
    }

    /** 把一条收藏移到 [groupId]（null = 不分组） */
    fun setItemGroup(key: String, groupId: String?) {
        viewModelScope.launch {
            suspendRunCatching { favorites.setGroup(key, groupId) }
                .onFailure { postMessage("保存失败，请重试") }
        }
    }

    /**
     * 删掉一条收藏：车走 [FavoritesRepository.removeFavorite]，路线走 [FavoritesRepository.removeRoute]，
     * 站走 [FavoritesRepository.removeStation]
     */
    fun removeItem(key: String) {
        viewModelScope.launch {
            suspendRunCatching {
                when {
                    key.startsWith(FavoriteItem.STOP_KEY_PREFIX) ->
                        favorites.removeFavorite(key.removePrefix(FavoriteItem.STOP_KEY_PREFIX))
                    key.startsWith(FavoriteItem.ROUTE_KEY_PREFIX) ->
                        favorites.removeRoute(key.removePrefix(FavoriteItem.ROUTE_KEY_PREFIX))
                    key.startsWith(FavoriteItem.STATION_KEY_PREFIX) ->
                        favorites.removeStation(key.removePrefix(FavoriteItem.STATION_KEY_PREFIX))
                }
            }.onFailure { postMessage("删除失败，请重试") }
        }
    }

    /**
     * 离开时清空进程级 [FavoriteGroupSelection]，避免 Activity 重建后残留上一次选择。
     */
    override fun onCleared() {
        selection.select(null)
        super.onCleared()
    }
}
