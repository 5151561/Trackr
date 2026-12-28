package com.trackr.feature.datasource

import com.trackr.core.data.repository.PendingRuleImportHolder
import com.trackr.ui.screens.me.DataSourceSwitcher
import com.trackr.ui.screens.me.DataSourceViewModel
import com.trackr.ui.screens.me.RuleImportViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.koin.dsl.onClose

/** 数据来源与规则导入的 Koin 模块。 */
val dataSourceModule = module {
    // 换数据源后对城市要等网络，不跟页面走（页面关了也要做完）
    single {
        DataSourceSwitcher(
            settings = get(),
            notices = get(),
            realtime = getOrNull(),
            userLocationStore = getOrNull()
        )
    } onClose { it?.close() }
    single { PendingRuleImportHolder() }
    viewModel { DataSourceViewModel(switcher = get(), notices = get()) }
    viewModel {
        RuleImportViewModel(
            switcher = get(),
            notices = get(),
            pendingImport = get(),
            ruleUrlFetcher = getOrNull()
        )
    }
}
