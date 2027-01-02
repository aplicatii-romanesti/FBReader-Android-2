---
task_id: "T15"
title: "[T15] Restore Brand-Neutral Upstream Packages & FBReader Classes on main"
epic: "Epic 3: Clean OSS Core Decoupling & Zero-Mutation -Pbrand Overlays"
milestone: "Epic 3: Clean OSS Core & -Pbrand White-Label Engine"
priority: "P1"
labels: ["priority:P1-high", "epic:3-clean-core-whitelabel", "area:whitelabel"]
findings: ["F-WL-01", "F-WL-02"]
adrs: ["ADR-0006"]
blocked_by: ["T14"]
unblocks: ["T16"]
regime: "clean-core"
status: "DONE"
---

# [T15] Restore Brand-Neutral Upstream Packages & `FBReader` Classes on `main`

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — making the repository's default build a **100% clean, brand-neutral, modern Open-Source `FBReader-Android-2` alternative** to `geometer/FBReader-Android-2` (`v2.6.15`).
- **Epic 3 Role (Step 2 of 4)**: Now that `T14` extracted every behavioral and string customization into `brand_config.xml` and `BuildConfig`, `T15` removes all pre-AGP package/class pollution (`romanesti_molitfelnic`, `FBReaderMolitfelnic`, `FBReaderApplicationMolitfelnic`, `org.nicolae.search_molitfelnic`, and the 5 accidental regex fossils) across `:app` and `:common` (`F-WL-01`), setting `brand_config.xml` defaults to Clean OSS Core (`org.fbreader.open`, system locale, standard FBReader defaults). Next, `T16` wires `-Pbrand=<App>` and `<activity-alias>` (`F-WL-02`) on top of this clean core!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md`](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)
  - [`docs/HISTORY_AND_DIVERGENCE.md`](../HISTORY_AND_DIVERGENCE.md) (§3 **Bucket C** items 1–6, 14, 15)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-WL-01`, `F-WL-02`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Use `git mv` for File Moves**: Use `git mv` when moving the 30 renamed Java files back to their clean upstream locations so `git log --follow` preserves the entire 17-year upstream + 9-year fork blame history!

## 3. Detailed Implementation Specification

1. **Unify `:app` Compile `namespace` & Default Clean-Core `applicationId`**:
   - In [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle):
     - Set `namespace = 'org.geometerplus.zlibrary.ui.android'`.
     - Set default `applicationId = 'org.fbreader.open'` (to be dynamically overridden per white-label brand via `-Pbrand=<App>` in `T16`).
   - In [`fbreader/api/build.gradle`](../../fbreader/api/build.gradle):
     - Default `FBREADER_DEFAULT_PACKAGE` = `"org.fbreader.open"` and `FBREADER_ACTION_PREFIX` = `"android.fbreader.action"`.
2. **Restore Upstream ZLibrary, App, and Search Packages via `git mv`**:
   - `git mv` the **3 classes** in `fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/{network,view}` -> `fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/{network,view}` (and update `<org.geometerplus.zlibrary.ui.android.view.ZLAndroidWidget>` in `fbreader/app/src/main/res/layout/main.xml`).
   - `git mv` the **25 classes** in `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/{error,image,library,util,view}` -> `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/{error,image,library,util,view}` (and update `BugReportActivity` in `fbreader/common/src/main/AndroidManifest.xml`).
   - `git mv` `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/{BookSearchHintProvider,LocalLibrarySearchActivity}.java` -> `fbreader/app/src/main/java/org/geometerplus/android/fbreader/search/`.
   - `git mv` `FBReaderMolitfelnic.java` -> `FBReader.java` and `FBReaderApplicationMolitfelnic.java` -> `FBReaderApplication.java`, updating imports and references across `:app` and `:common`.
   - Use `${actionPrefix}` and `${searchAuthority}` manifest placeholders in `fbreader/app/src/main/AndroidManifest.xml`.
3. **Clean Up the 5 Accidental Global-Regex Fossils & Brand URLs**:
   - `DataInterface.aidl:2` & `BookDownloaderInterface.aidl:2`: restore copyright notice `FBReader.ORG Limited`.
   - `ZLNetworkUtil.java`: restore `"FBReader"`.
   - `SyncService.java:45`: restore `"FBReader.Sync"`.
   - `BookReadingErrorActivity.java:47` & `ZLAndroidWidget.java`: restore `"FBReader"`.
   - `fbreader/resources/src/main/assets/resources/application/en.xml` (lines 849–864): restore neutral open-source FBReader links (moving `bibliotecaortodoxa.ro` / `aplicatii.romanesti@gmail.com` overrides to white-label brand config).
   - Set `res/values/brand_config.xml` defaults to Clean OSS Core (`app_name = "FBReader"`, `forced_locale = ""`, `first_bundled_book_path = ""`, `default_finger_scrolling = "byTapAndFlick"`, `enable_clutter_free_menu = false`).
   - Restore neutral open-source FBReader launcher icon in `fbreader/app/src/main/res/drawable-*dpi/fbreader.png` (`git show 90779f9ed:fbreader/app/src/main/res/drawable-xhdpi/fbreader.png` from upstream history! note `molitfelnic_to_any_app_res/Molitfelnic/drawable-*dpi/fbreader.png` already preserves `Molitfelnic`'s Orthodox icon safely!).

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `CleanCoreBrandNeutralityTest.java` (`fbreader/app/src/test/java/...`)**:
   - Walks all source/resource/manifest files under `fbreader/` and `third-party/` and asserts **zero occurrences** (case-insensitive) of `molitfelnic`, `nicolae`, `aplicatii.romanesti`, `bibliotecaortodoxa`, or `getFirstFileBookReplaceTOKEN`!
   - *(Note: `molitfelnic_to_any_app_res/`, `docs/`, `AGENTS.md`, `PrivacyPolicy.md`, and `scripts/` remain outside `fbreader/`, where brand definitions belong.)*
2. **Update & Run Full Test Suite + CleanCore Binary Contract Verification**:
   - Update test imports (`FBReaderMolitfelnic` -> `FBReader`).
   - `./gradlew clean testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [x] `CleanCoreBrandNeutralityTest` proves `fbreader/` and `third-party/` are 100% free of `molitfelnic` / `aplicatii.romanesti` / `nicolae` identifiers.
- [x] `./gradlew :app:assembleFatDebug` builds a pure, system-locale, brand-neutral Open-Source `FBReader` APK passing `verify_release_contracts.sh CleanCore`.
- [x] `git log --follow fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReader.java` traces unbroken history back to 2009.
- [x] Task marked `DONE` in `docs/tasks/T15-restore-clean-upstream-packages-and-classes.md` and `docs/tasks/README.md`.
