<div align="center">

<img src="androidApp/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="76" height="76" alt="追客 Logo" />

# 追客 · Trackr

<p align="center">
  <strong>Android 实时公交到站追踪</strong>
</p>

<p align="center">
  <a href="https://github.com/5151561/Trackr/releases/latest">
    <img src="https://img.shields.io/github/v/release/5151561/Trackr?label=Release&color=006874&logo=github&style=flat" alt="Release" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android" />
  </a>
  <a href="https://kotlinlang.org">
    <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin" />
  </a>
  <a href="https://www.jetbrains.com/compose-multiplatform/">
    <img src="https://img.shields.io/badge/Compose%20Multiplatform-1.12-4285F4?style=flat&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-E91E63?style=flat" alt="License" />
  </a>
</p>

</div>

---

## 📸 界面预览

| 公交首页 | 线路详情 | 在途车辆 | 站点详情 |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/01_home_screen_light.png" width="220" alt="公交首页" /><br/>公交首页 | <img src="screenshots/02_line_detail_horizontal.png" width="220" alt="线路详情" /><br/>线路详情 | <img src="screenshots/04_fleet_radar_bus_list.png" width="220" alt="在途车辆" /><br/>在途车辆 | <img src="screenshots/05_stop_detail_hub.png" width="220" alt="站点详情" /><br/>站点详情 |
| <img src="screenshots/06_search_screen.png" width="220" alt="搜索" /><br/>搜索 | <img src="screenshots/09_more_screen_light.png" width="220" alt="我的" /><br/>我的 | <img src="screenshots/08_home_screen_dark.png" width="220" alt="深色首页" /><br/>深色首页 | <img src="screenshots/07_line_detail_dark.png" width="220" alt="深色线路" /><br/>深色线路 |

> 全部 11 张截图（含「关于」页和深色版本）见 [截图物料库](screenshots/index.html)。截图由 Robolectric 在 JVM 上按 412 × 915 dp 渲染，不依赖真机。

---

## 📖 项目简介

追客（Trackr / BusOnRoad）是一款实时公交到站追踪应用，以 Android 为主，iOS 版复用同一套页面（见 [iOS 启动工程](docs/ios.md)）。它把「下一班还有几分钟」放在第一屏，围绕公交、线路、站点和换乘路线组织信息，没有开屏广告，也没有信息流。

应用基于 **Material Design 3 Expressive** 设计，采用 **MAD 分层架构 + Kotlin Multiplatform**：业务页面、状态和 UI 在 `commonMain`，Android / iOS 的平台能力经接口注入。**Trackr 不内置、不提供任何实时公交数据源**：使用前需要在「我的 → 数据源」中导入本地声明式 JSON 规则（见 [本地 JSON 规则规范](docs/rule-schema-v1.md)），或接入你自己部署的、实现了 [Trackr 数据源协议](docs/provider-api.md) 的服务。

> **发布说明**：GitHub Release 提供 Android 预编译安装包（`arm64-v8a` / `armeabi-v7a`），安装包**不含任何内置数据源和高德 Key**，首次使用请按下方说明配置数据源；iOS 端请按 [iOS 启动工程](docs/ios.md) 本地使用 Xcode 构建。
>
> **签名变更说明**：自 `v0.2.1` 起，官方 Release 安装包已更换为全新签名，用于防止 `v0.1.x` 旧版本用户直接覆盖安装导致的数据源与数据格式冲突。从 `v0.1.x` 迁移请先卸载旧版本再全新安装；后续 `v0.2.x` 及以上版本可正常覆盖升级。

---

## 🔌 接入数据源

Trackr 只负责展示与追踪，**不附带任何数据源**。首次使用时，在 App「我的 → 数据源」中任选以下两种方式之一：

1. **本地 JSON 规则（无需自建服务器）**：切换到「本地规则」，导入 `.json` 规则文件或粘贴规则 JSON（协议见 [本地 JSON 规则规范 Schema v1](docs/rule-schema-v1.md)），由客户端直接请求 HTTPS 接口并完成字段映射。引擎不执行任何脚本，强制执行仅 HTTPS、静态域名白名单、导入二次确认与定位隐私审计、禁重定向、内网地址拦截等安全护栏。
2. **标准协议服务（v1）**：部署一个实现了 [Trackr 数据源协议](docs/provider-api.md) 的 HTTPS 服务（简单 HTTP + JSON，任意语言均可实现），填写服务地址及可选访问令牌（以 `Authorization: Bearer` 发送）。

