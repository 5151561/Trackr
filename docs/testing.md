# 测试策略与指南

主题改动先运行 `./gradlew checkThemeContracts`，全量测试后运行 `python3 tests/theme-contracts/check.py --results`。参见[组件边界和反例](theming.md)。

本项目测试涵盖核心算法、ViewModel 业务逻辑、Navigation 3 路由、Compose 界面行为与 JaCoCo 代码覆盖率。

---

## Android Debug 快速导入本地源

首次使用先安装包含调试入口的包（`./gradlew :androidApp:installDebug`），后续修改 JSON 只需重新执行导入命令。以下命令任选一条。

```bash
./scripts/import-rule.sh chelaile
./scripts/import-rule.sh mygolbs
./scripts/import-rule.sh -s emulator-5554 /path/to/rule.json
```

短名对应项目根目录下的 `local-rules/<短名>.json`。也可通过 `ANDROID_SERIAL` 选择设备。需要 adb，应用无需停留在导入页面。

**仅导入可信规则。** 执行命令即确认规则访问的域名和定位权限范围，系统定位授权仍由 Android 管理。命令通过 `run-as` 写入 Debug 私有缓存，经应用校验后立即启用并按原流程匹配城市。成功时输出规则名称及域名，失败返回非零退出码。相同摘要复用已有令牌，内容变更后按新规则保存，规则库已满时请先在「我的 → 数据源」清理旧版本。

