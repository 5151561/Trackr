package com.trackr.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackr.core.data.repository.AmapKeyRepository
import com.trackr.core.navigation.Navigator
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TopLevel

/**
 * 底栏要显示的页签：按 [AmapKeyRepository.hasMapKey] 决定有没有「路线规划」，
 * 页签集合一变就交给 [Navigator.onTabsChanged]（正停在被去掉的页签上时清栈回首页）。
 *
 * 规则：任一可用平台 Key（Android / iOS）或 Web Key 存在即显示（只有 Web Key 时不画地图），见 `AmapKeyRules`。
 */
@Composable
fun rememberVisibleTabs(amapKeys: AmapKeyRepository, navigator: Navigator): List<ScreenKey> {
    val hasMapKey by amapKeys.hasMapKey.collectAsStateWithLifecycle()
    val tabs = remember(hasMapKey) { TopLevel.visibleTabs(hasMapKey) }
    LaunchedEffect(navigator, tabs) {
        navigator.onTabsChanged(tabs.toSet())
    }
    return tabs
}
