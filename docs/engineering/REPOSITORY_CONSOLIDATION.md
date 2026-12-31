# Repository History Consolidation

This engineering record documents the controlled consolidation of the
Roman24hClock Git repository around a single canonical development branch.

The consolidation preserves relevant historical development commits while
reducing redundant active references and establishing a predictable
workflow for future development.

## 1. Consolidation Date

30 December 2026 (`2026-12-30`).

## 2. Motivation

Accumulated merged and squash-merged local feature branches obscured the canonical development timeline in Git graphs and IDE clients. Consolidating locally around `main` improves day-to-day navigability while preserving full traceability of pre-squash development history and historical incidents.

## 3. Original Repository Topology

Before local consolidation:

- Active branch: `feature/configurable-dial-font-size` (`0f2f285685fcde13e2d2f6cf0fd34ab10698d162`).
- Local branches (`5`): `main`, `experiment/wff-solar-probe`, `feat/solar-engine`, `feature/manual-location-refresh`, `feature/configurable-dial-font-size`.
- Remote-tracking branches (`5`): exact SHA parity with local branches and live `origin` queries.
- Tags: none.
- Stashes: none.
- Worktrees: single registered worktree.
- Repository integrity: `git fsck --full` exited `0` (five benign dangling blobs; zero missing or corrupt objects).

## 4. Canonical Application Baseline

- Canonical branch: `main`.
- Canonical application commit (`BASE`): `223e7e9689ae3313102e37687b5f07d2c227642c` (`feat(watchface): add dial styles, Liberation Serif Bold, and proportional text scaling (FEAT-4H) (#5)`).
- Tracked tree ID: `7ed2008c63477ac02d04786d38458d903c2884a5` (`98` tracked files).
- Remote parity prior to consolidation: `main` matched `origin/main` (`0 ahead / 0 behind`); no fast-forward merge was required.
- Zero functional merges were performed during consolidation.

## 5. Branch Classification

| Branch | Original SHA | Category | Integration reference | Local action |
| :--- | :--- | :---: | :--- | :--- |
| `main` | `223e7e9` (`223e7e9689ae3313102e37687b5f07d2c227642c`) | Canonical | PR #5 (`223e7e9`) | Retained and activated |
| `experiment/wff-solar-probe` | `33837ee` (`33837ee79f45595d6c964c4d35145ef06ac1f4d3`) | A (merged) | PR #1 (`3edd0b2`) | Removed with `git branch -d` |
| `feat/solar-engine` | `c70c03c` (`c70c03cd2b3c1c24e5dac7288200dc1fd545697f`) | A (merged) | PR #2 (`d254419`), PR #3 (`c55f302`) | Removed with `git branch -d` |
| `feature/manual-location-refresh` | `6274317` (`6274317b31e88a0c26dc112ec5c252441644ce31`) | B (tree-equivalent) | PR #4 (`160c343`) | Archived with annotated tag, then removed with `git branch -D` |
| `feature/configurable-dial-font-size` | `0f2f285` (`0f2f285685fcde13e2d2f6cf0fd34ab10698d162`) | B (tree-equivalent) | PR #5 (`223e7e9`) | Archived with annotated tag, then removed with `git branch -D` |

## 6. Verified Tree-Equivalence Findings

Two squash-merged branches were verified via `git rev-parse '<rev>^{tree}'` and empty `git diff --stat` comparisons:

