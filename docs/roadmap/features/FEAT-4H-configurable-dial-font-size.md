# FEAT-4H — Dial Styles, Bold Typography, and Proportional Text Sizes

* **Status:** FEAT-4H has been implemented and integrated into the canonical development branch (`main@223e7e9`) through pull request #5 (original development commit `0f2f285` preserved locally and on `origin` via `archive/feature/configurable-dial-font-size`). Automated structural verification (`1,000/1,000` logical configuration combinations plus geometric SAT/bezel/orbit checks using parsed bundled TTF tables and estimated device-font metrics for `SYNC_TO_DEVICE`), JVM regression tests (`34/34`), Gradle Debug/Release builds, and `aapt2` APK inspections have been performed. Official `wff-validator` XSD schema validation, Wear OS emulator rendering/profiling, and physical-device runtime and visual validation on Samsung Galaxy Watch 6 remain pending and are tracked separately.
* **Priority:** P2 (controlled reprioritization ahead of Cycle 2 completion)
* **Strategic roadmap reference:** [ROADMAP.md](../ROADMAP.md) and [BACKLOG.md](../BACKLOG.md)
* **Impacted modules:** `:watchface` (`watchface.xml`, `strings.xml`, `res/font/classic_bold.ttf`), `tools/watchface_gen/generate_watchface.py`, `docs/licenses/Liberation_Serif-OFL.txt`
* **Unmodified modules:** `:solar-engine`, `:solar-provider`

## 1. Objective and Visual-Study Coverage

FEAT-4H evolves the native Wear OS customization surface so all **10 approved visual-study variants** (plus the existing `Roman Lapidary` typeface) are reachable through **three orthogonal WFF v1 `ListConfiguration` controls**, with zero executable code in `:watchface` (`android:hasCode="false"`):

| Study Variant | `dialStyle` | `dialFont` | `textSize` | Notes |
| :--- | :--- | :--- | :--- | :--- |
| **A** | `roman_classic` | `classic_serif` | `medium` | 24 Roman numerals (`18 px`, `PT Serif Regular`) |
| **A2** | `roman_classic` | `classic_bold` | `medium` | 24 Roman numerals (`18 px`, `Liberation Serif Bold`) |
| **B** | `roman_spacious` | `classic_serif` | `large` | 12 even Roman numerals (`25 px`) + 12 odd dots |
| **B2** | `roman_spacious` | `classic_bold` | `large` | 12 even Roman numerals (`25 px`) + 12 odd dots |
| **C** | `roman_spacious` | `classic_serif` | `huge` | 12 even Roman numerals (`30 px`, `R=203`) + 12 odd dots |
| **C2** | `roman_spacious` | `classic_bold` | `huge` | 12 even Roman numerals (`30 px`, `R=203`) + 12 odd dots |
| **D** | `roman_minimal` | `classic_bold` | `huge` | 4 cardinals (`30 px`, `R=203`) + hierarchical dots (`8 px` / `4 px`) |
| **E** | `arabic_classic` | `modern_sans` | `huge` | 24 Indo-Arabic numerals (`1..24`, `30 px`, `R=203`) |
| **F** | `arabic_spacious` | `modern_sans` | `huge` | 12 even Indo-Arabic numerals (`2..24`, `30 px`, `R=203`) + 12 odd dots |
| **G (Easy Read)** | `arabic_spacious` | `modern_bold` | `huge` | `SYNC_TO_DEVICE` `BOLD` (`30 px` dial, `45 px` digital, `33 px` solar); coordinates hideable via `showCoordinates=FALSE` |

## 2. Open-Source Font and License Audit

No proprietary fonts (e.g., Times New Roman, Segoe UI, Ludwigon Personal Use) are bundled or referenced. All bundled TTF files carry verified SIL Open Font License 1.1 terms under `docs/licenses/`:

