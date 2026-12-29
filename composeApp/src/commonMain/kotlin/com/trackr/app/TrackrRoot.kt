package com.trackr.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.trackr.core.data.repository.AmapKeyRepository
import com.trackr.core.designsystem.component.LocalSharedAnimatedVisibilityScope
import com.trackr.core.designsystem.component.LocalSharedTransitionScope
import com.trackr.core.designsystem.theme.ThemeResolver
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.rememberSystemReducedMotion
import com.trackr.core.designsystem.theme.specs.NavigationMotionSpec
import com.trackr.core.designsystem.theme.specs.PageTransitionStyle
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UiMode
import com.trackr.core.navigation.NavTransitionConfig
import com.trackr.core.navigation.NavTransitionStyle
import com.trackr.core.navigation.Navigator
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrTransitions
import com.trackr.core.navigation.deeplink.DeepLink
import com.trackr.core.navigation.scene.BottomSheetSceneStrategy
import com.trackr.core.navigation.rememberNavigationState
import com.trackr.feature.bus.busEntries
import com.trackr.feature.favorites.favoritesEntries
import com.trackr.feature.line.lineEntries
import com.trackr.feature.datasource.dataSourceEntries
import com.trackr.feature.me.meEntries
import com.trackr.feature.reminders.remindersEntries
import com.trackr.feature.theme.themeEntries
import com.trackr.feature.route.routeEntries
import com.trackr.feature.search.searchEntries
import com.trackr.feature.stop.stopEntries
import com.trackr.ui.navigation.LocalAppViewModelStoreOwner
import com.trackr.ui.navigation.rememberVisibleTabs
import com.trackr.ui.bottombar.LocalBottomBarCollapseOffset
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.motion.LocalSharedOriginRegistry
import com.trackr.ui.motion.rememberSharedOriginRegistry
import com.trackr.ui.perf.trackrLayoutTrace
import com.trackr.app.navigation.AppTabBar
import com.trackr.app.navigation.FloatingCapsuleTabBar
import com.trackr.feature.bus.home.BusHomeViewModel
import com.trackr.ui.screens.routedetail.RouteDetailViewModel
import com.trackr.ui.screens.routeplan.RoutePlanViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * 应用的根 Composable：主题和导航结构都按 [AppShellViewModel] 的界面模式选——
 * 标准版是底栏 + 各页签的返回栈（[TrackrNavApp]），长辈版是一条栈、没有底栏（[ElderNavApp]）。
 * `MainActivity` 只负责 Intent 处理和 `setContent { TrackrRoot(…) }`。
 *
 * @param deepLink 待落栈的链接（`DeepLinkParser` 解析小组件 / 快捷方式 / 通知的 `trackr://` 得到）。
 *   落完调 [onDeepLinkConsumed]，调用方把它清掉（一次性消费）。乘车码链接不入栈，由平台层直接处理，不传进来。
 */
