# Nothing OS Mobile Design System — Trackr Transit Edition (Bento Tiles & Dot-Matrix)

## 1. Visual Theme & Aesthetic Philosophy

Inspired by **Nothing OS (Nothing Phone)** mobile widgets and hardware industrial design — **tactile modular Bento tiles, geometric dots, dot-matrix telemetry, and zero wireframe borders**.

- **No Wireframes, No Ancient Borders**: Surfaces are NEVER outlined with thin grey wireframe boxes. Hierarchy comes from **filled tonal tiles** sitting on a soft cool-ash canvas (`#F0F1F3`), paired with high-contrast obsidian black hero tiles (`#141416`) and signature **Nothing Signal Red (`#D71921`)** live indicator dots.
- **Bento Modular Grid (磁贴布局)**: Information is organized into tactile, scannable widget tiles (2-column square/rectangular Bento cards + full-width modular cards) with generous `24px`–`28px` corner radii, circular `50%` icon buttons, and a floating pill bottom dock.
- **Dot-Matrix & Pixel Foreground ONLY (纯色磁贴 + 前景点阵像素)**:
  - **Tile backgrounds MUST be 100% pure solid matte colors** (`#FFFFFF`, `#141416`, `#E4E6EA`) — **NEVER** apply repeating dot-grid wallpaper or patterned textures to card/tile backgrounds.
  - Pixel and dot-matrix styling belongs strictly to **foreground elements**: `Ndot 55` dot-matrix numerals/titles (`325`, `2 MIN`, `07:45`), crisp pixel/dot-matrix icons & emblems, dotted route rails (`• • • • ●`), segmented dot progress indicators, and the signature `#D71921` red live dot.

---

## 2. Color Palette & Tonal Surfaces

| Token | Hex | Role & Usage |
|---|---|---|
| **Canvas (Ground)** | `#F0F1F3` | Main app background — cool light industrial grey so white & black tiles pop cleanly with zero borders. |
| **Tile Light** | `#FFFFFF` | Primary filled widget tile surface (favorites, nearby stops, schedule tiles, inputs). Zero border needed. |
| **Tile Tonal** | `#E4E6EA` | Secondary recessed tile / inactive chip / subtle dot-grid container surface. |
| **Tile Dark (Obsidian)** | `#141416` | High-priority Hero widget tiles (Active Live Tracking, Fastest Approaching Bus, Next Commute Alert, Primary CTA buttons, Active floating dock). |
| **Nothing Red (Signal)** | `#D71921` | **Strict live-signal accent ONLY**: pulsing live tracking dot, `ARRIVING / NOW` badge dot, active bus marker on the dotted route rail, ON switch accent dot, and urgent countdown highlight. |
| **Ink Primary** | `#111113` | Primary text on light tiles (`#FFFFFF` / `#F0F1F3`). |
| **Ink Muted** | `#6B6E73` | Secondary metadata, directions, distances, inactive labels on light surfaces. |
| **On Dark** | `#FFFFFF` | Primary text & dot-matrix numerals on `#141416` dark tiles (`#9A9DA3` for secondary on dark). |

---

## 3. Typography (Nothing Three-Voice System)

1. **Dot Matrix (`Ndot 55`)** — *Telemetry & Identity*:
   - Used for bus line numbers (`325`, `19`, `71`), hero ETA countdowns (`2 MIN`, `1 MIN`, `NOW`), alarm clock readouts (`07:45`), and big widget metrics.
   - `display-lg`: `44px / 44px`, `display-md`: `26px / 28px`, `display-sm`: `20px / 22px`.
2. **Editorial (`NType 82`)** — *Human-Readable Titles & Places*:
   - Used for screen headers (`上海`, `科技园站`, `定时`, `我的`), station names, route titles (`家 → 公司`), and body copy.
   - `heading-lg`: `30px / 34px`, `heading-md`: `20px / 26px`, `body-md`: `15px / 21px`.
3. **Technical Mono (`Lettera Mono LL`, UPPERCASE)** — *Controls, Tags & Micro-Telemetry*:
   - Used for widget headers (`LIVE TRACKING`, `NEARBY`, `NEXT ALERT`), button labels (`TRACK`, `BOARDED`, `END`), filter pills, stop counts, and distances (`120M · 6 LINES`).
   - `label-md`: `13px / 18px`, `label-sm`: `11px / 12px`, `caption`: `11px / 14px`.

---

## 4. Component & Interaction Patterns (Nothing OS UX)

- **Bento Widget Tiles**: `24px`–`28px` border radius, `16px`–`20px` internal padding, `12px` grid gap, **no borders**, **no heavy drop shadows** (pure tonal separation on `#F0F1F3`).
- **Circular Action Widgets**: `48px`–`56px` perfect circles (`rounded-full`) for quick actions (Swap Direction, Transit Code QR, Add Line, Map Navigate, Voice Search) — filled `#141416` or `#FFFFFF`.
- **Pill Buttons & Filter Chips**: Full pill (`rounded-full`) tactile buttons (`#141416` primary fill with `#FFFFFF` uppercase mono text; `#FFFFFF` or `#E4E6EA` secondary fill).
- **Nothing OS Toggle Switch**: Pill track (`#141416` when ON with a `#D71921` red indicator dot or crisp `#FFFFFF` circular knob; `#D8DBE0` when OFF).
- **Dotted Live Route Rail**: Vertical sequence of crisp circular dots (`4px` `#C5C8CE` inactive dots, `6px` `#141416` active approaching dots, concentric ring + `#D71921` red core for the selected boarding stop). Live buses appear as pill-shaped `#141416` micro-chips with a `#D71921` red live dot.
- **Floating Pill Bottom Dock**: Detached floating pill bar (`rounded-full`, `height: 64px`, `#141416` obsidian fill or frosted `#FFFFFF` fill with subtle shadow, inset `16px` from bottom/sides) containing 4 circular icon+mono tab indicators with a `#D71921` red dot under the active tab.
