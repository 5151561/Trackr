# Trackr 多主题框架审计与重构方案

2026-12-15 · 重构前审计与提案，以下条目保留审计时状态。当前实现和检查命令见[多主题规范](../theming.md)。对照 [最初的 UX Profile 方案](nothing-os/UX_PROFILE_PLAN.md)、[现行规范](../theming.md)、[动效](../motion.md)、[性能](../performance.md)和[测试](../testing.md)。审计基线为 `a3668f2`（下称 HEAD）及当时 28 个已修改文件的工作区（下称 W）。下文行号指 W，旧配置另标 HEAD。本文不改变现行代码与规则。

**建议保留已有主题包、配置存储和两套设计成果，撤掉页面对皮肤的判断权。** 同一业务状态只生成一份内容和动作。预设提供默认组合，用户可以只换配色、只换组件或整套应用。布局由有限的内容槽和局部排版规则组合。最终删除全局 `PageStyle`，不给它增加另一个可持久化的总开关。

首个验收场景是用 Material 动态色显示与 Nothing 预设相同的收藏磁贴，保持折叠顶栏、悬浮乘车码和Material 附近站点卡片。然后只换成黑白红配色，收藏排序、卡片结构、操作入口、滚动位置都应保持。反向再用 Nothing 配色跑经典列表。仅通过两套默认主题的截图无法证明这件事。

## 1. 审计结论和证据

### 1.1 原始约定与演变

原方案 §1.1 明列视觉、卡片、底栏、走向条、图标五个维度。§1.2 另要求开关、主卡、容器等经多态组件渲染。独立选择字体、顶栏和各区域布局属于本方案扩展，不能倒推成原文已有的设置。实现可以用函数、接口或规格，验收看用户能否分别选择、业务能否保持一致。

**产品意图以本次澄清为准**。原开关要切换 Material 列表和 Nothing 磁贴的完整布局。用户主动删除了只改变列数的错误实现。保留这项删除，不恢复旧开关，不把旧列数解释为选择了某套组件，也不把“双列”写成需求。真正的布局选择要等两套渲染器都接通后再提供。

- `396071d` 建立主题底座时，`AdaptiveTileCollection` 已把 BentoTiles 实现为双列排放。真正的 [DashboardFavorites](../../feature/bus/src/commonMain/kotlin/com/trackr/feature/bus/home/DashboardFavorites.kt) 到 `7134851` 才加入，同次引入 PageStyle。问题从最初的组件抽象就已出现，后来又建了另一条实现路径。
- HEAD 的 [FavoritesSection](../../feature/bus/src/commonMain/kotlin/com/trackr/feature/bus/home/FavoritesSection.kt) 先按 dashboard 选择模板。Material + BentoTiles 走 adaptiveTileItems → isCompactTile → FavoriteStopRow / FavoriteRouteRow / FavoriteStationRow，只调整网格、间距和行内堆叠，根本不调用 dashboardFavorites。反向选择 Nothing + StandardList 仍调用 dashboardFavorites，只改变 compact 和列数。NearbySection 也先分派到 DashboardNearbyStop 或通用行。
- W 移除了无效选项，保留两套预设的实际实现。仍需解决的是渲染器的选择权。现有磁贴函数接收 rows、颜色、形状、共享锚点和事件，签名没有要求 Nothing 主题。限制来自调用点，技术上可以复用。没有证据表明 Compose 或设计稿禁止混搭。
- [AGENTS.md](../../AGENTS.md) 第 6 条与现行规范 §1 主要约束直接判断 `VisualStyle`，规范 §4 路径 A 允许扩展页面枚举。语义组件内部选择自己的实现有合理用途，跨页面选择整套内容树则缺少约束。现行规范还允许业务读取完整布局对象。仅强调“走 TrackrTheme”拦不住代理判断。

### 1.2 优先处理的风险

