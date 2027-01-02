---
task_id: "T16"
title: "[T16] Implement Zero-Mutation -Pbrand=<App> Overlay Engine, <activity-alias> & whitelabel_build.sh"
epic: "Epic 3: Clean OSS Core Decoupling & Zero-Mutation -Pbrand Overlays"
milestone: "Epic 3: Clean OSS Core & -Pbrand White-Label Engine"
priority: "P1"
labels: ["priority:P1-high", "epic:3-clean-core-whitelabel", "area:whitelabel", "area:build"]
findings: ["F-WL-02", "F-WL-07", "F-SCR-04", "F-SCR-05"]
adrs: ["ADR-0006", "ADR-0001", "ADR-0009"]
blocked_by: ["T04", "T15"]
unblocks: ["T17", "T18"]
regime: "clean-core-plus-pbrand"
status: "DONE"
---

# [T16] Implement Zero-Mutation `-Pbrand=<App>` Overlay Engine, `<activity-alias>` & `whitelabel_build.sh`

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — uniting a 100% clean Open-Source `FBReader-Android-2` core (`T15`) with seamless, zero-mutation builds for all **13 live Google Play Orthodox apps** (`Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa`, `BibliotecaOrtodoxa_bibliotecaortodoxa`, `Pidalion`, `Sinaxar`, `Triodul`, `Mineiele`, `VietileSfintilor`, `Apostolul`, `Evanghelia`, `ColindeUraturiPlugusor`) and any future app added to `molitfelnic_to_any_app_res/`.
- **Epic 3 Role (Step 3 of 4)**: Supersedes [ADR-0001](../adr/0001-single-branch-white-label-template.md) (`molitfelnic_to_any_app.sh` `perl` + `git mv` over 186 tracked files) with [ADR-0006](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)'s `-Pbrand=<App>` Gradle property engine (`F-WL-07`), preserving **100% of Play Store external contracts** (`applicationId`, `<activity-alias>` launcher `ComponentName` `F-WL-02`, `<provider>` authority, intent action prefixes, zero permissions, and `epubs.list` staging quirks `F-SCR-04`, `F-SCR-05`) while leaving `git status` **100% untouched** and reusing compiled C++ `.so` outputs across all 13 apps!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md`](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md) (**Read Section "Decision Outcome" & every table row carefully!**)
  - [`docs/play_store_contracts.json`](../play_store_contracts.json) (**Every single variant's output APK must match this golden specification 100%!**)
  - [`docs/HISTORY_AND_DIVERGENCE.md`](../HISTORY_AND_DIVERGENCE.md) (§4 Production Play Store Contract Matrix & `scripts/*` Quirks)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-WL-02`, `F-WL-07`, `F-SCR-04`, `F-SCR-05`)
  - [`.agents/skills/white-label-app-build/SKILL.md`](../../.agents/skills/white-label-app-build/SKILL.md)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.

## 3. Detailed Implementation Specification

### 3.1. Root `build.gradle` `ext.brandConfig` Resolver
Parse `-Pbrand=<TargetApp>` (default `""` = Clean OSS Core):
- **Mode 0 (`brand == ""`, Clean OSS Core)**:
  - `isWhiteLabel = false`, `appId = "org.fbreader.open"`, `actionPrefix = "android.fbreader.action"`, `searchAuthority = "org.fbreader.open.BookSearchHintProvider"`, `launcherAlias = ""`.
- **Mode 1 (`brand == "BibliotecaOrtodoxa_bibliotecaortodoxa"`, Legacy Flagship)**:
  - Reads `molitfelnic_to_any_app_res/BibliotecaOrtodoxa_bibliotecaortodoxa/{name.metadata, epub_first_internal_path.list, epubs.list}`.
  - `isWhiteLabel = true`, `appId = "org.geometerplus.zlibrary.ui.android.aplicatii.romanesti"`, `actionPrefix = "android.fbreader.action"`, `searchAuthority = "org.nicolae.test.BookSearchHintProvider"`, **`launcherAlias = ""`** (**CRITICAL**: `FBReader` itself is the exported `MAIN`/`LAUNCHER` activity — do NOT add an `<activity-alias>` named `FBReader` or Android Manifest Merger / PackageManager will fail with duplicate component name!).
- **Mode 2 (12 Standard White-Label Apps: `Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, etc.)**:
  - Reads `molitfelnic_to_any_app_res/${brand}/{name.metadata, epub_first_internal_path.list, epubs.list}`.
  - `appCamel = NEWAPP_CAMEL.trim()`, `appSmall = appCamel.toLowerCase(Locale.ROOT)`.
  - `isWhiteLabel = true`, `appId = "org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_${appSmall}"`, `actionPrefix = "android.mfbreader${appSmall}.action"`, `searchAuthority = "org.nicolae.search_${appSmall}.BookSearchHintProvider"`, **`launcherAlias = "org.geometerplus.android.fbreader.FBReader${appCamel}"`**.
