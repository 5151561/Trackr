# 多主题架构与扩展规范（ThemePack + UxProfile）

本指南约束 Trackr 中**视觉主题**与**组件交互形态**的扩展方式。所有新增主题、改造组件样式或调整主题设置页的变更，都必须遵守本规范。开始实现前，按[性能实践指南](performance.md#theme)检查布局复用、样式缓存和状态边界。

### 组件边界与持久化

- “应用整套预设”切换 `base_style` 并清除外观覆写，动效偏好保持。只换 `palette` 影响 M3 和公交语义色以及是否应用已保存的自定义色。只换 `appearance` 影响字体、圆角、形状和尺寸。二者都不切换组件或动效。
- `components` 按组件名保存显式变体。例如 `{"base_style":"material","components":{"favorites":"bento","nearby":"classic"}}`。旧 `card_layout` 曾经只切列数，忽略它，不将它迁移成组件选择。未知槽和无效单项各自忽略。原有独立的 tab_bar、route_rail、icon_pack 和动效字段继续生效。
- 预设只提供默认值。禁止以预设名、页面类型、色值、字体、圆角、Hero、图标、能力布尔值、别名、VM、DI 或整页委托推断另一套页面。组件槽不得包含 Scaffold、导航宿主或另一个业务 Screen。组件可以改变自己的布局、样式、交互反馈和动作位置，不能吞掉动作、改变业务结果或决定兄弟组件实现。
- 首页收藏选择磁贴时必须用真实的车、路线、整站模板。列数随空间改变。用双列经典行、改标签或只改设置预览都不合格。站点首车和首页沿用领域层排序，禁止从格式化文案倒推业务顺序。
- 后续修改要给出正反组合的证据，不得自行放宽 CI、删除有效断言或仅以默认预设截图验收。禁止通过别名、布尔值、扩展属性、VM、DI、注册表或整页委托绕过边界约束。

---

## 1. 核心铁律（红线）

1. **业务页面零皮肤 `if/else`**：`:feature:*`、`:core:ui` 与 `:composeApp` 的业务代码**严禁**读取或分支判断 `VisualStyle`（例如禁止出现 `if (baseStyle == VisualStyle.Nothing)` 或 `when (visualStyle)`）。
2. **只消费语义 Token 与 Spec**：UI 组件只能读取 `MaterialTheme.*`（`colorScheme` / `typography` / `shapes` / `motionScheme`）和 `TrackrTheme.*`（`colors` / `dimens` / `specs` / `layout` / `motion` / `iconPack` / `icons` / `tabBar` / `kit`）。
3. **单一裁决点**：主题由纯函数 `ThemeResolver.resolve(uiMode, profile, reducedMotion)` 解析。系统弱动效优先于主题动效，详见[动效架构与扩展规范](motion.md)。视觉与布局的优先级如下。
   ```
   UiMode.Elder  >  主题包（含是否允许动态色） + 用户可选正交覆写
   ```
4. **长辈版不污染用户配置**：进入 `UiMode.Elder` 时，仅在 `ThemeResolver` 解析期强制返回 `ElderTokens` 与高可读标准规格，**绝不**修改持久化在 DataStore 中的 `UxProfile`。
5. **扩展走注册表**：主题列表一律从 `ThemePackRegistry.all` 动态读取，禁止在设置页或其他位置硬编码主题选项。

---

## 2. 架构总览

Trackr 采用**「配置层 `UxProfile` + 主题包注册层 `ThemePack` + 纯函数解析层 `ThemeResolver` + 语义规格消费层」**的分层设计：

```mermaid
flowchart TD
    A["DataStore: UxProfile\n(预设 + 配色 + 字体形状 + 组件 + 动效)"]
    B["AppShellViewModel\n根级收集 uiMode + themeMode + themeColors + customColorThemes + uxProfile"]
    C["ThemeResolver.resolve(uiMode, profile, reducedMotion)\n唯一裁决点，产出 ResolvedTheme"]
    R["系统弱动效设置"] --> C
    D["ThemePackRegistry\nMaterialThemePack / NothingThemePack / 新主题包..."]
    E["TrackrTheme 根装配\nCompositionLocalProvider + MaterialExpressiveTheme"]
    F["MaterialTheme.* & TrackrTheme.*\nColorScheme / TrackrColors / Typography / Dimens / Specs / Icons"]
    G["多态设计系统组件\nTrackrSurfaceCard / TrackrSwitch / TrackrHeroTile / TrackrTheme.kit / AppTabBar"]
    H["业务页面 (:feature:*)\n零 VisualStyle 判断"]

    A --> B --> C
    D --> C
    C --> E --> F --> G --> H
    F --> H
```

### 三层职责一览

| 层级 | 位置 | 职责 |
|---|---|---|
| **配置层** | `core/model/.../UxProfile.kt`<br>`core/data/.../UxProfileCodec.kt` | 定义预设、独立配色、字体形状、组件选择及专用枚举（`TabBarStyle`、`RouteRailStyle`、`IconPackStyle`）及动效开关；`null` 表示跟随当前主题包默认值。`UxProfileCodec` 负责字段级容错 JSON 编解码（未知 `base_style` 回退 `Material`，未知覆写或旧字段回退 `null`/忽略）。 |
| **主题包 & 解析层** | `core/designsystem/.../theme/ThemePack.kt`<br>`core/designsystem/.../theme/ThemeResolver.kt`<br>`core/designsystem/.../theme/specs/DesignSpecs.kt`<br>`core/designsystem/.../theme/packs/<name>/` | `ThemePack` 声明一套主题完整的 `ThemeTokens`（色彩、字体、圆角、尺寸、M3 动效）、语义规格（`SurfaceSpec`、`TrackrMotionSpec`）、`supportsDynamicColor` 以及 `componentDefaults`（`ControlSpec` 与 `HeroStyle` 在 `ThemePack.resolveWith()` 中由 `componentDefaults` / `kit` 派生）。`ThemeResolver.resolve()` 统一产出 `ResolvedTheme`。 |
| **语义消费层** | `core/designsystem/.../component/`<br>`core/designsystem/.../theme/TrackrComponentKit.kt`<br>`core/designsystem/.../icon/TrackrIconPack.kt`<br>`composeApp/.../TrackrRoot.kt` | 组件只读取 `TrackrTheme.*` 决定渲染方式，与具体主题包名彻底解耦。 |

### 现有语义组件与读取入口

编写或改造业务页面时，优先复用这些已接入多主题的组件，而不是手写硬编码样式：

| 场景 | 应该使用 | 驱动源 |
|---|---|---|
| 通用卡片容器 | `TrackrSurfaceCard` | `TrackrTheme.specs.surface`（圆角、描边、海拔） |
| 开关控件 | `TrackrSwitch` | `TrackrTheme.specs.controls`（原生 M3 / 自定义胶囊开关）+ `minTouchTarget` |
| 主追踪 / 到站 Hero 卡 | `TrackrHeroTile` / `ArrivalHeroTile` | `TrackrTheme.layout.heroStyle` + `TrackrTheme.specs.surface.useInvertedHeroSurface` |
| 收藏、附近、顶栏、表单等 | `TrackrTheme.kit` 的局部渲染器 | `ComponentSlot` 对应一项可独立替换的能力 |
| 底部操作栏 / 弹层 | `TrackrBottomActionBar` / `TrackrBottomSheet` | `TrackrTheme.specs.surface` + `TrackrTheme.dimens` |
| 主题感知图标 | `TrackrTheme.icons.Bus / Route / Timer / Me / Qr / Radar / DragGrip` | `TrackrTheme.iconPack` → `iconPackFor(...)` |
| 顶层底栏 | `TrackrRoot` 自动装配 | `TrackrTheme.tabBar`（`ClassicDocked` / `FloatingCapsule`） |
| 线路走向条 | `RouteRailDrawUtils` + 走向条组件 | `TrackrTheme.layout.routeRail`（`ContinuousLine` / `DottedMatrix`） |
| 面板切换与折叠 | `TrackrPanelTransition` / `TrackrExpandableSection` | `TrackrTheme.motion.panel` |
| 车辆移动与站点脉冲 | `busChipSpring()` / `animateBusMovement` / `pulseEnabled` | `TrackrTheme.motion.transit` |

---

### Android 桌面图标

桌面图标跟随解析后的 `iconPack`。标准图标保留四色轨迹，点阵图标使用黑底、白色轨迹和红色终点。单独切换配色不改变桌面图标。系统开启单色主题图标时使用自适应图标的单色层。

`LauncherIconSync` 在应用作用域监听图标包，仅在应用退到后台时切换两个 `activity-alias`（避免前台禁用当前别名触发系统以 `disabled-package` 结束正在运行的 Activity），并刷新收藏动态快捷方式。两份别名都要保留乘车码快捷方式元数据。通知和小组件直接指向始终启用的 `MainActivity`，不持有可能失效的别名。用 `LauncherIconSyncTest` 验证切换前后只有一个入口且前台不切换。真机另查升级后图标位置、长按快捷方式和桌面刷新延迟。

### Android 系统通知

常驻追踪、到站提醒和定时提醒共用 `ResolvedTheme.notificationColors` 和解析后的 `iconPack`。通知小图标与进度车标使用同一份单色资源。配色覆写只影响强调色、进度段和站点，图标包覆写只影响图形。长辈版沿用 `ThemeResolver` 的优先级。

系统决定通知卡片的明暗、字体和布局。应用取浅色方案的前景色，对过浅的强调色加深，保留原生 `ProgressStyle`、实时活动和锁屏脱敏版本。追踪服务监听主题设置，通知视觉发生变化时刷新正在追踪的各条通知。已发出的短时提醒不重发。

用 `NotificationThemeTest` 验证两个方向的混搭。真机验收时，在追踪中切换配色和图标包，分别检查普通通知、锁屏隐藏详情和 Android 16 实时活动，确认进度、按钮和跳转保持一致。

## 3. 新增一套视觉主题（标准 4 步）

如果新主题可以通过组合现有的 `ThemeTokens`、`DesignSpecs` 和 已有组件槽位表达（绝大多数新主题都属于此类），只需改动 **4 处**，**零业务页面改动**：

### 第 1 步：登记 `VisualStyle` 枚举

在 `core/model/src/commonMain/kotlin/com/trackr/core/model/UxProfile.kt` 中添加枚举项，**必须**指定稳定的 `@SerialName`（用于 DataStore JSON 持久化与降级兼容，发布后不可重命名）：

```kotlin
@Serializable
enum class VisualStyle {
    @SerialName("material")
    Material,

    @SerialName("nothing")
    Nothing,

    @SerialName("eink")
    EInk,
}
```

可按需在 `UxProfile.companion` 补充便捷预设（如 `val EInk = UxProfile(baseStyle = VisualStyle.EInk)`）。

### 第 2 步：补充主题包名称与字体资源

1. 在以下两份资源文件中添加主题包展示名和预设磁贴的简短说明：
   - `core/designsystem/src/commonMain/composeResources/values/strings.xml`
   - `core/designsystem/src/commonMain/composeResources/values-en/strings.xml`
   ```xml
   <string name="theme_pack_eink">水墨极简</string>
   <string name="theme_pack_eink_caption">水墨配色 · 标准列表</string>
   ```
2. 若主题需要自定义字体，将字体文件放到 `core/designsystem/src/commonMain/composeResources/font/`，并在 `ThemeTokens` 中覆写 `rememberTrackrTypography()`（参考 `NothingTokens`）。
   - **字体安全约束**：装饰性/点阵字体仅用于大数字 `eta` 与英文/数字微标签 `monoLabel`；中文正文、长站名与 M3 正文层级保持系统无衬线字体，避免中英混排基线错位与大字号裁剪。

### 第 3 步：实现 `ThemeTokens` 与 `ThemePack`

在 `core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/packs/<name>/` 下新建 `<Name>ThemePack.kt`（参考 `MaterialThemePack.kt` 与 `NothingThemePack.kt`）：

- 实现 `ThemeTokens`：
  - `colorScheme(darkTheme: Boolean)`：完整的浅色 / 深色 `ColorScheme`（明确区分 `background`、`surface`、`surfaceContainer*`、`inverseSurface` / `inverseOnSurface`、`outlineVariant`）。
  - `colors(darkTheme: Boolean)`：完整的浅色 / 深色 `TrackrColors`（`go`、`goContainer`、`warn`、`warnContainer`、`walk`、`inverseAccent`、`inverseWarn`）。
  - `typography`、`trackrTypography`（或覆写 `rememberTrackrTypography()`）、`shapes`、`dimens`、`motion`。
- 实现 `ThemePack`：
  - `style`、`displayName`、`tokens`
  - `badge`（`PresetBadge`）提供预设说明、色点和标题字形，仅在预设磁贴内使用。
  - `supportsDynamicColor`：若主题依赖固定品牌色板（如 Nothing / 水墨），设为 `false`；允许用户自定义动态配色种子时设为 `true`。
  - `surface`（`SurfaceSpec`）、`motion`（`TrackrMotionSpec`）
  - `componentDefaults` 只指定该预设要覆盖的组件，未声明时为 Classic。主卡反色和开关由各自组件选择解析。
  - `defaultTabBar`、`defaultRouteRail`、`defaultIconPack`

### 第 4 步：在 `ThemePackRegistry` 注册

在 `core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/ThemeResolver.kt` 的 `ThemePackRegistry` 中登记：

```kotlin
// 仅向 all 追加。get 从 all 派生，重复或缺少注册会失败。
val all: List<ThemePack> = listOf(MaterialThemePack, NothingThemePack, EInkThemePack)
```

### 确认无需改动的部分

完成上述 4 步后，以下部分**全部自动生效，不要手改**：

- `UxProfileCodec`：基于 `@SerialName` 自动编解码，旧版本降级时自动回退为 `VisualStyle.Material`。
- DataStore / Room：无需改存储 key，**不要**升 Room 数据库版本号。
- `ThemeSettingsScreen` 从 `ThemePackRegistry.all` 读取预设，保留模式、配色、字体与形状、动效和整套重置。预览跟随主信息卡，标题跟随顶栏，选项和组件入口跟随设置行。禁止根据预设切换整页。
- 直接放在页面上的普通磁贴用 `surfaceContainer`，反色磁贴用 `inverseSurface`。Material 动态配色下 `surface` 和 `background` 可能同色。混搭测试需检查浅色和深色下未选中磁贴与页面的实际像素。
- 设置行选择 Bento 时，整套预设用 `PresetTiles`，当前方案置前并反色。选择 Classic 时使用分段按钮。两者共用 `SetVisualStyle`，单独切换色板或字体不会改变预设选中项。
- 「我的 → 主题与颜色 → 组件样式」使用独立的 `ScreenKey.ThemeComponents`。首页、通用、出行、其他四组共用同一份仓库配置。新组件要在 `ComponentPicker.kt` 归入一组并补齐双向可达性测试。子页重置只清除组件、底栏、图标和走向条覆写，保留配色、字体形状和动效。
- `compose_stability.conf`：`VisualStyle` 已登记，新增枚举值无需修改。
- 所有 `:feature:*` 业务页面：零改动。

---

## 4. 扩展新的语义规格或正交槽位

只有当现有 `DesignSpecs` 或 已有组件槽位**确实无法表达**新主题的视觉/交互差异时，才按以下决策路径扩展，**绝不要退化回在业务页面写 `if (VisualStyle.Xxx)`**：

### 路径 A：扩展内部语义规格（不向用户暴露混搭开关）

适用场景：例如新主题需要特定的卡片边框、特殊的开关外观、新的 Hero 渲染变体或局部容器的尺寸。

1. 在 `core/designsystem/.../theme/specs/DesignSpecs.kt` 中扩展 `SurfaceSpec`、`TrackrMotionSpec` 字段（由主题包直接配置），或扩展由组件槽位派生的 `ControlSpec`、`HeroStyle`（默认值必须保持向后兼容，不破坏已有主题）。
2. 若为 `SurfaceSpec` / `TrackrMotionSpec`，在新主题包的 `ThemePack` 中配置该字段；若为 `ControlSpec` / `HeroStyle`，在 `ThemePack.resolveWith()` 中由对应 `ComponentSlot`（`Switch` / `Hero`）派生。
3. 在对应的**设计系统组件**（如 `TrackrSurfaceCard`、`TrackrSwitch`、`TrackrHeroTile`）中按该语义字段/枚举分发渲染。

### 路径 B：在已有正交槽位新增枚举变体（用户可混搭）

适用场景：新增一种底栏形态（`TabBarStyle`）、走向条形态（`RouteRailStyle`）或图标包（`IconPackStyle`）。

检查清单：
1. `core/model/.../UxProfile.kt`：给对应枚举加新项与稳定 `@SerialName`。
2. `feature/me/.../ThemeSettingsScreen.kt`：在对应的 `*StyleLabel(...)` 补充文案映射，并在 `feature/me/src/commonMain/composeResources/values/theme.xml` 与 `values-en/theme.xml` 补齐中英文文案。
3. 对应渲染器补充实现：
   - `TabBarStyle` → `composeApp/.../TrackrRoot.kt`
   - `IconPackStyle` → `core/designsystem/.../icon/TrackrIconPack.kt`（以及 iOS 侧 `composeApp/src/iosMain/.../UIKitAppTabBar.kt`）
   - `RouteRailStyle` → `core/designsystem/.../rail/RouteRailDrawUtils.kt` 及 `:feature:line` 走向条绘制器

### 路径 C：增加一个可独立选择的组件

1. 在 `ComponentSlot` 添加稳定序列化名，指定语义职责。两种实现共用现有 `components` 映射。需要第三种形态时为该类组件设计自己的类型与渲染器，不能迫使所有其他槽也实现第三种形态。
2. 在 [TrackrComponentKit](../core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/TrackrComponentKit.kt) 提供局部接口。普通组件调用 `Render`，惰性列表通过 `appendItems` 声明条目。在组合阶段取得渲染器，业务数据、回调、滚动和实时状态均由宿主持有，不能放进 Kit。
3. 在 `ComponentPicker` 加中英名称和选项。当前设置页按枚举生成，`SetComponent(slot, null)` 恢复单项跟随（单槽位不放独立预览卡，预览统一在顶层 `ThemeSettingsScreen` 展示）。
4. 加双向混搭、深浅色、大字号和真实事件测试。在 `tests/theme-contracts/check.py` 登记不可丢失的场景，并让 PR 工作流执行相应模块。

---

## 5. 视觉与无障碍底线

设计新 `ThemePack` 时必须同时满足以下约束：

1. **公交语义色可区分**：`go`（快到了）、`warn`（末班已过/停运/无数据）、`error`（结束/删除）、`walk`（已过站/步行）必须彼此清晰可辨，不能把不同状态混为同一种主色。
2. **深浅色双模式 + 反色卡对比度**：
   - `colorScheme(false)` 与 `colorScheme(true)` 均需完整定义。
   - 若 `surface.useInvertedHeroSurface = true`，必须针对浅色反色底（通常为深黑）和深色反色底（通常为浅灰/白）分别校准 `TrackrColors.inverseAccent` 与 `inverseWarn`，保证文字与状态色满足 **WCAG ≥ 4.5:1** 对比度。
3. **触控热区与无障碍语义**：自定义控件（如 `TrackrSwitch`、自定义底栏、Canvas 图标）必须保留 `TrackrTheme.dimens.minTouchTarget`（标准 48dp / 长辈 64dp）以及完整的 `Role` / `contentDescription`。
4. **跨平台兼容**：主题包、图标包与组件全部写在 `commonMain`（KMP + Compose Multiplatform），不引入 `android.*` API；若改动 `IconPackStyle`，需同步确认 iOS `UIKitAppTabBar` 的渲染效果。

---

## 6. 反模式对照（Code Review 清单）

| ❌ 反模式（禁止） | ✅ 正确做法 |
|---|---|
| 在页面里写 `if (TrackrTheme.resolved.baseStyle == VisualStyle.Nothing)`（`TrackrTheme.resolved` 已移除并由 `checkThemeContracts` 拦截） | 读取具体语义：`TrackrTheme.specs.surface.*`、`TrackrTheme.layout.*`、`TrackrTheme.colors.*` |
| 在 `:feature:*` 里硬编码圆角 `26.dp` 或颜色 `Color(0xFFD71921)` | 使用 `TrackrSurfaceCard`、`TrackrTheme.specs.surface.cardCornerRadius`、`MaterialTheme.colorScheme.*`、`TrackrTheme.colors.*` |
| 在反色 Hero 卡上直接用 `MaterialTheme.colorScheme.error` | 根据 `TrackrTheme.specs.surface.useInvertedHeroSurface` 选用 `TrackrTheme.colors.inverseAccent` / `inverseWarn` |
| 在设置页手动罗列 `listOf(VisualStyle.Material, VisualStyle.Nothing)` | 遍历 `ThemePackRegistry.all`，展示名读 `pack.displayName` |
| 进入长辈版时覆盖保存的 `UxProfile` | 保持持久化配置不动，由 `ThemeResolver.resolve(UiMode.Elder, profile)` 自动覆写解析结果 |
| 用 `if (uiMode == UiMode.Elder)` 绕过 `TrackrTheme.dimens` / `colors` | 统一读 `TrackrTheme.dimens`、`TrackrTheme.colors` 与 `MaterialTheme.typography` |

---

## 7. 验证清单

```sh
./gradlew checkThemeContracts
./gradlew test :androidApp:assembleDebug
python3 tests/theme-contracts/check.py --results
./gradlew :composeApp:compileKotlinIosSimulatorArm64 :core:designsystem:linkDebugTestIosSimulatorArm64 :feature:bus:linkDebugTestIosSimulatorArm64 :feature:me:linkDebugTestIosSimulatorArm64
```

`checkThemeContracts` 在 Android Host Test 前执行，包含 Kotlin PSI 语法树检查、文件内引用传播、坏例 / 正例自测与契约清单。结果检查读取 Gradle XML，跳过、缺失或失败的用例不能通过。

防绕过原则：
- 限制覆盖别名导入、局部赋值、布尔值、扩展属性、VM、DI、注册表和整页委托；禁止用颜色/圆角/Hero/图标或 `supportsDynamicColor` 推断页面结构。
- `tests/theme-contracts/check.py` 内置违规样例自测（拒绝假实现、放行弱动效/窄屏跨列等合法对照），防止检测器空跑。
- 新增预设同步扩展 `ThemeResolverTest` 的组合；不得用生产代码反算期望，也不得通过删减场景、扩大豁免或改写期望让检查变绿。
- 检查器不能证明任意跨模块数据流或 UI 语义。门禁源码、工作流、受保护用例和行为契约变化需独立复核。仓库维护者应将 Theme contracts 设为合并必需检查并启用独立审查。仓库文件本身不能开启服务端分支保护。
