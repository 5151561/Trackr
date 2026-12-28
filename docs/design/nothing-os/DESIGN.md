# Nothing OS Mobile Design System — Trackr Transit Edition

> **Upstream Base**: Monochrome `ink` / `canvas` reversal, three-voice typography, and 8px spacing grid adapted from Nothing OS design tokens.  
> **Mobile Transit Extension**: Adapts the editorial system to **Nothing OS Bento Widgets** on mobile (Light + Dark themes, solid tonal tiles on a cool-ash ground, zero wireframe borders, `#D71921` / `#FF4D55` for live transit signals, plus calibrated semantic transit tokens `go` / `warn` / `walk` / `inverseAccent` / `inverseWarn` in `NothingThemePack.kt`).

---

## 1. Visual Philosophy & Lineage from `myInk/Nothing`

| Dimension | `myInk/Nothing` (Base v1) | Trackr Mobile Extension |
|---|---|---|
| **Color Discipline** | Strict monochrome (`--ink`, `--ink-muted`, `--canvas`, `--hairline`). Reversal (`canvas` on `ink`) for emphasis. Zero decorative color. | Preserves strict monochrome reversal (`#141416` ↔ `#FFFFFF`). Adds tonal ground (`#F0F1F3`) for borderless Bento separation, Dark mode, and `#D71921` **only** for live telemetry signals. |
| **Surfaces & Borders** | White canvas + 1px `--hairline` (`#e5e7eb`) cards (`radius-md: 8px`). | **No wireframes**: filled solid matte tiles (`24px–28px` radius) separated by tonal contrast on `#F0F1F3`. Tile backgrounds are **always 100% solid** — never dot-patterned. |
| **Typography** | Three strictly separated voices: `--font-dot` (Ndot 55), `--font-editorial` (NType 82), `--font-mono` (Lettera Mono LL, UPPERCASE). | Exact same three-voice split: Dot-matrix for telemetry/identities (`325`, `2 MIN`, `NOW`), Editorial for places/titles, Uppercase Mono for labels/controls/badges. |
| **Spacing** | 8px base (`space-xs: 2px` → `space-2xl: 56px`). | Inherits `--space-xs` / `sm` / `md` / `base` (`2 / 8 / 12 / 16px`) for mobile Bento grid gaps (`12px`) and tile padding (`16px–20px`). |

---

## 2. Layer 1 — Core Color & Surface Tokens

All colors map cleanly between `myInk/Nothing` base variables, HTML design drafts, and Compose `MaterialTheme.colorScheme` (`NothingThemePack.kt`).

| Semantic Token | `myInk/Nothing` Origin | Light Hex | Dark Hex | Compose Slot | Role & Usage |
|---|---|---|---|---|---|
| **`--ground`** | *(Mobile ext.)* | `#F0F1F3` | `#000000` | `background` | Main app canvas — cool light ash (or pure OLED black in dark) so tiles pop with zero borders. |
| **`--tile-light`** | `--canvas` (`#ffffff`) | `#FFFFFF` | `#17181C` | `surfaceContainer` | Primary filled Bento tile (favorites, nearby stops, route timeline, top bar pills). Keeps tiles distinct from `background` even under Material dynamic color. |
| **`--tile-tonal`** | *(Mobile ext.)* | `#E4E6EA` | `#222328` | `surfaceVariant` | Recessed secondary tile (e.g., Nearest Stop shortcut) or inactive tonal container. |
| **`--tile-inset`** | `--ground` (`#F0F1F3`) | `#F0F1F3` | `#000000` | `background` | Nested row surface inside a `--tile-light` card (e.g., nearby stop line rows). |
| **`--tile-dark`** | `--ink` (`#000000`) | `#141416` | `#F2F2F4` | `inverseSurface` | High-priority Hero tile (Live Tracking, Live Arrival, Primary CTA, Floating Dock). Reverses in Dark mode. |
| **`--ink`** | `--ink` (`#000000`) | `#111113` | `#F5F5F7` | `onSurface` | Primary text on `--tile-light` / `--ground`. |
| **`--ink-muted`** | `--ink-muted` (`#585a5a`) | `#6B6E73` | `#A0A4AD` | `onSurfaceVariant` | Secondary metadata, directions, distances, inactive labels. Never used over `--tile-dark`. |
| **`--on-dark`** | `--canvas` (`#ffffff`) | `#FFFFFF` | `#0E0E10` | `inverseOnSurface` | Primary text & dot-matrix numerals on `--tile-dark`. Secondary on dark uses `68%` alpha (`#9A9DA3` on light-mode dark tile). |
| **`--hairline`** | `--hairline` (`#e5e7eb`) | `#F0F1F3` / `rgba(255,255,255,0.1)` | `#24262B` | `outlineVariant` | Internal section dividers only (e.g., Hero footer divider, timeline metadata separator). Never an outer card border. |
| **`--signal-red`** | *(Transit ext.)* | `#D71921` | `#FF4D55` | `secondary` | Primary live-signal accent (pulsing live dot, `NOW` dot, selected boarding stop core, ON toggle dot). `NothingThemePack.kt` also defines semantic transit tokens (`go`, `warn`, `walk`, `inverseAccent`, `inverseWarn`) for accessibility and contrast on inverted hero cards. |