| 级别 | 代码证据 | 影响和处理 |
|---|---|---|
| P0 功能错位 | HEAD 的 card_layout 仅改变排布，真正模板取决于 dashboard。W 的 BusHomeScreen:168 以 dashboard 和字号计算列数 | 删除错误开关合理。以完整组件替换为目标，列数成为组件内部的自适应结果。 |
| P0 测试盲区 | HEAD → W 的 ThemeResolverTest 从 324 组合变成 108。旧 BusHomeScreenTest 的 cardLayoutOverride_onlyChangesColumns_notThemeActions 断言卡片 top 或 bottom 和乘车码入口，新测试只切预设 | 数量下降符合删除错误维度的结果。旧测试本来就会放过假磁贴。保留入口独立性，重写组件身份、内容结构和操作验证，不恢复旧计数。 |
| P0 业务结果 | `DashboardHome:126–179` 按 session 分组后解析 `arrival.big` 的“到站了”“ 分钟”选主车，`DashboardStop:253` 另按“到站了”与“分钟”排序。两处对分钟的处理也不同 | 语言、舍入和未知 ETA 可能改变展示首项。排序和主项选择迁到共享的结构化数据映射。这里发现的是展示风险，未证明后台追踪引擎选错车。 |
| P1 总开关 | [ThemePack:50,81–83](../../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/ThemePack.kt) 直接赋值 pageStyle、defaultHeroStyle，[Dashboard:34](../../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/component/dashboard/Dashboard.kt) 导出 isDashboard。仅 Nothing 包选择 Dashboard | 外观配置经别名影响页面结构、入口、滚动和信息密度。把布尔值搬到 VM、DI、扩展函数、统一 Scaffold 或 `UxProfile` 仍会保留耦合。 |
| P1 设置能力 | `ThemeSettingsScreen:60–86` 在进入动态色逻辑前转入 `ProfileDashboard` 并返回。后者 :63 由 Hero 推断主题示例，:122 无条件显示固定色提示 | 当前默认值恰好匹配。若只放开 Dashboard，动态色包会走错设置路径。颜色能力必须跟有效色板走，设置项和编辑器只定义一次。 |
| P1 组件不独立 | `TrackrRoot:290–295` 给胶囊底栏传 dashboard，`FloatingCapsuleTabBar:47–99` 据此改变间距、高度和内容。`ExpressiveRouteRail:211` 同时依赖 dashboard 和点阵，`HorizontalRouteRail:90,214,598–610` 将列宽、定位、标记与距离显示绑在一起 | 用户选定同一底栏或轨道仍会得到不同实现。分别收回到底栏、轨道几何和信息展示策略。 |
| P2 扩展与视觉 | `ProfileDashboard:68` 硬编码示例蓝色，`RouteDashboard` 写死地图圆角 26dp，`Dashboard.kt` 多处自建等宽字样式，`DashIcon` 直接用资源 | 抽出语义字阶、形状和图标映射。色板样本、支付品牌色、几何对齐常量按用途审查，不批量替换所有数字。 |

### 1.3 配置到渲染的完整路径