保存后首页会立即按新数据源重新加载城市、附近站和收藏。数据源的数据从哪里来、是否获得授权，由使用者 / 部署者自行负责。

---

## ✨ 功能

### 公交首页

- **追踪卡片**：正在追踪的线路显示下一班倒计时、剩余站数和「结束」入口，切换页面不丢状态。
- **收藏**：线路、整个站点、换乘路线都能收藏，排在同一个列表里；按上车站展示到站时间，支持排序、分组（可设颜色）和编辑。
- **附近站点**：按距离列出周边站点，直接展开多条线路的到站信息。
- **乘车码**：悬浮按钮一键打开，跟随底部页签收起 / 展开移动。
- **城市切换**：首页标题点开城市列表，切换城市后收藏按城市分开显示。

### 线路与站点

- **线路详情**：横排或竖排走向条，标出每个站的站序、途经车辆和当前候车站；支持换向、时刻表、收藏和开始追踪，也可以只追某一辆车到指定站（下车提醒）。
- **一起等多条线路**：在站点详情里勾选任意条线路一起等，等车阶段只发一次站点请求；车到站后可以确认「上了哪辆」，支持定时提醒、上车自动结束以及下车后自动衔接下一程追踪。
- **到站前提醒**：支持单线路、一起等与多程路线创建定时提醒，到点自动开始追踪，快到站时发通知。
- **站点详情**：支持切换站台、收藏默认方向、查看地铁换乘标签和途经线路到站信息。仅提供混合线路列表的本地源可配置[按上下行分组](docs/rule-schema-v1.md#41-站点双向切换)。

### 路线规划

- 输入起点和终点，用高德公交算路给出换乘方案，按「最快 / 少换乘 / 少走路」标注。
- 地图上画出每段步行与公交折线；没有地图 Key 时只显示方案卡片，不影响算路。
- 方案可存成一条收藏路线，也可以直接开始追踪其中一程。

### 搜索与其他

- **搜索**：拼音、汉字模糊匹配，线路按方向一行显示「始发 → 终点」，区分主线和区间车。
- **通知与桌面**：常驻进度通知、到站提醒通知、Glance 桌面微件；小米设备额外适配焦点通知。
- **长辈版**：单列大字号界面，没有底部页签和地图规划；系统字体放大到 2 倍文字也不被裁，按钮不小于 64 dp。
- **主题**：浅色 / 深色可跟随系统或手动选，可换配色风格和主题色；地图同步切换夜间样式。

---

## 🏗️ 工程结构

```text
:androidApp          Android 壳：Activity、追踪服务、通知、桌面微件、定位、高德 Key 存储
:composeApp          根 Composable：主题、3 个页签、长辈版单栈、NavDisplay、Koin 模块装配；iosMain 是 iOS 宿主入口和平台能力
:core:designsystem   设计系统：颜色、字体、图标、通用文案
:core:model          领域模型（纯 Kotlin）
:core:domain         领域逻辑：到站规则、追踪状态机、坐标换算
:core:network        Ktor 客户端、Trackr 数据源协议客户端、本地 JSON 规则引擎、高德 Web 接口
:core:data           仓库实现、追踪会话、收藏合并、高德 Key 各槽
:core:database       Room（trackr.db）
:core:datastore      DataStore：设置、高德 Key、追踪会话
:core:navigation     Navigation 3 的页面键与返回栈
:core:ui             多个 feature 共用的组件（乘车码、到站样式、轮询协调）
:core:testing        各仓库的 Fake，供单元测试与截图测试使用
:feature:bus         公交首页
:feature:search      搜索
:feature:stop        站点详情、一起等
:feature:line        线路详情、时刻表
:feature:route       路线规划、路线详情、高德地图
:feature:favorites   收藏编辑与分组排序
:feature:me          我的、定时提醒、高德 Key、主题设置、关于
iosApp/              Xcode 宿主（UIKit 薄壳）和 TrackrWidgets 扩展
```

约定：

- UI 走单向数据流：`ViewModel` 暴露 `StateFlow<UiState>`，页面是无状态的 `Screen(state, onEvent)`。
- 功能模块只依赖 `:core:*`，模块之间不互相依赖；跨模块组件下沉到 `:core:ui`。
- Android 专有能力（定位、签名、乘车码、焦点通知）放在 `:androidApp`，高德地图 SDK 放 `:feature:route` 的 `androidMain`；`commonMain` 只依赖接口。
- 不同功能的改动分开提交，提交信息沿用 `type(scope): 描述`。

---

## 🛠️ 技术栈

| 模块 | 方案 |
| :--- | :--- |
| 语言 | Kotlin 2.4、Coroutines、Flow |
| UI | Jetpack Compose、Compose Multiplatform 1.12、Material 3 Expressive |
| 导航 | AndroidX Navigation 3（类型安全页面键、每个页签独立返回栈） |
| 依赖注入 | Koin 4.2 |
| 网络 | Ktor 3.6（Android 用 OkHttp 引擎，iOS 用 Darwin）、Kotlinx Serialization |
| 本地存储 | Room 2.8（SQLite）、DataStore Preferences |
| 桌面微件 | Glance 1.2、WorkManager |
| 地图与算路 | Android：高德 3dmap + location + search；iOS：高德 Web 算路，真机另接 AMap3DMap |
| 构建 | Gradle 9.8、AGP 9.5、Version Catalogs、约定插件 |
| 性能 | Baseline Profile、Macrobenchmark、Compose 稳定性配置 |
| 测试 | JUnit 4、Robolectric、Turbine、Ktor MockEngine、Jacoco |

---

## 🚀 构建与运行

### 环境要求

- JDK 21
- Android Studio 最新稳定版（需支持 AGP 9.5）
- Android 8.0（API 26）及以上设备
- `compileSdk 37` / `targetSdk 36` / `minSdk 26`

### 常用命令

```bash
# 全量单元测试（验收标准，不需要真机）
./gradlew test

# 只跑某个模块 / 某个测试类
./gradlew :feature:bus:testAndroidHostTest --tests "com.trackr.feature.bus.home.BusHomeViewModelTest"

# 编译并安装 Debug
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug

# 覆盖率报告
./gradlew jacocoTestReport
```

### 构建与发布 Release 包

> GitHub Release 分发的 Android APK 不内置任何数据源和高德 Key；iOS 端暂不提供预编译 IPA，请使用 Xcode 本地构建。

```bash
./gradlew :androidApp:assembleRelease
```

按 ABI 出两个包，不合并成一个大包（高德 SDK 的原生库只支持 arm）：

| 产物 | 大小 |
| :--- | :--- |
| `androidApp/build/outputs/apk/release/androidApp-arm64-v8a-release.apk` | 约 47 MB |
| `androidApp/build/outputs/apk/release/androidApp-armeabi-v7a-release.apk` | 约 36 MB |

上传到 GitHub Release 时按 `trackr-<版本>-arm64-v8a.apk` / `trackr-<版本>-armeabi-v7a.apk` 命名，应用内更新会按设备架构自动匹配对应安装包。仓库已配置 GitHub Actions 工作流（`.github/workflows/release-apk.yml`），发布 Release 时会自动在云端编译签名并上传安装包，也支持手动 `workflow_dispatch` 触发云端构建。

iOS 端使用 Xcode 本地构建，命令和限制见 [iOS 启动工程](docs/ios.md#打包-ipa)。

### 重新生成 README 截图

```bash
./gradlew :androidApp:testDebugUnitTest --tests "com.trackr.ui.ScreenshotGeneratorTest"
```

产物在 `androidApp/build/screenshots/promo/`，复制到 `screenshots/` 即可。截图测试用 Robolectric 的 native graphics，不启动模拟器。

---

## 🔑 高德 SDK 用法

路线规划页的地图和公交算路依赖高德。这一节说明**项目里怎么用**，以及**自己构建时怎么配 Key**。以下都是 Android 的做法；iOS 另有独立的 iOS Key 槽和配置方式，见 [iOS 启动工程](docs/ios.md#本机-key-与签名)。

### 用到了哪些能力

| 能力 | 实现 | 使用哪个 Key |
| :--- | :--- | :--- |
| 平面地图渲染：方案折线、起终点标记、定位蓝点、夜间样式 | `TextureMapView` + `AMap` | Android 平台 Key |
| 地点输入提示（起点 / 终点联想） | `Inputtips`（search SDK） | Android 平台 Key |
| 公交算路（换乘方案、步行段、票价） | `RouteSearch`（search SDK） | Android 平台 Key |
| 算路兜底 | `restapi.amap.com` 的公交路径规划接口 | Web 服务 Key |
| 定位 | 系统 `LocationManager`（不用高德定位取点） | 不需要 |

依赖只有一个一体化包，地图、定位、搜索都在里面：

```kotlin
amap-search = { group = "com.amap.api", name = "3dmap-location-search", version = "11.3.100_loc11.3.101_sea9.8.1" }
```

它只在 `:feature:route` 的 `androidMain`（以及 `:androidApp` 的构建配置）出现，`commonMain` 和其他模块不引用高德类。选 `11.2.100` 以上是因为从这个版本起 `.so` 按 16 KB 页对齐；低于它的版本在 16 KB 页大小的新设备上会加载失败。

### 两类 Key 严格分开

高德的「Android 平台 Key」和「Web 服务 Key」互不通用，填反是地图空白最常见的原因。

| Key 类型 | 用途 | 是否绑定包名 |
| :--- | :--- | :--- |
| Android 平台 Key | 地图渲染、输入提示、公交算路 SDK | 是，绑定包名 + 签名 SHA-1 |
| Web 服务 Key | `restapi.amap.com` 算路兜底 | 否 |

代码里两个槽位分别存储，互不回落（`AmapKeyRepository`）。生效优先级相同：

```text
App 内「我的 → 高德 Key」填的  >  local.properties / 环境变量注入的  >  空
```

两个槽都没有时，底栏不显示「路线」页签；只有 Web 服务 Key 时页签显示，能算路但不画地图；只有 Android Key 时地图和算路都可用。

### 配置 Key

**方式一：应用内填写（推荐给使用者）**

打开「我的 → 高德 Key」，分别填 Android 平台 Key 和 Web 服务 Key，保存后立即生效，不需要重新编译。首次使用会先弹高德隐私说明，同意后才初始化 SDK。

**方式二：构建时注入（推荐给自建打包）**

在 `local.properties`（已被 Git 忽略）里写：

```properties
# Android 平台 Key，绑定包名 + SHA-1
AMAP_ANDROID_KEY=你的 Android 平台 Key
# Web 服务 Key，只用于算路兜底，可选
AMAP_WEB_KEY=你的 Web 服务 Key
```

也可以用同名环境变量。构建时注入的 Android Key 会同时写进 `BuildConfig.AMAP_ANDROID_KEY` 和 Manifest 的 `com.amap.api.v2.apikey` 元数据。查看注入状态：

```bash
./gradlew amapKeyStatus
```

输出会列出两个 Key 是否已配置、最终包名，以及「一个 Key 可同时填发布版和调试版 SHA-1」的提示。

**注册 Key 时填什么**

- 包名：`com.github.u5151561.trackr`（debug 和 release 相同）。
- SHA-1：在路线规划页点「诊断信息」可以直接复制当前安装包的包名和签名 SHA-1。GitHub Release 分发的 APK 使用固定签名（自 `v0.2.1` 起新签名 SHA-1 为 `73:75:16:08:9B:D4:5A:4A:14:A6:87:35:0B:A3:21:FD:D7:75:89:6A`），所有使用官方包的人共用同一组包名 + SHA-1；自行从源码编译时签名不同，需按自己构建的 SHA-1 注册对应的 Key。

### 初始化顺序

顺序错了地图会一直黑屏或空白，所以代码里固定成这条链：

1. `TrackrApp` 启动时把 `BuildConfig` 里的 Key 交给 `MapSdkInitializer`。
2. 用户同意隐私说明后，`MapsInitializer.updatePrivacyShow/updatePrivacyAgree`、`ServiceSettings`、`AMapLocationClient` 一起完成合规声明。
3. `MapsInitializer.setApiKey`、`ServiceSettings.setApiKey`、`AMapLocationClient.setApiKey` 注入同一个 Android Key。
4. 之后才允许创建 `TextureMapView`；`AmapMapSession` 会等容器挂到窗口并完成一帧布局后再 `onCreate`。
5. 运行期换 Key 会销毁并重建地图实例，因为 SDK 只在创建时读一次 Key。

### 地图实例的生命周期

路线页挂在 Navigation 3 的 entry 上，切走页签时 composable 会被销毁。如果地图跟着销毁，每次切回来都要重新初始化 GL、重新拉瓦片，相机位置也会丢。

`AmapMapSession` 用一个 Activity 级的容器托管 `TextureMapView`：

- 切走页签：只把容器从窗口摘下（`onPause`），地图实例、瓦片缓存、相机位置保留；
- 切回来：同一个实例重新挂上（`onResume`）；
- 按 Home 或锁屏：暂停定位与渲染，回前台再恢复；
- Activity 真正销毁时才 `onDestroy`。

取景和坐标：

- 业务层统一存 WGS-84；交给高德前转成 GCJ-02（`CoordTransform`），否则会偏 300～600 米。
- 有方案时取景包住所有方案点，并为底部面板留出内边距；只有一个点或所有点重合时用 16 级街道缩放。
- 没有定位时用当前城市中心兜底，城市中心同样先转 GCJ-02。

### 算路与兜底

`AndroidAmapRouteGateway` 的规则：

1. 先走 Android 搜索 SDK 的公交算路；成功就直接返回。
2. 只有 SDK **调用失败**（未配 Key、网络、鉴权）才回落到 Web 服务接口。
3. SDK 成功但结果为空时不再请求 Web，避免重复打接口。
4. 算路结果按「城市 + 坐标 + 15 分钟时间桶」缓存，输入提示按「城市 + 关键字」缓存。
5. 所有高德调用都要求用户已同意隐私说明。

降级行为：

| 情况 | 界面表现 |
| :--- | :--- |
| 两个 Key 都没有 | 底栏不显示「路线」页签，其他功能不受影响 |
| 只有 Web 服务 Key | 路线页可算路，不显示地图区域 |
| Android Key 无效 / 未绑定当前签名 | 地图区显示失败原因和「重试」，算路仍可回落 Web |
| 15 秒内底图没画出来 | 浮层提示检查包名、SHA-1，或是否把 Web Key 当成了地图 Key |
| 设备是 x86 / x86_64 模拟器 | 原生库缺失，地图不可用；请用真机或 arm 模拟器 |

### 常见问题

- **地图一片空白**：先点「诊断信息」核对包名、SHA-1、Key 来源；再确认填的是 Android 平台 Key，不是 Web 服务 Key。
- **算路提示额度不足**：Web 服务 Key 的个人开发者配额较低（约 3 QPS），把应用内配置换成自己的 Key。
- **自己编译后地图不出图**：debug 签名和发布签名不同，需要把当前构建的 SHA-1 也加进同一个 Key，或单独注册。
- **16 KB 页设备上地图加载失败**：确认依赖是 `11.2.100` 及以上。

---

## iOS 开发

已提供复用现有 CMP 页面的 Xcode 宿主，打开 `iosApp/Trackr.xcodeproj` 的 Trackr scheme 即可构建。模拟器运行、存储说明和当前能力范围见 [iOS 启动工程](docs/ios.md)。

---

## ⚠️ 免责声明

项目仅用于学习与技术交流。Trackr 本身不内置、不提供任何实时公交数据，也不包含针对任何特定第三方服务的接入代码；接入的数据源由用户自行部署并负责，请确保你有权使用相应数据，并遵守数据提供方的服务条款。

---

## 📄 许可证

本项目采用 [MIT License](LICENSE)。

---

## 🌐 友情链接

- [LINUX DO](https://linux.do/) —— 真诚分享、友好讨论的技术社区，本项目的交流与反馈也发布于此。
