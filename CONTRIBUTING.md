# Contributing to Roman24hClock

Roman24hClock follows a lightweight GitHub Flow centered on a single
canonical development branch.

Development work is organized into focused, short-lived branches.
Changes are reviewed, validated, and integrated into main while preserving
the project's functional baseline and relevant engineering history.

## 1. Canonical Branch

`main` is the permanent canonical development branch.

- Do not establish a permanent `develop` branch.
- Do not create permanent branches for roadmap cycles.
- Keep `main` in a buildable, verified state reflecting the current accepted baseline.

## 2. Temporary Branch Naming

Use lowercase English branch names with hyphens and one of the standard prefixes:

```text
feature/<descriptive-name>
fix/<descriptive-name>
build/<descriptive-name>
docs/<descriptive-name>
refactor/<descriptive-name>
test/<descriptive-name>
perf/<descriptive-name>
experiment/<descriptive-name>
chore/<descriptive-name>
```

Prefer one primary active development task at a time. Additional concurrent branches are acceptable when justified by independent work.

## 3. Development Lifecycle

1. Start from a clean and synchronized `main`.
2. Select a defined backlog item from [docs/roadmap/BACKLOG.md](docs/roadmap/BACKLOG.md).
3. Create a focused temporary branch using a standard prefix.
4. Make small, atomic, and coherent changes.
5. Review the complete diff (`git diff --stat`, `git diff --check`, and line-by-line review).
6. Run relevant automated tests (for example `:solar-engine:test`, `:solar-provider:testDebugUnitTest`, and `python -B tools/watchface_gen/generate_watchface.py --verify`).
7. Verify application resources and generated APK contents when applicable (`--inspect-apks`).
8. Update affected specifications, roadmap, or engineering documentation.
9. Submit the branch for review (e.g., via pull request).
10. Integrate into `main` using an appropriate merge strategy.
11. Verify the resulting canonical baseline on `main`.
12. Preserve meaningful pre-squash development history with an archive tag when justified.
13. Remove redundant temporary branches after verifying integration or archival.
14. Return to `main` before starting the next task.

## 4. Commit and Language Conventions

- Write all repository-owned content in professional English (commit messages, documentation, comments, scripts, and user-facing `:watchface` labels).
- Follow imperative Conventional Commit titles (`feat(watchface): ...`, `fix(solar-provider): ...`, `docs(roadmap): ...`, `build(wff): ...`, `test(solar-engine): ...`).
- Provide separate **Summary** and **Description** fields compatible with GitHub Desktop.
- Never claim unperformed tests or physical-device validations passed. Distinguish static checks, JVM tests, builds, APK inspections, emulator runs, and physical watch tests.
- Never commit credentials, signing keys, local SDK paths, or proprietary fonts.

## 5. Merge Strategy

Choose the strategy that best preserves clarity and traceability; do not apply one strategy mechanically to every task:

- **Squash merge:** preferred for cohesive changes whose intermediate WIP commits do not need to appear individually in the canonical `main` history.
- **Regular merge:** preferred when individual development commits carry meaningful historical milestones worth keeping reachable directly on `main`.
- **Fast-forward:** appropriate for clean linear updates with no conflicting divergence.

## 6. Historical References and Tags

Use tags deliberately with distinct namespaces:

- `archive/<original-branch-name>` — annotated historical archive preserving a pre-squash or retired development branch tip (not a product release).
- `milestone/<descriptive-name>` — justified engineering milestones only.
- `vMAJOR.MINOR.PATCH` — deliberate product releases only.

Never delete, move, or force-overwrite existing tags.

## 7. Planning and Reference Discipline

Each repository mechanism serves a distinct purpose:

- **Roadmap** ([docs/roadmap/ROADMAP.md](docs/roadmap/ROADMAP.md)) defines strategic priorities and cycle order.
- **Backlog** ([docs/roadmap/BACKLOG.md](docs/roadmap/BACKLOG.md)) tracks pending features, diagnostics, and status distinctions (implementation vs. experimental validation).
- **Branches** represent active, temporary development work.
- **Historical tags** preserve selected development states outside the active branch list.

## 8. Engineering Safeguards

Always observe the repository rules in [AGENTS.md](AGENTS.md), including keeping `:watchface` strictly declarative (`android:hasCode="false"`, WFF v1), verifying official WFF schemas before introducing new attributes, preserving automatic local solar data (no fixed coordinates or fictitious values), and avoiding destructive Git history rewrites on shared branches.
