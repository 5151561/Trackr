# Trackr 动效架构与扩展规范

**用户操作要有明确反馈，实时轮询要保持画面稳定。** 用户从车辆列表点进单车跟随时，过渡应说明去了哪里。下一轮车辆数据到达时，只更新车的位置和到站信息，不能重播面板进场动画。

本文与[多主题规范](theming.md)配套，覆盖已接入的主题动效、导航、线路面板、主题切换过渡、微交互与共享元素过渡。逐帧状态读取、布局隔离和真机对照见[性能实践指南](performance.md)。

## 1. 先选动效入口

| 要做的事 | 使用入口 | 谁负责决定行为 |
|---|---|---|
| 开关滑块、颜色等通用反馈 | `MaterialTheme.motionScheme` 的空间与效果规格 | 组件按属性选规格，参考 [TrackrSwitch](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/component/TrackrSwitch.kt) |
| 切页签、进详情、返回、底栏显隐 | `TrackrTheme.motion.navigation` | 导航模块判定动作，应用壳传入主题参数 |
| 切换同一区域内的内容 | `TrackrPanelTransition` | 页面提供稳定的目标键和层级，容器读取 `motion.panel` |
| 展开或收起一段内容 | `TrackrExpandableSection` | 页面传入 `expanded`，容器处理高度与淡入淡出 |
| 车标移动、选中站点脉冲 | `TrackrTheme.motion.transit` | 线路组件读取 `animateBusMovement`、`pulseEnabled` 和弹簧规格 |
| 根级主题切换快照过渡 | `ThemeTransitionHost` + `AppTabBar.supportsThemeSnapshot` | 应用壳判定是否含原生视图；弱动效、原生视图活跃或捕获失败/超时直接同步切换 |
| 列表重排、星标收藏、下拉刷新 | `trackrAnimateItemPlacement()`、`FavoriteStarIcon`、`TrackrPullToRefreshBox` | 仅对用户主动操作或重排给反馈，轮询静默更新 |
| 跨页与页内共享元素 | `Modifier.trackrSharedBounds()` + `TrackrSharedKey` | 导航内容区的 `SharedTransitionLayout` 配合强类型消歧 Key 与来源登记器；弱动效/长辈版自动关闭 |

页面只消费 `MaterialTheme.*` 与 `TrackrTheme.*`，不要按 `VisualStyle` 选择动画。复用现有布局的主题可以直接沿用容器。新布局先确定哪些内容一起移动、哪些内容应留在原位，再选择容器边界。

**动画不能决定业务结果。** 导航、切车和追踪状态在收到事件时更新。不要用固定延时等待退场，也不要把业务写入放进动画完成回调。中断动画或完全关闭动画后，最终状态和返回路径应相同。

## 2. 主题解析与弱动效

[TrackrTheme](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/Theme.kt) 读取系统设置，调用纯函数 [ThemeResolver.resolve(uiMode, profile, reducedMotion)](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/ThemeResolver.kt)。主题包提供两套互补配置。

- `ThemeTokens.motion` 注入 `MaterialTheme.motionScheme`，用于通用控件。位移可选 `fastSpatialSpec()`，颜色可选 `fastEffectsSpec()`。
- `ThemePack.motion` 经解析后由 `TrackrTheme.motion` 提供。字段、默认值和降级值见 [DesignSpecs.kt](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/specs/DesignSpecs.kt)。

动效优先级从高到低为**系统弱动效 → 长辈模式 → 主题包默认值**。长辈模式保留轻量淡入和平稳车标移动，关闭脉冲、微动效和共享元素。系统弱动效用 `TrackrMotionSpec.Reduced` 覆盖应用动效规格，不修改持久化的 `UxProfile`，也不会自动替换 Material 的 `MotionScheme`。

| 平台 | 设置变化如何进入组合 |
|---|---|
| [Android](../core/designsystem/src/androidMain/kotlin/com/trackr/core/designsystem/theme/ReducedMotion.android.kt) | `ANIMATOR_DURATION_SCALE == 0` 时启用。用 `ContentObserver` 监听，回到前台时再读一次 |
| [iOS](../core/designsystem/src/iosMain/kotlin/com/trackr/core/designsystem/theme/ReducedMotion.ios.kt) | 读取 `UIAccessibilityIsReduceMotionEnabled()`，收到减弱动态效果变更通知后更新 |

新增自定义动画时，优先复用已处理降级的容器。直接使用动画 API 时，弱动效下直接渲染目标值或使用 `snap()`。无限动画要在创建前判断开关，关闭时绘制静态状态。只调高弹簧刚度仍然会有位移。

## 3. 导航按动作选择转场

