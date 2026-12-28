# 高德 SDK 接入与排障

路线规划页的地图和公交算路依赖高德。本文说明**项目里怎么用**，以及**自己构建时怎么配 Key**。以下都是 Android 的做法；iOS 另有独立的 iOS Key 槽和配置方式，见 [iOS 启动工程](ios.md#本机-key-与签名)。

## 用到了哪些能力

| 能力 | 实现 | 使用哪个 Key |
| :--- | :--- | :--- |
| 平面地图渲染：方案折线、起终点与周边公交站标记、定位蓝点、夜间样式 | `TextureMapView` + `AMap` | Android 平台 Key |
| 地点输入提示（起点 / 终点联想） | `Inputtips`（search SDK） | Android 平台 Key |
| 周边公交站搜索 | `PoiSearchV2` / `searchNearbyBusStops`（search SDK） | Android 平台 Key |
| 公交算路（换乘方案、步行段、票价） | `RouteSearch`（search SDK） | Android 平台 Key |
| 算路兜底 | `restapi.amap.com` 的公交路径规划接口 | Web 服务 Key |
| 定位 | 系统 `LocationManager`（不用高德定位取点） | 不需要 |

依赖只有一个一体化包，地图、定位、搜索都在里面：

```kotlin
amap-search = { group = "com.amap.api", name = "3dmap-location-search", version = "11.3.100_loc11.3.101_sea9.8.1" }
```

它只在 `:feature:route` 的 `androidMain`（以及 `:androidApp` 的构建配置）出现，`commonMain` 和其他模块不引用高德类。选 `11.2.100` 以上是因为从这个版本起 `.so` 按 16 KB 页对齐；低于它的版本在 16 KB 页大小的新设备上会加载失败。

## 两类 Key 严格分开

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

## 配置 Key

**方式一：应用内填写（推荐给使用者）**

打开「我的 → 高德 Key」，分别填 Android 平台 Key 和 Web 服务 Key，保存后立即生效，不需要重新编译。首次使用会先弹高德隐私说明，同意后才初始化 SDK。

**方式二：构建时注入（推荐给自建打包）**

在 `local.properties`（已被 Git 忽略）里写：

```properties
# Android 平台 Key，绑定包名 + SHA-1（debug / release 包名不同，推荐分开配置）
AMAP_ANDROID_KEY_DEBUG=调试版 Android 平台 Key
AMAP_ANDROID_KEY_RELEASE=发布版 Android 平台 Key
# 或通用兜底
AMAP_ANDROID_KEY=你的 Android 平台 Key
# Web 服务 Key，只用于算路兜底，可选
AMAP_WEB_KEY=你的 Web 服务 Key
```

也可以用同名环境变量。构建时注入的 Android Key 会同时写进 `BuildConfig.AMAP_ANDROID_KEY` 和 Manifest 的 `com.amap.api.v2.apikey` 元数据。查看注入状态：

```bash
./gradlew amapKeyStatus
```

输出会列出 `AMAP_ANDROID_KEY`、`AMAP_ANDROID_KEY_DEBUG`、`AMAP_ANDROID_KEY_RELEASE`、`AMAP_WEB_KEY` 的配置状态、debug 与 release 包名，并提示由于两者包名不同，需分别配置匹配包名和签名 SHA-1 的 Android Key。

**注册 Key 时填什么**

- 包名：release 为 `com.github.u5151561.trackr`，debug 为 `com.github.u5151561.trackr.debug`。
- SHA-1：在「我的 → 高德 Key」可以直接复制当前安装包的包名和签名 SHA-1（地图加载失败或超时时，路线规划页的「诊断信息」弹窗也提供复制）。GitHub Release 分发的 APK 使用固定签名（自 `v0.2.1` 起新签名 SHA-1 为 `73:75:16:08:9B:D4:5A:4A:14:A6:87:35:0B:A3:21:FD:D7:75:89:6A`），所有使用官方包的人共用同一组包名 + SHA-1；自行从源码编译时签名不同，需按自己构建的 SHA-1 注册对应的 Key。

## 初始化顺序

顺序错了地图会一直黑屏或空白，所以代码里固定成这条链：

1. `TrackrApp` 启动时把 `BuildConfig` 里的 Key 交给 `MapSdkInitializer`。
2. 用户同意隐私说明后，`MapsInitializer.updatePrivacyShow/updatePrivacyAgree`、`ServiceSettings`、`AMapLocationClient` 一起完成合规声明。
3. `MapsInitializer.setApiKey`、`ServiceSettings.setApiKey`、`AMapLocationClient.setApiKey` 注入同一个 Android Key。
4. 之后才允许创建 `TextureMapView`；`AmapMapSession` 会等容器挂到窗口并完成一帧布局后再 `onCreate`。
5. 运行期换 Key 会销毁并重建地图实例，因为 SDK 只在创建时读一次 Key。

## 地图实例的生命周期

路线页挂在 Navigation 3 的 entry 上，切走页签时 composable 会被销毁。如果地图跟着销毁，每次切回来都要重新初始化 GL、重新拉瓦片，相机位置也会丢。

`AmapMapSession` 用一个 Activity 级的容器托管 `TextureMapView`：

- 切走页签：只把容器从窗口摘下（`onPause`），地图实例、瓦片缓存、相机位置保留；
- 切回来：同一个实例重新挂上（`onResume`）；
- 按 Home 或锁屏：暂停定位与渲染，回前台再恢复；
- Activity 真正销毁时才 `onDestroy`。

取景和坐标：

- 业务层统一存 WGS-84；交给高德前转成 GCJ-02（`CoordTransform`），否则会偏 300～600 米。
- 有方案时优先按当前选中方案取景（选中方案无可用点时退回全部方案），并为底部面板留出内边距；只有一个点或所有点重合时用 16 级街道缩放。
- 没有定位时用当前城市中心兜底，城市中心同样先转 GCJ-02。

## 算路与兜底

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

## 常见问题

- **地图一片空白**：先点「诊断信息」核对包名、SHA-1、Key 来源；再确认填的是 Android 平台 Key，不是 Web 服务 Key。
- **算路提示额度不足**：Web 服务 Key 的个人开发者配额较低（约 3 QPS），把应用内配置换成自己的 Key。
- **自己编译后地图不出图**：debug（`com.github.u5151561.trackr.debug`）与 release（`com.github.u5151561.trackr`）包名和签名都不同，需要为 debug 单独注册一个 Android Key，并配到 `AMAP_ANDROID_KEY_DEBUG` 或应用内填写。
- **16 KB 页设备上地图加载失败**：确认依赖是 `11.2.100` 及以上。
