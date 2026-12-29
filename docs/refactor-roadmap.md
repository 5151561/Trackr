# Trackr 架构收口与重构路线图

本文档记录在 `bbf68bf`（0.3 工程体检提交）之后开展的结构收口计划、批次顺序与硬验收标准，避免后续迭代偏离既定目标或以形式主义绕过架构规范。多主题设计理念与红线见 [theming.md](theming.md)。

> [!NOTE]
> **进度更新（截至 `abbf5ed`）**：Batch 1、Batch 2、Batch 3 与 Batch 4A（`:feature:me` 拆分）已完成；且按用户决策，已进一步移除 22 个细粒度 `ComponentSlot`、`TrackrComponentKit` / `SlotRenderer`、`ThemeComponentsScreen` 与 `ThemeBoundary.java`，回归 `Material` / `Nothing` 两套预设 + 大粒度覆写。以下基线与批次说明保留作为历史记录。

## 基线状态（`bbf68bf` 之后）

- **已完成的 0.3 体检修复**：[0.3-roadmap.md](0.3-roadmap.md) 中的并发竞态、备份原子性与渐进刷新已提交。
- **已修复的协程取消问题**：[DefaultRealtimeRepository.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/repository/DefaultRealtimeRepository.kt) 与 [TransitProviderCoordinator.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/provider/TransitProviderCoordinator.kt) 已迁移至 `suspendRunCatching`。
- **仍待收口的存量问题**（基于当前仓库实测）：
  - 非测试代码共有 115 处裸 `runCatching`，其中绝大多数是纯同步代码（JSON 解析、系统 API、MapView 生命周期等），真正包在 `suspend` 调用外层的残留集中在下方 Batch 1 所列文件。
  - 业务页内仍有 59 处 `TrackrTheme.kit.*.Render(...)` / `.appendItems(...)` 调用，存在重复业务分支（如 `LegPhase`、`canTrack`、`isFavorite`）与单侧硬编码文案（如 `"追踪"`、`"结束追踪"`、`"START TRACKING · "`）。
  - Android 端 [TransitRepository.kt](../androidApp/src/main/java/com/trackr/data/repository/TransitRepository.kt) 与 KMP 端 [DefaultSettingsRepository.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/repository/DefaultSettingsRepository.kt) 存在约 200 行重复实现，且已出现逻辑漂移（Android 将 256KB `ruleJson` 序列化移入后台写盘协程，KMP 端尚未同步）。
  - `:feature:me` 主代码聚集了定时提醒、主题工作台、数据源与备份等多个领域，`ui/screens/me/` 单包达 39 个文件 / 11,768 行；另有多个千行级单文件。

---

## Batch 1：高危小债与跨平台逻辑漂移清零

目标：快速消除真隐患与半截子重构残留，零产品行为变更。

1. **清剿剩余 `suspend` 裸 `runCatching`**（纯同步 `runCatching` 保持不动）：
   - [RouteAlignmentService.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/route/RouteAlignmentService.kt)
   - [DefaultRoutePlanRepository.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/route/DefaultRoutePlanRepository.kt)
   - [CustomTransitProvider.kt](../core/network/src/commonMain/kotlin/com/trackr/core/network/provider/custom/CustomTransitProvider.kt)
   - [RouteDetailViewModel.kt](../feature/route/src/commonMain/kotlin/com/trackr/ui/screens/routedetail/RouteDetailViewModel.kt)
   - [RouteEditViewModel.kt](../feature/route/src/commonMain/kotlin/com/trackr/ui/screens/routeedit/RouteEditViewModel.kt)
   - [RoutePlanViewModel.kt](../feature/route/src/commonMain/kotlin/com/trackr/ui/screens/routeplan/RoutePlanViewModel.kt)
   - [AmapSdkTransitService.kt](../feature/route/src/androidMain/kotlin/com/trackr/data/remote/amap/AmapSdkTransitService.kt)
   - [IosNotifications.kt](../composeApp/src/iosMain/kotlin/com/trackr/app/platform/IosNotifications.kt)
   - [BusStopWidgetWorker.kt](../androidApp/src/main/java/com/trackr/widget/BusStopWidgetWorker.kt)
   - 并补充一条轻量静态检查，防止 `:core:data`、`:core:network`、`*ViewModel` 新增 `suspend` 裸 `runCatching`。
2. **收口设置与搜索历史仓库，消除 Android / KMP 双份复制**：
   - 将后台序列化 `ruleJson` 的修复同步至 [DefaultSettingsRepository.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/repository/DefaultSettingsRepository.kt)。
   - 让 Android 直接复用 `:core:data` 的 `DefaultSettingsRepository` 与 `DefaultSearchHistoryRepository`，删除 [TransitRepository.kt](../androidApp/src/main/java/com/trackr/data/repository/TransitRepository.kt) 中的重复实现。
   - 将残留消费者（`BusTrackingService`、`AppModule`、`PlatformBridgeModule`、`FavoritesShortcutWidgetSync` 等）改接细粒度接口，退役 `ITransitRepository`。
3. **清理 `EngineMode` 幽灵参数**：
   - 移除 [TransitProviderCoordinator.kt](../core/data/src/commonMain/kotlin/com/trackr/core/data/provider/TransitProviderCoordinator.kt) 等处的 `@Suppress("UNUSED_PARAMETER")` 与全仓无意义透传（持久化兼容字段可暂留忽略）。

---

## Batch 2：多主题 UI 与业务逻辑真分离（A 类通用交互壳）