- `feature/manual-location-refresh` (`6274317`) and `160c343` (PR #4) both reference tree `3b9eec0c28e9487da5359d87d94ead3985d03894`.
- `feature/configurable-dial-font-size` (`0f2f285`) and `223e7e9` (PR #5) both reference tree `7ed2008c63477ac02d04786d38458d903c2884a5`.

No unique tracked source changes existed outside `main`. Consequently, no redundant merge commits were manufactured.

## 7. Historical Archive References

Two annotated archive tags (not product releases) were created locally during consolidation and subsequently published to `origin` to preserve the pre-squash development chains:

| Archive tag | Target commit | Tag object | Integration commit | Availability |
| :--- | :--- | :--- | :--- | :--- |
| `archive/feature/manual-location-refresh` | `6274317b31e88a0c26dc112ec5c252441644ce31` | `89605d81bc0cda533a9288ac0067952a6f176731` | `160c343d0d262a7ac5515bff2d5f56cf1d457e56` | Local and `origin` |
| `archive/feature/configurable-dial-font-size` | `0f2f285685fcde13e2d2f6cf0fd34ab10698d162` | `ba1663072e24564816faf9e6afac50c63f57c2be` | `223e7e9689ae3313102e37687b5f07d2c227642c` | Local and `origin` |

Both tags were verified locally with `git cat-file -t` (confirming type `tag`), `git rev-parse '<tag>^{commit}'`, and `git show --no-patch`, and verified remotely via `git ls-remote --tags origin` with identical tag object IDs and peeled targets.

## 8. Local Branch Cleanup

After verifying a private offline Git bundle backup and passing an independent `git clone --mirror` restoration test, the four redundant local branches were removed one at a time (`experiment/wff-solar-probe`, `feat/solar-engine` via `-d`; `feature/manual-location-refresh`, `feature/configurable-dial-font-size` via `-D` after archive tag verification).

Local branch count was reduced from `5` to `1` (`main`).

### 8.1 Subsequent Remote Synchronization (30 December 2026)

Following the initial local-only consolidation, a separate owner-executed remote synchronization event on 30 December 2026 aligned `origin` with the consolidated local repository:

- Published the local consolidation documentation commits (`de4a09d`, `291f027`, `cf172d5`, and `1114a93`) on `main`, establishing `1114a93f80e2fc1992ea2728233844663d1310e0` as the verified historical consolidation baseline.
- Published both annotated historical archive tags to `origin` with verified parity against their original local tag object IDs and peeled commit targets (`archive/feature/manual-location-refresh` `89605d81bc0cda533a9288ac0067952a6f176731` → `6274317b31e88a0c26dc112ec5c252441644ce31`; `archive/feature/configurable-dial-font-size` `ba1663072e24564816faf9e6afac50c63f57c2be` → `0f2f285685fcde13e2d2f6cf0fd34ab10698d162`).
- Removed the four redundant remote branches (`experiment/wff-solar-probe`, `feat/solar-engine`, `feature/manual-location-refresh`, and `feature/configurable-dial-font-size`) from `origin`.
- Confirmed live remote synchronization via `git ls-remote --heads --tags origin` showing `main` (`1114a93f80e2fc1992ea2728233844663d1310e0`) as the sole remote branch alongside both annotated archive tags, matching local `main` and `origin/main` at that baseline.

## 9. Application Integrity Checks

Consolidation modified documentation files only; zero executable code, WFF XML resources, font assets, manifests, build scripts, or agent instructions were changed.

Critical baseline checks executed against `BASE` (`223e7e9`):

- `watchface/src/main/res/raw/watchface.xml`: `465,917` bytes, SHA-256 `15e75b5034eacfda2fccc799255347288cc0da9b349baece806a6004c2ebc4f9`.
- `watchface/src/main/AndroidManifest.xml`: `android:hasCode="false"`, `com.google.wear.watchface.format.version = 1`, `standalone = true`, zero `uses-permission`.
- Three SIL OFL 1.1 bundled fonts preserved (`classic_bold.ttf`, `classic_serif.ttf`, `roman_lapidary.ttf`); zero proprietary fonts bundled.

## 10. Automated Validation Evidence

Executed on the canonical baseline prior to documentation commits:

- `python -B tools/watchface_gen/generate_watchface.py --verify`: `PASS` (`1,000/1,000` logical combinations, SAT/bezel/dot/orbit checks, strict integer `Font/@size`).
- `:solar-engine:test --rerun-tasks`: `15 passed, 0 skipped, 0 failed`.
- `:solar-provider:testDebugUnitTest --rerun-tasks`: `19 passed, 0 skipped, 0 failed`.
- `:watchface:assembleDebug`, `:watchface:assembleRelease`, and `:solar-provider:assembleDebug`: succeeded.
- `aapt2` APK inspection (`--inspect-apks`): exact `raw/watchface` SHA-256 parity (`465,917 B` uncompressed / `17,399 B` DEFLATE) and manifest invariants confirmed in both `:watchface` APKs.

## 11. Known Limitations

- **Two-stage consolidation scope:** The initial consolidation was intentionally executed locally without remote mutations. Remote publication of documentation commits `de4a09d` through `1114a93`, publication of both annotated archive tags, and controlled removal of the four redundant remote branches were completed in a separate subsequent remote synchronization event on 30 December 2026 (see Section 8.1).
- **Historical GitHub PR API metadata:** `gh` CLI was unavailable/unauthenticated during consolidation; PR numbers were verified from local Git merge and commit messages.
- **Pending product validation:** Official `wff-validator` XSD checks (Cycle 2), Wear OS emulator profiling, and Samsung Galaxy Watch 6 physical testing of FEAT-4H and remaining `EXP-MANUAL-002` items remain open.
- **Legacy documentation language:** Existing Portuguese sections in `README.md`, older experiment records, and `:solar-provider/src/main/res/values/strings.xml` remain outside the consolidation scope (tracked under Cycle 4).

## 12. Recovery Procedure

Every removed branch remains recoverable through either `main`, an annotated archive tag (preserved locally and on `origin`), or an offline Git bundle backup.

To restore an archived branch under a new name without altering `main` or existing tags:

```powershell
git branch recovered/<branch-name> 'archive/feature/<branch-name>^{commit}'
```

To inspect an archived development commit directly:

```powershell
git show --no-patch 'archive/feature/<branch-name>'
git log --oneline -10 'archive/feature/<branch-name>^{commit}'
```

To perform an isolated recovery from a stored Git bundle backup:

```powershell
git bundle verify "<path-to-bundle>"
git clone --mirror "<path-to-bundle>" "<isolated-restore-directory>"
```

## 13. Future Maintenance Principles

- Keep `main` clean, buildable, and always matching the canonical baseline.
- Follow the lightweight GitHub Flow defined in [CONTRIBUTING.md](../../CONTRIBUTING.md).
- Create an annotated `archive/<branch-name>` tag before deleting any local squash-merged branch whose intermediate commits carry debugging or experimental value.
- Never rewrite published history on `main`.
- Keep private backup paths, raw logs, and machine-specific identifiers outside tracked repository files.
