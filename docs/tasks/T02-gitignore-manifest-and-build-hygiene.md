---
task_id: "T02"
title: "[T02] Fix .gitignore Native Module Trap, Prune Orphan JARs & Clean AGP 9 Manifest Debt"
epic: "Epic 0: Build Hygiene, 64-Bit ABIs & Test Foundation"
milestone: "Epic 0: Build Hygiene & Test Foundation"
priority: "P0"
labels: ["priority:P0-blocker", "epic:0-hygiene", "area:build"]
findings: ["F-BLD-01", "F-BLD-04", "F-BLD-05", "F-MAN-02", "F-MAN-03", "F-3RD-02"]
adrs: ["ADR-0008"]
blocked_by: ["T01"]
unblocks: ["T09", "T10", "T11"]
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T02] Fix `.gitignore` Native Module Trap, Prune Orphan JARs & Clean AGP 9 Manifest Debt

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — modernizing to Android 16+ (`SDK 36+`) and preparing a clean Open-Source core + 13 white-label Play Store apps.
- **Epic 0 Role**: Before Epic 2 upgrades bundled C/C++ libraries (`libexpat 2.6.4+` in `T09`) inside `fbreader/text-formats/`, we **must** defuse a dangerous 2017 trap in `.gitignore` (`line 32`) that silently ignores any newly created file inside `fbreader/text-formats/` (`F-BLD-01`). Simultaneously, this task cleans up AGP 9 manifest deprecation debt (`F-MAN-02`, `F-MAN-03`), removes an unreferenced orphan JAR on disk (`F-BLD-04`), removes bogus `aidl` blocks on non-AIDL modules (`F-BLD-05`), and deletes a dead `android.util.FloatMath` import (`F-3RD-02`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-BLD-01`, `F-BLD-04`, `F-BLD-05`, `F-MAN-02`, `F-MAN-03`, `F-3RD-02`)
  - [`docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`](../adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **White-Label Regime (`molitfelnic` Pre-Decoupling)**: Do not touch `molitfelnic`/`Molitfelnic` tokens or the 5 `git mv` paths.

## 3. Detailed Implementation Specification

1. **Fix [`.gitignore`](../../.gitignore) (`F-BLD-01`)**:
   - Remove `fbreader/text-formats/` (line 32) and obsolete pre-AGP flavor folders `fbreader/app/{arm64v8a,armv7a,fat,x86,x8664}/` (lines 33–37).
   - Add targeted intermediate build output rules:
     ```gitignore
     **/build/
     **/src/main/obj/
     **/src/main/libs/
     ```
   - Run `git status --untracked-files=all` after building to verify no stale build artifacts currently sit untracked under `fbreader/text-formats/`.
2. **Delete Orphaned JAR (`F-BLD-04`)**:
   - Delete `fbreader/common/libs/json-simple-1.1.1.jar` (unreferenced by Gradle; `:common` and `:app` already resolve `com.googlecode.json-simple:json-simple:1.1.1` from Maven). Do **not** delete `LingvoIntegration_2.5.2.12.jar` or `open-dictionary-api-1.2.1.jar` yet (handled in `T20`).
3. **Remove Dead `FloatMath` Import (`F-3RD-02`)**:
   - In [`third-party/AmbilWarna/src/yuku/ambilwarna/widget/AmbilWarnaPrefWidgetView.java`](../../third-party/AmbilWarna/src/yuku/ambilwarna/widget/AmbilWarnaPrefWidgetView.java) (line 8): remove unused `import android.util.FloatMath;`.
4. **Clean AGP 9 Manifest Attributes (`F-MAN-02`, `F-MAN-03`)**:
   - Remove `package="yuku.ambilwarna"` from [`third-party/AmbilWarna/AndroidManifest.xml`](../../third-party/AmbilWarna/AndroidManifest.xml) (line 2) — namespace is already declared in `third-party/AmbilWarna/build.gradle`.
   - Remove `package="group.pals.android.lib.ui.filechooser"` from [`third-party/android-filechooser/code/AndroidManifest.xml`](../../third-party/android-filechooser/code/AndroidManifest.xml) (line 8) — namespace is already declared in `third-party/android-filechooser/build.gradle`.
   - Remove invalid `android:launchMode="singleTask"` from `<service>` tags `ApiService` (line 53), `LibraryService` (line 191), and `ConfigService` (line 196) in [`fbreader/app/src/main/AndroidManifest.xml`](../../fbreader/app/src/main/AndroidManifest.xml).
5. **Clean Bogus `aidl` & Obsolete `multiDexEnabled` Configs (`F-BLD-05`)**:
   - Remove `buildFeatures { aidl = true }` and `main.aidl.srcDirs = ['src/main/java']` from [`fbreader/common/build.gradle`](../../fbreader/common/build.gradle) (0 `.aidl` files).
   - Remove `main.aidl.srcDirs = ['src/main/java']` from [`fbreader/resources/build.gradle`](../../fbreader/resources/build.gradle) and [`fbreader/text-formats/build.gradle`](../../fbreader/text-formats/build.gradle) (keep `aidl = true` ONLY in `:api` and `:app`).
   - Remove obsolete `multiDexEnabled true` from [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle) (line 95; native on ART `minSdk >= 21`).

## 4. Mandatory Automated Tests & Verification Gate
1. **Add Repo Hygiene Verification Test**:
   - Extend `scripts/verify_release_contracts.sh` (or add a dedicated `--check-repo-hygiene` mode / JUnit `RepoHygieneTest`) asserting:
     - `git check-ignore fbreader/text-formats/src/main/jni/NewProbeFile.cpp` exits with status `1` (NOT ignored!).
     - No `AndroidManifest.xml` across any of the 11 modules contains a `package=` attribute or `<service ... android:launchMode=`.
2. **Execute Verification Suite**:
   - `analyze_file` on modified Java/XML/Gradle files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --allow-32bit --allow-legacy-post-notifications`

## 5. Definition of Done
- [ ] `git check-ignore` no longer ignores new files under `fbreader/text-formats/`, while `git status` remains clean after `:app:assembleFatDebug`.
- [ ] All unit tests, Android Lint (`:app:lintFatDebug`), and binary contract checks pass with zero errors.
- [ ] Task marked `DONE` in `docs/tasks/T02-gitignore-manifest-and-build-hygiene.md` and `docs/tasks/README.md`.