| 边界 | 当前行为 | 保留或纠正 |
|---|---|---|
| 模型 / 写入 | `UxProfile.withBaseStyle` 清外观覆写、保留动效，`resetOverrides` 清全部。`ThemeSettingsViewModel:88–120` 把等于默认值的选择折叠为 null | 明确“跟随”和“固定为当前值”的区别。换色不调用整套重置。重置文案讲清动效范围。 |
| 持久化 | Android `TransitRepository:165,283` 与 iOS 使用的 `DefaultSettingsRepository:94,191` 都读写 Codec，经 writer 保存整份 JSON。Android `SharedPrefsStores`、`LegacyDataStoreMigrations`、`NewStores` 转交 ux_profile | 保留键、队列、字段级容错和旧路径，新增字段两端一起测。无需改 Room。现有忽略未知字段不意味着会原样写回。 |
| 应用壳 | `AppShellViewModel` 合并配色、自定义主题、模式及 profile。`TrackrRoot:113–161` 将动效覆写剥离出视觉快照，显示时合回 | 保留视觉快照与实时动效边界，避免仅改动效触发整屏过渡。区分目标 profile 和正在显示的 profile，组件不得偷读另一份。 |
| 解析 | [ThemeResolver](../../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/ThemeResolver.kt) 处理长辈和弱动效，`ThemePack.resolveWith` 合并槽位，Registry 的 get 与 all 分开维护 | 保留纯解析。注册表单一来源，测试枚举覆盖、无重复、每个变体有实现。长辈模式独立导航继续保留。 |
| 视觉 | [Theme:57–89](../../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/Theme.kt) 同一 supportsDynamicColor 控制动态色和自定义覆盖。动态色生成 M3 色板，公交语义色来自 tokens，随后分别应用自定义覆盖并派生旧别名 | 动态色和编辑权限分别描述。Android S 以下和当前 iOS 无系统色时沿用种子回退。验证 M3、公交语义色、反色面、旧别名一致，混搭后不能假定对比度天然成立。 |
| 组件 | `TrackrSwitch`、`TrackrSurfaceCard`、`TrackrHeroTile`、`TrackrIconPack`、`RouteRailDrawer` 已有分发。W 中 feature 与 core/ui 的 commonMain 只找到一处直接调用 TrackrHeroTile，经 ArrivalHeroTile 转接，另有 50 处 DashTile 调用 | 先复用现有入口，按用途逐个迁移。调用数反映审查范围，不能将普通磁贴都算作主卡。检查反色文字和背景由同一组件配对。 |
| 平台 | Android 经典栏 `MaterialAppTabBar` 走 AppTabIcon，iOS `UIKitAppTabBar:43,96` 区分系统符号和像素字形。胶囊为共享实现，DashboardTab 又选一次像素字形 | 共用语义图标 ID，保留平台绘制适配、底部占位、滚动收起和截图能力。iOS 新图标包不能默认为像素。Glance 的 BusStopWidget 有独立 ColorProvider，未接入根 Compose 主题，此次不扩大到桌面组件、系统通知或地图底图。 |

### 1.4 业务迁移清单

两份源码中直接出现 `isDashboard` 或 `PageStyle.Dashboard` 的 feature commonMain 均为 **18 个文件**。W 中引用 `component.dashboard.*` 路径的文件共 33 个，两个集合有重叠。文件数不是页面数，别名传参、专属组件和应用壳须跟踪调用链。

| 模块 | 直接命中（省略 .kt） | 需要一起迁移和验收的内容 |
|---|---|---|
| bus · 2 | BusHomeScreen、CityPickerBottomSheet | 首页滚动顶栏、搜索、快捷区、乘车码、追踪、城市选择。跟进 FavoritesSection、DashboardFavorites、NearbySection、DashboardNearby、DashboardHome。核对城市筛选、分组、站点整行、空态和共享元素来源。 |
| line · 3 | LineDetailScreen、ExpressiveRouteRail、HorizontalRouteRail | LineDashboard、BusListDashboard、BusFollowDashboard 与经典面板共用状态。BusListContent:132 与 BusListDashboard:91 复制了同一排序和稳定键逻辑。保留换向、追这辆车、选站、横竖切换和返回定位。 |
| stop · 1 | StopDetailScreen | 顶栏、底栏、watchHeader、lineItems 与 dashboardStopItems 共用站台、候车列表、首项和动作。保留一起等、加线、选车弹层和导航。 |
| route · 4 | RoutePlanScreen、SearchConsole、RouteEditScreen、RouteDetailScreen | RouteDashboard、RouteDraft、RouteDetailDashboard 只重排地图、输入、行程、候选线和操作。保留地图会话、输入焦点、分页、返程、删除确认及追踪。 |
| favorites · 1 | FavoritesEditScreen | 统一分组、拖动、删除与重排模型，独立行容器与拖起效果。验证跨组顺序、稳定键和无障碍替代操作。 |
| me · 7 | MeScreen、RemindersScreen、ReminderEditScreen、ThemeSettingsScreen、DataSourceScreen、DataSourceDetailScreen、RuleImportScreen | 收敛设置区块、定时主卡、编辑表单和操作栏。检查 ProfileDashboard、DisplayTiles、DashboardPreview。数据源导入确认、权限提示、保存事件和取消条件不能由皮肤改变。 |
| search · 0 | SearchScreen 无直接命中 | 保留 searchRows、字号和形状消费，作为新增皮肤无需改页的对照。路线搜索框 SearchConsole 属于 route。 |
| core/ui、composeApp | 非上述 18 个 | 审核 ArrivalHeroTile、AdaptiveTileCollection、乘车码、底栏和导航过渡。不要将分支下沉到共享业务组件后宣布完成。 |