| Resource File | Font Name & Version | `usWeightClass` | `upem` | `hhea` (asc/desc/gap) | `capHeight` | Size | SHA-256 | License File |
| :--- | :--- | ---: | ---: | :---: | ---: | ---: | :--- | :--- |
| `classic_bold.ttf` | Liberation Serif Bold v2.1.5 | `700` | `2048` | `1825 / -443 / 87` | `1341` | `370,096 B` | `d754ba427cfe0bca54ae052384baa8f842da5bd6550ad4da024ac441e7a7d5ce` | [Liberation_Serif-OFL.txt](../../licenses/Liberation_Serif-OFL.txt) |
| `classic_serif.ttf` | PT Serif Regular v1.000W | `400` | `1000` | `1039 / -286 / 0` | `700` | `359,048 B` | `a4951fade06ff8f09b7673aa81ffb65a8cd409e24d3289a6dc670bc4dda2557a` | [PT_Serif-OFL.txt](../../licenses/PT_Serif-OFL.txt) |
| `roman_lapidary.ttf` | Cinzel Regular v2.000 | `400` | `1000` | `976 / -372 / 0` | `700` | `125,468 B` | `f4d83d34d1f6c741193e4acf4b3dff9531e5a67b6aa65228d00a7db72a4e0f34` | [Cinzel-OFL.txt](../../licenses/Cinzel-OFL.txt) |

`modern_sans` uses `SYNC_TO_DEVICE` (normal weight); `modern_bold` uses `SYNC_TO_DEVICE` with `weight="BOLD"` (supported in WFF v1 without adding font assets).

## 3. Configuration Contract

All labels are declared in English in `watchface/src/main/res/values/strings.xml`. Preserved configurations (`themeColor`, `showCoordinates`, `showLogo`, `showDigitalClock`, `tintedNight`), Slot 1 (`solarPayload` / `provisional_layer` / `empty_layer`), and Slot 2 (`160×68`, `isSetupPill`, `CONFIG.` pill fixed at `size="15"`) remain intact.

| Configuration ID | String Key (`displayName`) | Label | Default | Options (`id` → label) |
| :--- | :--- | :--- | :--- | :--- |
| `dialStyle` | `dial_style_label` | `Dial style` | `roman_classic` | `roman_classic` (`Roman Classic`), `roman_spacious` (`Roman Spacious`), `roman_minimal` (`Roman Minimal`), `arabic_classic` (`Arabic Classic`), `arabic_spacious` (`Arabic Spacious`) |
| `dialFont` | `dial_font_label` | `Dial font` | `classic_bold` | `classic_bold` (`Classic Bold`), `classic_serif` (`Classic`), `roman_lapidary` (`Roman`), `modern_sans` (`Modern`), `modern_bold` (`Modern Bold`) |
| `textSize` | `text_size_label` | `Text size` | `medium` | `small` (`Small`, 80%), `medium` (`Medium`, 100%), `large` (`Large`, 125%), `huge` (`Huge`, 150%) |

**Design decision notes:**

* `dialFont` default was promoted to `classic_bold` (`Liberation Serif Bold`, 1:1 metrically compatible with Times New Roman Bold) per owner decision; existing font IDs (`classic_serif`, `roman_lapidary`, `modern_sans`) remain preserved.
* `textSize` replaces the unmerged Phase 1 `dialFontSize` identifier because the scale now governs both peripheral numerals and internal texts.

## 4. WFF v1 Compatibility & Strict Integer `Font/@size`

Per official WFF documentation and Google Issue Tracker `#358594663`, the official WFF v1 XSD types `<Font size="...">` as an integer (`xs:int`), not a decimal float. Every `<Font size>` in `watchface.xml` is therefore emitted and verified as a strict positive integer (`^[1-9]\d*$`). All `<Ellipse>` marker coordinates and dimensions are likewise strict integers (minor odd dots in `roman_minimal` use `4×4` instead of `5×5` to avoid `.5` coordinates).

Key WFF v1 constraints respected:

