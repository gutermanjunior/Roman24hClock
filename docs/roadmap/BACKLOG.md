# Feature and Issue Backlog — Roman 24h Clock Day-Night

Living, version-controlled backlog reconciled against actual repository source code and experimental evidence. For the overarching nine-cycle engineering plan and controlled reprioritization history, see [ROADMAP.md](ROADMAP.md).

> **Historical identifier note:** Identifiers `4A`–`4G` originated in the initial post-core Cycle 4 feature breakdown (`Roman24hClock_Guia_de_Retomada_v1.0.pdf`, 2026-12-25) and were later extended with proposals `4H` and `4I`. They are preserved as permanent feature identifiers and do not represent sequential strategic roadmap cycles.

## Feature Backlog (`4A`–`4I`)

| ID | Feature | Implementation Status | Experimental Validation Status | Priority | Specification |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **4A** | Configurable color palettes and styles (`themeColor`, `tintedNight`, `dialFont`, `showLogo`) | **Implemented** (`main@160c343`) | **Partially experimentally validated** (full 5-palette active/AOD visual sign-off pending) | P2 | [FEAT-4A-color-palettes.md](features/FEAT-4A-color-palettes.md) |
| **4B** | Customizable seconds, orbit, and AOD | **Partially implemented** (`showDigitalClock` toggle present; seconds/orbit/AOD controls **Planned**) | Not validated as full feature | P2 | *To be specified* |
| **4C** | Daylight duration, solar transit, and next event | **Planned** | Not applicable | P2 | *To be specified* |
| **4D** | Twilight and additional astronomical features | **Planned** | Not applicable | P3 | *To be specified* |
| **4E** | Date, battery, and optional complications | **Planned** | Not applicable | P3 | *To be specified* |
| **4F** | Manual mode and companion application | **Deferred** (on demand) | Not applicable | P3 | *To be specified* |
| **4G** | Central geographic coordinates (Slot 2 `LONG_TEXT`, `showCoordinates`, unified setup/manual refresh) | **Implemented & Automatically tested** (`CoordinateFormatterTest` 6/6, `Slot2ContractTest` 3/3) | **Partially experimentally validated** on Galaxy Watch 6 (remaining `EXP-MANUAL-002` checks pending) | P2 | [FEAT-4G-geographic-coordinates.md](features/FEAT-4G-geographic-coordinates.md) |
| **4H** | Dial styles, bold open typography, and unified proportional text scaling (`dialStyle`, `dialFont` incl. `classic_bold` Liberation Serif Bold OFL & `modern_bold`, `textSize` 80/100/125/150%) | **Implemented & Integrated (`main@223e7e9`, PR #5)** — structurally verified (`1,000/1,000` logical combinations, geometric SAT/bezel/orbit checks), JVM-tested (`34/34`), built (Debug/Release) & AAPT2-inspected; archived locally and on `origin` at `archive/feature/configurable-dial-font-size` | **Pending** (official `wff-validator` XSD schema validation, Wear OS emulator profiling & Galaxy Watch 6 physical validation of all 10 visual-study variants) | P2 | [FEAT-4H-configurable-dial-font-size.md](features/FEAT-4H-configurable-dial-font-size.md) |
| **4I** | Coordinate display resolution (coarser rounding / optional tenths of arcminute) | **Proposed** (intake 2026-12-29) | Not applicable | P2 | *To be specified* |

## Diagnostic and Release Backlog Items

| ID | Item | Status | Target Cycle | Notes |
| :--- | :--- | :--- | :---: | :--- |
| **TST-HAPTIC-01** | Imperceptible manual refresh haptic feedback on Galaxy Watch 6 | **Proposed** (open investigation; root cause unconfirmed) | Cycle 3 | Taps and Toasts observed; physical click not felt. Investigate interruption filter, vibrator availability, system preferences, and timing without adding acquisitions. |
| **REL-PACK-01** | Coordinated distribution of `:solar-provider` and `:watchface` packages | **Proposed** (open option) | Cycles 5–7 | Compare coordinated archive vs integrated / AAB / Play Store delivery constraints and cross-package signer rules. |

## Historical Reconciliation Notes

* **4A & 4G:** Previously listed as "Proposta aprovada" in the 2026-12-25 backlog snapshot; both were implemented prior to `main@160c343` (commits `28db4ce`, `837d96e`, `d48042d`, `160c343`) and are reconciled above with separate implementation and experimental-validation statuses.
* **4H extensions:** Unified proportional text scaling (`textSize`) for peripheral numerals, solar event times, coordinates, and the orbiting digital clock is already implemented and integrated in `main@223e7e9`. Proposed future independent per-element size or thickness controls (separate overrides for solar event times, coordinates, digital clock, logo size, hand thickness, solar ray thickness, or distinct active/ambient typography) remain unapproved future items outside the integrated `4H` scope.
* **4I documentation note:** When editing `CoordinateFormatter` documentation under `4I`, align the example longitude rounding (`23° 35′ S` and `46° 39′ W`).

## Deferred Items (No Current Justification)

* Dedicated phone companion app, external server, continuous background location tracking, and lunar phase rendering — reopen only with explicit user justification after core and stabilization cycles conclude.
