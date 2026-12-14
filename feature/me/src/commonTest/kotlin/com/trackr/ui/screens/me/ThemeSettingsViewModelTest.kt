package com.trackr.ui.screens.me

import com.trackr.core.model.*
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.MainDispatcherHolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeSettingsViewModelTest {
    private val main = MainDispatcherHolder()
    @BeforeTest fun setUp() = main.install()
    @AfterTest fun tearDown() = main.reset()

    @Test
    fun rapidChoicesKeepIndependentPreferencesAndReopenImmediately() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        val vm = ThemeSettingsViewModel(settings)
        vm.onEvent(ThemeSettingsEvent.SetPreset(ThemeSeed.Teal))
        vm.onEvent(ThemeSettingsEvent.SetStyle(ThemeColorStyle.Expressive))
        vm.onEvent(ThemeSettingsEvent.SetSource(ThemeColorSource.Custom))
        vm.onEvent(ThemeSettingsEvent.SetCustomColor(0xCF304A))
        vm.onEvent(ThemeSettingsEvent.SetMode(ThemeMode.Dark))
        testScheduler.runCurrent()
        val reopened = ThemeSettingsViewModel(settings).uiState.value
        assertEquals(ThemeMode.Dark, reopened.mode)
        assertEquals(ThemeSeed.Teal, reopened.colors.preset)
        assertEquals(ThemeColorStyle.Expressive, reopened.colors.style)
        assertEquals(0xCF304A, reopened.colors.customRgb)
        assertEquals(ThemeColorSource.Custom, reopened.colors.source)
    }

    @Test
    fun systemFollowingAndSourceSwitchingKeepPreviousChoices() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        val vm = ThemeSettingsViewModel(settings)
        vm.onEvent(ThemeSettingsEvent.SetPreset(ThemeSeed.Rose))
        vm.onEvent(ThemeSettingsEvent.SetStyle(ThemeColorStyle.Monochrome))
        vm.onEvent(ThemeSettingsEvent.SetSource(ThemeColorSource.System))
        vm.onEvent(ThemeSettingsEvent.SetSystemSeed(SystemThemeSeed.Tertiary))
        assertFalse(settings.themeColors.value.followSystem)
        vm.onEvent(ThemeSettingsEvent.FollowSystem)
        assertTrue(settings.themeColors.value.followSystem)
        vm.onEvent(ThemeSettingsEvent.SetSource(ThemeColorSource.Preset))
        assertEquals(ThemeSeed.Rose, settings.themeColors.value.preset)
        assertEquals(ThemeColorStyle.Monochrome, settings.themeColors.value.style)
        assertEquals(SystemThemeSeed.Tertiary, settings.themeColors.value.systemSeed)
    }

    @Test
    fun invalidRgbDoesNotOverwriteLastColorAndElderModeRetainsPreferences() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        settings.setUiMode(UiMode.Elder)
        val vm = ThemeSettingsViewModel(settings)
        vm.onEvent(ThemeSettingsEvent.SetCustomColor(0x00796B))
        vm.onEvent(ThemeSettingsEvent.SetCustomColor(-1))
        vm.onEvent(ThemeSettingsEvent.SetCustomColor(0x1000000))
        testScheduler.runCurrent()
        assertEquals(0x00796B, vm.uiState.value.colors.customRgb)
        assertTrue(vm.uiState.value.elderMode)
        settings.setUiMode(UiMode.Standard)
        testScheduler.runCurrent()
        assertFalse(vm.uiState.value.elderMode)
        assertEquals(0x00796B, vm.uiState.value.colors.customRgb)
    }

    @Test
    fun visualStyleSwitchClearsOverridesAndTabBarNormalizesDefaultToNull() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        val vm = ThemeSettingsViewModel(settings)

        vm.onEvent(ThemeSettingsEvent.SetTabBarStyle(TabBarStyle.FloatingCapsule))
        assertEquals(TabBarStyle.FloatingCapsule, settings.uxProfile.value.tabBarOverride)
        assertTrue(settings.uxProfile.value.hasOverrides)

        // 选回 Material 默认底栏时自动归一化为 null
        vm.onEvent(ThemeSettingsEvent.SetTabBarStyle(TabBarStyle.ClassicDocked))
        assertNull(settings.uxProfile.value.tabBarOverride)
        assertFalse(settings.uxProfile.value.hasOverrides)

        // 重复点击当前已选主题包时保留用户的局部覆写（不清空自定义底栏）
        vm.onEvent(ThemeSettingsEvent.SetTabBarStyle(TabBarStyle.FloatingCapsule))
        vm.onEvent(ThemeSettingsEvent.SetVisualStyle(VisualStyle.Material))
        assertEquals(TabBarStyle.FloatingCapsule, settings.uxProfile.value.tabBarOverride)

        // 覆写后再切到不同主题包，覆写自动清空
        vm.onEvent(ThemeSettingsEvent.SetVisualStyle(VisualStyle.Nothing))
        assertEquals(UxProfile.NothingOs, settings.uxProfile.value)
        assertFalse(settings.uxProfile.value.hasOverrides)

        // 在 Nothing 下改为经典底栏，再点恢复主题默认
        vm.onEvent(ThemeSettingsEvent.SetTabBarStyle(TabBarStyle.ClassicDocked))
        assertEquals(TabBarStyle.ClassicDocked, settings.uxProfile.value.tabBarOverride)
        vm.onEvent(ThemeSettingsEvent.ResetProfileOverrides)
        assertEquals(UxProfile.NothingOs, settings.uxProfile.value)
    }

    @Test
    fun mixAndMatchOverridesNormalizeDefaultsAndResetCleanly() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        val vm = ThemeSettingsViewModel(settings)

        // Material 主题下混搭双列磁贴、点阵图标与点阵轨道
        vm.onEvent(ThemeSettingsEvent.SetCardLayoutStyle(CardLayoutStyle.BentoTiles))
        vm.onEvent(ThemeSettingsEvent.SetIconPackStyle(IconPackStyle.PixelDotMatrix))
        vm.onEvent(ThemeSettingsEvent.SetRouteRailStyle(RouteRailStyle.DottedMatrix))
        assertEquals(CardLayoutStyle.BentoTiles, settings.uxProfile.value.cardLayoutOverride)
        assertEquals(IconPackStyle.PixelDotMatrix, settings.uxProfile.value.iconPackOverride)
        assertEquals(RouteRailStyle.DottedMatrix, settings.uxProfile.value.routeRailOverride)
        assertTrue(settings.uxProfile.value.hasOverrides)

        // 逐个选回 Material 默认值时应归一化为 null
        vm.onEvent(ThemeSettingsEvent.SetCardLayoutStyle(CardLayoutStyle.StandardList))
        vm.onEvent(ThemeSettingsEvent.SetIconPackStyle(IconPackStyle.LineVector))
        vm.onEvent(ThemeSettingsEvent.SetRouteRailStyle(RouteRailStyle.ContinuousLine))
        assertFalse(settings.uxProfile.value.hasOverrides)

        // 切到 Nothing 后再混搭回 Material 组件，点恢复主题默认清空所有覆写
        vm.onEvent(ThemeSettingsEvent.SetVisualStyle(VisualStyle.Nothing))
        vm.onEvent(ThemeSettingsEvent.SetCardLayoutStyle(CardLayoutStyle.StandardList))
        vm.onEvent(ThemeSettingsEvent.SetIconPackStyle(IconPackStyle.LineVector))
        vm.onEvent(ThemeSettingsEvent.SetRouteRailStyle(RouteRailStyle.ContinuousLine))
        assertTrue(settings.uxProfile.value.hasOverrides)
        vm.onEvent(ThemeSettingsEvent.ResetProfileOverrides)
        assertEquals(UxProfile.NothingOs, settings.uxProfile.value)
        assertFalse(settings.uxProfile.value.hasOverrides)
    }
}