[Navigator](../core/navigation/src/commonMain/kotlin/com/trackr/core/navigation/Navigator.kt) 和 `ElderNavigator` 记录 `lastAction`。[TrackrRoot](../composeApp/src/commonMain/kotlin/com/trackr/app/TrackrRoot.kt) 和 [ElderNavApp](../composeApp/src/commonMain/kotlin/com/trackr/app/ElderNavApp.kt) 经 `toNavTransitionConfig()` 把设计系统参数传给 [TrackrTransitions.specs](../core/navigation/src/commonMain/kotlin/com/trackr/core/navigation/TrackrTransitions.kt)。保持 `:core:navigation` 独立于 `:core:designsystem`。

从「我的」回到「公交」，点击页签和按系统返回的起止页面相同。用 `classifyNavTransition` 判定动作，不能从 `Scene.key` 字符串推断。

| 动作 | 分级规则 |
|---|---|
| `SelectTab`、`ShowInTab` | `FadeThrough`，即使收到 pop 回调也一样 |
| `Back`、`ReselectTab` 回到栈根 | `Backward`。已经在根页时重复点击只发重选事件 |
| `Open`、`DeepLinkWarm` | push 用 `Forward`，pop 用 `Backward` |
| `DeepLinkCold`、`TabsChanged`、`None` | `Instant` |
| 预测性返回 | 单独走 `predictivePop`，按返回方向处理，不沿用上一次点击动作 |

`Instant` 风格优先于上述分类。Material 默认使用 `SharedAxis`，Nothing 使用 `SnappySlide`，长辈版使用 `FadeOnly`。弹层保留 `BottomSheetSceneStrategy` 自身的过渡。新增导航动作时同步检查动作记录、分类函数和测试，页面仍只调用导航接口。

## 4. 面板切换、折叠与实时数据

[通用容器](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/component/TrackrMotionContainers.kt)只负责过渡。业务模块决定哪个变化值得播放动画。下面的例子中，刷新明细不会重新播放面板动画。

```kotlin
TrackrPanelTransition(
    targetState = showDetails,
    depthOf = { if (it) 1 else 0 },
    label = "trip_details",
) { renderedDetails ->
    if (renderedDetails) DetailsContent() else SummaryContent()
}
```

- **按回调传入的键渲染。** 过渡期间新旧内容可以同时存在。上例若在回调内读取外层 `showDetails`，退场内容也会立即变成新页面。
- **只传决定切换的字段。** 不要把整个 `UiState`、`LiveBus`、ETA 或刷新时间传作面板键。相同层级不做方向性位移。固定尺寸的外层传 `animateSize = false`，容器通过 `transform using null` 关闭默认尺寸过渡。
- **折叠只包需要消失的部分。** 标题和触发按钮留在外层，正文用 `TrackrExpandableSection(expanded = expanded) { … }`。不要让父子两层对同一次操作同时改变高度。

### 线路页实例

[LineDetailScreen](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/LineDetailScreen.kt) 和 [LinePanelTransition](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/LinePanelTransition.kt) 展示了两种布局如何共用同一组业务状态。

| 面板形态 | 切换范围 | 退场时要保留什么 |
|---|---|---|
| Classic（`kit.linePanel`） | 主卡内切换到站卡、全部车辆、单车跟随 | 用 `LinePanelKey(mode, collapsed, followedBusId)` 渲染各自的内容 |
| Bento（`kit.linePanel`） | 顶卡切换到站卡与全部车辆，外层切换普通内容区与单车跟随 | 进入跟随时，退场顶卡保持 `followBackTo`，避免车辆列表退场时再闪出到站卡 |

从列表进入跟随，返回列表。从走向条直接选车，返回到站卡。层级深度只决定动画方向，返回目标由 ViewModel 决定。

**单车跟随退出时，业务状态可以立即清空车辆 ID。** 活跃面板读取最新车辆，退场面板通过 `FollowedBusTransitionState.busFor(renderedKey)` 读取自己 ID 对应的只读快照。车辆在活跃期间消失时清掉旧缓存。退场内容离开组合时由 `ReleaseExitSnapshotOnDispose` 释放快照。快照不能用于发起追踪或回写仓库。

**轮询验收分两层。** 外层面板不能重新进场，内层允许车标平滑移动。标准版 [ArrivalHeadline](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/components/StationArrivalContent.kt) 通过 `AnimatedContent(..., contentKey = { it.key })` 仅在主动切换站点或方向时淡入淡出，并严格按回调参数渲染（确保退场层保留旧站数字与颜色），后台轮询刷新同站 ETA 直接静默替换数字。

### 主题切换与微交互约束