---

## 3. Layer 2 — Component Semantic Token Tables

### 3.1 Line Badge (`LineBadge`)

Line number pills follow a strict **component-role hierarchy** (Scheme A). Badges represent **line identity**, never real-time arrival status — live urgency is communicated by the right-hand dot-matrix ETA and `--signal-red` dot.

| Token | Base Mapping | Fill (Light / Dark) | Ink (Light / Dark) | Compose Mapping | Usage |
|---|---|---|---|---|---|
| **`LineBadge.Primary`** | `canvas` on `ink` | `#141416` / `#F2F2F4` | `#FFFFFF` / `#0E0E10` | `inverseSurface` / `inverseOnSurface` | **Standalone line entity**: whenever a card or row represents one specific bus line — Favorite Bus tile, Nearby Stop line row, Stop Detail line row, Search line row, Watch-Together mini tile. |
| **`LineBadge.Inline`** | `ink` on tonal | `#F0F1F3` / `#222328` | `#111113` / `#F5F5F7` (`#6B6E73` for secondary items) | `background` (or `surfaceVariant`) / `onSurface` | **Embedded preview tag inside a composite card**: strictly for multi-leg chains inside a Favorite Route tile (`325 ·· 19`) and multi-line previews inside a Favorite Station tile (`19 · 2M`). Prevents multiple obsidian blocks from competing with the card title and hero ETA. |
| **`LineBadge.OnDark`** | `ink` on `canvas` | `#FFFFFF` / `#0E0E10` | `#141416` / `#F2F2F4` | `inverseOnSurface` / `inverseSurface` | **Inverted badge inside a `--tile-dark` Hero card**: e.g., `01B` Watch-Together hero card `325`. |

> **Forbidden**: Never render a white-filled (`#FFFFFF`) line badge on light/inset rows (such as nearby stop rows). All standalone line rows MUST use `LineBadge.Primary`.

### 3.2 Surface Nesting (`Tile`)

To keep borderless Bento hierarchy crisp without accidental low-contrast stacking:

| Level | Token | Typical Parent | Typical Children |
|---|---|---|---|
| **L0 — Canvas** | `--ground` (`#F0F1F3`) | Screen viewport | L1 Tiles (`--tile-light`, `--tile-tonal`, `--tile-dark`), Top bar circular buttons. |
| **L1 — Card** | `--tile-light` (`#FFFFFF`) | L0 Canvas | Direct content, `LineBadge.Primary` / `LineBadge.Inline`, or L2 Inset rows. |
| **L1 — Hero** | `--tile-dark` (`#141416`) | L0 Canvas | `--on-dark` dot-matrix metrics, `--signal-red` dot, `LineBadge.OnDark`, `Chip.OnDark`. |
| **L2 — Inset Row** | `--tile-inset` (`#F0F1F3`) | L1 `--tile-light` | Standalone line items (Nearby Stop rows, Stop Detail rows) with `LineBadge.Primary`. |

### 3.3 Chips & Controls (`Chip` / `Button`)

| Token | Fill (Light / Dark) | Ink (Light / Dark) | Usage |
|---|---|---|---|
| **`Chip.Selected`** | `#141416` / `#F2F2F4` | `#FFFFFF` / `#0E0E10` | Active group filter (`全部`), selected boarding stop tag (`候车`). |
| **`Chip.Unselected`** | `#FFFFFF` / `#141518` (on canvas) or `#F0F1F3` / `#222328` (on tile) | `#6B6E73` / `#A0A4AD` | Inactive group filters (`通勤`, `回家`), secondary tags. |
| **`Chip.OnDark`** | `#26272B` (`onDark @ 10%`) | `#D4D6DC` / `#9A9DA3` | `NEXT 8M`, `15M`, `END` pills inside `--tile-dark` Hero cards. |
| **`Button.Circle`** | `#FFFFFF` / `#141518` | `#111113` / `#F5F5F7` | `44px` top-bar actions (`+`, Search, Locate, Back, Star, Schedule); `56px` bottom-bar secondary actions (Swap, QR). |
| **`Button.PrimaryPill`** | `#141416` / `#F2F2F4` | `#FFFFFF` / `#0E0E10` | `56px` primary CTA (`TRACK THIS BUS · 追踪`, `SAVE ROUTE · 保存路线`). |