复核入口，仓库根目录运行。文本搜索只用于盘点。

```sh
git log --oneline -S 'enum class PageStyle' -- core
git diff a3668f2 -- '*UxProfile*' '*ThemeResolverTest.kt' '*BusHomeScreenTest.kt' docs/theming.md
git grep -lE 'isDashboard|PageStyle\.Dashboard' a3668f2 -- 'feature/*/src/commonMain/*.kt'
rg -l 'isDashboard|PageStyle\.Dashboard' feature -g '**/src/commonMain/**/*.kt'
rg -n 'dashboard\b|component\.dashboard\.|defaultHeroStyle|supportsDynamicColor|TrackrTheme\.(resolved|layout|specs)' feature core/ui composeApp
```

## 2. 目标架构和职责

### 2.1 三个操作，两个输出

| 用户动作 | 允许变化 | 必须保持 |
|---|---|---|
| 应用整套预设 | 明示替换视觉与组件组合，沿用现有保留动效偏好的行为 | 业务数据、权限、导航、自定义色板库 |
| 仅换视觉或其中的配色 | 视觉包或色板，按需另选字体和形状 | 所有已解析组件，包括此前跟随预设的槽；内容顺序、入口和选择 |
| 仅换某个组件 | 该槽的完整渲染器及其局部排版、交互反馈 | 其他槽、色板、业务动作和可达性。容器可因尺寸重新测量 |

保留 `baseStyle` 为预设来源，增加可空视觉来源，必要时再细分 palette、type、shape。只换色时只写 palette，绝不调用 withBaseStyle。组件的“跟随预设”读取原预设默认值，显式选择即使等于当前默认也可固定。“重置本项”“恢复整套”“重置动效”分开描述。保留 ThemeMode、ThemeColors、SavedColorTheme 各自的存储，避免平行写入两份色值。固定色板暂不应用自定义覆盖，切回可编辑色板时恢复，界面明确说明。

```text
SettingsRepository → AppShellViewModel → ThemeResolver（纯函数）
    输入  模式、预设默认值、用户覆写、系统弱动效
    输出  VisualSpec                    ComponentSelection
          ↓                             ↓
    TrackrTheme 装配实际色板与字形       rememberComponentKit 装配局部渲染器
          ↓                             ↓
    MaterialTheme / 语义 Token          语义组件或宿主适配器
                  ↘                   ↙
           单份页面内容、稳定业务 ID、事件回调
```

1. `:core:model` 只存稳定、可序列化的选择。恢复原意建议新设 `collection_style`（`material_list` / `bento_surface`），作为收藏和附近的共同默认。区域覆写可选，优先级为区域显式值 → 用户共同选择 → 预设该区域默认。**不复用 card_layout，不迁移旧列数**。遇到旧字段按未知字段忽略，同时保留可识别字段。未选时 Material 和 Nothing 各自保持现有默认模板。新版本降级再写入可能丢失新字段，纳入往返测试与发布说明。
2. `:core:designsystem` 保留 ThemePack 作为默认值集合。Resolver 只输出值，禁止根据预设 ID 再次改写已解析槽位。Elder 临时套用安全规格，系统弱动效最后覆盖 TrackrMotionSpec，均不回写。系统色、字体资源等依赖平台或 Compose 的工作仍在根节点。只换视觉不得顺带换动效策略。
3. `TrackrComponentKit` 通过 CompositionLocal 下发。按不可变选择装配，避免把定位、轮询数据、列表、VM 或整个页面状态放入 Kit。组件在组合时读取当前 Token，不能把首次色板捕获到长期缓存。优先复用现有 TrackrSwitch、TrackrSurfaceCard、TrackrHeroTile、IconPack 和 RailDrawer。Kit 不提供可切换的 BusHomeScreen、MeScreen 等整页接口。
4. `:core:ui` 组合到站、乘车码、共享动画等业务语义组件。设计系统只接收通用槽位内容、尺寸和回调，不引用 feature 类型。仅一个 feature 使用的具体内容适配器留在该模块 internal 边界，依赖局部接口，不把 FavoriteRowUi 等上提到设计系统。跨 feature 内容才下沉。应用壳装配平台底栏，iOS/Android 实现仅处理平台差异。
5. 业务 Route 收集一次状态，Screen 描述内容和事件。业务条件决定内容是否存在，组件决定如何呈现。设置编辑器允许读写选择目录，预览用真实组件和固定样例；禁止拿正在编辑的值决定设置页自身有哪些功能。逐步收窄 TrackrTheme.resolved、layout 与可读的全量规格，业务可见面保留颜色、排版、尺寸、动效和语义入口。

