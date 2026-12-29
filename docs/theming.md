# 多主题架构与扩展规范（ThemePack + UxProfile）

本指南约束 Trackr 中**视觉主题**与**大粒度外观覆写**的扩展方式。开始实现前，按[性能实践指南](performance.md#theme)检查布局复用、样式缓存和状态边界。

> [!NOTE]
> **架构简化说明（用户明确决策）**：项目已移除 22 个细粒度 `ComponentSlot`、`UxProfile.components`、`TrackrComponentKit` / `SlotRenderer`、`ScreenKey.ThemeComponents` / `ThemeComponentsScreen` / `ComponentPicker`。原因：在 Material 列表与 Nothing Bento 仪表盘之间开放 22 个组件槽位任意混搭带来过高维护成本与绕过风险。现行方案回归清晰的 **2 套整套预设（Material / Nothing）+ 大粒度覆写**，并保留全部已完成的单源业务逻辑（A 类统一语义组件、B 类纯展示模型）与 Material 动态取色/自定义配色库。

### 核心理念与保留边界

1. **预设差异鲜明**：`Material`（`ComponentStyle.Classic`）与 `Nothing`（`ComponentStyle.Bento`）是视觉与布局配套鲜明的两套整套预设。
2. **大粒度可选覆写**：保留以下与组件布局解耦的覆写项，均可在「我的 → 主题与颜色」直接调整：
   - 配色（`paletteOverride`）与字体/形状/尺寸（`appearanceOverride`）
   - 底栏（`tabBarOverride`）、图标包（`iconPackOverride`）、走向条（`routeRailOverride`）
   - 动效性能开关（`sharedElementsOverride`、`microMotionOverride`）
3. **Material 配色定制保留**：动态取色（跟随系统 / 预设色 / 自定义 HEX）、自定义配色库、Token 编辑器及 JSON 导入导出完整保留（仅在解析后 `supportsDynamicColor = true` 时生效）。
4. **UI 表现与业务逻辑严格分离**：业务状态推导（`LegPhase`、可追踪条件、空/错态、排序）、回调分发和 `stringResource` 文案解析只写一份，通过 A 类统一语义组件（`TrackrTopBar`、`TrackrActionBar`、`TrackrSettings*`、`TrackrStatusHero*`、`TrackrHeroTile`、`TrackrSwitch`）与 B 类纯展示模型（`LinePanelModels`、`StopBoardModels`、`BusHomeTemplateModels` 等）复用。

持久化与兼容约定：
- `UxProfileCodec` 按字段级容错 JSON 编解码；旧备份或 DataStore 中遗留的 `components`、`card_layout` 字段自动忽略，不影响已识别字段。
- “应用整套预设”切换 `base_style` 并清除外观与导航覆写，保留用户的动效开关偏好。
- 单独切换 `palette`、`appearance`、`tab_bar`、`icon_pack`、`route_rail` 均不会改变 `componentStyle` 或其他未修改项。

---

## 1. 核心铁律

1. **业务页面零预设名 `if/else`**：`:feature:*`、`:core:ui` 与 `:composeApp` 的业务代码**严禁**读取或分支判断 `VisualStyle` / `baseStyle` / `ThemePackRegistry` / `supportsDynamicColor`。
2. **只消费语义 Token 与 `TrackrTheme.componentStyle`**：UI 组件读取 `MaterialTheme.*` 和 `TrackrTheme.*`（`colors` / `dimens` / `specs` / `layout` / `motion` / `iconPack` / `icons` / `tabBar` / `componentStyle`）。
3. **单一裁决点**：主题由纯函数 `ThemeResolver.resolve(uiMode, profile, reducedMotion)` 解析。优先级如下：
   ```
   UiMode.Elder（强制 Classic）  >  主题包（含 componentStyle 与 supportsDynamicColor） + 大粒度覆写
   ```
   系统弱动效优先于主题与长辈版动效，详见[动效架构与扩展规范](motion.md)。
4. **长辈版不污染用户配置**：进入 `UiMode.Elder` 时，仅在 `ThemeResolver` 解析期强制返回 `ElderTokens`、`ComponentStyle.Classic` 与高可读标准规格，不修改 DataStore 中的 `UxProfile`。
5. **扩展走注册表**：预设列表一律从 `ThemePackRegistry.all` 动态读取。

---

## 2. 架构总览

```mermaid
flowchart TD
    A["DataStore: UxProfile\n(baseStyle + palette/appearance + tabBar/iconPack/routeRail + 动效)"]
    B["AppShellViewModel\n根级收集 uiMode + themeMode + themeColors + customColorThemes + uxProfile"]
    C["ThemeResolver.resolve(uiMode, profile, reducedMotion)\n唯一裁决点，产出 ResolvedTheme"]
    R["系统弱动效设置"] --> C
    D["ThemePackRegistry\nMaterialThemePack / NothingThemePack"]
    E["TrackrTheme 根装配\nCompositionLocalProvider + MaterialExpressiveTheme"]
    F["MaterialTheme.* & TrackrTheme.*\ncomponentStyle / specs / colors / dimens / icons / tabBar"]
    G["A 类统一语义组件 & B 类纯展示模型渲染壳"]
    H["业务页面 (:feature:*)\n零 VisualStyle 判断"]

    A --> B --> C
    D --> C
    C --> E --> F --> G --> H
    F --> H
```

| 层级 | 位置 | 职责 |
|---|---|---|
| **配置层** | `core/model/.../UxProfile.kt`<br>`core/data/.../UxProfileCodec.kt` | 定义 `VisualStyle`、`ComponentStyle`（`Classic` / `Bento`）、`TabBarStyle`、`RouteRailStyle`、`IconPackStyle` 与 `UxProfile`。`UxProfileCodec` 忽略旧 `components` / `card_layout` 并按字段容错解码。 |
| **主题包 & 解析层** | `core/designsystem/.../theme/ThemePack.kt`<br>`core/designsystem/.../theme/ThemeResolver.kt`<br>`core/designsystem/.../theme/specs/DesignSpecs.kt`<br>`core/designsystem/.../theme/packs/<name>/` | `ThemePack` 声明 `tokens`、`surface`、`motion`、`componentStyle`、`supportsDynamicColor` 与默认底栏/走向条/图标包。`ThemeResolver.resolve()` 统一产出 `ResolvedTheme`。 |
| **语义消费层** | `core/designsystem/.../component/`<br>`core/designsystem/.../icon/TrackrIconPack.kt`<br>`composeApp/.../TrackrRoot.kt` | 组件仅读 `TrackrTheme.componentStyle`、`TrackrTheme.specs` 等语义属性，与具体预设名解耦。 |

---

## 3. 现有语义组件读取入口

| 场景 | 应该使用 | 驱动源 |
|---|---|---|
| 通用卡片容器 | `TrackrSurfaceCard` | `TrackrTheme.specs.surface` |
| 开关控件 | `TrackrSwitch` | `TrackrTheme.specs.controls` + `minTouchTarget` |
| 通用顶栏 / 底栏 / 设置行 | `TrackrTopBar` / `TrackrActionBar` / `TrackrSettings*` | `TrackrTheme.componentStyle` |
| 激活态 / 主信息 Hero | `TrackrStatusHeroCard` / `TrackrHeroTile` / `ArrivalHeroTile` | `TrackrTheme.componentStyle` / `TrackrTheme.layout.heroStyle` |
| 主题感知图标 | `TrackrTheme.icons.*` | `TrackrTheme.iconPack` |
| 顶层底栏 | `TrackrRoot` 自动装配 | `TrackrTheme.tabBar` |
| 线路走向条 | `RouteRailDrawUtils` + 走向条组件 | `TrackrTheme.layout.routeRail` |
| 面板切换与折叠 | `TrackrPanelTransition` / `TrackrExpandableSection` | `TrackrTheme.motion.panel` |

### Android 桌面图标与系统通知

- **桌面图标**：`LauncherIconSync` 仅在后台切换两个 `activity-alias`，跟随解析后的 `iconPack`。
- **系统通知**：常驻追踪、到站提醒与定时提醒共用 `ResolvedTheme.notificationColors` 和 `iconPack`，追踪服务在视觉变更时刷新通知。

---

## 4. 新增主题预设或大粒度选项

1. 在 `VisualStyle` 添加枚举值与稳定 `@SerialName`。
2. 在 `core/designsystem/src/commonMain/composeResources/values*/strings.xml` 添加预设名与说明文案。
3. 在 `core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/packs/<name>/` 实现 `ThemeTokens` 与 `ThemePack`（指定 `componentStyle` 为 `Classic` 或 `Bento`）。
4. 在 `ThemePackRegistry.all` 登记，并同步更新 `ThemeResolverTest`。

如需新增 `TabBarStyle`、`RouteRailStyle` 或 `IconPackStyle` 变体，在对应枚举、渲染器与 `ThemeSettingsScreen` 的标签映射中添加即可。

---

## 5. 视觉与无障碍底线

1. **公交语义色可区分**：`go`、`warn`、`error`、`walk` 清晰可辨。
2. **深浅色双模式 + 反色卡对比度**：`inverseAccent` 与 `inverseWarn` 在浅色/深色反色底上满足 WCAG ≥ 4.5:1。
3. **触控热区与无障碍语义**：保留 `TrackrTheme.dimens.minTouchTarget`（标准 48dp / 长辈 64dp）与完整语义描述。
4. **跨平台兼容**：主题包、图标包与组件全部写在 `commonMain`。

---

## 6. 验证清单

```sh
./gradlew checkThemeContracts checkSuspendRunCatching
./gradlew test :androidApp:assembleDebug
python3 tests/theme-contracts/check.py --results
./gradlew :composeApp:compileKotlinIosSimulatorArm64 :core:designsystem:linkDebugTestIosSimulatorArm64 :feature:bus:linkDebugTestIosSimulatorArm64 :feature:theme:linkDebugTestIosSimulatorArm64
```

为保留组件级布局选择并防止主题改变整页流程，`checkThemeContracts` 同时运行 `build-logic/convention/src/themeBoundary/kotlin/ThemeBoundary.kt`。它用 Kotlin PSI 检查 `if` 和 `when`，追踪同文件的变量、属性和表达式函数，禁止用颜色等视觉值决定分支，或用组件风格选择整页。内置正反例覆盖别名、整页委托、合法组件切换及普通业务导航。该检查不做跨文件类型推断。

`tests/theme-contracts/check.py` 为轻量静态边界与契约结果检查：
- 禁止重新引入已删除的 `ComponentSlot` / `TrackrComponentKit` / `SlotRenderer` / `ThemeComponents` 及旧全局开关；
- 禁止在主题编辑器（`ThemeSettingsViewModel` / `ThemeSettingsScreen` / `DashboardPreview`）之外直接读取预设身份或覆写字段；
- 禁止业务 ViewModel（`AppShellViewModel` 与 `ThemeSettingsViewModel` 除外）读取 `TrackrTheme` 或 `UxProfile`；
- 校验 `CONTRACTS` 中的双主题一致性与大粒度覆写测试均已执行并通过。