* Zero nested `<ListConfiguration>` or `<BooleanConfiguration>` inside any option block (all multi-axis dispatch uses nested `<Condition>` elements referencing `[CONFIGURATION.*]`).
* Every `<Compare>` and `<Default>` branch wraps exactly one child element (Sunrise/Sunset pairs use a `<Group>` wrapper).
* Invariant dot markers (`roman_spacious`: 12 × `6×6`; `roman_minimal`: 8 × `8×8` + 12 × `4×4`; `arabic_spacious`: 12 × `6×6`) are factored **once per style** outside font/size dispatch.
* In `roman_classic`, `medium`, `large`, and `huge` collapse into a single `<Default>` branch per font to eliminate duplicate XML nodes and enforce the SAT-verified collision ceiling.

## 5. Size Matrices

### 5.1 Peripheral Numerals (`R ≈ 205`, `Huge = R 203` tuck)

| `dialStyle` | `Small` (80%) | `Medium` (100%) | `Large` (125%) | `Huge` (150%) | Layout Boxes (W×H) |
| :--- | ---: | ---: | ---: | ---: | :--- |
| `roman_classic` (`classic_bold` / `classic_serif`) | `16` | `18` | `18` (cap) | `18` (cap) | `72×26` (exact baseline) |
| `roman_classic` (`roman_lapidary`) | `15` | `17` | `17` (cap) | `17` (cap) | `72×26` (exact baseline) |
| `roman_classic` (`modern_sans` / `modern_bold`) | `14` | `16` | `16` (cap) | `16` (cap) | `72×26` (exact baseline) |
| `roman_spacious`, `roman_minimal` (all 5 fonts) | `16` | `20` | `25` | `30` | `72×26` / `80×32` / `96×38` / `114×44` (`R=203`) |
| `arabic_classic`, `arabic_spacious` (all 5 fonts) | `16` | `20` | `25` | `30` | `52×26` / `56×32` / `64×38` / `72×44` (`R=203`) |

Roman horological spelling (`IIII` and `XXIIII`) is preserved across all Roman styles.

### 5.2 Internal Texts (Exact Integer Proportional Scaling)

| Element | `Small` (80%) | `Medium` (100% baseline) | `Large` (125%) | `Huge` (150%) | Layout / Weight Rule |
| :--- | ---: | ---: | ---: | ---: | :--- |
| Orbiting digital clock (`digital_time`) | `24` | `30` | `38` | `45` | `150×36` / `150×44` / `170×54` / `190×64`; orbit center `(225, 365)`, `R=21.1`; `BOLD` when `modern_bold`; AOD `alpha="128"` |
| Solar times (`solar_layer`: SR/SS) | `18` | `22` | `28` | `33` | `110×28` / `110×32` / `124×42` / `136×48`; `BOLD` when `modern_bold`; AOD `alpha="0"` |
| Provisional / EMPTY `--:--` | `16` | `20` | `25` | `30` | Same scale-aligned boxes as SR/SS; `alpha="150"`; AOD `alpha="0"` |
| Slot 2 coordinates (`coordinates_layer`) | `13` | `16` | `20` | `24` | Strictly inside `160×68` centered at `(225, 140)` (`160×38` / `140×44` / `160×56` / `160×68`); `alpha="242"`; AOD `alpha="0"` |
| Slot 2 setup pill (`CONFIG.`) | `15` | `15` | `15` | `15` | Fixed `160×36` ergonomics |

## 6. Quantitative Geometric, SAT, and Multi-Resolution Analysis

Binary TTF tables (`head`, `hhea`, `OS/2`, `cmap`, `hmtx`) were analyzed via stdlib Python (`tools/watchface_gen/generate_watchface.py --verify --report`); `Pillow` is not installed locally. Conservative OEM estimators were used for `SYNC_TO_DEVICE`.