### 2.2 选择的粒度

| 选择 | 归属和边界 | 不得顺带改变 |
|---|---|---|
| 收藏 / 附近集合 | 完整列表或磁贴，包括容器、信息层级、局部标题、行模板、跨列与间距。两区可共用默认，局部替换 | 顶栏、乘车码、过滤结果、主车 |
| Hero / 卡面 / 开关 | 主卡结构、通用表面、控件各有自己的实现。主卡负责反色配对，磁贴内部的特殊表面由其自身定义 | 数据、默认选中项、权限、其他组件的形态 |
| 顶栏 / 快捷区 / 乘车码位置 | 独立宿主槽。折叠或固定决定滚动行为。快捷区呈现已分配动作 | 搜索、城市和乘车码的可用性 |
| 底栏 / 图标 | 底栏负责停靠、悬浮与占位；图标包负责符号。现有两种胶囊内容若需保留，明确登记为底栏变体 | 页签集合、路由、返回栈、地图权限 |
| 轨道 | 横竖两种方向共用轨道选择，绘制、几何、滚动目标由同一策略提供 | 站序、距离数据、选中站、跟车对象 |
| 动效 | 保留独立开关和系统约束 | 动作结果、面板键、业务计时 |

**允许组件内部多项联动**。一次选择磁贴当然可以同时改变容器、内容排列、徽章、指标和占位。不能为了形式上的“正交”把每个间距都暴露成开关。跨槽依赖要有具体的用户理由、确定的降级规则和测试。例如乘车码关闭时任何布局都没有入口，开启时只出现一次。若选择顶部入口后隐藏快捷区，由动作宿主将入口保留在顶栏可达位置。建议按统一动作 ID 分配位置，禁止两个组件各自决定是否显示。此处回退位置为提议。

### 2.3 第一条完整链路，收藏和附近

以 [设计规范](nothing-os/DESIGN.md)、[首页需求 §收藏和附近](nothing-os/PRD.md) 和当前真实实现为参照。旧设计稿的页签和业务规则若与现行产品冲突，以当前业务契约为准。

1. 先把 FavoritesSection 的筛选、折叠、稳定键、导航目标和共享锚点构造成同一份展示项。两种渲染器消费同一列表，不接收整个 BusHomeUiState。附近同理，复用排序后的站点和线路动作。
2. 从现有 FavoriteStopRow、FavoriteRouteRow、FavoriteStationRow 提取 Material 列表实现。从 dashboardFavorites、TileBadge、TileName、StationTile 提取唯一的磁贴实现。**两种色板选磁贴必须命中同一个实现**。不复制一份“Material 版磁贴”，不保留通过 isCompactTile 仿造磁贴的第三条路径。附近将已有 DashboardNearbyStop 与标准站点卡配成同一局部接口。
3. 示例接口形态如下，名称可调整。选择只在装配处发生，feature 内的挂接点只拿到该集合的选择，不能读页面类型。LazyGridScope 构建时不能调用 Composable，先在组合阶段取好实现和测量结果。

```kotlin
// feature:bus 内部。实现只追加收藏项，不持有整个首页。
internal interface FavoriteCollectionRenderer {
    fun LazyGridScope.render(items: List<FavoriteItemUi>, actions: FavoriteActions)
}

// 组合阶段取得局部渲染器。业务列表只传内容。
val favorites = rememberFavoriteCollectionRenderer()
LazyVerticalGrid(columns = GridCells.Fixed(gridTracks)) {
    with(favorites) { render(favoriteItems, favoriteActions) }
    // 附近、追踪等各自追加内容
}
```

