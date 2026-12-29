# Trackr 性能实践指南

写新组件、接入主题、修改动效或排查掉帧时，从这里开始。**先说清楚一次变化应该让哪些内容更新，再检查实际多做了哪些工作。** 例如车标向前移动一像素，应该改变车标位置。站名、票价、整张卡片的高度和导航宿主都不需要跟着变。

保持相同的信息量、数据刷新频率和动画效果。不要靠少显示车辆、缩短转场、降帧或关闭共享元素换取更好看的指标。用户主动关闭动效、长辈版和系统弱动效仍按[动效规范](motion.md)处理。

## 1. 写代码前，先列出变化

给每个高频输入找一个最小的消费位置。下面以「为新主题做一张可折叠的到站卡」为例。

| 发生了什么 | 应该更新 | 应该保持稳定 | 参考 |
|---|---|---|---|
| 切换主题或字号 | 字体、颜色、尺寸及依赖它们的缓存 | 当前线路、选中站、返回栈 | [主题与样式](#theme) |
| 首次进入、缓存过期 | 先显示可用的静态内容，实时数据到了再展开对应区域 | 已显示的标题和操作入口 | [状态边界](#state) |
| 同站收到下一轮车况 | 到站数字、车辆行、车标目标位置 | 票价、首末班、面板身份 | [状态边界](#state) |
| 滚动一像素 | 内容偏移，跨过列边界才换站点窗口 | 全线高度、未变的站点内容 | [长列表](#list) |
| 主卡收起、车标移动 | 主卡自身尺寸、走向条或车标的位置 | 走向条自身测量约束 | [布局与绘制](#layout) |
| 点击车辆进入跟随 | 目标车辆的共享锚点、面板和返回目标 | 其他车辆行、导航宿主 | [动效](#motion) |

开发前选出相似的现有组件和一个可复现的操作。开发后用同一操作验收。遇到多种变化叠加，优先看发生最频繁、影响范围最大的那一项。

## 2. 已经观察到的结果

### 2026-12-15 · 0.2.4 Debug 包基线复测

SM-S9310，Android 16，Nothing/Bento 组合，已安装的 0.2.4 Debug 与本地 arm64 APK 的 SHA-256 一致（前 12 位 `cd176350e1dc`）。沿用手机当前设置，未锁定刷新率。每组每场景预热 2 轮，测量 5 轮。第一组测首页滑动、进出线路和等待缓存过期后进出线路，后两组只复测滑动。收藏线路已收班，本次没有测到车辆跟随。

| 组次 | 场景 | 轮数 | 帧数 | 卡顿率 | 慢 UI 帧 | 帧 P95 / P99 (ms) | 正向 / 返回中位数 (ms) |
|---|---|---:|---:|---:|---:|---:|---:|
| 1 | scroll | 5 | 931 | 20.30% | 188 | 18 / 29 | 53 / 54 |
| 1 | line | 5 | 421 | 12.35% | 47 | 40 / 121 | 477 / 404 |
| 1 | line_expired | 5 | 436 | 10.55% | 45 | 28 / 97 | 467 / 375 |
| 2 | scroll | 5 | 942 | 19.32% | 182 | 15 / 20 | 55 / 60 |
| 3 | scroll | 5 | 939 | 17.68% | 164 | 14 / 20 | 65 / 60 |

三组首页滑动共 **2,812 帧**，P95 为 **14–18 ms**，P99 为 **20–29 ms**。后两组的慢帧耗时较低，仍有卡顿帧。正向和返回时间包含自动化检测开销，滑动检测的是首个滚动事件，线路检测的是目标控件出现。不能把它们当作像素上屏时间，也不能从单组结果推断缓存过期会更快。

复测时在可滚动的 Debug 首页选择一条可换向的收藏线路。测试 APK 已部署时可加 `SKIP_BUILD=1`。脚本只操作当前安装的目标应用，不需要构建 Release 应用。

```sh
scripts/motion-probe.sh '示例线路' 5 scroll,line,line_expired
SKIP_BUILD=1 scripts/motion-probe.sh '示例线路' 5 scroll
SKIP_BUILD=1 scripts/motion-probe.sh '示例线路' 5 scroll
```

### 2026-12-14 · 早期优化前后对照

2026-12-14 的阶段 6.5 真机对照使用 SM-S9310、Android Debug、Nothing/Bento 组合。每个场景预热 2 轮、测量 5 轮。下表由当时的 `original.log` 和 `opt.log` 经 [motion-report.py](../scripts/motion-report.py) 汇总，两个版本均保留共享布局。帧耗时来自 gfxinfo 直方图，单位为毫秒。

| 场景 | 帧数（原包 → 优化包） | 卡顿率 | 慢 UI 帧数 | P95 | P99 |
|---|---:|---:|---:|---:|---:|
| 首页滑动往返 | 934 → 935 | 18.20% → 18.29% | 169 → 170 | 17 → 17 | 31 → 28 |
| 进入线路再返回 | 657 → 660 | 8.37% → 7.27% | 53 → 44 | 30 → 23 | 117 → 101 |
| 车辆列表与单车跟随往返 | 563 → 589 | 9.24% → 6.79% | 50 → 38 | 25 → 23 | 73 → 61 |

这组样本里，车辆面板的卡顿率下降 **2.45 个百分点**。首页滑动的 P99 降低了 3 ms，P95 不变，卡顿率基本持平。只看最慢的一部分帧，容易高估整体改善。

当时没有锁定刷新率和实时车况，日志也没有标注精确提交号。不能从这组数据推算发布版、iOS 或后续四批优化的提升幅度。后续工作分别补齐了测量工具（`9e18761`）、网格复用与组件拆分（`c876c2d`）、按下预激活（`debd6aa`）、走向条布局隔离与车辆列表按需组合（`5ace4a6`）。下面按可复用的实现讲解，数字结论留给[同条件复测](#verify)。

<a id="theme"></a>
## 3. 新主题沿用已有的数据和交互

1. 按[多主题规范](theming.md)先判断改的是配色、排版、组件形态还是布局。仅改外观时，在 `ThemePack` 提供默认值，经 `ThemeResolver` 合并 `UxProfile`。业务组件消费 `MaterialTheme.*` 和 `TrackrTheme.*`，禁止按 `VisualStyle` 分支。
2. 通用交互壳（顶栏、操作底栏、设置行等）使用 `:core:designsystem` 内的单接口数据驱动语义组件，由组件内部读取 `TrackrTheme` 决定样式；强结构差异的领域模板消费同一份预计算的纯展示模型与回调（见[多主题规范](theming.md)）。两套布局复用同一个 ViewModel、事件、数据源与业务状态推导，禁止在样式分支里重复判断业务逻辑或同时组合两棵完整页面再用透明度切换。验证混搭，例如换了主题仍由用户覆写走向条样式。
3. 缓存重复的文字分段、样式构造和形状时，把所有影响结果的值列入键。[Dashboard.kt](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/component/dashboard/Dashboard.kt) 的 `MatrixTitle` 依赖文本、字号和主题文字样式，`DashTile` 的圆角只依赖半径。只记文本会在切主题后沿用旧字体，用整个页面状态作键又会让轮询冲掉缓存。简单取值无需逐个包 `remember`。
4. [TrackrRoot](../composeApp/src/commonMain/kotlin/com/trackr/app/TrackrRoot.kt) 将共享元素和微动效偏好排除在整屏快照的触发条件之外。切开关时保持 `NavDisplay` 和共享布局结构稳定。[ThemeTransitionHost](../composeApp/src/commonMain/kotlin/com/trackr/app/ThemeTransitionHost.kt) 只在需要切换时捕获旧画面，原生地图、可见原生底栏等不适合快照的场景直接切换。

<a id="state"></a>
## 4. 首帧和轮询只更新相关区域

**首帧读已有值，订阅时仍要接住最新值。** [LineDetailViewModel](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/LineDetailViewModel.kt) 初始化时读取收藏分组、乘车码偏好、走向条模式等 StateFlow 当前值，避免先画默认布局再连续改版。开始收集后，相等就复用原状态。不要用 `drop(1)` 跳过首个值，初始化和订阅之间用户可能已经改了设置。这是 `cb20341` 修过的竞态。

**按变化频率拆参数。** [LineDashboard](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/LineDashboard.kt) 在外层整理数据，动态主卡拿到站信息，静态运营区只拿首末班、票价、站数和事件回调。这样 Compose 有机会跳过输入没变的子树。新组件沿用这一划分，避免把整份 `UiState` 传到每个叶子。列表行回调要绑定正确的对象和事件接收方，避免记住旧站点。

**分清数据更新和内容切换。** 静态线路已到、实时车况未到时，保留静态卡片，只让实时区随可用性展开。面板用 `TrackrPanelTransition`，局部折叠用 `TrackrExpandableSection`。面板键只含模式、折叠状态和跟随车辆等身份信息。ETA、时间戳和整份车辆对象都不进键。退场内容按容器传入的键渲染，快照只供显示，追踪操作仍校验最新车况。

**数据层也要减少重复工作。** 冷启动避免主线程串行等待存储预热（`777a52b`）。附近站和逆地理查询在城市已确定时可并发，结果返回仍须防止旧请求覆盖新选择（`90f918e`）。线路与车辆请求只有在参数互不依赖时才能并发（`40ec54e`）。后台追踪将 UI 状态发布与会话写盘分开，合并待写快照、去重通知（`4edad44`）。新增主题或卡片不要另起轮询。

<a id="list"></a>
## 5. 长列表让工作量跟着视口走

- **列表身份与复用分开设计。** [公交首页](../feature/bus/src/commonMain/kotlin/com/trackr/feature/bus/home/BusHomeScreen.kt) 的网格用稳定 `key` 识别具体条目，用 `contentType` 区分可复用的结构，如附近站、标题、加载占位。相同结构共用类型。把唯一 ID 当类型会失去同类复用机会，把位置当身份会在排序后串状态。
- **先看谁负责纵向滚动。** [线路详情](../feature/line/src/commonMain/kotlin/com/trackr/ui/screens/linedetail/LineDetailScreen.kt) 在车辆区域有有限高度、可独立滚动时启用 `useLazyList`。纵向空间由外层滚动容器管理且没有高度上限时，沿用普通内容分支，避免同方向无界嵌套。不能为省布局只展示前几辆车。
- **自绘长轨道保留全长，只组合窗口内的站点。** [HorizontalRouteRail](../feature/line/src/commonMain/kotlin/com/trackr/ui/components/HorizontalRouteRail.kt) 缓存站序到首次下标的映射，兼容重复或不连续站序。用 `derivedStateOf` 把像素滚动量换成列范围，前后各多留两列。站点和背景线段共用这个范围。首帧还没有视口宽度时先估十列。这些数字适用于这里的列宽，新布局要按实际视口验证。
- **窗口变化不应改变内容高度。** 高度依据全线站名、候车标记、条件标签、车道和字体缩放计算并缓存。只按可见站点求最大值，最长站名一出屏，整条轨道就会跳动。检查长站名、选中站与标签重合、1.5 倍字体以及滑到末端再返回。

<a id="layout"></a>
## 6. 动画每帧到底要做什么

| 变化 | 读取动画值的位置 | 避免的额外工作 |
|---|---|---|
| 字符串、组件是否存在 | 需要该值的最小 Composable | 父页面跟着局部变化重组 |
| 尺寸确实改变 | 对应容器的测量阶段 | 让兄弟节点也收到每帧变化的约束 |
| 只改变位置 | `offset { … }` 或自定义布局的放置阶段 | 为移动重新计算内容尺寸 |
| 只改变颜色、脉冲或透明度 | 绘制回调，或合适的 `graphicsLayer { … }` | 为绘制变化重新组合和布局 |

以 [TrackrSwitch](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/component/TrackrSwitch.kt) 为例，下面两段的区别在于**在哪里读取 `.value`**。仅仅改成 lambda，仍在外面取值，组合阶段依然会订阅逐帧变化。

```kotlin
// 滑块位移为 State<Dp>。这样写会在组合阶段读每一帧。
val x = thumbOffsetState.value
Modifier.offset(x = 4.dp + x)

// 将读取移到放置阶段。
Modifier.offset { IntOffset((4.dp + thumbOffsetState.value).roundToPx(), 0) }
```

**主卡折叠时，走向条需要移动，尺寸可以保持不变。** `LineDetailScreen` 的横排分支在一次自定义 `Layout` 中测量主卡与走向条。走向条始终用 `minHeight = 0` 的约束，剩余空间只用于计算放置坐标。避免用 `onGloballyPositioned` 写回主卡高度再触发第二轮布局。父容器仍会处理主卡高度变化，验收重点是走向条自身的高度和测量次数。

别假定每次调用 Composable 都产生一个节点。空站表下走向条直接返回，因此用 `measurables.getOrNull(1)`，缺席时按零高度处理（`eb098b4`）。测试要从父布局传入空数据，单测走向条本身覆盖不到父级越界。

<a id="motion"></a>
## 7. 共享元素只为当前交互挂载

复用 [TrackrSharedElements.kt](../core/ui/src/commonMain/kotlin/com/trackr/ui/motion/TrackrSharedElements.kt)，不要给密集列表的每行常驻 `sharedBounds`。

1. **静止时**，候选行用 `derivedStateOf` 只观察自己的键是否活跃。列表条目的唯一键和共享元素的匹配键用途不同。车辆必须在整份列表里先检查 `busId` 唯一性，再划分即将到站和已过站。重复 ID 的行仍可显示，禁用歧义共享。
2. **按下线路卡时**，参考 [Dashboard 收藏卡](../feature/bus/src/commonMain/kotlin/com/trackr/feature/bus/home/DashboardFavorites.kt)。`trackrPreActivateLineAnchor` 只预激活命中的来源，不消费手势，不提前导航。滑动取消要释放预激活。车辆列表走独立的 `BusSharedOriginState`，只共享车牌文字。
3. **确认点击时**，`OnDemandSharedLauncher` 对已完成 `onPlaced` 的来源可以同帧执行。未落位时等一帧再检查当前页面、线路和目标是否有效。无锚点、关闭共享元素或弱动效时直接执行有效动作。保留无障碍点击路径。
4. **打断时**，新动作取消旧等待，离开组合释放来源。连续点击、车辆消失、返回和切换其他入口都不能让旧请求再次导航。详见[动效规范](motion.md)。

<a id="verify"></a>
## 8. 验收与复测

### 先证明行为没变

按改动范围从[测试指南](testing.md)选择任务。用 Fake 仓库，轮询 ViewModel 传 `enableAutoPolling = false`。测试同站两轮更新、切站、快速返回和目标消失。动画测试暂停时钟，检查起点、中间帧和终点，不能只看最后一帧。

| 参考测试 | 可复用的断言 |
|---|---|
| [LineLayoutIsolationTest](../feature/line/src/androidHostTest/kotlin/com/trackr/ui/screens/linedetail/LineLayoutIsolationTest.kt) | 主卡折叠时轨道高度不变。两套车辆列表在 360 dp 限高、24 辆车时仍能选中正确车辆 |
| [HorizontalRouteRailUiTest](../feature/line/src/androidHostTest/kotlin/com/trackr/ui/components/HorizontalRouteRailUiTest.kt) | 屏外站点滚入后出现，大字体下选中站和条件标签滚出时高度稳定 |
| [TrackrSharedElementsTest](../core/ui/src/androidHostTest/kotlin/com/trackr/ui/motion/TrackrSharedElementsTest.kt) | 共享来源消歧、快速切车时隔离状态、取消与离开组合清理 |

### 再确认减少了哪些工作

Android Debug 和 benchmarkRelease 开启[布局追踪](../core/ui/src/commonMain/kotlin/com/trackr/ui/perf/TrackrLayoutTrace.kt)，正式 release 默认不加追踪节点。在 Perfetto 中搜索 `TrackrLayout:`，按同一动作区间比较次数和耗时。

- `M` 是普通测量，`L` 是 Lookahead 预测量。后缀 `C` 表示首次测量或约束变化，`=` 表示约束与上一次相同。相同约束下内容也可能变了，不能直接判为浪费。
- `P` 是放置。例如折叠主卡时对照 `horizontal_route_rail` 的 P 与 M。位置变化符合预期，若 M 持续出现 C，先查父级传下来的约束。首页查 `bus_home_grid`，车辆切换查 `bus_list_dashboard` 和 `bus_follow_dashboard`。
- 这些切片只描述布局。还要结合帧时间线、主线程和绘制耗时定位慢帧。新增埋点用稳定标签，不拼车辆 ID 或时间戳。

### 最后比较真机帧耗时

快速对照按[真机脚本](motion.md#6-真机动效回归脚本)执行。发布前在准备好数据的 Android 测试机上运行相应 Macrobenchmark，把示例线路替换为首页可找到、有在途车辆的收藏线路。

```sh
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.trackr.baselineprofile.ScrollBenchmark

./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.trackr.baselineprofile.LineDetailBenchmark \
  -Pandroid.testInstrumentationRunnerArguments.lineName=示例线路
```

[旅程脚本](../baselineprofile/src/main/java/com/trackr/baselineprofile/Journeys.kt)分别测量首页纵向滚动、切换页签、打开线路详情和单车跟随。每轮都要到达对应的起点和终点，滚动还要收到目标应用的纵向滚动事件。首页不可滚、找不到线路或没有车辆时，对应基准会报错，该轮不能作为性能样本。只有生成 Baseline Profile 时允许跳过缺少样本的可选操作。按相同编译模式比较改动前后，分开报告 `CompilationMode.None` 与带 Baseline Profile 的 `Partial`，查看 `frameDurationCpuMs` 和设备支持时的 `frameOverrunMs`。iOS 用 Instruments 复测同一手势。编译、链接和 UI 测试都不能证明真机更流畅。

### 提交前自检

- [ ] 写清触发动作、预期更新区域和应保持稳定的区域。确认缓存键随主题、字号和数据正确失效。
- [ ] 检查空数据、长列表、重复 ID、轮询与动画相遇、快速取消。按改动覆盖 Classic、Bento、混搭、长辈版与弱动效。
- [ ] 核对信息量、动画效果、点击命中和返回路径。记录执行过的测试与未覆盖项。
- [ ] 报告性能收益时附前后提交、设备与系统、刷新率、构建与编译模式、主题、车站和车辆数量、缓存状态、预热与轮数、帧数和分位数。只验证了代码路径时，说明减少了哪项工作，把真机收益标为待测。