目标：保留预设与自由混搭，先啃掉数量最多、收益最大的通用壳层（顶栏、底栏、设置行），**从编译期杜绝业务页写两遍逻辑**。

1. **收口 `TrackrTopBar` 与 `TrackrActionBar`**（放在 `:core:designsystem`）：
   - 业务页只计算一份标题/副标题、动作列表、启用态、`LegPhase` 分支与 `stringResource` 文案，交给单接口语义组件渲染。
   - 迁移所有业务页的 `topBar.Render` 与 `actionBar.Render`，删除双份业务判断与硬编码文案。
   - 迁移完成后，从 [TrackrComponentKit.kt](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/TrackrComponentKit.kt) 删除 `topBar` 与 `actionBar` 对外暴露的 `Render(classic, bento)` 方法。
2. **收口 `TrackrSettingsGroup` / `TrackrSettingsRow`**（及适合统一的通用状态头）：
   - 迁移 `MeScreen`、`ThemeSettingsScreen`、`DataSourceScreen`、`AmapKeyScreen`、`RuleImportScreen`、`SettingsForm` 等处的 `settingsRows.Render`。
   - 从 [TrackrComponentKit.kt](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/TrackrComponentKit.kt) 删除 `settingsRows` 对外暴露的 `Render(classic, bento)` 方法。
3. **升级门禁，把假门禁变真门禁**：
   - 更新 [ThemeBoundary.java](../tests/theme-contracts/ThemeBoundary.java) 与 [check.py](../tests/theme-contracts/check.py)，拦截在通用交互壳上重新引入的 `Render(classic, bento)` 调用及违规双分支，并保留双向混搭契约校验。

---

## Batch 3：多主题 B 类领域模板瘦身

目标：处理剩余确需多形态混搭的强业务区块（`Favorites`、`Nearby`、`Hero`、`StopBoard`、`LinePanel`、`RouteLegs`、`RouteEditor`、`RouteResults`、`FavoriteEditor`、`Schedule` 等）。

1. 为每个槽位定义与样式无关的 **纯展示模型**（业务状态、排序、`stringResource` 文案全部在业务层 / Mapper 算完一次）。
2. 将 `Dashboard*.kt` 等样式实现收束为只消费展示模型与回调的薄渲染壳，清空其中残存的业务分支与硬编码文案。
3. 审视全部 22 个 `ComponentSlot`，合并仅用于内部拆分的冗余槽位，保留用户真正关心的混搭维度。

---

## Batch 4：模块拆分、巨石文件瘦身与长期债务

放在 Batch 2–3 之后执行，可大幅减少需要搬迁和拆分的冗余代码。

1. **拆分 `:feature:me`**：
   - 拆出 `:feature:reminders`（首页一级底栏页签）、`:feature:datasource`（数据源与规则导入）、`:feature:theme`（主题工作台与配色编辑器）；`:feature:me` 仅保留「我的」首页、关于、备份与高德 Key。
2. **拆分千行级单文件**：
   - [RouteDetailScreen.kt](../feature/route/src/commonMain/kotlin/com/trackr/ui/screens/routedetail/RouteDetailScreen.kt)：抽离 4 个大弹窗，结合 Batch 2 删除双底栏。
   - [FavoritesEditScreen.kt](../feature/favorites/src/commonMain/kotlin/com/trackr/ui/screens/favoritesedit/FavoritesEditScreen.kt)：抽离 `ReorderableColumn` 拖拽重排组件。
   - [LineDetailViewModel.kt](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/LineDetailViewModel.kt)、[RouteEditViewModel.kt](../feature/route/src/commonMain/kotlin/com/trackr/ui/screens/routeedit/RouteEditViewModel.kt)、[BusHomeViewModel.kt](../feature/bus/src/commonMain/kotlin/com/trackr/feature/bus/home/BusHomeViewModel.kt)：按子职责拆出无状态协助类/UseCase。
3. **0.3 稳定后择机清理**：
   - 退场 `USE_NEW_STORE` / [SharedPrefsStores.kt](../androidApp/src/main/java/com/trackr/data/local/SharedPrefsStores.kt) 与构造期 `runBlocking`。
   - 统一历史包名 `com.trackr.ui.screens.*` 与 `I*` 接口前缀（单独纯改名提交）。
   - 为 `:composeApp` 补充最小 iOS 测试源（覆盖 Koin 装配与关键流程），防止再次出现 Android / iOS 静默漂移。

---

## 硬验收标准（防形式主义）

每完成一个 Batch，报告必须给出可直接核对的量化证据，而不是只贴“测试全绿”：

| Batch | 硬验收指标 |
|---|---|
| **Batch 1** | 上述 9 个文件的 `suspend` 裸 `runCatching` 归零；`TransitRepository` 中重复设置/历史实现被删除；`EngineMode` `@Suppress("UNUSED_PARAMETER")` 归零；全量测试通过。 |
| **Batch 2** | `TrackrComponentKit` 中 `topBar` / `actionBar` / `settingsRows` 不再对外暴露 `Render(classic, bento)`；对应双份 Composable 与硬编码文案被真实删除；`checkThemeContracts` 与双向混搭测试通过。 |
| **Batch 3** | B 类样式渲染器不直接接收原始 `UiState + onEvent`；零硬编码业务文案；正反混搭、深浅色与大字号测试通过。 |
| **Batch 4** | `:feature:me` 职责收拢且模块依赖保持无环；被拆分的大文件与测试全部通过，iOS 编译与相关测试链接通过。 |