@Composable
fun TrackrRoot(
    deepLink: DeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onAmapPrivacyAccepted: () -> Unit = {}
) {
    // 界面模式在 NavDisplay 之上读：决定主题和导航结构（标准版 / 长辈版）
    val shellViewModel = koinViewModel<AppShellViewModel>()
    val shell by shellViewModel.shell.collectAsStateWithLifecycle()
    val reducedMotion = rememberSystemReducedMotion()
    val resolvedTarget = remember(shell.uiMode, shell.uxProfile, reducedMotion) {
        ThemeResolver.resolve(shell.uiMode, shell.uxProfile, reducedMotion)
    }
    // 路线规划页含原生地图视图（AndroidView / UIKitView），处于该页签时关闭全屏快照捕获，自动降级为直接切换
    var allowThemeSnapshot by remember { mutableStateOf(false) }
    // 仅将影响视觉外观的字段纳入快照触发键；修改动效开关不触发整屏主题快照，保留开关自身流畅动画
    val visualUxProfile = remember(shell.uxProfile) {
        shell.uxProfile.copy(
            sharedElementsOverride = null,
            microMotionOverride = null,
        )
    }
    val themeVisualState = remember(
        shell.uiMode,
        shell.themeMode,
        shell.themeColors,
        shell.activeCustomTheme,
        visualUxProfile,
    ) {
        ThemeVisualState(
            uiMode = shell.uiMode,
            themeMode = shell.themeMode,
            themeColors = shell.themeColors,
            customColorTheme = shell.activeCustomTheme,
            uxProfile = visualUxProfile,
        )
    }
    ThemeTransitionHost(
        targetState = themeVisualState,
        style = resolvedTarget.specs.motion.themeSwitch,
        allowSnapshot = ENABLE_THEME_SNAPSHOT && allowThemeSnapshot,
        reducedMotion = reducedMotion,
    ) { displayed ->
        val effectiveUxProfile = remember(
            displayed.uxProfile,
            shell.uxProfile.sharedElementsOverride,
            shell.uxProfile.microMotionOverride,
        ) {
            displayed.uxProfile.copy(
                sharedElementsOverride = shell.uxProfile.sharedElementsOverride,
                microMotionOverride = shell.uxProfile.microMotionOverride,
            )
        }
        TrackrTheme(
            uiMode = displayed.uiMode,
            themeMode = displayed.themeMode,
            themeColors = displayed.themeColors,
            customColorTheme = displayed.customColorTheme,
            uxProfile = effectiveUxProfile,
            reducedMotion = reducedMotion,
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                // 跨页共享的 Activity 级 ViewModel（首页、路线规划、路线详情）挂在这一层
                val appViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) {
                    "TrackrRoot 要放在有 ViewModelStoreOwner 的地方（Activity / ComposeUIViewController）"
                }
                CompositionLocalProvider(LocalAppViewModelStoreOwner provides appViewModelStoreOwner) {
                    // Android：地图会话（切页签不销毁地图）；iOS：直接显示
                    val amapKeys = koinInject<AmapKeyRepository>()
                    val privacyConsent by amapKeys.privacyConsent.collectAsStateWithLifecycle()
                    // 长辈版没有地图规划，不建地图会话
                    PlatformHost(enabled = privacyConsent == true && displayed.uiMode == UiMode.Standard) {
                        // 标准版 4 个页签各一条栈；长辈版一条栈、没有底栏。切换模式时新模式从首页开始
                        UiModeNavHost(
                            uiMode = displayed.uiMode,
                            standard = {
                                TrackrNavApp(
                                    deepLink = deepLink,
                                    onDeepLinkConsumed = onDeepLinkConsumed,
                                    onAmapPrivacyAccepted = onAmapPrivacyAccepted,
                                    onAllowThemeSnapshotChanged = { allowThemeSnapshot = it },
                                )
                            },
                            elder = {
                                LaunchedEffect(Unit) { allowThemeSnapshot = true }
                                ElderNavApp(
                                    deepLink = deepLink,
                                    onDeepLinkConsumed = onDeepLinkConsumed
                                )
                            }
                        )
                    }
                    // 申请定位与通知权限（Android：首次打开时弹说明再申请；iOS：直接申请使用期间定位）。
                    // 说明对话框和系统权限弹窗都关掉后，系统字体 ≥ 1.3 倍时再提示一次「试试长辈版」，两个对话框不叠在一起
                    PermissionOnboarding {
                        FontScalePrompt(
                            dismissed = shell.fontScalePromptDismissed,
                            onEnableElder = shellViewModel::enableElderFromPrompt,
                            onDismiss = shellViewModel::dismissFontScalePrompt
                        )
                    }
                }
            }
        }
    }
}

// 独立的构建期性能对照开关。禁用共享布局时不创建 Lookahead 作用域和导航装饰器。
private const val ENABLE_THEME_SNAPSHOT = true
private const val ENABLE_SHARED_LAYOUT = true
private const val ENABLE_DENSE_ANCHORS = true

