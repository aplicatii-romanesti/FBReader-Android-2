---
task_id: "T04"
title: "[T04] Fix Release Orchestration Script Bugs (build_all_molitfelnic_based.sh & dockerbuild.sh)"
epic: "Epic 0: Build Hygiene, 64-Bit ABIs & Test Foundation"
milestone: "Epic 0: Build Hygiene & Test Foundation"
priority: "P0"
labels: ["priority:P0-blocker", "epic:0-hygiene", "area:whitelabel", "area:build"]
findings: ["F-SCR-01", "F-SCR-02", "F-SCR-03"]
adrs: ["ADR-0001"]
blocked_by: ["T01"]
unblocks: ["T16"]
regime: "molitfelnic-pre-decoupling"
status: "DONE"
---

# [T04] Fix Release Orchestration Script Bugs (`build_all_molitfelnic_based.sh` & `dockerbuild.sh`)

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — until Epic 3 (`T16`) replaces in-place source mutations with `-Pbrand=<App>`, official Play Store release builds run `scripts/build_all_molitfelnic_based.sh` -> `scripts/molitfelnic_to_any_app.sh` -> `scripts/dockerbuild.sh` in `/home/aplicatii-romanesti/FBReader-Android-2/scripts`.
- **Epic 0 Role**: Our audit uncovered three concrete operational bugs in the active release orchestration scripts (`F-SCR-01`, `F-SCR-02`, `F-SCR-03`) that waste a full Docker APK+AAB build cycle on every batch run, invert `apk`/`aab` single-artifact builds, and risk mid-batch `git pull` aborts on a dirty working tree. Fixing these now ensures intermediate SDK 36+ hotfix releases (after Epic 1/2, even before Epic 3) run cleanly and deterministically.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`.agents/skills/white-label-app-build/SKILL.md`](../../.agents/skills/white-label-app-build/SKILL.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-SCR-01`, `F-SCR-02`, `F-SCR-03`)
  - [`scripts/build_all_molitfelnic_based.sh`](../../scripts/build_all_molitfelnic_based.sh) & [`scripts/dockerbuild.sh`](../../scripts/dockerbuild.sh)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Scope Rule**: Do **NOT** modify `scripts/molitfelnic_to_any_app.sh` in this task (its token replacement rules remain untouched until `T16` introduces `whitelabel_build.sh`).

## 3. Detailed Implementation Specification

1. **Deduplicate `Molitfelnic` in [`scripts/build_all_molitfelnic_based.sh`](../../scripts/build_all_molitfelnic_based.sh) (`F-SCR-01`, line 7)**:
   - Currently:
     ```bash
     APPS_M_BASED=(Molitfelnic $(ls -d ../molitfelnic_to_any_app_res/[A-Z]* | cut -d/ -f3) )
     ```
     Because `../molitfelnic_to_any_app_res/Molitfelnic` also matches `[A-Z]*`, `Molitfelnic` is built **twice** (14 builds instead of 13!).
   - Fix so `Molitfelnic` runs first (as canary) and is excluded from the remaining `[A-Z]*` list (e.g., `grep -vx 'Molitfelnic'`), yielding exact 13 unique apps.
2. **Fix Inverted `apk` / `aab` Argument Switch in [`scripts/dockerbuild.sh`](../../scripts/dockerbuild.sh) (`F-SCR-02`, lines 23–34)**:
   - Currently:
     ```bash
     case $1 in
     apk)
       RELEASE_TYPE="aab"
       ;;
     aab)
       RELEASE_TYPE="apk"
       ;;
     ```
   - Fix to `apk) RELEASE_TYPE="apk" ;;` and `aab) RELEASE_TYPE="aab" ;;`, and guard lines 129–144 (`ls`/`cp`/`ln` of `.apk` and `.aab`) on `$RELEASE_TYPE` so requesting `apk`-only or `aab`-only does not fail `set -e` trying to copy the skipped artifact!
3. **Remove Dirty-Tree `git pull` Inside Per-App `dockerbuild.sh` (`F-SCR-03`, lines 43–50)**:
   - `build_all_molitfelnic_based.sh` calls `molitfelnic_to_any_app.sh "$app"` (which mutates 186 tracked files!) **before** calling `dockerbuild.sh "$app"`. Running `git pull` inside `dockerbuild.sh` while 186 tracked files are modified fails if `origin/molitfelnic` advances mid-batch and adds 4 seconds of `sleep` per app.
   - Perform any optional `git fetch`/`pull` check **once** at the top of `build_all_molitfelnic_based.sh` (before the loop, only when the tree is clean) or skip `git pull` inside `dockerbuild.sh` when `git status --porcelain` is non-empty.

## 4. Mandatory Automated Tests & Verification Gate
1. **Create Automated Script Regression Test `scripts/test_build_scripts.sh`**:
   - Validates `bash -n scripts/build_all_molitfelnic_based.sh scripts/dockerbuild.sh scripts/molitfelnic_to_any_app.sh` (and `shellcheck` if installed).
   - Tests the app-discovery expression against `molitfelnic_to_any_app_res/`, asserting:
     - Total discovered apps == `13`.
     - `Molitfelnic` appears **exactly once** (at index 0).
     - `_Template` is **not** included.
   - Unit-tests `dockerbuild.sh`'s argument parser in a subshell/function harness verifying `apk -> RELEASE_TYPE=apk`, `aab -> RELEASE_TYPE=aab`, and omitted arg -> `RELEASE_TYPE=""` (builds both).
2. **Execute Verification Suite**:
   - `./scripts/test_build_scripts.sh`
   - `./gradlew testFatDebugUnitTest`

## 5. Definition of Done
- [ ] `scripts/test_build_scripts.sh` passes 100% of assertions (`bash -n`, 13 unique apps, `apk`/`aab` CLI routing).
- [ ] Existing Gradle unit test suite continues passing.
- [ ] Task marked `DONE` in `docs/tasks/T04-fix-release-orchestration-scripts.md` and `docs/tasks/README.md`.