- **根级快照安全边界**：[ThemeTransitionHost](../composeApp/src/commonMain/kotlin/com/trackr/app/ThemeTransitionHost.kt) 切换期间按需录制旧主题的一帧，平时不录制全屏图层。仅在 `ThemeSwitchStyle.SnapshotCrossfade`、`allowSnapshot == true` 且非弱动效时执行快照淡出；捕获阶段显式重抛 `CancellationException`、带超时与低内存降级，动画结束或离组合立即释放 `ImageBitmap`。路线规划页（原生地图）与 iOS 可见原生底栏（`UIKitAppTabBar.supportsThemeSnapshot == false`）自动降级为直接切换。
- **单列表稳定锚点**：[ThemeSettingsScreen](../feature/me/src/commonMain/kotlin/com/trackr/ui/screens/me/ThemeSettingsScreen.kt) 使用单个 `LazyColumn` 与 `rememberLazyListState()`，通过稳定分区 key（预览 / 视觉主题 / 组件样式入口 / 深浅色 / 配色等）保持切换预设或样式时的滚动位置，组件混搭独立在 `ThemeComponentsScreen`，不叠加页面级 `TrackrPanelTransition`。
- **微交互一致性**：列表项重排统一经 `trackrAnimateItemPlacement()` 仅开位置动画；收藏星标统一走 `FavoriteStarIcon`（首帧不播）；主动下拉刷新走 `TrackrPullToRefreshBox` 提供主题色指示器与轻量触觉反馈。
- **共享元素过渡**：[TrackrRoot](../composeApp/src/commonMain/kotlin/com/trackr/app/TrackrRoot.kt) 仅在 Scaffold 内容区包裹 NavDisplay，底栏不参与共享测量。以 `SharedTransitionLayout` 提供 `LocalSharedTransitionScope`，并通过 `NavEntryDecorator` 桥接 Navigation 3 的 `LocalNavAnimatedContentScope` 至 `LocalSharedAnimatedVisibilityScope`；页内 `TrackrPanelTransition` 默认覆盖提供局部动画作用域。所有锚点均走 [TrackrSharedElements.kt](../core/ui/src/commonMain/kotlin/com/trackr/ui/motion/TrackrSharedElements.kt) 的 `trackrSharedBounds`（默认 `RemeasureToBounds` 防字体拉伸）与强类型消歧 `TrackrSharedKey`：
  - 页内试点：`BusListContent` / `BusListDashboard` ↔ `BusFollowContent` / `BusFollowDashboard`（`TrackrSharedKey.BusItem`）。经 `BusSharedOriginState` + `trackrBusOriginSharedBounds` 按需激活，列表静止时 0 挂载，仅被点击或返回中的 1 辆车挂载 `sharedBounds`，且只共享车牌文字。行程流使用有限高度的 LazyColumn，第一次直接定位，正常前进才滚动。
  - 跨页锚点：首页收藏、首页附近站点（含 Bento 组合）与站点详情的线路徽标 ↔ 线路详情顶栏标题。经 `SharedOriginRegistry` + `trackrLineOriginSharedBounds`（`derivedStateOf` 按键隔离）实现静止/滚动 0 挂载，仅在导航被生命周期放行时登记 1 个来源节点；详情 entry 记住来源后清理待交接记录，退出销毁时释放活跃锚点。
  - 动效偏好与导航宿主稳定：修改 `sharedElementsOverride` / `microMotionOverride` 不触发整屏主题快照，也不销毁重建 `NavDisplay`。

### 无损优化约束

- 不通过缩短动画时间提升性能指标。
- 不通过降低动画帧率提升性能指标。
- 不通过删除共享元素降低节点数量。
- 不通过减少动画层次、取消弹簧、取消过渡进行优化。
- 不通过降低实时数据刷新频率掩盖渲染问题。
- 不通过减少站点、车辆或文字展示数量降低负载。
- 优先减少无效组合、测量、绘制、状态订阅、对象分配和图层复制。
- 性能改善与视觉一致性必须分别验收。
- 系统弱动效、长辈模式和用户主动关闭动效的偏好继续尊重。

## 5. 扩展与验证

新增主题时先复用默认值，按需覆写主题包的 `motion`，参考 [NothingThemePack](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/packs/nothing/NothingThemePack.kt)。新增规格时同时检查默认值、长辈版、`Reduced` 和实际消费点。导航字段还要核对应用壳的转换函数。

在仓库根目录按改动范围运行，完整测试约定见[测试指南](testing.md)。

```sh
./gradlew :core:designsystem:testAndroidHostTest :core:navigation:testAndroidHostTest \
  :feature:line:testAndroidHostTest :composeApp:testAndroidHostTest

./gradlew :composeApp:compileKotlinIosSimulatorArm64 \
  :core:designsystem:linkDebugTestIosSimulatorArm64 \
  :core:navigation:linkDebugTestIosSimulatorArm64 \
  :feature:line:linkDebugTestIosSimulatorArm64
```