- Wire `brandConfig` into:
  - `:api/build.gradle`: `buildConfigField`s `FBREADER_DEFAULT_PACKAGE` and `FBREADER_ACTION_PREFIX`.
  - `:app/build.gradle`: `applicationId`, `manifestPlaceholders` (`actionPrefix`, `searchAuthority`, `launcherAlias`), and white-label `resValue` overrides (`app_name`, `search_hint`, `first_bundled_book_path`, `forced_locale = "ro_RO"`, `crash_report_email = "aplicatii.romanesti@gmail.com"`, `default_finger_scrolling = "byFlick"`, `enable_immersive_sticky = true`, `enable_clutter_free_menu = true`, `enable_network_library = false`, `enable_tips = false`, `enable_external_file_intents = false`, `search_suggest_authority`, `search_suggest_intent_action`, `search_settings_description = "Biblioteca Ortodoxa"`, `search_voice_language = "ro"`).

### 3.2. Manifest Merger Overlays (`<activity-alias>` Launcher Contract `F-WL-02`)
- **`fbreader/app/src/whitelabel/AndroidManifest.xml`** (included when `brandConfig.isWhiteLabel == true`): ensures zero network/storage permissions (`tools:node="remove"` on `INTERNET`, `ACCESS_NETWORK_STATE`, etc.).
- **`fbreader/app/src/whitelabelAlias/AndroidManifest.xml`** (included **ONLY** when `brandConfig.launcherAlias != ""`, i.e., the 12 suffixed apps):
  - Removes `MAIN`/`LAUNCHER` `<intent-filter>` from `<activity android:name="org.geometerplus.android.fbreader.FBReader">` via `tools:node="remove"`.
  - Declares `<activity-alias android:name="${launcherAlias}" android:targetActivity="org.geometerplus.android.fbreader.FBReader" android:icon="@drawable/fbreader" android:label="@string/app_name" android:exported="true">` with `MAIN` + `LAUNCHER`!

### 3.3. Build-Directory Staging Task `prepareBrandAssetsAndRes` (`F-SCR-04`, `F-SCR-05`)
Stages into `fbreader/app/build/generated/whitelabel/${brand}/{res,assets}` (wired into `:app` `sourceSets` when `isWhiteLabel == true`, never touching `src/main/`!):
1. **Icons**: Copies ONLY `drawable-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/*.png` from `molitfelnic_to_any_app_res/${brand}/` (skipping obsolete `drawable-ldpi/`, `*.png.kra` Krita files, `AppIcons/`, and stale XML folders). Also clean up the stale 2018 `layout/`, `layout-large/`, `xml/`, `values/`, `drawable/` directories in `molitfelnic_to_any_app_res/BibliotecaOrtodoxa_bibliotecaortodoxa/` and move `.png.kra` files out of `drawable-*dpi/` into `AppIcons/`.
2. **Intro & Bundled EPUBs**:
   - Stages Romanian Orthodox `HowTO` `intro-ro.epub` (preserved under `scripts/resources/` or `molitfelnic_to_any_app_res/_shared/assets/data/intro/`).
   - Parses `epubs.list` safely: handles missing trailing EOF newlines (`Apostolul`, `Sinaxar`), unescapes `\ ` -> `' '`, resolves source books from `-PbooksDir` (defaulting to `~/Books`, with optional `-PallowEmptyBooks=true` for CI/IDE contract-only builds when `~/Books` is absent!), verifies CRC/`cksum` against `~/Books_with_HowTO` when present, and implements all **3 GNU `cp -rfp` modes**:
     - `.` -> copies contents of `booksDir` into `.../assets/data/SDCard/Books/`
     - `<Subdir>/` (directory) -> copies into `.../assets/data/SDCard/Books/<Subdir>/`
     - `<Subdir>/<File>.epub` (single file) -> copies flattened to `.../assets/data/SDCard/Books/<File>.epub`

