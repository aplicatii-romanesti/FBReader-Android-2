---
task_id: "T20"
title: "[T20] Prune Dead Subsystems (HTTPD, Legacy Network/Sync, DragSort, FileChooser), Vendored JARs & SDK < 36 Shims"
epic: "Epic 5: Dead-Code Pruning, UI Framework Refresh & UX Backlog"
milestone: "Epic 5: Codebase Pruning, UI Refresh & UX Polish"
priority: "P2"
labels: ["priority:P2-medium", "epic:5-cleanup-ux", "area:build"]
findings: ["F-DEAD-01", "F-DEAD-02", "F-DEAD-03", "F-DEAD-04", "F-3RD-01", "F-3RD-04", "F-BLD-06"]
adrs: ["ADR-0004", "ADR-0005"]
blocked_by: ["T17", "T19"]
unblocks: ["T21", "T23"]
regime: "clean-core-plus-pbrand"
status: "TODO"
---

# [T20] Prune Dead Subsystems (`HTTPD`, Legacy Network/Sync, `DragSort`, `FileChooser`), Vendored JARs & SDK < 36 Shims

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — cutting ~35–45% of unreachable 2010–2014 code, retiring 2 entire `third-party/*` modules (`:drag-sort-listview`, `:android-filechooser`), deleting all 6 legacy `.jar` files, and centralizing Gradle dependencies in `gradle/libs.versions.toml` for long-term maintainability.
- **Epic 5 Role**: Now that `T06` severed ghost service calls, `T17` added zero-permission SAF book import, and `T03` locked `minSdk = 36`, massive swathes of legacy code are 100% dead weight (`F-DEAD-01`..`04`, `F-3RD-01`, `F-3RD-04`, `F-BLD-06`). Removing them simplifies every future refactor, speeds up compilation, and shrinks the APK further.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-DEAD-01`, `F-DEAD-02`, `F-DEAD-03`, `F-DEAD-04`, `F-3RD-01`, `F-3RD-04`, `F-BLD-06`)
  - [`docs/adr/0004-zero-permission-offline-privacy-posture.md`](../adr/0004-zero-permission-offline-privacy-posture.md) & [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.

## 3. Detailed Implementation Specification

1. **Delete Double-Dead `DataService` / `NanoHTTPD` (`F-DEAD-01`)**:
   - Delete `fbreader/app/src/main/java/org/geometerplus/android/fbreader/httpd/` (`DataService`, `DataServer`, `DataUtil`, `DataInterface.aidl`), `OpenVideoAction.java`, `getCoverUrl` in `LibraryInterface.aidl`, and `fbreader/app/libs/nanohttpd-2.0.5.jar`.
2. **Retire `:drag-sort-listview` & Dead 2012 Apache-HTTP Network/Sync/Tips Stack (`F-DEAD-02`, `F-DEAD-04`, `F-3RD-01`)**:
   - Remove `:drag-sort-listview` from `settings.gradle` and `fbreader/app/build.gradle`, and delete `third-party/drag-sort-listview/`.
   - Remove dead `org.geometerplus.fbreader.network.*`, `org.geometerplus.android.fbreader.network.*`, `org.geometerplus.android.fbreader.sync.*`, `zlibrary.core.network.*`, `SQLiteCookieDatabase`, `tips/` (`TipsActivity`, `TipsManager`), `pdfparse.jar` (`PDFPlugin` external stub), `httpmime-4.2.5.jar`, `com.googlecode.json-simple:json-simple:1.1.1`, `useLibrary 'org.apache.http.legacy'`, `<uses-library android:name="org.apache.http.legacy"/>`, and the commented-out L274–409 block in `AndroidManifest.xml`. *(Note: full `DeviceType`, E-Ink/`Nook2Util`, YotaPhone, trackball, capacitive button lights, `TelephonyManager`, and Ant cleanup is scoped cleanly in parallelizable [`T23`](T23-remove-legacy-hardware-and-ant-remnants.md).)*
3. **Replace Legacy External Dictionary SDK JARs with Native `Intent.ACTION_PROCESS_TEXT` (`F-DEAD-03`)**:
   - Delete `fbreader/common/libs/LingvoIntegration_2.5.2.12.jar` and `open-dictionary-api-1.2.1.jar`.
   - Implement dictionary / translation lookup (`SelectionTranslateAction` / `DictionaryUtil`) via standard Android `Intent.ACTION_PROCESS_TEXT` (`Intent.EXTRA_PROCESS_TEXT`, `Intent.EXTRA_PROCESS_TEXT_READONLY = true`) with graceful toast fallback when no handler is installed — zero third-party JARs and zero `<queries>` needed!
4. **Retire `:android-filechooser` (~5,100 LOC) via SAF Wallpaper Picker (`F-3RD-04`)**:
   - In `preferences/background/Chooser.java`: replace `FileChooserUtil` with zero-permission `Intent.ACTION_OPEN_DOCUMENT` (`image/*`), copying the selected wallpaper into `<filesDir>/Wallpapers/`!
   - Remove broken `/sdcard` directory pickers from `PreferenceActivity` (`directoriesScreen`) and simplify `FixBooksDirectoryActivity` to reset to `Paths.internalBooksDirectory(this)`.
   - Remove `:android-filechooser` from `settings.gradle`, `fbreader/app/build.gradle`, and `AndroidManifest.xml`, and delete `third-party/android-filechooser/`.
5. **Clean `< 36` `SDK_INT` Branches, `api` Leakage & Introduce `gradle/libs.versions.toml` (`F-DEAD-04`, `F-BLD-06`)**:
   - Remove all 17 dead `Build.VERSION.SDK_INT < 36` branches and `Class.forName("android.os.AsyncTask")` in `ZLAndroidApplication.java:43`.
   - Replace `androidx.legacy:legacy-support-v4:1.0.0` with explicit modern AndroidX artifacts in `gradle/libs.versions.toml`, and change `:app/build.gradle`'s `api project(...)` declarations to `implementation project(...)`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `ProcessTextAndWallpaperImportTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - Verify text-selection translation fires `Intent.ACTION_PROCESS_TEXT` with `EXTRA_PROCESS_TEXT` matching selected word/phrase and handles `ActivityNotFoundException` gracefully without crashing.
   - Verify custom wallpaper import copies a `content://` PNG stream into `<filesDir>/Wallpapers/` and sets the background option cleanly.
   - Assert **zero** `.jar` files remain under `fbreader/app/libs/` or `fbreader/common/libs/`.
2. **Execute Verification Suite**:
   - `./gradlew clean testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`
   - `./gradlew -Pbrand=Molitfelnic -PallowEmptyBooks=true :app:assembleFatDebug && ./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] All 6 legacy `.jar` files, `:drag-sort-listview`, `:android-filechooser`, `org.apache.http.legacy`, `legacy-support-v4`, and dead `httpd/`/`network/`/`sync/`/`tips/` code are removed cleanly.
- [ ] Module count drops from 11 -> 9 modules (and `docs/ARCHITECTURE.md` + `AGENTS.md` module tables are updated in the same commit).
- [ ] All unit tests, lint, and Clean Core + White-Label contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md` and `docs/tasks/README.md`.