| 改动 | 回归测试与观察点 |
|---|---|
| 主题与弱动效 | `ThemeResolverTest`、`TrackrMotionContainersTest`。运行中开关系统设置，检查脉冲、车标、底栏和面板，不重启应用 |
| 导航 | `TrackrTransitionsTest`。比较点击页签与系统返回，检查冷启动深链、栈恢复及预测性返回取消 |
| 面板 | `TrackrMotionContainersTest`、`LinePanelTransitionTest`。暂停 Compose 测试时钟，检查开始、中间帧和结束，覆盖快速切车、车辆消失、返回、禁用尺寸动画 |
| 实时数据 | 用 Fake 仓库注入连续两轮数据，确认数值更新、面板不重进、退场车辆不串号。涉及轮询的 ViewModel 测试关闭自动轮询 |
| 主题切换与微交互 | `ThemeTransitionHostTest`、`ThemeSettingsScreenTest`、`StationArrivalContentTest`、`BusHomeScreenTest`、`FavoriteStarIconTest`、`TrackrSharedElementsTest`。覆盖快照中间帧、50ms 打断、捕获失败/超时/取消、原生底栏/地图降级、语义锚点保持、跨站 ETA 退场保留、共享元素来源消歧与目标消失降级 |

编译和链接无法验证手势、画面与帧耗时。双端实测时分别检查普通模式和弱动效，并重点对比根级快照图层在以下场景的帧耗时与内存：首页长列表滑动、线路详情持续刷新、横向走向条车辆移动、连续切换主题、低端设备内存占用。Android 可复用 [ScrollBenchmark](../baselineprofile/src/main/java/com/trackr/baselineprofile/ScrollBenchmark.kt) 对比首页滚动与页签切换，用 [LineDetailBenchmark](../baselineprofile/src/main/java/com/trackr/baselineprofile/LineDetailBenchmark.kt) 对比线路详情与面板切换。iOS 用 Instruments 检查相同操作。


## 6. 真机动效回归脚本

手机上打开已配置数据的 Trackr Debug 版公交首页，确保列表能滚动，选一条可换向且有在途车辆的收藏线路。在仓库根目录运行以下命令，把示例线路名替换为手机上显示的名称。

```sh
scripts/motion-probe.sh '示例线路' 5 scroll,line,panel
# 已部署测试 APK 时，可只复测某段
SKIP_BUILD=1 scripts/motion-probe.sh '示例线路' 3 panel
```

脚本通过 `:baselineprofile` 部署独立的 UiAutomator 测试 APK，保留被测应用和数据。一次连接一台设备或设置 `ANDROID_SERIAL`。测试时保持亮屏，关闭占用 UiAutomation 的其他检查器。仪器测试仅在显式指定 `motionLine` 时运行。

- `scroll` 翻屏后回翻，记录手势开始至首个滚动事件的时间。列表不足一屏时请省略此项。
- `line` 按可见线路名查找并进入详情，等到换向控件可见后返回。重复线路名时使用首先匹配的控件。
- `line_expired` 每轮进线路前等待 2.3 秒，覆盖当前 2 秒实时详情缓存过期后的加载路径。变更缓存时长时同步检查脚本。
- `panel` 按全部车辆和查看单车跟随控件往返，第一辆车消失或收班时应重新选线。

每项预热两轮，再按指定轮数计数。输出 `forwardMs` / `backMs` 是每轮正反向事件或控件检测延迟，包含自动化查询开销，不能代替触摸到像素上屏耗时。`frames`、`jank`、`slowUI` 和 `p95` / `p99`（毫秒，直方图分桶）来自同一进程 gfxinfo 前后差值。只在同设备、同构建类型、同场景比较，并记录刷新率、实时数据量等差异。发布前仍用 Macrobenchmark 和 Perfetto 复核。

在 `TrackrRoot.kt` 中可独立调整构建期对照开关 `ENABLE_THEME_SNAPSHOT`、`ENABLE_SHARED_LAYOUT` 和 `ENABLE_DENSE_ANCHORS`。每次只改变一项，重新构建安装 Debug 包再测。脚本本身不替换被测 APK。

多版本对照时可将每次成功的脚本输出保存为日志，再离线生成 Markdown 表格。每行单独统计，避免把帧数或刷新率不同的样本混在一起。

```sh
# 基线包已安装且在首页
scripts/motion-probe.sh '示例线路' 5 > /tmp/before.log
# 安装待测包并回到相同首页后，复用已安装的测试 APK
SKIP_BUILD=1 scripts/motion-probe.sh '示例线路' 5 > /tmp/after.log
python3 scripts/motion-report.py /tmp/before.log /tmp/after.log
```