* **Collision sweep (`roman_classic`, `XXIII ↔ XXIIII`):** `classic_bold` reaches `+1.89 px` at `18 px` (collides at `-0.95 px` at `19 px` and `-3.79 px` at `20 px`); `classic_serif` is `+5.92 px` at `18 px`; `roman_lapidary` is `+9.62 px` at `17 px`; `modern_bold` (est.) is `+5.19 px` at `18 px` and capped at `16 px` for wide OEM font safety.
* **Expanded styles at `30 px` (`Huge`, `R=203`):**
  * Tightest bezel margin (`R=225`): `roman_spacious / modern_bold / huge(30px) XXIIII` at `r = 217.8 px` (`+7.17 px` margin).
  * Tightest dot-marker SAT gap: `roman_spacious / classic_bold / huge XXIIII ↔ dot[11]` = `+4.99 px`.
  * `arabic_classic` orientation transitions at `30 px` (`R=205` baseline check): `18(90°) ↔ 19(285°)` = `+13.61 px` (`modern_bold` est.) to `+23.75 px` (`roman_lapidary`); `6(90°) ↔ 7(285°)` = `+31.91 px` to `+35.72 px`.
* **Internal texts (all pass conservative bold estimators):**
  * Slot 2 `huge (24 px)`: worst-case string width `118.8 / 160 px` (`+41.2 px`), `2×capH = 34.6 / 68 px`, `2×lineH = 61.4 / 68 px`.
  * Solar `huge (33 px)`: bold `23:59` width `92.5 / 136 px`; Sunrise ends at `x = 188` and Sunset starts at `x = 262` (`37 px` from `x = 225` axis).
  * Digital clock `huge (45 px)` at `R = 21.1`: glyph top at `30 s` is `327.7` (`+8.7 px` below `brand_logo` bottom `319`); glyph bottom at `0 s` is `402.3` (`+14.9 px` above `XXIIII/24` glyph top `417.2` at `R=203`).

### Multi-Resolution Font Scaling Reference (`S_px = S_WFF × D_px / 450`)

| WFF `size` | `384 px` | `432 px` | `450 px` (design) | `480 px` (`SM-R965F`) |
| ---: | ---: | ---: | ---: | ---: |
| `13` | `11.1` | `12.5` | `13.0` | `13.9` |
| `16` | `13.7` | `15.4` | `16.0` | `17.1` |
| `18` | `15.4` | `17.3` | `18.0` | `19.2` |
| `20` | `17.1` | `19.2` | `20.0` | `21.3` |
| `22` | `18.8` | `21.1` | `22.0` | `23.5` |
| `24` | `20.5` | `23.0` | `24.0` | `25.6` |
| `25` | `21.3` | `24.0` | `25.0` | `26.7` |
| `28` | `23.9` | `26.9` | `28.0` | `29.9` |
| `30` | `25.6` | `28.8` | `30.0` | `32.0` |
| `33` | `28.2` | `31.7` | `33.0` | `35.2` |
| `38` | `32.4` | `36.5` | `38.0` | `40.5` |
| `45` | `38.4` | `43.2` | `45.0` | `48.0` |

## 7. Quantitative WFF v1 Budget & Generator

Deterministic generator and validator: `tools/watchface_gen/generate_watchface.py` (stdlib-only Python 3.10+):

```powershell
python tools\watchface_gen\generate_watchface.py --generate --verify --report
python tools\watchface_gen\generate_watchface.py --inspect-apks
```

| Metric | Baseline (`main@160c343`) | Phase 1 (`dialFontSize`) | Complete FEAT-4H (`dialStyle × dialFont × textSize`) |
| :--- | ---: | ---: | ---: |
| `watchface.xml` uncompressed | `67,389 B` | `119,043 B` | **`465,917 B`** |
| `watchface.xml` DEFLATE in APK | `5,025 B` *(ref. 2026-12-26)* | `7,280 B` | **`17,399 B`** |
| Lines | `1,284` | `1,781` | **`3,287`** |
| Total XML elements | `511` | `1,118` | **`6,092`** |
| `<PartText>` / `<Font>` / `<Text>` / `<Template>` | `82` | `226` | **`1,329`** *(max `24` peripheral + `5` internal active)* |
| `<ListConfiguration>` / `<ListOption>` | `2 / 6` | `3 / 9` | **`4 / 19`** |
| `<Condition>` / `<Compare>` / `<Expression>` | `2 / 2 / 2` | `5 / 8 / 8` | **`37 / 110 / 110`** |
| `<Ellipse>` | `6` | `6` | **`50`** *(44 factored style markers + 6 existing)* |
| Debug APK (`watchface-debug.apk`) | — | `890,232 B` | **`1,100,016 B`** |
| Release unsigned APK (`watchface-release-unsigned.apk`) | — | `820,064 B` | **`1,032,708 B`** |

