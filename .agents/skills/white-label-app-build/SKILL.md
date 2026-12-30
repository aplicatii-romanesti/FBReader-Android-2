---
name: white-label-app-build
description: >-
  Use this skill when building, troubleshooting, modifying, or adding white-label
  Orthodox eBook app variants (such as Liturghier, Molitfelnic, BibliaOrtodoxa,
  or BibliotecaOrtodoxa_bibliotecaortodoxa), editing build scripts under scripts/,
  updating molitfelnic_to_any_app_res/, or diagnosing official Docker build failures.
---

# White-Label Multi-App Build Runbook

This repository (`molitfelnic` branch) builds **13+ separate Android apps** from one shared codebase using shell-driven source transformation and Dockerized Gradle builds.

## 1. Dev Workspace vs. Official Build Workspace

- **Development Workspace (IDE)**: `/home/aplicatii-romanesti/FBReader-Android-2-dev`
  - Make and commit all code edits here; verify `:app:assembleFatDebug` passes in Android Studio.
- **Official Release Workspace (Scripts)**: `/home/aplicatii-romanesti/FBReader-Android-2` (no `-dev` suffix)
  - Official command (run from `/home/aplicatii-romanesti/FBReader-Android-2/scripts`):
    ```bash
    ./build_all_molitfelnic_based.sh Liturghier
    # Or omit arguments to build every app under ../molitfelnic_to_any_app_res/[A-Z]*
    ./build_all_molitfelnic_based.sh
    ```
  - **Build Errors & Reports Location**: `/home/aplicatii-romanesti/FBReader-Android-2/build/reports/`
  - **WARNING**: `build_all_molitfelnic_based.sh` runs `git reset --hard HEAD` before each app and pulls/merges on `molitfelnic`. Never run it in a workspace with uncommitted edits.

## 2. How the Script Pipeline Works

1. `scripts/build_all_molitfelnic_based.sh`:
   - Extracts `~/ToateCartile_EPUB_latest.zip` into `~/Books/` and overlays `~/Books_with_HowTO/*`.
   - Loops through target apps, resets git to `HEAD`, then calls `./molitfelnic_to_any_app.sh "$app" && ./dockerbuild.sh "$app"`.
2. `scripts/molitfelnic_to_any_app.sh` (requires `SHLVL >= 3`, i.e., called by `build_all_molitfelnic_based.sh`):
   - Sanity checks: current branch must be `molitfelnic`; `fbreader/app/build.gradle` must contain `molitfelnic`.
   - Copies icons from `molitfelnic_to_any_app_res/<App>/drawable-*dpi/` into `fbreader/app/src/main/res/` (stripping `*.png.kra`).
   - Clears and populates `fbreader/app/src/main/assets/data/SDCard/Books/` using `<App>/epubs.list` (verifying `cksum` against `~/Books_with_HowTO/` when present).
   - Reads `NEWAPP_CAMEL`, `NEWAPP_NAME`, `NEWAPP_SEARCH_HINT` from `<App>/name.metadata`.
   - Runs `perl` in-place substitutions across all `*.java`, `*.xml`, `*.gradle`, `*.properties` (excluding `*/build`, `./.gradle`, `*/.git`):
     - Standard apps: `molitfelnic` -> lowercase `NEWAPP_CAMEL`; `Molitfelnic` -> `NEWAPP_CAMEL`.
     - Special legacy app `BibliotecaOrtodoxa_bibliotecaortodoxa`: `search_molitfelnic` -> `test`, `org.nicolae.search.` -> `org.nicolae.test.`, `mfbreadermolitfelnic` -> `fbreader`, removes `_molitfelnic` and `Molitfelnic`.
   - Patches `BookUtil.java` line containing `"data/SDCard/Books/Molitfelnicul necenzurat - mirem.ro,bibliotecaortodoxa.ro.epub"` using `<App>/epub_first_internal_path.list`.
   - Overwrites `fbreader/app/src/main/res/values/strings.xml` with `app_name` and `search_hint`.
   - Executes `git mv` on 5 paths (skipped for `Molitfelnic`):
     1. `fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/`
     2. `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/`
     3. `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/`
     4. `fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderApplicationMolitfelnic.java`
     5. `fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java`