private data class ThemeVisualState(
    val uiMode: UiMode,
    val themeMode: com.trackr.core.model.ThemeMode,
    val themeColors: com.trackr.core.model.ThemeColors?,
    val customColorTheme: com.trackr.core.model.SavedColorTheme?,
    val uxProfile: com.trackr.core.model.UxProfile,
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun TrackrNavApp(
    deepLink: DeepLink?,
    onDeepLinkConsumed: () -> Unit,
    onAmapPrivacyAccepted: () -> Unit,
    onAllowThemeSnapshotChanged: (Boolean) -> Unit = {},
) {
    // 4 个页签各一条返回栈 + 当前页签，跨进程重建恢复（:core:navigation）
    val navigationState = rememberNavigationState()
    val navigator = remember(navigationState) { Navigator(navigationState) }

    // 跨页共享的 ViewModel：首页（首页 / 权限回调）、规划页和路线详情（规划页 / 路线详情页共用）。
    // 在这里（NavDisplay 外）先取一次 Activity 级的实例，收藏的自动 ETA 刷新从这时开始
    val appViewModelStoreOwner = LocalAppViewModelStoreOwner.current
    val homeViewModel = koinViewModel<BusHomeViewModel>(viewModelStoreOwner = appViewModelStoreOwner)
    // 首页 ViewModel 建好就开着轮询；恢复到别的页签、或首页栈顶是子页时首页 Route 不组合，没人关它。
    // 首页根页未显示时先关掉轮询，之后由首页 Route 的 LifecycleStartEffect 开关
    LaunchedEffect(homeViewModel) {
        if (!navigationState.isShowingRootOf(ScreenKey.Home)) homeViewModel.setPollingActive(false)
    }
    koinViewModel<RoutePlanViewModel>(viewModelStoreOwner = appViewModelStoreOwner)
    koinViewModel<RouteDetailViewModel>(viewModelStoreOwner = appViewModelStoreOwner)

    // 没有高德 Key 就不显示「路线规划」；Key 被清空且正停在那个页签时回首页、清掉它的栈
    val visibleTabs = rememberVisibleTabs(koinInject<AmapKeyRepository>(), navigator)
    val hasMapKey = ScreenKey.RoutePlan in visibleTabs
    val amapKeys = koinInject<AmapKeyRepository>()
    val privacyConsent by amapKeys.privacyConsent.collectAsStateWithLifecycle()
    var showAmapPrivacyDialog by rememberSaveable { mutableStateOf(false) }

    // 恢复到路线页但还没同意时回首页，并在用户主动进入路线页时再显示说明。
    LaunchedEffect(navigationState.topLevel, privacyConsent, hasMapKey) {
        if (hasMapKey && navigationState.topLevel == ScreenKey.RoutePlan && privacyConsent != true) {
            navigator.selectTab(ScreenKey.Home)
            showAmapPrivacyDialog = true
        }
    }

    // 收藏变化后同步桌面快捷方式与小组件：在应用级作用域里做（见 FavoritesShortcutWidgetSync）
    // 首页轮询开关：由首页 Route 的 LifecycleStartEffect 控制

    // 来自桌面小组件、快捷方式或通知栏的跳转：合成返回栈，按返回回到页签根页。一次性消费，重放结果也不变
    // 首帧就带着的链接（冷启动）：只有它需要补关首页轮询，见下面
    val coldStartLink = remember { deepLink }
    LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        when (link) {
            is DeepLink.Stack -> {
                navigator.applyDeepLink(link, coldStart = link === coldStartLink)
                // 冷启动时首帧先组合了首页，它的 entry 还没到 STARTED 就被线路页换掉，LifecycleStartEffect 不会跑 onStop，
                // 首页 ViewModel 就一直开着默认的轮询。和上面首帧的判断一样：首页根页没显示就关掉。
                // 只管冷启动：热启动时首页 entry 已经 STARTED，离开时自己会关；这里再关的话，推入动画没完就按返回，
                // 首页 entry 没离开过组合、不会再走 onStart，轮询就一直关着
                if (link === coldStartLink && !navigationState.isShowingRootOf(ScreenKey.Home)) {
                    homeViewModel.setPollingActive(false)
                }
            }
            // 「上了哪辆？」：弹层叠在当前栈顶，页签和下面的页都不动；栈顶已是它就不重复叠
            is DeepLink.ChooseBoardedBus -> navigator.open(ScreenKey.ChooseBoardedBus(link.sessionId))
            // 乘车码由平台层直接拉起，不会传到这里
            is DeepLink.TransitCode -> Unit
        }
        onDeepLinkConsumed()
    }

    val platformTabBar = koinInject<AppTabBar>()
    val instrumentTabs = TrackrTheme.componentStyle == ComponentStyle.Bento
    val floatingCapsuleTabBar = remember(instrumentTabs) { FloatingCapsuleTabBar(instrumentTabs) }
    val tabBar: AppTabBar = when (TrackrTheme.tabBar) {
        TabBarStyle.ClassicDocked -> platformTabBar
        TabBarStyle.FloatingCapsule -> floatingCapsuleTabBar
    }
    val isTopLevel = navigationState.isAtTabRoot

    // 控制滑动时底部导航栏平滑收起与展开
    var isNavigationBarVisible by rememberSaveable { mutableStateOf(true) }

    // 切换 Tab 或从子页面返回根页面时，确保导航栏重置为显示状态
    LaunchedEffect(isTopLevel, navigationState.topLevel) {
        if (isTopLevel) {
            isNavigationBarVisible = true
        }
    }

    val nestedScrollConnection = remember(isTopLevel, tabBar) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (isTopLevel && tabBar.collapsesOnScroll) {
                    // 手指向上推，浏览下方更多内容 -> 向下滑出隐藏导航栏
                    if (consumed.y < -8f) {
                        isNavigationBarVisible = false
                    }
                    // 手指向下拉，回看上方内容或在顶部下拉 -> 向上滑入显示导航栏
                    else if (consumed.y > 8f || available.y > 8f) {
                        isNavigationBarVisible = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    val motion = TrackrTheme.motion
    val navTransitions = remember(motion.navigation, navigator) {
        TrackrTransitions.specs(
            config = motion.navigation.toNavTransitionConfig(),
            actionProvider = { navigator.lastAction },
        )
    }

    val navBarTranslationYState = animateFloatAsState(
        targetValue = if (isNavigationBarVisible) 0f else 1f,
        animationSpec = if (motion.reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "navBarTranslationY"
    )

    // 页面里贴底的悬浮元素（首页「乘车码」）要跟着底栏一起收起：给它一个「底栏已经滑下去多少」的距离。
    // 高度含系统导航栏内边距，收起后按钮仍停在系统栏上方，所以只按净高度挪。
    var navBarHeightPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(tabBar) {
        navBarHeightPx = 0
        isNavigationBarVisible = true
    }
    val density = LocalDensity.current
    val systemNavBarInsetPx = WindowInsets.navigationBars.getBottom(density)
    // 延迟读取 navBarTranslationYState.value 到 Layout/Draw 阶段，避免滚动收起底栏时每帧重组整棵 TrackrNavApp
    val bottomBarCollapseOffset: () -> Float = remember(navBarTranslationYState, navBarHeightPx, systemNavBarInsetPx) {
        {
            computeBottomBarCollapseOffsetPx(
                translationFraction = navBarTranslationYState.value,
                navBarHeightPx = navBarHeightPx,
                systemNavBarInsetPx = systemNavBarInsetPx,
            )
        }
    }

    // 仅在非滚动收起型底栏（如 iOS 原生 TabBar）时才订阅 IME 高度，并用 derivedStateOf 折叠为布尔值，
    // 避免 Android 软键盘动画期间每帧（60-120fps）触发根级全树重组。
    val showTabBar = if (!isTopLevel) {
        false
    } else if (tabBar.collapsesOnScroll) {
        true
    } else {
        val imeInsets = WindowInsets.ime
        val keyboardVisible by remember(density, systemNavBarInsetPx) {
            derivedStateOf { imeInsets.getBottom(density) > systemNavBarInsetPx }
        }
        !keyboardVisible
    }
    val allowThemeSnapshot = shouldAllowThemeSnapshot(
        topLevel = navigationState.topLevel,
        showTabBar = showTabBar,
        tabBarSupportsSnapshot = tabBar.supportsThemeSnapshot,
    )
    LaunchedEffect(allowThemeSnapshot) {
        onAllowThemeSnapshotChanged(allowThemeSnapshot)
    }
    val tabBarContentHeight = computeBottomBarContentHeight(
        showTabBar = showTabBar,
        navBarHeightPx = navBarHeightPx,
        systemNavBarInsetPx = systemNavBarInsetPx,
        initialContentHeight = tabBar.initialContentHeight,
        density = density,
    )
    val onSelectTab: (ScreenKey) -> Unit = { key ->
        if (key == ScreenKey.RoutePlan && privacyConsent != true) {
            showAmapPrivacyDialog = true
        } else {
            navigator.selectTab(key)
        }
    }
    val navEntryProvider = remember(navigator) {
        entryProvider {
            busEntries(navigator)
            routeEntries(navigator)
            searchEntries(navigator)
            lineEntries(navigator)
            stopEntries(navigator)
            meEntries(navigator)
            remindersEntries(navigator)
            dataSourceEntries(navigator)
            themeEntries(navigator)
            favoritesEntries(navigator)
        }
    }

    val sharedOriginRegistry = rememberSharedOriginRegistry(ENABLE_DENSE_ANCHORS)
    val sharedScopeDecorator = remember {
        NavEntryDecorator<NavKey> { entry ->
            CompositionLocalProvider(
                LocalSharedAnimatedVisibilityScope provides LocalNavAnimatedContentScope.current
            ) {
                entry.Content()
            }
        }
    }

    CompositionLocalProvider(
        LocalSharedOriginRegistry provides sharedOriginRegistry,
        LocalBottomBarCollapseOffset provides bottomBarCollapseOffset,
        LocalBottomBarHeight provides tabBarContentHeight,
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(nestedScrollConnection),
            contentWindowInsets = WindowInsets(0.dp),
            bottomBar = {
                val bar: @Composable () -> Unit = {
                    tabBar.Content(
                        tabs = visibleTabs,
                        selected = navigationState.topLevel,
                        onSelect = onSelectTab,
                        modifier = Modifier.onSizeChanged { navBarHeightPx = it.height },
                    )
                }
                if (tabBar.collapsesOnScroll) {
                    val barDuration = motion.navigation.barVisibilityMillis
                    val barEnter = if (motion.reducedMotion || barDuration <= 0) {
                        EnterTransition.None
                    } else {
                        slideInVertically(initialOffsetY = { it }, animationSpec = tween(barDuration)) +
                            fadeIn(tween((barDuration * 0.7f).toInt().coerceAtLeast(1)))
                    }
                    val barExit = if (motion.reducedMotion || barDuration <= 0) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(targetOffsetY = { it }, animationSpec = tween(barDuration)) +
                            fadeOut(tween((barDuration * 0.7f).toInt().coerceAtLeast(1)))
                    }
                    AnimatedVisibility(
                        visible = showTabBar,
                        enter = barEnter,
                        exit = barExit,
                        modifier = Modifier.graphicsLayer { translationY = navBarTranslationYState.value * size.height },
                    ) { bar() }
                } else if (showTabBar) {
                    // 原生视图不套 Compose 图层位移动画，避免点击区域和 UIKit 位置不同步。
                    bar()
                }
            }
        ) { _ ->
            // 保持导航宿主组合结构稳定：动态开关共享元素或系统弱动效时，不销毁重建 NavDisplay，
            // 仅通过 LocalSharedTransitionScope 与 TrackrTheme.motion 控制共享元素是否挂载。
            val sharedElementsActive = ENABLE_SHARED_LAYOUT && motion.sharedElementsEnabled && !motion.reducedMotion
            val decorators = remember(sharedScopeDecorator) {
                if (ENABLE_SHARED_LAYOUT) listOf(sharedScopeDecorator) else emptyList()
            }
            val display: @Composable () -> Unit = {
                NavDisplay(
                    // 起始页签垫底：非首页页签根页按返回回首页；切页签由 actionProvider 识别为 FadeThrough
                    entries = navigationState.toDecoratedEntries(
                        startUnderneath = true,
                        entryProvider = navEntryProvider,
                        extraDecorators = decorators,
                    ),
                    onBack = { navigator.back() },
                    modifier = Modifier.fillMaxSize().trackrLayoutTrace("nav_display"),
                    // 弹层型目的地：entry 带 BottomSheetSceneStrategy.bottomSheet() 就叠在上一页上；其余照常单页
                    sceneStrategies = remember { listOf(BottomSheetSceneStrategy<NavKey>()) },
                    transitionSpec = navTransitions.push,
                    popTransitionSpec = navTransitions.pop,
                    predictivePopTransitionSpec = navTransitions.predictivePop
                )
            }
            if (ENABLE_SHARED_LAYOUT) {
                SharedTransitionLayout(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalSharedTransitionScope provides if (sharedElementsActive) this else null
                    ) {
                        display()
                    }
                }
            } else {
                display()
            }
        }
    }

    if (showAmapPrivacyDialog && hasMapKey && privacyConsent != true) {
        AlertDialog(
            onDismissRequest = { showAmapPrivacyDialog = false },
            title = { Text("高德地图隐私说明") },
            text = {
                Text("路线规划会使用高德地图与公交服务获取地图、地点提示和公交路线。相关请求会包含你输入的地点及必要的位置信息，请阅读并同意高德隐私政策后继续。")
            },
            confirmButton = {
                TextButton(onClick = {
                    amapKeys.setPrivacyConsent(true)
                    showAmapPrivacyDialog = false
                    onAmapPrivacyAccepted()
                    navigator.selectTab(ScreenKey.RoutePlan)
                }) { Text("同意并继续") }
            },
            dismissButton = {
                TextButton(onClick = { showAmapPrivacyDialog = false }) { Text("暂不使用") }
            }
        )
    }
}