### 3.4. Next-Gen Zero-Mutation Release Script (`scripts/whitelabel_build.sh`) & Docs Update
- Create `scripts/whitelabel_build.sh` (and update `scripts/build_all_molitfelnic_based.sh` / `scripts/dockerbuild.sh` + `.agents/skills/white-label-app-build/SKILL.md` + `AGENTS.md`) to build one or all 13 apps via `-Pbrand="$app"` inside Docker (or host Android Studio!) with automatic `scripts/verify_release_contracts.sh "$app" <apk>` verification after every build and **zero `git reset --hard` / `perl` / `git mv`**.

## 4. Mandatory Automated Tests & Verification Gate
1. **Contract Matrix Verification Across All Archetypes**:
   - Build and run `scripts/verify_release_contracts.sh` against:
     1. Clean Core (`./gradlew :app:assembleFatDebug` -> `verify_release_contracts.sh CleanCore ...`)
     2. `Molitfelnic` (`./gradlew -Pbrand=Molitfelnic -PallowEmptyBooks=true :app:assembleFatDebug` -> `verify_release_contracts.sh Molitfelnic ...`)
     3. `Liturghier` (`./gradlew -Pbrand=Liturghier -PallowEmptyBooks=true :app:assembleFatDebug` -> `verify_release_contracts.sh Liturghier ...`)
     4. `BibliaOrtodoxa` (`./gradlew -Pbrand=BibliaOrtodoxa -PallowEmptyBooks=true :app:assembleFatDebug` -> `verify_release_contracts.sh BibliaOrtodoxa ...`)
     5. `BibliotecaOrtodoxa_bibliotecaortodoxa` (`./gradlew -Pbrand=BibliotecaOrtodoxa_bibliotecaortodoxa -PallowEmptyBooks=true :app:assembleFatDebug` -> `verify_release_contracts.sh BibliotecaOrtodoxa_bibliotecaortodoxa ...`)
   - Assert `git status --porcelain` is **100% empty** after running all 5 builds!
2. **Write `EpubsListParserAndStagingTest.java`**:
   - Unit-test all 13 production `molitfelnic_to_any_app_res/*/name.metadata`, `epubs.list`, and `epub_first_internal_path.list` files against a mock `Books/` folder (including missing trailing newlines in `Apostolul`/`Sinaxar`, `\ ` escaped spaces, `.` full-tree mode, `Biblia/` subfolder mode, and `Slujbe/Liturgher...` flattened mode), verifying `first_bundled_book_path` matches the staged path for every single app!
3. **Live Emulator Upgrade & Launcher Shortcut Test** *(if emulator available)*:
   - Install a pre-decoupling `Liturghier` debug APK (`FBReaderLiturghier` direct activity), create a bookmark, then `adb install -r` the new `-Pbrand=Liturghier` APK (`FBReaderLiturghier` `<activity-alias>` -> `FBReader`), launch explicitly via `adb shell am start -n org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_liturghier/org.geometerplus.android.fbreader.FBReaderLiturghier`, and verify the reader opens with the bookmark intact!

## 5. Definition of Done
- [x] Clean Core and all 13 white-label variants pass `verify_release_contracts.sh` against `docs/play_store_contracts.json` with zero tracked files dirtied.
- [x] `EpubsListParserAndStagingTest` validates all 13 variants' metadata and staging rules.
- [x] [ADR-0001](../adr/0001-single-branch-white-label-template.md) status updated to `Superseded by ADR-0006`, [ADR-0006](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md) updated to `Accepted`, and `.agents/skills/white-label-app-build/SKILL.md` + `AGENTS.md` updated.
- [x] Task marked `DONE` in `docs/tasks/T16-zero-mutation-pbrand-overlay-engine.md` and `docs/tasks/README.md`.
