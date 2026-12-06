package com.trackr.core.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/**
 * 外部应用「用 Trackr 打开」或分享 `.json` 规则文件时，暂存在内存里的读取结果。
 * 规则原文最长 256 KB，不放进导航 `ScreenKey`（SavedState），由「导入规则」页打开后一次性消费。
 */
sealed interface PendingRuleImport {
    data class Content(val text: String, val displayName: String?) : PendingRuleImport
    data class Error(val message: String) : PendingRuleImport
}

/**
 * 进程内单例（Koin `single`）：平台入口读完外部 `.json` 文件后调用 [offer]，
 * `RuleImportViewModel` 收到后调用 [consume] 一次性取走，避免离开再进来时重复填入。
 */
class PendingRuleImportHolder {
    private val _pending = MutableStateFlow<PendingRuleImport?>(null)
    val pending: StateFlow<PendingRuleImport?> = _pending.asStateFlow()

    fun offer(item: PendingRuleImport) {
        _pending.value = item
    }

    fun consume(): PendingRuleImport? = _pending.getAndUpdate { null }
}