4. 共享网格只提供可用轨道。常规宽度下磁贴可以半行，Material 列表、站点摘要与标题使用 maxLineSpan。靠 span 而非全局列数决定每个区域。窄屏、大字时磁贴可占满一行，仍渲染同一磁贴。保留稳定 key 和分类型 contentType、位置动画、返回锚点。不要重建整个 Lazy 容器、嵌套纵向滚动或用 index 奇偶猜跨列位置。
5. 主项选择使用到站状态、数值 ETA、剩余站数和稳定 ID，复用现有领域规则。先用样例锁定同一业务场景的并列、已过站、无数据处理，再提取 mapper。UI 不解析中文、英文或格式化数字排序。线路两套列表共用同一 keyedBuses。不得顺带改后台追踪规则。
6. 设置选项明确显示“Material 列表 / Nothing 磁贴”，给真实组件预览。预览和正式渲染使用同一实现，示例数据不请求网络。只有完整实现通过下表后才开放选择。

| 同一组测试数据 | 通过条件 | 专门排除的假实现 |
|---|---|---|
| Material 色板 + 磁贴 | 车卡顶区有线路徽章、分组标记（有分组时）和类型，中区站名与方向，底部独立到站指标。路线卡有线路链与真实程数，站点摘要整行 | 经典行压窄、换圆角、叠两列 |
| Nothing 色板 + 列表 | 使用经典行的线路、站名方向和尾部到站结构，路线、站点均为对应列表实现 | 磁贴扩成一列 |
| 同一磁贴切换色板 | 同源渲染器，分别按明暗色板取色。固定字号和尺寸时对比关键节点相对位置与内容 | 按颜色、字形或 Hero 再选模板 |
| 磁贴 + 大字 / 窄屏 | 单行占满仍保留徽章、主指标和路线层级，长站名可读 | 用两列作为磁贴的唯一证据 |
| 收藏磁贴 + 附近列表，及反向 | 各自模板正确。城市筛选、分组、展开、点击线路和站点、返回锚点、乘车码均与数据一致 | 父网格一刀切或偷换整个首页 |

测试同时核对真实装配、节点内容/相对位置、点击事件和视觉样本。测试 tag、类名、列数、截图中的任意单项都不构成验收。没有分组的卡片不得凭空添加标记。

## 3. 防止换名绕过的执行机制

以下为拟新增规则。仓库当前的 release-apk 与 update-branch 工作流没有提供这些 PR 门禁，本文不会自动启用它们。

### 3.1 建议写入 AGENTS.md 和 theming.md 的条款

> 业务代码不能从主题身份、组件选择、视觉值、配置组合或其派生值决定整页内容、其他组件的实现、数据、行为或功能可达性。限制跟随数据来源、使用位置和实际影响，覆盖别名、布尔值、扩展、参数、VM、DI、注册表、Modifier、提前返回和整页委托。
>
> 每个可选组件必须有明确的输入、负责范围、实际实现和跨预设样例。允许组件在其边界内选择完整布局。禁止用列数、占位、换色、文案、标签或仅预览的替代实现交付另一种组件。新增纯视觉包不得修改业务页面。新增组件能力必须写明影响范围。
>
> 修改、删除错误功能时记录用户意图、旧实现偏差、替代验收和不受影响的能力。不能把错误行为固化成兼容性要求，也不能通过删减正确场景、修改期望或扩大豁免让 CI 变绿。涉及产品语义或门禁本身的变化需要独立复核。没有明确证据时不得宣称技术上无法混搭。

### 3.2 CI 分层防线