Release 包不包含该广播入口。只需检查映射且不想切换设备数据源时，用[离线规则检查](rule-schema-v1.md#6-规则检查)。

## 1. 测试架构概览

- 单元测试框架：JUnit 4 (`junit:junit:4.13.2`), `kotlinx-coroutines-test:1.10.2`
- 无头环境与平台测试：Robolectric (`org.robolectric:robolectric:4.14.1`)，使用预置 `android-all-14-robolectric-10818077` 离线桩
- Compose UI 测试：`androidx.compose.ui:ui-test-junit4`, `androidx.compose.ui:ui-test-manifest`
- 协程与数据流测试：`MainDispatcherRule` (基于 `StandardTestDispatcher` 与 `Dispatchers.setMain`), `Turbine`
- 代码覆盖率：JaCoCo Gradle Plugin (`jacocoTestReport`)

---

## 2. 内存隔离机制（Fake 仓库）

单元测试不发起真实网络请求，也不依赖本地存储。功能模块的 ViewModel 测试直接用 `:core:testing` 里按接口拆开的 Fake（`FakeSettingsRepository`、`FakeFavoritesRepository`、`FakeRealtimeRepository`、`FakeSearchHistoryRepository`、`FakeLocationRepository`、`FakeAmapKeyRepository`）。`:androidApp` 里还拿合并接口 `ITransitRepository` 的代码（追踪服务、接收器、导航测试）用 `FakeTransitRepository`（位于 `androidApp/src/test/java/com/trackr/data/repository/FakeTransitRepository.kt`），它把上面几个 Fake 合在一起。

支持配置以下模拟响应：
- `supportedCitiesResult`：城市列表
- `stopDetailResult`：站点详情与多站台途经线路
- `lineDetailResult`：线路在途公交与反向线路
- `searchResult`：线路与站点混合搜索
- `favorites`：收藏夹变更

### 协程后台轮询参数化

为避免 ViewModel 中 `while(isActive) { delay(...) }` 轮询导致协程测试调度器死循环，所有带后台轮询的 ViewModel 均提供 `enableAutoPolling: Boolean = true` 构造参数：
- 生产环境：使用默认值 `true`，按各自的周期轮询（首页 3 秒，见各 ViewModel 的常量）。
- 测试环境：传入 `enableAutoPolling = false`，通过 `testScheduler.runCurrent()` 或 `testScheduler.advanceTimeBy(ms)` 控制执行时序。

---

## 3. 测试范围与目录

默认运行 `./gradlew test`，各模块的实际用例数及耗时见 `build/reports/tests/`。默认保留布局、交互和像素断言，跳过只生成宣传图的用例，也不写出长辈版和路线页的预览 PNG。

按需生成截图时运行 `./gradlew test -PrecordScreenshots=true --rerun-tasks`。只需要宣传图时运行 `./gradlew :androidApp:testDebugUnitTest --tests "com.trackr.ui.ScreenshotGeneratorTest" -PrecordScreenshots=true --rerun`。图片位于对应模块的 `build/screenshots/` 下。

另有只在 iOS 模拟器上跑的 `:core:datastore` `IosPrivateDirectoryTest`（`src/iosTest`：`private/` 目录的备份排除标记在原子替换和重开后还在），不在默认任务中。

KMP 模块的 `test` 由约定插件 `trackr.kmp.library` 补上，只跑 Android 主机测试（`testAndroidHostTest`）；iOS 另跑 `./gradlew :core:domain:iosSimulatorArm64Test`（`:core:network`、`:core:data` 同理，需要 Xcode 和 iOS 模拟器运行时），`:core:database` 的 DAO 测试同样在 iOS 模拟器上跑（`./gradlew :core:database:iosSimulatorArm64Test`，用 BundledSQLiteDriver），设计系统只做编译检查 `./gradlew :core:designsystem:compileKotlinIosSimulatorArm64`，导航做编译检查加测试链接 `./gradlew :core:navigation:linkDebugTestIosSimulatorArm64`。各 `:feature:*`、`:composeApp`、`:core:ui` 在 iOS 上也只做这两步：`./gradlew :feature:bus:compileKotlinIosSimulatorArm64`、`./gradlew :feature:bus:linkDebugTestIosSimulatorArm64`（其他模块换模块名）。

页面和 ViewModel 位于 `:feature:*`、`:composeApp`、`:core:ui`，对应测试也在各模块内：

- ViewModel 测试放各模块的 `src/commonTest`，用 `kotlin.test`。`commonTest` 里没有 JUnit 的 `MainDispatcherRule`，改用 `:core:testing` 的 `MainDispatcherHolder`：`@BeforeTest` 调 `install()`、`@AfterTest` 调 `reset()`，用例写 `runTest(main.dispatcher)`，`viewModelScope` 里的 `delay` 才受 `advanceTimeBy` 控制。
- 这些测试看不到 `:androidApp`，Fake 都在 `:core:testing`：`FeatureTestSupport.kt`（`FakeUserLocationStore`、`MainDispatcherHolder`）、`RouteGroupFakes.kt`（`InMemoryFavoritesStore`、`InMemoryRouteGroupRepository`（转调真实的 `DefaultFavoritesRepository`）、`FakeAmapRouteGateway`、`FakeLocalMigrationFlags`）、`SearchFakes.kt`（`RecordingSearchRealtimeRepository`：记下每次搜索，可让搜索挂起）、`FakeScheduledReminderRepository`。
- Compose UI 测试和高德 SDK 测试放 `src/androidHostTest`，跑 Robolectric。新模块的 Robolectric 配置在各自 `src/androidHostTest/resources/robolectric.properties`（`sdk=34`）。
- 单跑某个模块：`./gradlew :feature:route:testAndroidHostTest`（其他模块同理）。

Koin 由 `TrackrApp.onCreate` 启动，Robolectric 用例里每个用例都会重新启动一次。通知、提醒用 Koin 里的 `LiveProgressNotifier`、`ArrivalAlertNotifier` 实例（Robolectric 用例里 `GlobalContext.get().get()`），纯函数和常量在 `ReminderAlarmScheduler`、`AmapKeyStorage` 的伴生对象里。要换掉某个依赖（如定位、实时数据、`TrackingController`）时，在用例里 `loadKoinModules(module { single<接口> { fake } })` 覆盖，下一个用例重启 Koin 后自动恢复。

追踪会话列表由 `:core:data` 的 `TrackingRepository` 统一管理。ViewModel 测试用真实的 `DefaultTrackingRepository(InMemoryTrackingSessionStore(), scope)` 加 `FakeTrackingController(repository)`（命令转给仓库，不启动服务）；要造某个追踪状态时 `start` 一个目标后用 `update(generation) { it.copy(state = ...) }` 改。

`TrackrApp.onCreate` 会打开本地存储（`StorageBackend`：默认 Room + DataStore，并把旧 SharedPreferences 导入一次）。带 `TrackrApp` 的 Robolectric 用例因此用的是新存储；要测旧存储，直接 new 仓库的旧构造函数（`RouteGroupRepository(context)`、`ScheduledReminderRepository(context)`），要单独测存储本身，用 `@Config(application = Application::class)` 不启动 `TrackrApp`（同一进程里同一个 DataStore 文件只能开一个）。

### 按风险选择测试

| 场景 | 重点验证 | 代表测试 |
| --- | --- | --- |
| 公交首页与搜索 | 切城后旧请求不能覆盖新结果、定位失败后的操作、取消过时搜索、恢复输入 | `BusHomeViewModelTest`、`SearchViewModelTest`、`TrackrAppNavigationTest` |
| 站点与线路 | 上下行和同名站选择、换向时丢弃旧结果、指定车辆、一起等和上车确认 | `LineDetailViewModelTest`、`StopDetailViewModelTest`、`ChooseBoardedBusTest` |
| 追踪与提醒 | 到站去重、误判上车、换乘、并行会话隔离、进程重建、定时结束和通知隐私 | `TrackingEngineTest`、`TrackingRepositoryTest`、`BusTrackingServiceTest`、`ScheduledReminderReceiverTest` |
| 路线与收藏 | 路线编辑期间的并发请求、保存返程、跨类型排序、分组删除与恢复 | `RouteEditViewModelTest`、`RoutePlanViewModelTest`、`FavoritesRepositoryTest` |
| 数据源 | 导入确认、地址限制、定位授权、响应映射、切换数据源后缓存隔离 | `RuleValidatorTest`、`RuleGuardDnsTest`、`RuleImportViewModelTest`、`RealtimeRepositorySourceGenerationTest` |
| 数据安全 | 旧库升级、旧偏好导入、备份恢复失败处理、密钥与会话备份排除 | `TrackrDatabaseMigrationTest`、`LegacyLibraryMigrationTest`、`TrackrBackupServiceTest`、`BackupRulesTest` |
| 界面与导航 | 多栈恢复、主题切换、动效取消、长辈版 2 倍字号的裁切和触控区域 | `NavigationStateRestorationTest`、`ThemeSwitchNavigationTest`、`ThemeTransitionHostTest`、`ElderBusHomeScreenTest` |

新增测试时，先确定哪一种错误会让它失败。纯规则在所属模块验证，页面测试集中检查用户操作、布局约束和跨层交互。同一操作的请求参数和最终状态可以在一次执行中断言。修复回归时保留能复现问题的最小场景，注明触发条件或关联 issue。

Android 应用测试在 `androidApp/src/test` 和 `androidApp/src/testDebug`。各模块实际运行的测试及失败详情以 Gradle 报告为准。

---

## 4. 常用测试执行命令

### 运行全量测试

```bash
./gradlew test
```

### 运行特定 ViewModel 测试

```bash
./gradlew :feature:line:testAndroidHostTest --tests "com.trackr.ui.screens.linedetail.LineDetailViewModelTest"
./gradlew :feature:bus:testAndroidHostTest --tests "com.trackr.feature.bus.home.BusHomeViewModelTest"
```

### 运行 Compose UI 测试

```bash
./gradlew :feature:line:testAndroidHostTest --tests "com.trackr.ui.components.ExpressiveRouteRailUiTest"
./gradlew :androidApp:testDebugUnitTest --tests "com.trackr.TrackrAppNavigationTest"
```

### 功能模块的 iOS 检查

```bash
./gradlew :feature:bus:compileKotlinIosSimulatorArm64
./gradlew :feature:bus:linkDebugTestIosSimulatorArm64
```

### 生成 JaCoCo 代码覆盖率报告

```bash
./gradlew jacocoTestReport
```

报告输出路径：
- JaCoCo HTML：`androidApp/build/reports/jacoco/jacocoTestReport/html/index.html`
- 单元测试 HTML：`androidApp/build/reports/tests/testDebugUnitTest/index.html`
