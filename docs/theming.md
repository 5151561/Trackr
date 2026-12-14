# 多主题架构与扩展规范（ThemePack + UxProfile）

本指南约束 Trackr 中**视觉主题**与**组件交互形态**的扩展方式。所有新增主题、改造组件样式或调整主题设置页的变更，都必须遵守本规范。开始实现前，按[性能实践指南](performance.md#theme)检查布局复用、样式缓存和状态边界。

---

## 1. 核心铁律（红线）

1. **业务页面零皮肤 `if/else`**：`:feature:*`、`:core:ui` 与 `:composeApp` 的业务代码**严禁**读取或分支判断 `VisualStyle`（例如禁止出现 `if (baseStyle == VisualStyle.Nothing)` 或 `when (visualStyle)`）。
2. **只消费语义 Token 与 Spec**：UI 组件只能读取 `MaterialTheme.*`（`colorScheme` / `typography` / `shapes` / `motionScheme`）和 `TrackrTheme.*`（`colors` / `dimens` / `specs` / `layout` / `motion` / `iconPack` / `icons` / `tabBar` / `supportsDynamicColor`）。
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
    A["DataStore: UxProfile\n(baseStyle + 4 个可空正交覆写)"]
    B["AppShellViewModel\n根级收集 uiMode + themeMode + themeColors + uxProfile"]
    C["ThemeResolver.resolve(uiMode, profile, reducedMotion)\n唯一裁决点，产出 ResolvedTheme"]
    R["系统弱动效设置"] --> C
    D["ThemePackRegistry\nMaterialThemePack / NothingThemePack / 新主题包..."]
    E["TrackrTheme 根装配\nCompositionLocalProvider + MaterialExpressiveTheme"]
    F["MaterialTheme.* & TrackrTheme.*\nColorScheme / TrackrColors / Typography / Dimens / Specs / Icons"]
    G["多态设计系统组件\nTrackrSurfaceCard / TrackrSwitch / TrackrHeroTile / AdaptiveTileCollection / AppTabBar"]
    H["业务页面 (:feature:*)\n零 VisualStyle 判断"]

    A --> B --> C
    D --> C
    C --> E --> F --> G --> H
    F --> H
```

### 三层职责一览

| 层级 | 位置 | 职责 |
|---|---|---|
| **配置层** | `core/model/.../UxProfile.kt`<br>`core/data/.../UxProfileCodec.kt` | 定义 `VisualStyle` 与 4 个正交覆写枚举（`CardLayoutStyle`、`TabBarStyle`、`RouteRailStyle`、`IconPackStyle`）；`null` 表示跟随当前主题包默认值。`UxProfileCodec` 负责字段级容错 JSON 编解码（未知 `base_style` 回退 `Material`，未知覆写回退 `null`）。 |
| **主题包 & 解析层** | `core/designsystem/.../theme/ThemePack.kt`<br>`core/designsystem/.../theme/ThemeResolver.kt`<br>`core/designsystem/.../theme/specs/DesignSpecs.kt`<br>`core/designsystem/.../theme/packs/<name>/` | `ThemePack` 声明一套主题完整的 `ThemeTokens`（色彩、字体、圆角、尺寸、M3 动效）、语义规格（`SurfaceSpec`、`ControlSpec`、`TrackrMotionSpec`、`PageStyle`、`HeroStyle`）、`supportsDynamicColor` 以及 4 个正交槽位默认值。`ThemeResolver.resolve()` 统一产出 `ResolvedTheme`。 |
| **语义消费层** | `core/designsystem/.../component/`<br>`core/designsystem/.../icon/TrackrIconPack.kt`<br>`core/ui/.../layout/AdaptiveTileCollection.kt`<br>`composeApp/.../TrackrRoot.kt` | 组件只读取 `TrackrTheme.*` 决定渲染方式，与具体主题包名彻底解耦。 |

### 现有语义组件与读取入口

编写或改造业务页面时，优先复用这些已接入多主题的组件，而不是手写硬编码样式：

| 场景 | 应该使用 | 驱动源 |
|---|---|---|
| 通用卡片容器 | `TrackrSurfaceCard` | `TrackrTheme.specs.surface`（圆角、描边、海拔） |
| 开关控件 | `TrackrSwitch` | `TrackrTheme.specs.controls`（原生 M3 / 自定义胶囊开关）+ `minTouchTarget` |
| 主追踪 / 到站 Hero 卡 | `TrackrHeroTile` / `ArrivalHeroTile` | `TrackrTheme.layout.heroStyle` + `TrackrTheme.specs.surface.useInvertedHeroSurface` |
| 单列 / Bento 双列集合 | `adaptiveTileItems` / `fullWidthItem` | `TrackrTheme.layout.cardLayout` |
| 仪表盘风格页面结构 | `Dashboard` 组件族（`core/designsystem/.../component/dashboard/`） | `TrackrTheme.layout.pageStyle`（`PageStyle.Standard` / `PageStyle.Dashboard`） |
| 底部操作栏 / 弹层 | `TrackrBottomActionBar` / `TrackrBottomSheet` | `TrackrTheme.specs.surface` + `TrackrTheme.dimens` |
| 主题感知图标 | `TrackrTheme.icons.Bus / Route / Timer / Me / Qr / Radar / DragGrip` | `TrackrTheme.iconPack` → `iconPackFor(...)` |
| 顶层底栏 | `TrackrRoot` 自动装配 | `TrackrTheme.tabBar`（`ClassicDocked` / `FloatingCapsule`） |
| 线路走向条 | `RouteRailDrawUtils` + 走向条组件 | `TrackrTheme.layout.routeRail`（`ContinuousLine` / `DottedMatrix`） |
| 面板切换与折叠 | `TrackrPanelTransition` / `TrackrExpandableSection` | `TrackrTheme.motion.panel` |
| 车辆移动与站点脉冲 | `busChipSpring()` / `animateBusMovement` / `pulseEnabled` | `TrackrTheme.motion.transit` |

---

## 3. 新增一套视觉主题（标准 4 步）

如果新主题可以通过组合现有的 `ThemeTokens`、`DesignSpecs` 和 4 个正交槽位表达（绝大多数新主题都属于此类），只需改动 **4 处**，**零业务页面改动**：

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

1. 在以下两份资源文件中添加主题包展示名（由 `ThemePack.displayName` 引用，设置页自动展示）：
   - `core/designsystem/src/commonMain/composeResources/values/strings.xml`
   - `core/designsystem/src/commonMain/composeResources/values-en/strings.xml`
   ```xml
   <string name="theme_pack_eink">水墨极简</string>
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
  - `supportsDynamicColor`：若主题依赖固定品牌色板（如 Nothing / 水墨），设为 `false`；允许用户自定义动态配色种子时设为 `true`。
  - `surface`（`SurfaceSpec`）、`controls`（`ControlSpec`）、`motion`（`TrackrMotionSpec`）
  - `pageStyle`（默认 `PageStyle.Standard`，需要仪表盘风格排版时设为 `PageStyle.Dashboard`）
  - `defaultHeroStyle`、`defaultCardLayout`、`defaultTabBar`、`defaultRouteRail`、`defaultIconPack`

### 第 4 步：在 `ThemePackRegistry` 注册

在 `core/designsystem/src/commonMain/kotlin/com/trackr/core/designsystem/theme/ThemeResolver.kt` 的 `ThemePackRegistry` 中登记：

```kotlin
object ThemePackRegistry {
    fun get(style: VisualStyle): ThemePack = when (style) {
        VisualStyle.Material -> MaterialThemePack
        VisualStyle.Nothing -> NothingThemePack
        VisualStyle.EInk -> EInkThemePack
    }

    val all: List<ThemePack> = listOf(
        MaterialThemePack,
        NothingThemePack,
        EInkThemePack,
    )
}
```

### 确认无需改动的部分

完成上述 4 步后，以下部分**全部自动生效，不要手改**：

- `UxProfileCodec`：基于 `@SerialName` 自动编解码，旧版本降级时自动回退为 `VisualStyle.Material`。
- DataStore / Room：无需改存储 key，**不要**升 Room 数据库版本号。
- `ThemeSettingsScreen` / `ProfileDashboard` / `ThemeSettingsViewModel`：自动从 `ThemePackRegistry.all` 渲染主题包选项并支持局部混搭与一键重置。
- `compose_stability.conf`：`VisualStyle` 已登记，新增枚举值无需修改。
- 所有 `:feature:*` 业务页面：零改动。

---

## 4. 扩展新的语义规格或正交槽位

只有当现有 `DesignSpecs` 或 4 个正交槽位**确实无法表达**新主题的视觉/交互差异时，才按以下决策路径扩展，**绝不要退化回在业务页面写 `if (VisualStyle.Xxx)`**：

### 路径 A：扩展内部语义规格（不向用户暴露混搭开关）

适用场景：例如新主题需要特定的卡片边框、特殊的开关外观、新的 Hero 渲染变体或新的页面排版语义。

1. 在 `core/designsystem/.../theme/specs/DesignSpecs.kt` 中扩展 `SurfaceSpec`、`ControlSpec`、`TrackrMotionSpec` 字段，或在 `HeroStyle` / `PageStyle` 中新增语义枚举值（默认值必须保持向后兼容，不破坏已有主题）。
2. 在新主题包的 `ThemePack` 中配置该字段/枚举值。
3. 在对应的**设计系统组件**（如 `TrackrSurfaceCard`、`TrackrSwitch`、`TrackrHeroTile`）中按该语义字段/枚举分发渲染。

### 路径 B：在已有正交槽位新增枚举变体（用户可混搭）

适用场景：新增一种底栏形态（`TabBarStyle`）、卡片集合形态（`CardLayoutStyle`）、走向条形态（`RouteRailStyle`）或图标包（`IconPackStyle`）。

检查清单：
1. `core/model/.../UxProfile.kt`：给对应枚举加新项与稳定 `@SerialName`。
2. `feature/me/.../ThemeSettingsScreen.kt`：在对应的 `*StyleLabel(...)` 补充文案映射，并在 `feature/me/src/commonMain/composeResources/values/theme.xml` 与 `values-en/theme.xml` 补齐中英文文案。
3. 对应渲染器补充实现：
   - `TabBarStyle` → `composeApp/.../TrackrRoot.kt`
   - `IconPackStyle` → `core/designsystem/.../icon/TrackrIconPack.kt`（以及 iOS 侧 `composeApp/src/iosMain/.../UIKitAppTabBar.kt`）
   - `CardLayoutStyle` → `core/ui/.../layout/AdaptiveTileCollection.kt` 及相关网格消费点
   - `RouteRailStyle` → `core/designsystem/.../rail/RouteRailDrawUtils.kt` 及 `:feature:line` 走向条绘制器

### 路径 C：新增全新的正交覆写槽（高门槛，谨慎新增）

仅当该维度确实值得作为独立选项展示在「外观设置」中供所有主题自由混搭时才新增：
1. `core/model/.../UxProfile.kt`：新增枚举与 `UxProfile` 可空 `*Override` 字段，同步更新 `hasOverrides`。
2. `compose_stability.conf`：登记新枚举的全限定名。
3. `core/data/.../UxProfileCodec.kt`：补充字段级容错 `decodeEnumOrNull`。
4. `core/designsystem/.../ThemePack.kt` & `ThemeResolver.kt`：`ThemePack` 加 `defaultXxx`、`ResolvedTheme` 加最终解析字段、`resolveWith()` 做 `override ?: default`、长辈版 `elderResolvedTheme` 锁定安全默认值。
5. `TrackrTheme` 暴露读取入口；`ThemeSettingsViewModel` / `ThemeSettingsScreen` 补充事件与选项分段条。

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
| 在页面里写 `if (TrackrTheme.resolved.baseStyle == VisualStyle.Nothing)` | 读取具体语义：`TrackrTheme.specs.surface.*`、`TrackrTheme.layout.*`、`TrackrTheme.colors.*` |
| 在 `:feature:*` 里硬编码圆角 `26.dp` 或颜色 `Color(0xFFD71921)` | 使用 `TrackrSurfaceCard`、`TrackrTheme.specs.surface.cardCornerRadius`、`MaterialTheme.colorScheme.*`、`TrackrTheme.colors.*` |
| 在反色 Hero 卡上直接用 `MaterialTheme.colorScheme.error` | 根据 `TrackrTheme.specs.surface.useInvertedHeroSurface` 选用 `TrackrTheme.colors.inverseAccent` / `inverseWarn` |
| 在设置页手动罗列 `listOf(VisualStyle.Material, VisualStyle.Nothing)` | 遍历 `ThemePackRegistry.all`，展示名读 `pack.displayName` |
| 进入长辈版时覆盖保存的 `UxProfile` | 保持持久化配置不动，由 `ThemeResolver.resolve(UiMode.Elder, profile)` 自动覆写解析结果 |
| 用 `if (uiMode == UiMode.Elder)` 绕过 `TrackrTheme.dimens` / `colors` | 统一读 `TrackrTheme.dimens`、`TrackrTheme.colors` 与 `MaterialTheme.typography` |

---

## 7. 验证清单

新增主题包或扩展 Spec / 槽位后，必须完成以下验证：

1. **更新并运行解析器全组合测试**：`core/designsystem/src/commonTest/kotlin/com/trackr/core/designsystem/theme/ThemeResolverTest.kt`
   - 补充新主题包的默认解析单测（含 `supportsDynamicColor`、各项 `specs`、默认槽位）。
   - 同步更新全组合矩阵测试（`exhaustiveMatrix_*`）的组合总数断言，验证新主题在所有覆写组合与长辈版下的解析行为。
2. **运行主题与导航测试**：
   ```bash
   ./gradlew :core:designsystem:testAndroidHostTest \
             :core:data:testAndroidHostTest \
             :feature:me:testAndroidHostTest \
             :composeApp:testAndroidHostTest --tests "com.trackr.app.Theme*"
   ```
3. **校验 iOS 编译**：
   ```bash
   ./gradlew :core:designsystem:compileKotlinIosSimulatorArm64 \
             :feature:me:compileKotlinIosSimulatorArm64 \
             :composeApp:compileKotlinIosSimulatorArm64
   ```
4. **全量回归**（提交前）：`./gradlew test`。
