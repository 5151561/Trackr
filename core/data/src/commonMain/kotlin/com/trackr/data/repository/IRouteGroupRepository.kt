package com.trackr.data.repository

import com.trackr.core.model.CandidateLine
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.TransitGroup
import kotlinx.coroutines.flow.StateFlow

/**
 * 路线与多段换乘仓储接口
 */
interface IRouteGroupRepository {

    /**
     * 全部路线响应式数据流（按 sortOrder / 更新时间排序）
     */
    val groups: StateFlow<List<TransitGroup>>

    /**
     * 全部收藏分组响应式数据流（按 sortOrder 排序）
     */
    val favoriteGroups: StateFlow<List<FavoriteGroup>>

    /**
     * 新增路线
     */
    suspend fun addGroup(group: TransitGroup)

    /**
     * 更新已有路线
     */
    suspend fun updateGroup(group: TransitGroup)

    /**
     * 删除指定路线
     */
    suspend fun deleteGroup(groupId: String)

    /**
     * 将地图导入的临时方案转存为正式分组
     */
    suspend fun saveOrConvertTemporaryGroup(
        groupId: String,
        newName: String? = null,
        newCategory: GroupCategory? = null,
        customGroupId: String? = null
    )

    /**
     * 获取指定 ID 的路线
     */
    fun getGroupById(groupId: String): TransitGroup?

    /**
     * 创建自定义收藏分组
     */
    suspend fun createFavoriteGroup(name: String): FavoriteGroup

    /**
     * 向指定行程段添加备选候选线路
     */
    suspend fun addCandidateLineToLeg(groupId: String, legIndex: Int, candidateLine: CandidateLine)
}
