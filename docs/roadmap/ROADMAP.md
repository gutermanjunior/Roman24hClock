# Strategic Engineering Roadmap — Roman 24h Clock Day-Night

Authoritative English roadmap reconciling the nine-cycle engineering plan with historical post-core feature identifiers (`4A`–`4I`) and actual repository evidence.

## Relationship Between Historical Feature IDs and Strategic Cycles

Earlier project documents (see [BACKLOG.md](BACKLOG.md)) grouped post-core visual and functional enhancements under historical "Cycle 4" identifiers (`4A` through `4G`, later extended with proposed items `4H` and `4I`). Those identifiers are **stable feature IDs**, not sequential release-cycle numbers in the current nine-cycle strategic roadmap below. Historical IDs are preserved to maintain traceability across commits, pull requests, and specifications.

## Controlled Reprioritization Notice

Following completion of **Cycle 1** (`main@160c343`), the project owner authorized implementing **FEAT-4H** ahead of **Cycle 2 (WFF integrity validation)**.

* FEAT-4H was implemented and integrated into `main` through pull request #5 (`223e7e9`).
* The original development history is preserved locally and on `origin` via annotated archive tag `archive/feature/configurable-dial-font-size` (`0f2f285`).
* **Cycle 2 is NOT completed** and remains the next planned infrastructure cycle.
* Strategic cycle numbering (Cycles 1–9) is preserved without renumbering.

## Nine-Cycle Strategic Roadmap

| Cycle | Focus | Status | Evidence / Notes |
| :---: | :--- | :--- | :--- |
| **1** | Functional baseline (solar engine, provider, unified Slot 2 interaction, provisional solar fallback, manual location refresh) | **Completed** (baseline) / **Partially experimentally validated** | Consolidated on `main` via PR #4 (`160c343`). Debug APKs built and installed on Galaxy Watch 6; automatic acquisition, coordinate tap, and Toasts observed; full manual interaction & battery matrix in [EXP-MANUAL-002.md](../experiments/EXP-MANUAL-002.md) remains pending. |
| **—** | *Controlled reprioritization:* **FEAT-4H** — Dial styles (`dialStyle`), licensed bold typography (`classic_bold` / `modern_bold`), and proportional integer text scaling (`textSize`) | **Implemented & Integrated** (`main@223e7e9`, PR #5; structurally verified `1,000/1,000` logical combinations, JVM-tested, built & AAPT2-inspected; schema, emulator & physical validation pending) | Integrated via PR #5 (`223e7e9`); original history archived at `archive/feature/configurable-dial-font-size` (`0f2f285`); generator `tools/watchface_gen/generate_watchface.py`; see [FEAT-4H-configurable-dial-font-size.md](features/FEAT-4H-configurable-dial-font-size.md). |
| **2** | WFF integrity validation (`wff-validator` XSD checks, non-empty/structural guards in build pipeline) | **Planned** (not completed) | Preliminary specification prepared; planned branch `build/wff-integrity-validation` not yet created. Protects against regressions like historical zero-byte `watchface.xml` (`7b2bfd9`). |
| **3** | Emulator validation, Logcat diagnostics, and regression testing | **Planned** | Includes `TST-HAPTIC-01` (imperceptible manual refresh haptic feedback on Galaxy Watch 6) and remaining `EXP-MANUAL-002` runtime tests. |
| **4** | Comprehensive English standardization | **Planned** (partially started progressively) | `:watchface` `values/strings.xml`, `watchface.xml` comments, and roadmap docs updated progressively during `FEAT-4H`; `:solar-provider` `strings.xml` (coupled to Slot 2 contract) and legacy docs remain for Cycle 4. |
| **5** | Packaging and distribution strategy | **Planned** | Evaluates `REL-PACK-01` (coordinated two-package distribution vs integrated/AAB/Play constraints). |
| **6** | Application identity, versioning, and signing | **Planned** | Production package IDs, versioning policy, release signing configuration, and cross-package trust verification. |
| **7** | Controlled clean installation on Galaxy Watch 6 | **Planned** | Clean-slate verification after recovery planning and signing alignment. |
| **8** | Energy efficiency and refinements | **Planned** | Paired 8–12 h battery measurements and AOD / refresh refinements. |
| **9** | Publication readiness | **Planned** | Licensing audit (including font licenses), privacy compliance, Play store checks, and release sign-off. |

## Recommended Next Steps

1. Begin **Cycle 2** on a dedicated `build/wff-integrity-validation` branch from `main` to integrate official WFF v1 XSD validation (`wff-validator`) and automated XML/APK integrity checks.
2. Physically validate **FEAT-4H** (already integrated on `main@223e7e9` via PR #5) on the Samsung Galaxy Watch 6 (`SM-R965F`, Android 16 / API 36, One UI 8 Watch), covering all 10 visual-study variants (`A/A2`, `B/B2`, `C/C2`, `D`, `E`, `F`, `G`), `XXIII`/`XXIIII` spacing in `classic_bold`, `SYNC_TO_DEVICE` real widths, `Large`/`Huge` clipping checks, palettes/`tintedNight`, lock screen redaction, AOD, persistence, and Slot 2 single tap; open a focused `fix/` branch only if physical validation reveals visual clipping or crowding.
3. Execute **Cycle 3** emulator/Logcat diagnostics, including `TST-HAPTIC-01` and remaining `EXP-MANUAL-002` experiments.
