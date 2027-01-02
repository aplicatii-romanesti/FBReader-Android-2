---
name: white-label-app-build
description: >-
  Use this skill when building, troubleshooting, modifying, or adding white-label
  Orthodox eBook app variants (such as Liturghier, Molitfelnic, BibliaOrtodoxa,
  or BibliotecaOrtodoxa_bibliotecaortodoxa), editing build scripts under scripts/,
  updating molitfelnic_to_any_app_res/, or diagnosing official Docker build failures.
---

# White-Label Multi-App Build Runbook (Zero-Mutation `-Pbrand=<App>` Engine)

As of **Epic 3 (`T14`–`T17`, [ADR-0006](../../docs/adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md))**, this repository is a **clean, brand-neutral Open-Source `FBReader-Android-2` core** (`org.fbreader.open`) that builds all **13+ Romanian Orthodox Play Store apps** via **zero-mutation Gradle `-Pbrand=<App>` overlays** (`build/generated/whitelabel/<App>/`) with zero `git reset --hard`, zero `perl` regexes, and zero `git mv` working-tree mutations.

## 1. Quick Build Commands (Host IDE or Official Docker)

- **Clean Open-Source Core (no `-Pbrand`)**:
  ```bash
  ./gradlew :app:assembleFatDebug
  bash scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --check-repo-hygiene
  ```
- **Single White-Label Variant on Host (Debug / Contract Check)**:
  ```bash
  ./gradlew -Pbrand=Liturghier -PallowEmptyBooks=true :app:assembleFatDebug
  bash scripts/verify_release_contracts.sh Liturghier fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk
  ```
  *(Omit `-PallowEmptyBooks=true` and pass `-PbooksDir=~/Books` when bundling real EPUBs from `~/Books/`.)*
- **Zero-Mutation Batch Release Script (`scripts/whitelabel_build.sh`)**:
  ```bash
  # Build & verify one app in Docker (both APK & AAB):
  ./scripts/whitelabel_build.sh --docker --release Liturghier

  # Build & verify all 13 Play Store apps in Docker:
  ./scripts/whitelabel_build.sh --docker --release

  # Host debug smoke build without ~/Books/:
  ./scripts/whitelabel_build.sh --host --debug --type apk --allow-empty-books Molitfelnic Liturghier
  ```
- **Strict Secrets Policy**: NEVER read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`. Home-directory signing templates: `~/local.properties.docker` (release APK), `~/local.properties.docker.upload.aab` (Play Store AAB), `~/local.properties.outsidedocker` (host Android Studio).

## 2. How the `-Pbrand=<App>` Engine Works (`ADR-0006`)

1. **Root `build.gradle` (`project.ext.brandConfig`)**:
   - **Mode 0 (Clean Core, no `-Pbrand`)**: `applicationId = org.fbreader.open`, `actionPrefix = android.fbreader.action`, `searchAuthority = org.fbreader.open.BookSearchHintProvider`, direct `MAIN`/`LAUNCHER` on `FBReader`, `enable_external_file_intents = true`.
   - **Mode 1 (`-Pbrand=BibliotecaOrtodoxa_bibliotecaortodoxa`)**: `applicationId = org.geometerplus.zlibrary.ui.android.aplicatii.romanesti`, `actionPrefix = android.fbreader.action`, `searchAuthority = org.nicolae.test.BookSearchHintProvider`, direct `MAIN`/`LAUNCHER` on `FBReader` (no `<activity-alias>` collision).
   - **Mode 2 (12 Standard White-Label Apps: `Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, etc.)**: reads `molitfelnic_to_any_app_res/<App>/{name.metadata, epub_first_internal_path.list, epubs.list}`, derives `applicationId = org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_<small>`, `actionPrefix = android.mfbreader<small>.action`, `searchAuthority = org.nicolae.search_<small>.BookSearchHintProvider`, and preserves homescreen shortcuts via `<activity-alias android:name="org.geometerplus.android.fbreader.FBReader<Camel>" android:targetActivity="org.geometerplus.android.fbreader.FBReader"/>`.
2. **Declarative Behavioral Hooks (`BrandConfig` + `brand_config.xml`)**:
   - `BrandConfig` (`:common`) reads compile-time `R` values (`first_bundled_book_path`, `forced_locale`, `crash_report_email`, `about_website_url`, `default_finger_scrolling`, `default_font_scale`, `default_screen_brightness`, `enable_immersive_sticky`, `enable_clutter_free_menu`, `enable_network_library`, `enable_tips`, `enable_external_file_intents`), overridden via `productFlavors.fat` `resValue`s when `isWhiteLabel == true`.
   - `BookSearchHintProvider` binds its `UriMatcher` dynamically from `ProviderInfo.authority` inside `attachInfo()`.
   - `:api` exposes `BuildConfig.FBREADER_DEFAULT_PACKAGE` and `BuildConfig.FBREADER_ACTION_PREFIX` consumed by `FBReaderIntents`.
3. **Manifest Merger Overlays (`fbreader/app/src/`)**:
   - `directLauncher/AndroidManifest.xml` (Mode 0)
   - `whitelabel/AndroidManifest.xml` (Mode 1: zero forbidden permissions + direct `FBReader` launcher)
   - `whitelabelAlias/AndroidManifest.xml` (Mode 2: zero forbidden permissions + `<activity-alias>` launcher)
4. **Build-Directory Asset Staging (`:app:prepareBrandAssetsAndRes`)**:
   - Stages icons (`drawable-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/*.png`), shared Romanian Orthodox `HowTO` `intro-ro.epub` (`molitfelnic_to_any_app_res/_shared/assets/data/intro/intro-ro.epub`), and `epubs.list` books (handling missing EOF newlines, `\ ` space unescaping, CRC32 parity against `~/Books_with_HowTO`, and `.` / `<Subdir>/` / flattened single-file copy modes) into `fbreader/app/build/generated/whitelabel/<App>/{res,assets}` without touching `src/main/`.

## 3. Pre-Commit Checklist

- [ ] `CleanCoreBrandNeutralityTest` passes (zero `molitfelnic` / `nicolae` / `aplicatii.romanesti` / `bibliotecaortodoxa` literals under `fbreader/` or `third-party/`).
- [ ] `EpubsListParserAndStagingTest` validates all 13 brand packs under `molitfelnic_to_any_app_res/`.
- [ ] `bash scripts/test_build_scripts.sh` passes.
- [ ] `verify_release_contracts.sh` passes for `CleanCore`, standard suffixed variants (`Molitfelnic`, `Liturghier`), and legacy flagship (`BibliotecaOrtodoxa_bibliotecaortodoxa`) with clean `git status`.

## 4. Adding a New White-Label App Variant

1. Copy `molitfelnic_to_any_app_res/_Template/` to `molitfelnic_to_any_app_res/<NewAppCamel>/`.
2. Populate `name.metadata`, `epubs.list`, `epub_first_internal_path.list`, and `drawable-{mdpi,hdpi,xhdpi,xxhdpi}/fbreader.png` (keep any `.kra` sources inside `AppIcons/`).
3. Add its contract entry to `docs/play_store_contracts.json` and run `./scripts/whitelabel_build.sh --host --debug --type apk --allow-empty-books <NewAppCamel>`.
