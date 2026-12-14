# Trackr UX Profile 架构设计与落地计划（`UxProfile` + `TrackrComponentKit` 版）

> 这份原始设计保留作历史参照。实施以[多主题架构规范](../../theming.md)和[重构审计](../theme-architecture-audit.md)为准。文中 `CardLayout` 不再作为列数开关。收藏和附近分别选择真实组件，列数由可用空间和字号决定。禁止恢复 `card_layout` 或用它推断组件选择。

> 目标：在 Trackr 的 KMP + Compose Multiplatform 工程中，采用 Android / Compose 成熟的**「两层分离：配置层 `UxProfile` + 多态渲染器层 `TrackrComponentKit`」**架构，将视觉 Token 与组件交互 UX 彻底解耦，做到**业务页面（`:feature:*`）零 `if (Nothing)` 判断**、支持自由混搭与未来无限扩展新皮肤，并以定稿的 12 页 **Nothing OS 纯色磁贴设计稿**作为首个新 Profile 落地。

---

## 1. 两层分离架构总览

```mermaid
flowchart TD
    A["DataStore: UxProfile 配置<br/>(VisualStyle × CardLayout × TabBar × RouteRail × IconPack)"]
    B["AppShellViewModel<br/>根级收集 shell.uxProfile"]
    C["TrackrTheme 根节点装配"]
    D["视觉 Token 层<br/>Material / Nothing / Elder Tokens<br/>(ColorScheme · Typography · Shapes)"]
    E["多态组件渲染器层<br/>LocalComponentKit (TrackrComponentKit)"]
    F["TabBarRenderer<br/>经典贴底栏 / Nothing 悬浮黑胶囊"]
    G["SwitchRenderer<br/>M3 Switch / Nothing 红点开关"]
    H["HeroTileRenderer<br/>M3 追踪卡 / Nothing 5 槽位黑磁贴"]
    I["RouteRailRenderer<br/>连续实线 / 圆点点阵（横竖双模）"]
    J["IconPack<br/>线性矢量 / Nothing 像素点阵"]
    K["业务页面 (:feature:*)<br/>零皮肤判断，只调用 TrackrTheme.kit.*"]

    A --> B --> C
    C --> D --> K
    C --> E
    E --> F & G & H & I & J --> K
```

### 1.1 配置层（`:core:model/UxProfile.kt`）
只负责持久化（存 DataStore）和设置页的自由混搭，不直接进业务逻辑分支：
- `VisualStyle`：`Material` | `Nothing`
- `CardLayoutStyle`：`StandardList` | `BentoTiles`
- `TabBarStyle`：`ClassicDocked` | `FloatingCapsule`
- `RouteRailStyle`：`ContinuousLine` | `DottedMatrix`
- `IconPackStyle`：`LineVector` | `PixelDotMatrix`
- 预设：`UxProfile.MaterialDefault`（老用户默认，零突变）、`UxProfile.NothingOs`；长辈版（`UiMode.Elder`）仍强制走 `ElderTokens` 高对比大字号，互不冲突。

### 1.2 多态渲染器层（`:core:designsystem` — `TrackrComponentKit`）
在 `TrackrTheme` 根节点，通过纯函数 `rememberComponentKit(uxProfile)` 将配置装配成不可变接口集合，通过 `LocalTrackrComponentKit`（读取入口 `TrackrTheme.kit`）下发：

| 槽位接口 | Material 默认实现 | Nothing OS 实现 | 业务页面调用方式 |
|---|---|---|---|
| **`TrackrSwitchRenderer`** | `MaterialSwitchRenderer`（原生 M3 `Switch`） | `NothingSwitchRenderer`（黑底白球 + `#D71921` 红芯胶囊开关） | `TrackrSwitch(checked, onCheckedChange)` |
| **`TrackrHeroTileRenderer`** | `MaterialHeroCardRenderer`（现有 M3 追踪/提醒卡片） | `NothingHeroTileRenderer`（统一 5 槽位纯黑主磁贴 + 5 颗站距圆点） | `TrackrHeroTile(status, context, metric, ...)` |
| **`TrackrSurfaceCardRenderer`** | `MaterialCardRenderer`（标准 M3 卡片容器） | `NothingTileRenderer`（无边框 `26.dp` 实心纯色白/灰/黑磁贴） | `TrackrSurfaceCard(tone, content)` |
| **`TrackrIconPack`** | `VectorIconPack`（现有线性矢量图标） | `PixelDotIconPack`（Canvas 矢量绘制的 Nothing 圆点像素图标：`Bus`/`Route`/`Timer`/`Me`/`Qr`/`Radar`/`DragGrip`/`MiniBus`） | `TrackrTheme.kit.icons.Bus(...)` |
| **`AppTabBar`**（`:composeApp`） | `MaterialAppTabBar`（经典贴底栏） | `NothingFloatingTabBar`（`68.dp` 悬浮黑胶囊 + 像素/线性图标 + 文字正下方居中红点） | `TrackrRoot` 自动按 `uxProfile.tabBar` 装配 |
| **`RouteRailStyle`**（`:feature:line`） | `ContinuousRailDrawer`（现有连续实线走向条） | `DottedMatrixRailDrawer`（竖排 & 横排圆点轨 + 红芯双环候车站 + 像素车标） | 走向条组件按 `kit.routeRailStyle` 委托绘制器 |