1. **先限制能读什么。** 设计系统内部保留完整解析结果和渲染器工厂。外部优先拿语义函数或窄接口。模型枚举因共享模块仍可能可见，Kotlin internal 无法限制同模块的包，须补静态检查。注册表、设置编辑、根装配、平台适配按具体符号授权，不能豁免整个 me、composeApp 或名为 renderer 的目录。编辑器可列出选项，不能借此分出两棵设置页面树。
2. **检查符号和流向。** 在 build-logic 接入 Kotlin PSI 与符号解析的独立检查任务，覆盖 commonMain、androidMain、iosMain 及 Android main。禁止业务导入具体 pack、整套解析对象、私有变体工厂或直接读选型字段。跟踪一层以上的局部赋值、别名导入、扩展 getter、函数返回、参数和 when 分派，检查是否流入页面结构、业务动作、列表排序、导航或跨槽选择。颜色用于绘制、宽度用于测量、弱动效用于动画均合法。用颜色或圆角猜身份后换内容树违规。静态分析不能完备证明跨模块语义，未知来源的新增分派交人工复核。
3. **固定存量，逐项清除。** 初版生成经审查的基线，记录规则 ID、模块、声明全名、源到使用点、负责人、清理阶段。禁止只比较总数、按行号全文件忽略或自动刷新基线。旧问题移除后删除对应项，搬家或新建等价分支仍失败。最终基线清零。
4. **独立行为契约。** 建议在 tests/theme-contracts 保存场景 ID、输入、应命中实现、必须出现的内容、动作和不得变化的槽。用现有模块测试执行并核对结果。期望值由固定样例提供，不能由生产 Registry、默认值或同一个 resolver 反算。对照目标分支的契约与测试任务清单，检测删用例、跳过、过滤、零执行、删除断言或只改截图基线。旧契约确实错了时提交替代证据，允许经复核有意修正。
5. **保护门禁自身。** 增加 PR 必跑的静态检查、行为契约和平台检查。受保护的目标分支要求独立评审，覆盖规范、检查器、基线、契约、测试、构建脚本和工作流。检查差异使用目标分支可信版本，不让同一改动自行关闭检查；执行候选代码用无发布密钥、只读权限的任务。CODEOWNERS 需配合仓库端必需审核，普通文档或同一 Agent 自审无法保证执行。分支保护和审核人员由维护者配置，未在本次审计中验证远端设置。
6. **提交证据。** PR 列出修改的选择、预期变化和保持项、两组反向组合、失败过的反例、测试结果和未验证平台。审查者以用户实际操作验收。不能把“预设看起来对”“编译通过”或“搜索不到某单词”当作独立性证明。

### 3.3 用故意写错的实现测试门禁

将下表的坏例做成隔离 fixture。CI 同时要求坏例被拒绝、好例通过，避免检测器空跑或禁止所有条件语句。

| 故意引入的变更 | 应触发的检查 |
|---|---|
| 给 isDashboard 改名、import as、包进扩展或从 VM 传 useCompact | 符号依赖和派生值流向 |
| 用 supportsDynamicColor、颜色相等、圆角阈值、Hero 或图标推断页面 | 非本槽结构分派检查，加同值不同预设测试 |
| Kit 或 Koin 按预设返回整套 Screen，页面没有 if | 装配接口范围审查，单槽替换后其他组件身份和动作不变测试 |
| 列表复用经典行，只改 GridCells.Fixed(2)，另补一个“磁贴”tag | 实际渲染器、内容层级、相对几何、跨列与截图检查 |
| 预览显示真实磁贴，正式页仍是压缩行 | 从设置点选、返回首页、重启后的端到端检查 |
| 一种布局吞掉了保存或乘车码，或以格式化文案重新排序 | 动作集合、触发次数、事件载荷和多语言数据顺序检查 |
| 把坏例移到 core/ui、改测试期望、删除一个组合、更新白名单 | 跨模块扫描、目标分支契约差异、独立审批 |
| 合法对照：弱动效停动画、窄屏磁贴跨整行、无地图 Key 隐藏规划、设置中展示预设名 | 应通过，且不改动用户持久化选择 |

## 4. 分批执行和验收