### 3.4 Dotted Route Rail (`RouteRail`)

| Element | Visual Spec |
|---|---|
| **Inactive / Passed Stop Dot** | `10px` circle, `#C8CBD0` (Light) / `#3A3C42` (Dark); connecting dots `4px` `#D0D3D8`. |
| **Approaching Segment** | `10px` circle, `#141416` (`--ink`); connecting dots `4px` `#141416`. |
| **Selected Boarding Stop** | `16px` halo (`--signal-red @ 20%`) + `8px` solid `--signal-red` core. |
| **Nearest Approaching Bus Chip** | Full pill, `--tile-dark` (`#141416`) fill + white dot-matrix bus icon & mono distance (`380M`). |
| **Other Online Bus Chip** | Full pill, `--tile-tonal` (`#E4E6EA`) fill + `--ink` dot-matrix bus icon & mono distance (`1.6K`). |

---

## 4. Layer 3 — Typography, Spacing & Radius Tokens

### 4.1 Typography (Three-Voice System)

Actual bundled font assets in the app use open-source `ndot47_regular.ttf` alongside system sans-serif and monospace (`NothingThemePack.kt`):

| Voice | Typeface (Implemented) | Mobile Scale | Usage |
|---|---|---|---|
| **Dot Matrix** | `ndot47_regular.ttf` (`TrackrTypography.eta`) | `display-lg` `44/44`, `display-md` `24/24`, `display-sm` `20/22` | Telemetry & numeric identity ONLY: hero ETA (`2 MIN`, `NOW`), line title (`325`), distances (`120M`), alarm clock (`07:45`). Never for prose or buttons. |
| **Editorial** | System sans-serif (CJK-safe) | `heading-lg` `30/34`, `heading-md` `18/24`, `body-md` `15/21`, `body-sm` `13/18` | Human-readable titles & places: city name (`上海`), station names (`科技园站`), route names (`家 → 公司`), directions. |
| **Technical Mono** | `FontFamily.Monospace` (`TrackrTypography.monoLabel`, UPPERCASE) | `label-md` `12/16`, `label-sm` `11/14`, `caption` `10/12`, `micro` `9/10` | Labels, badges, chips, buttons, metadata captions, and telemetry tags (`LIVE TRACKING`, `325`, `1 STOP AWAY`, `EDIT`, `06:30–22:30`). |

### 4.2 Spacing & Radius

| Token | Value | Origin | Usage |
|---|---|---|---|
| `--space-xs` | `2px` | `myInk/Nothing` | Micro hairline gaps. |
| `--space-sm` | `8px` | `myInk/Nothing` | Tight stacks, top-bar icon gap, chip gaps. |
| `--space-md` | `12px` | `myInk/Nothing` | Bento grid gap (horizontal & vertical). |
| `--space-base` | `16px` | `myInk/Nothing` | Screen horizontal gutter, standard tile padding (`16px`–`20px`). |
| `--radius-tile-sm` | `18px` | *(Mobile ext.)* | L2 inset rows (`NearbyLineRowShape`). |
| `--radius-tile` | `24px–28px` | *(Mobile ext.)* | L1 Bento tiles (`NothingShapes.large = 26.dp`). |
| `--radius-pill` | `9999px` | *(Mobile ext.)* | `LineBadge`, filter chips, circular icon buttons, CTA buttons, floating bottom dock (`68px` height, `16px` inset). |

---

## 5. Key Screen Structural Rules

- **Bus Home (`01A` / `01B`)**:
  - Top bar: `[● City v]` pill on the left; three `44px` circular buttons `[+] [🔍] [🎯]` on the right (`+` opens Custom Multi-Leg Route creation directly from Home, ensuring discoverability even when no AMap key is configured and the Route tab is hidden).
  - Do not bury "新建路线" at the bottom of the scroll list.
- **Line Detail (`04A` Vertical & `04B` Horizontal)**:
  - Unified structure: (1) Obsidian `LIVE ARRIVAL` Hero Tile (primary ETA, nearest bus plate/distance, `NEXT` chips, `ALL N BUSES →`) + (2) Compact `40px` single-line white metadata pill (`06:30–22:30 · ¥2.00 · 24 站` + `时刻表 →`, tapping opens Timetable) + (3) White `ROUTE TIMELINE` Tile.
  - **Vertical Rail height**: NEVER cap with a fixed `maxHeight` (e.g., `340.dp`). The vertical timeline tile fills all remaining viewport height (`weight(1f)`) down to the floating bottom bar clearance, showing ~8–9 stops at a glance (and expands further when the Hero tile collapses).
  - **No separate 3-tile HOURS/FARE/STOPS row**, **no swipe hint text**, and **no redundant `APPROACHING FLEET` card** below the horizontal rail.
