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

追客（Trackr）是一款无开屏广告、无信息流的实时公交到站追踪应用，以 Android 为主，iOS 复用同一套 Compose Multiplatform 页面（见 [iOS 启动工程](docs/ios.md)）。基于 **Material Design 3 Expressive** 设计与 **MAD 分层架构**。

> **发布说明**：GitHub Release 提供 Android 安装包（`arm64-v8a` / `armeabi-v7a`，不含内置数据源与高德 Key）。自 `v0.2.1` 起更换全新签名，从 `v0.1.x` 迁移请先卸载旧版本再安装。

---

## 📸 界面预览

| 公交首页 | 线路详情 | 在途车辆 | 站点详情 |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/01_home_screen_light.png" width="220" alt="公交首页" /> | <img src="screenshots/02_line_detail_horizontal.png" width="220" alt="线路详情" /> | <img src="screenshots/04_fleet_radar_bus_list.png" width="220" alt="在途车辆" /> | <img src="screenshots/05_stop_detail_hub.png" width="220" alt="站点详情" /> |

> 全部 11 张截图（含深色模式、搜索、「我的」、「关于」页）见 [截图物料库](screenshots/index.html)。

---

## ✨ 主要功能

- **首页与收藏**：首屏展示追踪倒计时、附近站点和统一收藏列表（线路、站点、换乘路线混排，支持分组与颜色）；附带乘车码悬浮按钮与城市切换。
- **线路与站点**：横/竖排走向条展示途经车辆，支持换向、时刻表、追单车（下车提醒）与站台切换；混合线路列表的本地源可配置[按上下行分组](docs/rule-schema-v1.md#41-站点双向切换)。
- **一起等与定时提醒**：在站点页勾选多条线路一起等，到站确认「上了哪辆」；提供独立的「定时」页签管理定时提醒，支持上车自动结束与下车衔接下一程。
- **路线规划与自定义路线**：基于高德公交算路展示换乘方案与地图折线（无地图 Key 时仅隐藏地图区域），并支持手动创建 / 编辑多段路线、从站点页跳转外部地图导航及直接追踪其中一程。
- **搜索与通知**：支持拼音与汉字模糊搜索、常驻进度与到站提醒通知、Glance 桌面微件，并适配 Android 16 实时更新通知、小米焦点通知与 OPPO 流体云。
- **长辈版、主题与备份**：提供单列大字号长辈版（适配 2× 字体放大），支持浅色 / 深色、多套视觉主题与大粒度外观覆写（`UxProfile`）、自定义配色库与 JSON 导入导出，以及完整的数据备份与恢复。

---

## 🔌 接入数据源

Trackr **不内置、不提供任何实时公交数据源**。首次使用请在「我的 → 数据源」中任选其一：

1. **本地 JSON 规则（无需自建服务）**：导入 `.json` 文件或粘贴规则 JSON（见 [Schema v1 规范](docs/rule-schema-v1.md)）。纯声明式字段映射，不执行脚本，强制仅 HTTPS、域名白名单、导入确认、禁重定向与内网拦截。
2. **标准协议服务（v1）**：部署实现了 [Trackr 数据源协议](docs/provider-api.md) 的 HTTPS 服务，填写服务地址及可选 Bearer 令牌。

保存后首页立即按新数据源重新加载；数据来源与授权合规由使用者 / 部署者自行负责。

---

## 🔑 高德地图 Key

路线规划与地图需自备高德 Key（**Android 平台 Key** 与可选的 **Web 服务 Key** 严格分开、互不通用；两者都未配置时仅隐藏底栏「路线」页签）：

- **应用内填写**：在「我的 → 高德 Key」中填写，保存即生效。
- **构建时注入**：在 `local.properties`（或同名环境变量）中配置 `AMAP_ANDROID_KEY`（或分包名的 `AMAP_ANDROID_KEY_DEBUG` / `AMAP_ANDROID_KEY_RELEASE`）与 `AMAP_WEB_KEY`。
- **官方包信息**：包名 `com.github.u5151561.trackr`，`v0.2.1+` 签名 SHA-1 为 `73:75:16:08:9B:D4:5A:4A:14:A6:87:35:0B:A3:21:FD:D7:75:89:6A`（自编译请按自身签名注册）。

初始化顺序、生命周期、降级规则与常见问题见 [高德 SDK 接入与排障](docs/amap.md)；iOS 配置见 [iOS 启动工程](docs/ios.md#本机-key-与签名)。

---

## 🚀 构建与运行

环境要求：JDK 21 · Android Studio（支持 AGP 9.5） · Android 8.0+（`minSdk 26` / `targetSdk 36` / `compileSdk 37`）。

```bash
# 全量单元测试（无需真机）
./gradlew test

# 编译并安装 Debug
./gradlew :androidApp:installDebug

# 构建 Release APK（按 arm64-v8a / armeabi-v7a 分别输出至 androidApp/build/outputs/apk/release/）
./gradlew :androidApp:assembleRelease
```

Release 发布通过 `.github/workflows/release-apk.yml` 自动构建签名并上传。iOS 端先执行 `pod install --project-directory=iosApp`，再打开 `iosApp/Trackr.xcworkspace` 选择 `Trackr` scheme 构建，详见 [docs/ios.md](docs/ios.md)。

---

## 📚 架构与文档

- **技术栈**：Kotlin 2.4、Coroutines/Flow、Compose Multiplatform 1.12、Material 3 Expressive、Navigation 3、Koin 4.2、Ktor 3.6、Room 2.8、DataStore、Glance 1.2、AGP 9.5 / Gradle 9.8。
- **模块划分**：`:androidApp`（Android 壳与追踪服务）、`:composeApp`（根页面与 iOS 宿主桥接）、`:core:*`（设计系统、模型、领域、网络、数据、存储、导航、通用组件、测试工具）、`:feature:*`（bus / search / stop / line / route / favorites / me）、`:baselineprofile`（Baseline Profile 生成器与 Macrobenchmark）、`iosApp/`（Xcode 宿主）。工程约定见 [AGENTS.md](AGENTS.md)。

| 文档 | 内容 |
| :--- | :--- |
| [rule-schema-v1.md](docs/rule-schema-v1.md) | 本地 JSON 规则规范与安全护栏 |
| [provider-api.md](docs/provider-api.md) | Trackr 标准数据源协议（v1） |
| [amap.md](docs/amap.md) | 高德 SDK 接入、生命周期与排障 |
| [ios.md](docs/ios.md) | iOS 启动工程与打包说明 |
| [testing.md](docs/testing.md) | 测试策略与常用命令 |
| [theming.md](docs/theming.md) | 多主题规范与设计令牌 |

---

## ⚠️ 免责声明

项目仅用于学习与技术交流。Trackr 不内置、不提供任何实时公交数据，也不包含针对特定第三方服务的接入代码；请确保所接入的数据源已获得授权并遵守相关服务条款。

## 📄 许可证

本项目采用 [MIT License](LICENSE)。

## 🌐 友情链接

- [LINUX DO](https://linux.do/) —— 真诚分享、友好讨论的技术社区，本项目的交流与反馈也发布于此。