*`watchface.xml` SHA-256:* `15e75b5034eacfda2fccc799255347288cc0da9b349baece806a6004c2ebc4f9` (verified idempotent across consecutive `--generate` runs).

## 8. Validation Evidence vs. Pending Work

### Verified (Static & Automated)

* **Idempotent generation & static verification (`--generate --verify --report`):** `1,000/1,000` logical configuration combinations (`5 dialStyle × 5 dialFont × 4 textSize × 5 themeColor × 2 modes` — static structural coverage, not independently rendered images), strict integer `Font/@size` and `Ellipse` coords, zero nested config blocks, exact open-font hashes & OFL license files, and geometric SAT/bezel/dot/orbit clearances (using parsed TTF tables for bundled fonts and conservative estimated metrics for `SYNC_TO_DEVICE`).
* **Android Studio inspections (`studio_analyze_file`):** `0` errors / `0` warnings on `watchface.xml` and `strings.xml`.
* **Unit regression tests (`--rerun-tasks`):** `:solar-engine:test` (`15 passed, 0 failed, 0 skipped`) and `:solar-provider:testDebugUnitTest` (`19 passed, 0 failed, 0 skipped`) — **`34/34` passed**.
* **Gradle builds:** `:watchface:assembleDebug` and `:watchface:assembleRelease` succeeded.
* **AAPT2 & `apksigner.jar` APK inspection:**
  * Debug APK: `1,100,016 B`, SHA-256 `c91c3b7e5244293de064d659d227345bdb9896ecf319c61e165c4cb1b0a2fbbe`, valid debug signature (`ccf4b1f3...`), `raw/watchface -> res/raw/watchface.xml` (`465,917 B` / `17,399 B` compressed, exact SHA-256 match).
  * Release unsigned APK: `1,032,708 B`, SHA-256 `b721cb2d4dab8444818ef5452e4b05ccb9d99da7ad016133f0b4222314067509`, unsigned (expected without release keystore), `raw/watchface -> res/li.xml` (`465,917 B` / `17,399 B` compressed, exact SHA-256 match).
  * Both APKs include `font/classic_bold`, `font/classic_serif`, `font/roman_lapidary`, zero proprietary fonts, all `dial_style_*`/`font_*`/`text_size_*` strings, `android:hasCode="false"`, `com.google.wear.watchface.format.version=1`, `standalone=true`, and zero `uses-permission`.
* **Git hygiene & integration scope:** `git diff --check` exited `0`. The FEAT-4H integration (`0f2f285` / `223e7e9`) added the previously untracked feature intake document (`Roman24hClock_Feature_Intake_20261229.md`, `blob 237251f4...`) to version control; Git metadata records its addition rather than its prior untracked content history. The `:solar-engine` and `:solar-provider` modules and `watchface/release/watchface-release.apk` remained unchanged between `160c343` and `223e7e9`.

### Pending (Not Executed)

* Official `wff-validator` XSD validation (Cycle 2).
* Wear OS emulator rendering & runtime profiling (especially verifying that `6,092` XML nodes / `1,329` `<PartText>` declarations inflate smoothly with low memory overhead in One UI 8 Watch).
* Physical Samsung Galaxy Watch 6 (`SM-R965F`, Android 16 / API 36, One UI 8 Watch) validation: all 10 visual-study variants (`A/A2`, `B/B2`, `C/C2`, `D`, `E`, `F`, `G`), `XXIII`/`XXIIII` spacing in `classic_bold`, `SYNC_TO_DEVICE` real glyph widths (`Modern` / `Modern Bold`), clipping of coordinates/solar/digital in `Huge`, palettes + `tintedNight`, lock screen redaction, AOD, configuration persistence across reboot, and Slot 2 single tap (without triggering unintended location acquisitions).