/** 底栏文字：公交 / 路线 / 定时 / 我的（Key 名 Home / More 暂不改） */
internal fun bottomTabLabel(key: ScreenKey): String = when (key) {
    ScreenKey.Home -> "公交"
    ScreenKey.RoutePlan -> "路线"
    ScreenKey.Reminders -> "定时"
    ScreenKey.More -> "我的"
    else -> error("$key 不是顶层页签")
}

/** 底栏净占位高度（不含系统导航栏安全区），供 [LocalBottomBarHeight] 输出给页面与乘车码 FAB。 */
internal fun computeBottomBarContentHeight(
    showTabBar: Boolean,
    navBarHeightPx: Int,
    systemNavBarInsetPx: Int,
    initialContentHeight: Dp,
    density: Density,
): Dp = when {
    !showTabBar -> 0.dp
    navBarHeightPx == 0 -> initialContentHeight
    else -> with(density) { (navBarHeightPx - systemNavBarInsetPx).coerceAtLeast(0).toDp() }
}

/** 底栏滚动收起时的净下移像素（不包含系统导航栏高度，避免悬浮按钮落入系统导航栏区域）。 */
internal fun computeBottomBarCollapseOffsetPx(
    translationFraction: Float,
    navBarHeightPx: Int,
    systemNavBarInsetPx: Int,
): Float = translationFraction * (navBarHeightPx - systemNavBarInsetPx).coerceAtLeast(0)