| 批次 | 工作 | 退出条件 |
|---|---|---|
| 0 固定真实参照 | 以 W 的删除为起点。记录两套正确组件的固定样例和当前动作，加入契约与存量清单。用 HEAD 的旧双列路径做失败对照 | 旧双列无法冒充磁贴，真实磁贴和列表通过各自参照。无旧开关回滚 |
| 1 打通纵向样例 | 新选择的模型、Codec、两个仓库、解析、局部 Kit、设置和预览、首页收藏与附近在同一批打通。先移除该区域 dashboard 依赖 | §2.3 全过。冷启动、旧 JSON、长辈进出、连续修改不串项。没有只写设置没接 UI 的中间交付 |
| 2 分离视觉和应用壳 | 分开预设、色板和动效。统一设置区块与锚点、底栏、图标、顶栏和动作位置 | 动态色与磁贴可同时使用。固定色与经典布局可同时使用。两端底栏正确，切换不重建导航 |
| 3 实时页面 | 合并主车计算和列表排序，迁移首页追踪、线路、站点、横竖轨道、Hero、弹层 | 轮询与切换前后同车同站同事件，锚点、跟车、一起等和提醒无回归 |
| 4 其余业务页 | 依次迁移路线、收藏编辑、我的、定时、数据源、城市选择，复查搜索和共享组件 | 每批删除对应存量，核对 §1.4 行为。地图、编辑草稿、拖动和权限流程保持 |
| 5 收尾 | 删除 PageStyle、isDashboard 和等价全局代理，收窄公开 API，同步 AGENTS、theming、performance、testing 与旧设计说明 | 零存量。增加仅测试用的第三种视觉包，复用现有组件且不修改业务页。再新增一种局部渲染器，其他槽测试无需改期望 |

每批独立可回退，保留新字段容错。某个变体未完成时延后开放该选项，不加一个覆盖全应用的新旧页面开关。不以删除用户其他改动来恢复基线。

### 验证矩阵

- **解析与存储**：原有底栏、图标、轨道、动效的 null / 显式值、未知字段、非法单字段、损坏 JSON、legacy 导入均覆盖。旧 card_layout 单独喂入两种值，均不得解释为用户已选真实磁贴。测试预设应用、只换色、只换组件、恢复跟随、长辈往返、系统弱动效和连续写入。小维度穷举，新增多维使用两两组合加高风险三元组合。不要删除原有有效场景来控制总数。
- **真实 UI**：测试两种色板 × 两种集合 × 明暗 × 正常/大字，另测窄屏、长站名、空与错误态、混合奇数项、站点整行。覆盖两种底栏 × 两种图标、横竖 × 两种轨道、开关与主卡的交叉选择。验证颜色、结构、读屏顺序、可达动作、48/64dp 热区和项目要求的正文对比度。使用 Fake 仓库和固定时钟，关闭自动轮询，手动推送下一帧。
- **状态与性能**：沿用 ThemeSwitchNavigationTest、ThemeTransitionHostTest、LineLayoutIsolationTest，另测真实 TrackrRoot，避免测试宿主复制了正确逻辑却漏掉真实路径。切换前后核对多栈、滚动、输入、弹层、地图会话、共享锚点与系统栏。轮询不能重装 Kit 或重播面板；高频位置只由绘制或布局节点读取。按性能指南记录重组、测量和真机帧数据，编译结果不代表性能结论。
- **平台**：Android 有/无系统动态色、iOS 种子回退和 UIKit 图标分别验证。iOS 编译和测试链接只证明可构建，视觉结果需模拟器或真机另验。

实施期命令示例，按批次补齐受影响模块。以下为计划，未在本次文档审计中运行。

```sh
./gradlew :core:data:testAndroidHostTest :core:designsystem:testAndroidHostTest :core:ui:testAndroidHostTest
./gradlew :feature:bus:testAndroidHostTest :feature:me:testAndroidHostTest :composeApp:testAndroidHostTest
./gradlew :feature:line:testAndroidHostTest :feature:stop:testAndroidHostTest :feature:route:testAndroidHostTest :feature:favorites:testAndroidHostTest :feature:search:testAndroidHostTest
./gradlew :composeApp:compileKotlinIosSimulatorArm64 :composeApp:linkDebugTestIosSimulatorArm64
./gradlew test :androidApp:assembleDebug
```

**最终完成条件**：用户从设置选择的真实组件，在不同视觉包、重启、字号变化和实时更新后仍然是同一套实现。业务页无需认识任何预设。把正确磁贴偷偷换回压缩列表时，即使设置、预览、标签和列数全部正确，CI 仍然必须失败。