3. `scripts/dockerbuild.sh` & Android Studio Builds (APK + AAB):
   - Builds can be run **both from Android Studio and via `scripts/dockerbuild.sh`**, producing both **APK** (`assembleRelease` / `assembleFatDebug`) and **AAB** (`bundleRelease`) bundles.
   - `local.properties` controls signing keys and passwords:
     - `~/local.properties.docker` -> release APK signing (`~/777/aplicatii.romanesti-release-key.keystore`)
     - `~/local.properties.docker.upload.aab` / `~/local.properties.upload` -> Play Store AAB bundle upload signing (`~/777/aplicatii.romanesti-upload-key.jks`)
     - `~/local.properties.outsidedocker` -> host Android Studio signing (restored after Docker runs)
   - **Secrets Policy**: NEVER read `local.properties` (or `local.properties.*`) or inspect keystore passwords (`k.keyPassword`, `k.storePassword`) via any tool. Its structure is: `k.keyAlias=aplicatii.romanesti`, `k.keyPassword=<secret>`, `k.storeFile=/p/aplicatii.romanesti-release-key.keystore` (Docker mount path), `k.storePassword=<secret>`, `sdk.dir=/home/aplicatii-romanesti/Android/Sdk`.
   - Runs `./gradlew --gradle-user-home=/p/.gradle/ assembleRelease` and `bundleRelease` inside Docker image from `scripts/dockerBuilderImage.txt` (`mingc/android-build-box:1.29.0`) with `~/Android/Sdk` mounted to `/opt/android-sdk/`.
   - Restores `local.properties.outsidedocker` afterward so Android Studio builds keep working.
   - Copies outputs (`app-fat-release.apk`, `app-fat-release.aab`, `native-debug-symbols.zip`) to `~/` and symlinks `~/<App>.apk` / `~/<App>.aab`.

## 3. Pre-Commit Checklist for Any Code Change

Before finishing edits that could affect white-label builds, verify:
- [ ] No new Java/XML/Gradle/Properties file hardcodes an app name other than `molitfelnic` / `Molitfelnic` where per-app uniqueness is required (applicationId, authorities, intent actions, R/BuildConfig imports).
- [ ] `BookUtil.getFirstFile()` still preserves the exact `ZLResourceFile.createResourceFile("data/SDCard/Books/Molitfelnicul necenzurat - mirem.ro,bibliotecaortodoxa.ro.epub" //getFirstFileBookReplaceTOKEN` pattern (unless `scripts/molitfelnic_to_any_app.sh` step 1.1 is updated in lockstep).
- [ ] `fbreader/app/VERSION` is valid (`X.Y.Z`, `X.Y`, `X.Y beta N`, or `X.Y rc N`).
- [ ] `build.gradle` `globalMinSdkVersion`, `globalTargetSdkVersion`, and `globalCompileSdk*` match the intended release (not left on beta/RC test values for Play Store uploads).
- [ ] IDE build (`:app:assembleFatDebug`) succeeds without errors.

## 4. Adding a New White-Label App Variant

1. Copy `molitfelnic_to_any_app_res/_Template/` to `molitfelnic_to_any_app_res/<NewAppCamel>/`.
2. Populate:
   - `name.metadata` (`NEWAPP_CAMEL`, `NEWAPP_NAME`, `NEWAPP_SEARCH_HINT`)
   - `epubs.list` (relative paths under `~/Books/`, one per line)
   - `epub_first_internal_path.list` (single line: `data/SDCard/Books/<FileName>.epub`)
   - `drawable-{ldpi,mdpi,hdpi,xhdpi,xxhdpi}/fbreader.png`
3. Test by committing to `molitfelnic` and running `./build_all_molitfelnic_based.sh <NewAppCamel>` in `/home/aplicatii-romanesti/FBReader-Android-2/scripts`.