> [!TIP]
> **开闭原则**：未来新增第 3 套风格（如水墨 E-Ink / iOS Cupertino）时，只需新增对应的 `Tokens` 与 `Renderer` 实现并在 `TrackrTheme` 装配表注册，**所有 `:feature:*` 页面无需新增任何 `if/else` 分支**。

---

## 2. 字体与资源策略
- 将 `/Users/changlepan/Projects/myInk/Nothing/fonts/` 中的 4 个核心字体（`ndot55_regular.otf`、`ntype82_regular.otf`、`lettera_mono_regular.otf`、`lettera_mono_medium.otf`）放入 `core/designsystem/src/commonMain/composeResources/font/`，供 `NothingTokens` 的 `display`/`eta`/`label` 排版使用（仅用于本地设计与效果验证；公开发布前可随时无痛替换为开源点阵/等宽字体）。
- Nothing 像素图标直接用 Kotlin Compose `Canvas` / `ImageVector` 绘制在 `core/designsystem`（零位图模糊、天然跨 Android / iOS）。

---

## 3. 分阶段实施路线（每阶段独立编译、单测、可真机体验）

| 阶段 | 涉及模块 | 交付内容 |
|---|---|---|
| **阶段 1：底座 + ComponentKit + 悬浮底栏 + UX Profile 组合页** | `:core:model`、`:core:datastore`、`:core:data`、`:androidApp`（仓库适配）、`:core:testing`、`:core:designsystem`、`:composeApp`、`:feature:me` | 1. 完成 `UxProfile` 模型、DataStore 持久化（不改 Room 版本）与仓库全链路接入。<br/>2. 搭建 `NothingTokens`、`PixelDotIconPack`、`TrackrComponentKit`（含 `TrackrSwitch`、`TrackrHeroTile`、`TrackrProximityDots`、`TrackrSurfaceCard`）。<br/>3. 接入 `NothingFloatingTabBar`（悬浮黑胶囊底栏，与 `LocalBottomBarHeight` / 滚动收起完全兼容）。<br/>4. 升级 `ThemeSettingsScreen` 为 **外观与 UX Profile 自由组合页**，并将 `MeScreen` 顶部接入紧凑单行主题入口磁贴。 |
| **阶段 2：核心高频出行页切换至 ComponentKit** | `:feature:bus`、`:feature:line`、`:feature:stop` | 1. 公交首页接入 `TrackrHeroTile`、Bento 快捷/收藏磁贴与新版 `CityPickerBottomSheet`。<br/>2. 线路详情接入 `TrackrHeroTile`、**竖排 & 横排圆点走向条**绘制器与 56dp 底部操作栏。<br/>3. 站点详情「一起等」接入 `TrackrHeroTile`（统一 5 颗站距圆点）、双列候车磁贴与像素雷达条。 |
| **阶段 3：路线、定时与编辑流闭环** | `:feature:route`、`:feature:me`（定时列表 & 编辑）、`:feature:favorites` | 1. 路线规划 & 新建多段路线（`LEG 01/02` 磁贴）。<br/>2. 定时列表（时间在上、长站名/方向独立成行）& 新建/编辑定时页。<br/>3. 编辑收藏（分组管理 + 像素 6 点拖拽手柄 + 拖拽反色态）。 |

---

## 4. 验证标准
- 每个阶段结束运行对应模块 JVM 单测（`testAndroidHostTest`）+ iOS 编译检查（`compileKotlinIosSimulatorArm64`）。
- 全部阶段完成后执行 `./gradlew test` 与 `./gradlew :androidApp:assembleDebug`，保证新旧两套 Profile 均无回归。
