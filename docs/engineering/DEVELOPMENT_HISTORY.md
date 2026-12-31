# Development History

Roman 24h Clock Day-Night

This document records the major engineering milestones of Roman24hClock,
including architectural decisions, functional development, experimental
investigations, and repository consolidation.

It complements the Git commit history by explaining the technical
significance of selected milestones and distinguishing implementation,
integration, and experimental validation.

## 1. Project Origins

Roman24hClock began as an independent Wear OS engineering effort to faithfully adapt a minimalist 24-hour analog watch face design (originally prototyped on Facer) into a declarative, energy-conscious Watch Face Format (WFF) application.

Key design invariants were established from the start: noon (`XII` / `12`) at `0°` (top), midnight (`XXIIII` / `24`) at `180°` (bottom), clockwise time progression, floating skeletonized hands, horological Roman spelling (`IIII` and `XXIIII`), and dynamic daytime/nighttime solar geometry driven by local geographic data rather than fixed coordinates or fictitious solar values.

## 2. Migration to Watch Face Format

The repository was initialized on 25 December 2026 (`aa7f91e`) as a native Watch Face Format v1 project (`com.google.wear.watchface.format.version = 1`, `android:hasCode="false"`), keeping the watch face package strictly resource-only with zero executable application code.

Initial project standards and the solar feasibility probe were recorded in `e9bb2af`, followed by early watch face prototypes and solar validation scripts (`456e9a8`, `5ca8f01`) and binding solar geometry to a complication slot (`33837ee`, merged via pull request #1 at `3edd0b2`).

## 3. Astronomical Calculation Engine

To separate astronomical mathematics from Android framework APIs and preserve determinism, the project introduced the standalone Kotlin/JVM module `:solar-engine` alongside `:watchface`.

The engine models solar states explicitly (`Normal`, `PolarDay`, `PolarNight`, `SingleEvent`, `Unavailable`) and provides pure coordinate formatting. Development was integrated into `main` through pull requests #2 (`d254419`) and #3 (`c55f302`), followed by Cycle 1–2 hardening, location policy, privacy safeguards, and unit tests (`5662c22`).

## 4. Location Provider and Complication Architecture

The `:solar-provider` Wear OS module encapsulates location acquisition, permission management, caching, single-flight refresh coordination, cooldown handling, and complication publishing via `SolarComplicationService`.

Subsequent commits established the native customization baseline and core visual architecture:

- Configurable color palettes and shielding of Slot 1 (`isCustomizable="FALSE"`, `28db4ce`, FEAT-4A).
- Central geographic coordinates inside the solar disc (`837d96e`, FEAT-4G).
- Dial font selection, metallic brand logo preservation, boolean visibility toggles, and tap interaction adjustments (`d48042d`).
- Solar fallback and preview improvements (`52fd14a`, `d5cc6a6`).
- Preservation of WFF resources in release APK builds (`deb11d2`).
- Brand logo asset update and WFF `Text` alignment normalization (`d06b6e5`).

## 5. Manual Location Refresh

Manual tap-to-refresh on the geographic coordinates area, native feedback handling, and provisional solar fallback for invalid or unavailable `RANGED_VALUE` payloads were developed on branch `feature/manual-location-refresh` (implementation commits `928458f`, `77e995b`, `7b2bfd9`, `688a213`, `c6d1da6`, and `6274317`).

The corresponding tracked repository state was integrated into `main` via squash merge `160c343` (pull request #4). Both `6274317` and `160c343` resolve to the exact same Git tree (`3b9eec0c28e9487da5359d87d94ead3985d03894`). The original development history is preserved locally and on `origin` via annotated archive tag `archive/feature/manual-location-refresh`.

As documented in [EXP-MANUAL-002.md](../experiments/EXP-MANUAL-002.md), compilation, JVM tests, APK installation, and automatic location acquisition were observed on the primary reference device; however, manual tap continuity, Toast behavior under varying notification permissions, imperceptible haptic feedback (`TST-HAPTIC-01`), concurrency, timeout recovery, and paired battery measurements remain pending experimental validation.

## 6. Watch Face Integrity and Historical Incidents

During debugging on 28 December 2026, checkpoint commit `7b2bfd9` (`wip: checkpoint antes de depurar boot loop e fallback da watchface`) recorded an empty, zero-byte `watchface/src/main/res/raw/watchface.xml` (`blob e69de29bb2d1d6434b8b29ae775ad8c2e48c5391`, size `0`).

The file was restored in `688a213` (`67,389` bytes, `blob 2963cf9808dd6a97ef977b2ba1c5568fff2c1105`), which also unified the Slot 2/3 interaction contract into a single WFF v1 `LONG_TEXT` / `EMPTY` Slot 2. This incident motivates the planned Cycle 2 WFF integrity validation pipeline (`wff-validator` XSD checks and non-empty resource guards).

## 7. Dial Customization and Accessibility

FEAT-4H expanded native WFF v1 customization from font-family selection into three orthogonal `ListConfiguration` controls: `dialStyle` (`roman_classic`, `roman_spacious`, `roman_minimal`, `arabic_classic`, `arabic_spacious`), `dialFont` (`classic_bold` using open-source Liberation Serif Bold v2.1.5 under SIL OFL 1.1, `classic_serif`, `roman_lapidary`, `modern_sans`, `modern_bold`), and `textSize` (`small`, `medium`, `large`, `huge` using strict integer `xs:int` `Font/@size` scaling).

The deterministic generator and static verifier `tools/watchface_gen/generate_watchface.py` enforces open-font licensing, zero nested configuration blocks, SAT collision clearances (capping `roman_classic` to avoid `XXIII`/`XXIIII` collisions), radial bezel bounds (`R=203` tuck on `Huge`), Slot 2 `160×68` containment, and `1,000/1,000` logical combination coverage.

Development commit `0f2f285` on `feature/configurable-dial-font-size` was integrated into `main` via squash merge `223e7e9` (pull request #5). Both commits reference the identical Git tree (`7ed2008c63477ac02d04786d38458d903c2884a5`). The original development commit is preserved locally and on `origin` via annotated archive tag `archive/feature/configurable-dial-font-size`.

## 8. Repository Consolidation

On 30 December 2026, the local repository was consolidated around `main` (`223e7e9689ae3313102e37687b5f07d2c227642c`) without rewriting history, discarding commits, or altering application source code. Two fully merged branches (`experiment/wff-solar-probe` and `feat/solar-engine`) and two tree-equivalent squashed branches (`feature/manual-location-refresh` and `feature/configurable-dial-font-size`, preserved via annotated archive tags) were removed locally, followed by consolidation documentation commits `de4a09d` through `1114a93`.

In a separate subsequent remote synchronization event on 30 December 2026, documentation commits `de4a09d` through `1114a93` (establishing `1114a93f80e2fc1992ea2728233844663d1310e0` as the verified historical consolidation baseline) and both annotated archive tags (`89605d81...` → `6274317` and `ba166307...` → `0f2f285`) were published to `origin`, and the four redundant remote branches were removed. Details and recovery guidance are recorded in [REPOSITORY_CONSOLIDATION.md](REPOSITORY_CONSOLIDATION.md).

## 9. Remaining Validation Requirements

Consolidated source integrity, automated unit tests (`:solar-engine:test` `15/15`, `:solar-provider:testDebugUnitTest` `19/19`), Gradle Debug/Release assemblies, WFF static structural and geometric checks (`1,000/1,000` logical configuration combinations using parsed bundled TTF tables and estimated device-font metrics), and `aapt2` APK inspections do not substitute for observed runtime rendering or official schema validation. The following remain pending:

- Official WFF v1 XSD validation via `wff-validator` (Cycle 2).
- Wear OS emulator rendering and runtime memory inflation profiling for FEAT-4H (`6,092` XML elements / `1,329` `<PartText>` declarations).
- Physical validation on Samsung Galaxy Watch 6 (`SM-R965F`, Android 16 / API 36, One UI 8 Watch): all 10 FEAT-4H visual-study variants, `XXIII`/`XXIIII` spacing in `classic_bold`, `SYNC_TO_DEVICE` glyph widths, `Huge` internal text fit, palettes and `tintedNight`, lock screen redaction, AOD behavior, persistence across reboot, and Slot 2 manual refresh tap behavior.
- Remaining `EXP-MANUAL-002` checks, `TST-HAPTIC-01` root-cause investigation, and paired battery measurements.
- Progressive English standardization of remaining legacy documentation and `:solar-provider` user-facing strings (Cycle 4).

## 10. Historical References

| Date | Milestone | Git reference | Engineering significance |
| :--- | :--- | :--- | :--- |
| 25 December 2026 | Project initialization | `aa7f91e` | Initialized native declarative WFF v1 watch face project. |
| 25 December 2026 | Standards and probe plan | `e9bb2af` | Established engineering instructions and solar feasibility probe plan. |
| 25 December 2026 | Solar probe and slot binding | `33837ee` (impl.) / `3edd0b2` (PR #1 merge) | Bound solar geometry to complication slot and switched numeral font. |
| 26 December 2026 | Solar engine and Cycle 4 backlog | `c70c03c` (impl.) / `d254419` (PR #2) / `c55f302` (PR #3) | Integrated `:solar-engine` and initial Cycle 4 roadmap specifications. |
| 26 December 2026 | Core hardening and tests | `5662c22` | Completed location policy, privacy safeguards, and unit tests. |
| 26 December 2026 | Color palettes and coordinates | `28db4ce`, `837d96e`, `d48042d` | Added FEAT-4A palettes, shielded Slot 1, FEAT-4G coordinates, dial fonts, toggles, and metallic logo. |
| 26–27 December 2026 | Release packaging and logo alignment | `deb11d2`, `d06b6e5` | Preserved WFF resources in release builds and normalized `Text` alignment. |
| 27–28 December 2026 | Manual refresh and solar fallback | `928458f`, `77e995b` | Implemented manual location refresh with native feedback and provisional solar fallback. |
| 28 December 2026 | Zero-byte `watchface.xml` incident | `7b2bfd9` | WIP checkpoint recorded empty `watchface.xml` (`0` bytes); later restored. |
| 28 December 2026 | Restoration and unified Slot 2 | `688a213` | Restored `watchface.xml` (`67,389` bytes) and unified Slot 2/3 interaction in WFF v1. |
| 29 December 2026 | Phase 2 reconciliation and PR #4 | `6274317` (impl.) / `160c343` (PR #4 squash) | Integrated manual location refresh and fallback; tree `3b9eec0c...` preserved at `archive/feature/manual-location-refresh`. |
| 30 December 2026 | FEAT-4H and PR #5 | `0f2f285` (impl.) / `223e7e9` (PR #5 squash) | Integrated dial styles, Liberation Serif Bold (OFL), and proportional integer text scaling; tree `7ed2008c...` preserved at `archive/feature/configurable-dial-font-size`. |
| 30 December 2026 | Local repository consolidation | `de4a09d`–`1114a93` (see [REPOSITORY_CONSOLIDATION.md](REPOSITORY_CONSOLIDATION.md)) | Consolidated local repository around `main`, archived squashed branches via annotated tags, removed 4 redundant local branches, and documented GitHub Flow. |
| 30 December 2026 | Remote repository synchronization | `1114a93` (`origin/main`), tags `89605d81...` & `ba166307...` | Published consolidation documentation commits (`de4a09d`–`1114a93`) and both annotated archive tags to `origin`, removed 4 redundant remote branches, and verified live parity at historical baseline `1114a93`. |

Related specifications and experiment records:

- [ADR-001.md](../architecture/ADR-001.md)
- [ER_R24_001_v0.2.md](../specifications/ER_R24_001_v0.2.md)
- [EXP-SOLAR-001.md](../experiments/EXP-SOLAR-001.md)
- [EXP-MANUAL-002.md](../experiments/EXP-MANUAL-002.md)
- [ROADMAP.md](../roadmap/ROADMAP.md)
- [BACKLOG.md](../roadmap/BACKLOG.md)
- [FEAT-4H-configurable-dial-font-size.md](../roadmap/features/FEAT-4H-configurable-dial-font-size.md)