/**
 * 是否允许执行根级主题快照捕获：
 * - 路线规划页含原生地图视图（AndroidView / UIKitView），禁止快照；
 * - 可见底栏不支持 Compose 快照（如 iOS 原生 UIKitAppTabBar）时禁止快照。
 */
internal fun shouldAllowThemeSnapshot(
    topLevel: ScreenKey,
    showTabBar: Boolean,
    tabBarSupportsSnapshot: Boolean,
): Boolean = topLevel != ScreenKey.RoutePlan && (!showTabBar || tabBarSupportsSnapshot)

/** 将 `:core:designsystem` 的导航动效规格桥接为 `:core:navigation` 的纯配置，保持模块边界单向。 */
internal fun NavigationMotionSpec.toNavTransitionConfig(): NavTransitionConfig = NavTransitionConfig(
    style = when (pageTransition) {
        PageTransitionStyle.SharedAxis -> NavTransitionStyle.SharedAxis
        PageTransitionStyle.SnappySlide -> NavTransitionStyle.SnappySlide
        PageTransitionStyle.FadeOnly -> NavTransitionStyle.FadeOnly
        PageTransitionStyle.Instant -> NavTransitionStyle.Instant
    },
    tabFadeThroughMillis = tabFadeThroughMillis,
    tabEnterScale = tabEnterScale,
    pushDurationMillis = pushDurationMillis,
    pushEnterFraction = pushEnterFraction,
    pushParallaxFraction = pushParallaxFraction,
)
