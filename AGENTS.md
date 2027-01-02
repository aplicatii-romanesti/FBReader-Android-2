---
description: Project guide, architecture summary, white-label build invariants, and engineering rules for the aplicatii.romanesti FBReader-Android-2 fork.
---

# AGENTS.md — FBReader-Android-2 (`aplicatii.romanesti` Fork)

## 1. Project Overview

This repository is a heavily customized GPLv2+ fork of **FBReader for Android 2.x** (Java 11 + Android XML Views + C/C++ NDK; no Kotlin or Compose) maintained by `aplicatii.romanesti`.

It serves as a **clean, brand-neutral Open-Source `FBReader-Android-2` core** (`org.fbreader.open`) that also produces **13+ Romanian Orthodox eBook Android apps** (e.g., `Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa`, `Pidalion`, `Sinaxar`, `Triodul`, `Mineiele`, `VietileSfintilor`, etc.) via **zero-mutation `-Pbrand=<App>` Gradle overlays** (`ADR-0006`, completed in Epic 3 / `T14`–`T17`).

### Deep-Dive Documentation & Skills (Read On Demand)
- **Master Task Execution Board & 23 Atomic Agent Task Specs (`T01`..`T23`)**: `docs/tasks/README.md` (synced to GitHub Issues via `scripts/github/sync_github_issues.sh`)
- **Complete 68-Item Audit Findings Catalog (`F-*` -> Task & ADR Traceability)**: `docs/AUDIT_FINDINGS.md` & `docs/LEGACY_HARDWARE_AUDIT.md`
- **Architecture Decision Records (`ADR-0001`..`0009` — Read Before Cross-Cutting Changes)**: `docs/adr/README.md`
- **SDK 36+ Modernization, Native Security & Clean-Core `-Pbrand` Decoupling Roadmap (Epics 0–5)**: `docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`
- **Full System Map, Module/IPC/JNI Dependency Graphs & Customizations Registry**: `docs/ARCHITECTURE.md`
- **9-Year Git History (`2017–2026`), 589-File Upstream Diff & 13-App Play Store Contracts**: `docs/HISTORY_AND_DIVERGENCE.md` & `docs/play_store_contracts.json`
- **Long-Term Multi-Year Maintenance Playbook & Release Invariants**: `docs/MAINTENANCE_PLAYBOOK.md`
- **Completed App-Private Storage & SQLite `v42` Migration Report & Historical Plan**: `docs/STORAGE_MIGRATION_REPORT.md` & `docs/ROADMAP_STORAGE_AND_BUGS.md`
- **White-Label Multi-App Build Runbook** (skill): `.agents/skills/white-label-app-build/SKILL.md`
- **Embedded Books, SQLite DB & Multi-Process Search Runbook** (skill): `.agents/skills/embedded-books-and-db/SKILL.md`

---

## 2. Critical Guardrails (DO NOT BREAK)

### A. Clean OSS Core & Zero-Mutation `-Pbrand=<App>` Invariants (`ADR-0006`, `DONE`)
Epic 3 (`T14`–`T17`) superseded the legacy `perl` + `git mv` mutation script (`ADR-0001`) with a clean, brand-neutral core + `-Pbrand=<App>` overlay engine:
1. **Brand Neutrality under `fbreader/` and `third-party/`**: `CleanCoreBrandNeutralityTest` enforces **zero occurrences** of hardcoded white-label identifiers (`molitfelnic`, `nicolae`, `aplicatii.romanesti`, `bibliotecaortodoxa`, `getFirstFileBookReplaceTOKEN`) inside `fbreader/` and `third-party/`. All brand packs live exclusively under `molitfelnic_to_any_app_res/` and root `build.gradle`.
2. **Centralized Intents & Dynamic Provider Authority**: All internal intents MUST derive from `FBReaderIntents.DEFAULT_PACKAGE` and `FBReaderIntents.ACTION_PREFIX` (`:api` `BuildConfig`). `BookSearchHintProvider` binds its `UriMatcher` dynamically in `attachInfo()` from manifest `${searchAuthority}`.
3. **Declarative Behavioral Hooks**: All behavioral differences between Clean OSS Core and white-label apps MUST be driven by `BrandConfig` (`:common`, backed by `brand_config.xml` and overridden via `productFlavors.fat` `resValue`s when `-Pbrand=<App>` is set).
4. **Manifest Merger Launcher Contracts**:
   - Mode 0 (Clean Core, no `-Pbrand`): `src/directLauncher/AndroidManifest.xml` (`FBReader` direct `MAIN`/`LAUNCHER`, `applicationId = org.fbreader.open`, `ExternalBookLauncherAlias` enabled for SAF `content://` `ACTION_VIEW`).
   - Mode 1 (`-Pbrand=BibliotecaOrtodoxa_bibliotecaortodoxa`): `src/whitelabel/AndroidManifest.xml` (zero forbidden permissions, `FBReader` direct `MAIN`/`LAUNCHER`, `applicationId = org.geometerplus.zlibrary.ui.android.aplicatii.romanesti`).
   - Mode 2 (12 standard white-label apps): `src/whitelabelAlias/AndroidManifest.xml` (zero forbidden permissions, `<activity-alias android:name="${launcherAlias}" android:targetActivity="org.geometerplus.android.fbreader.FBReader"/>`).
5. **Untouched Working Tree Staging**: `:app:prepareBrandAssetsAndRes` stages icons, shared Orthodox `intro-ro.epub`, and `epubs.list` books into `fbreader/app/build/generated/whitelabel/<App>/{res,assets}` without touching tracked `src/main/` files.

### B. Development vs. Official Release Builds
- **IDE Development Workspace**: `/home/aplicatii-romanesti/FBReader-Android-2-dev`
  - Every code change MUST compile cleanly from Android Studio / Gradle (`:app:assembleFatDebug` for Clean OSS Core, and `-Pbrand=Liturghier -PallowEmptyBooks=true :app:assembleFatDebug` for white-label verification).
  - Clean OSS Core opens external `.epub`/`.fb2`/`.mobi`/`.rtf`/`.txt`/`.html` files via zero-permission SAF (`ACTION_OPEN_DOCUMENT`) and `content://` `ACTION_VIEW` (`ExternalBookImporter` -> `<filesDir>/Books/Imported/`).
- **Zero-Mutation Release Script (`scripts/whitelabel_build.sh`)**:
  - `./scripts/whitelabel_build.sh --docker --release Liturghier` (or omit app name for all 13 apps; pass `--host --debug --type apk --allow-empty-books` for fast host verification).
  - Automatically runs `scripts/verify_release_contracts.sh` after every build with zero working-tree mutation.

### B.1. `local.properties`, APK/AAB Signing & Secrets Policy (STRICT)
**NEVER read `local.properties` (or `local.properties.*`) or expose keystore passwords to the LLM.** You may manipulate the file mechanically (copy/modify non-secret paths, etc.) without printing or inspecting secret values.

Builds can be executed **both from Android Studio and via `scripts/dockerbuild.sh`**, producing **both APK (`assembleRelease` / `assembleFatDebug`) and AAB (`bundleRelease`)** bundles:
- **`local.properties`** (in the repo root) controls the active signing key alias, keystore path, and key/store passwords for both Android Studio and Gradle builds.
- Home-directory variants control per-target signing:
  - `~/local.properties.docker` — Docker APK release signing (`aplicatii.romanesti-release-key.keystore`)
  - `~/local.properties.docker.upload.aab` and `~/local.properties.upload` — Play Store AAB upload signing (`aplicatii.romanesti-upload-key.jks`)
  - `~/local.properties.outsidedocker` — host Android Studio signing (restored by `dockerbuild.sh` after Docker runs)

Its schema is:
```properties
k.keyAlias=aplicatii.romanesti
k.keyPassword=<secret>
k.storeFile=/p/aplicatii.romanesti-release-key.keystore # path relative to the mount inside the docker that builds the app
# Optional for local Android Studio release-signed testing on host before invoking Docker:
# k.hostStoreFile=/home/aplicatii-romanesti/777/aplicatii.romanesti-release-key.keystore
k.storePassword=<secret>
sdk.dir=/home/aplicatii-romanesti/Android/Sdk
```
Because `k.storeFile` points to `/p/...` (the mount path inside the Docker build container), debug builds outside Docker automatically fall back to `signingConfigs.debug` when neither `k.storeFile` nor optional `k.hostStoreFile` exists on the host, while release builds (`assembleRelease` / `bundleRelease`) always require `signingConfigs.release`.

### C. Current Toolchain & SDK Notice
Defined centrally in root `build.gradle` (`allprojects.project.ext`) and `gradle/wrapper/gradle-wrapper.properties`:
- **AGP**: `9.5.3` | **Gradle**: `9.9.4` | **Java**: `11` | **NDK**: `31.0.16996043`
- **SDK**: Production default `compileSdk` = `36` (`buildToolsVersion` `36.0.0`), `minSdk` = `36`, `targetSdk` = `36`, 64-bit-only ABIs (`arm64-v8a`, `x86_64`) per `ADR-0005`. Pass `-PpreviewSdk=true` to test against preview `android-38.0-beta2` / `buildToolsVersion` `38.0.0-rc2` without editing build files.
- **16 KB Page Size**: Verified passing under NDK `31.0.16996043` (`PT_LOAD p_align = 0x4000` and 16 KB-aligned uncompressed APK ZIP offsets on all 64-bit `.so` files — enforced by `scripts/verify_release_contracts.sh`).
- **Versioning**: `fbreader/app/VERSION` (currently `2.6.72`) drives both `versionName` and `versionCode` (computed via `androidComponents.onVariants`: `major*1_000_000 + minor*10_000 + patch*100 + 10 + abiCode`).
- **R8 / ProGuard**: Enabled on `release` (`minifyEnabled true`, `shrinkResources true`) using root `proguard.cfg` synced 1-to-1 with `NativeFormats/android/AndroidUtil.cpp` (`JniProguardSyncTest` enforces zero drift; `docs/adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md`). Pass `-PallowDebugSignForLocalR8Test=true` for host-side local R8 release verification without the Docker release keystore.
- **`.gitignore`**: `fbreader/app/src/main/assets/data/SDCard/` is ignored; `fbreader/text-formats/` was fixed in `T02` so new native files are tracked normally (only `**/build/`, `**/src/main/obj/`, `**/src/main/libs/` are ignored).

### D. Android 13–16+ (`SDK 36+`) Platform & Play Store Contract Rules
When touching Intents, Receivers, UI Windows, or Manifest components:
- Internal intents & broadcasts MUST set `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)` (enforced in `SQLiteConfig`, `ApiServerImplementation`, `LibraryService`, and `FBReaderIntents.internalIntent(...)`).
- Dynamic `Context.registerReceiver(...)` calls MUST specify `Context.RECEIVER_NOT_EXPORTED` (or `RECEIVER_EXPORTED` only if truly required).
- Every `<activity>`, `<service>`, `<receiver>`, `<provider>` in `AndroidManifest.xml` with an `<intent-filter>` MUST declare `android:exported`.
- `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`, `INTERNET`, `WAKE_LOCK`, and `POST_NOTIFICATIONS` permissions are intentionally disabled (strict zero-permission privacy posture, `ADR-0004`) — use scoped `FileProvider` (`${applicationId}.fileprovider`) for outbound sharing and SAF (`ACTION_OPEN_DOCUMENT`) for user book/image import.
- **SDK 36+ Mandatory Compliance (`Epic 1`, `DONE`)**: `targetSdk >= 36` enforces Predictive Back (`OnBackInvokedCallback` in `TreeActivity` & `FBReaderMolitfelnic`), mandatory Edge-to-Edge + `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` (`WindowInsetsUtil` + `ZLAndroidWidget`/`FBView` safe insets), and ignores `screenOrientation` locks on screens `>= 600dp`.
- **13-App Play Store Contracts (`ADR-0006`)**: When decoupling Clean OSS Core from `aplicatii.romanesti` white-label variants, preserve exact `applicationId`, exported `MAIN`/`LAUNCHER` component FQN (`<activity-alias>` for the 12 `FBReader<Camel>` apps; direct `FBReader` for `BibliotecaOrtodoxa_bibliotecaortodoxa`), and `<provider>` authorities (`docs/HISTORY_AND_DIVERGENCE.md` §4).

---

## 3. Repository & Module Map (8 Modules)

| Gradle Module | Path | Role | Native (NDK) |
| :--- | :--- | :--- | :--- |
| `:app` | `fbreader/app` | Main Android app, AndroidX UI activities (`AppCompatActivity`, `PreferenceFragmentCompat`, `RecyclerView`, `ViewPager2`), services, SQLite DBs, search provider, EPUB assets | `libLineBreak-v2.so` |
| `:api` | `fbreader/api` | AIDL IPC contracts (`LibraryInterface`, `ConfigInterface`, `ApiInterface`), shadow proxies, `FBReaderIntents` | — |
| `:common` | `fbreader/common` | Shared ZLibrary core, filesystem (`ZLFile`, `ZLResourceFile`, `AndroidAssetsFile`), view/canvas, `Paths`, menus, `ReaderBanner`, `DictionaryUtil` (`ACTION_PROCESS_TEXT`) | — |
| `:resources` | `fbreader/resources` | Localized UI XML string trees (`assets/resources/{application,zlibrary}/`) | — |
| `:text-formats` | `fbreader/text-formats` | Pure JNI C++ book format parsers (EPUB/OEB, FB2, HTML, MOBI, RTF, DOC, TXT) + static `libexpat 2.11.0` | `libNativeFormats-v4.so` |
| `:zip-amse` | `fbreader/zip-amse` | Pure-Java ZIP archive reader backed by `java.util.zip.Inflater(true)` (`libDeflatingDecompressor-v3.so` retired in `T12`) | — |
| `:util` | `fbreader/util` | Lightweight utilities (`Pair`, `IOUtil`, `Boolean3`, `NaturalOrderComparator`) | — |
| `:AmbilWarna` | `third-party/AmbilWarna` | Color picker dialog library (polished for TalkBack & zero draw-loop allocations in `T21`) | — |

*(Note: `:drag-sort-listview`, `:android-filechooser`, `:SuperToasts`, and all vendored `.jar` files were retired in Epic 5 / `T20`–`T21`; Maven dependencies are centralized in `gradle/libs.versions.toml`.)*

See `docs/ARCHITECTURE.md` for the full Mermaid module graph, consolidated single-process + `:crash` architecture (`ADR-0007`), and JNI/AIDL boundaries.

---

## 4. Key Fork Customizations (vs. Upstream FBReader 2.x)

1. **App-Private Bundled EPUB Sync (Zero Storage Permissions)**:
   - Bundled EPUBs are staged in `fbreader/app/src/main/assets/data/SDCard/Books/` at build time and extracted on first launch/upgrade by `BundledBooksSyncManager` into permission-free `context.getFilesDir()/Books` (`ZLPhysicalFile`), preserving subfolders and tracking checksums in `.bundled_manifest`.
   - `Paths.init(this)` in `ZLAndroidApplication.onCreate()` defaults `BooksDirectory` to `<filesDir>/Books`, so upstream `BookCollection.startBuild()`, `FileInfoSet`, SHA-1 `BookHash`, `FileFirstLevelTree` (`Biblioteca`), and native POSIX I/O in `libNativeFormats-v4.so` work natively without asset-reading hacks.
2. **Data-Preserving SQLite Migrations (`SQLiteBooksDatabase`)**:
   - Fixed schema version (`CURRENT_SCHEMA_VERSION = 42`, WAL enabled). Legacy `drop_all()` and `BuildConfig.VERSION_CODE` coupling were removed; `updateTables41()` migrates legacy asset-backed `Files` rows (`data/SDCard/Books/...`) to `<filesDir>/Books/...` while preserving bookmarks, reading positions, favorites, and history across app upgrades. See `docs/STORAGE_MIGRATION_REPORT.md`.
3. **Custom Local Book Search Hints (`org.nicolae.search_molitfelnic`)**:
   - `BookSearchHintProvider` runs inside `android:process=":libraryService"`, shares the singleton WAL-enabled `SQLiteBooksDatabase` connection, and queries the `BookSearchHintsV2` view (owned by `SQLiteBooksDatabase`) to power `LocalLibrarySearchActivity` search suggestions and Romanian voice search.
4. **Forced Romanian Locale**:
   - `ZLTreeResource`, `ZLLanguageUtil`, and `BookUtil.getHelpFile()` force `ro_RO`.
5. **UI/UX Decluttering & Reader Defaults**:
   - Tips disabled (`TipsActivity` auto-finishes; `TipRunner` commented out).
   - Network library / sync / OPDS / book downloader removed from manifest and menus (`MenuData`, `PreferenceActivity`).
   - Immersive sticky fullscreen (`SYSTEM_UI_FLAG_IMMERSIVE_STICKY`) in `FBReaderMolitfelnic`.
   - Page turning defaults to `FingerScrollingType.byFlick` (`PageTurningOptions`).
   - Temp/cache forced to app external cache dir (`Paths.TempDirectoryOption`).
   - Crash report emails go to `aplicatii.romanesti@gmail.com` (`BugReportActivity`).

---

## 5. Coding & Verification Conventions

- **Language & Style**: Stick to Java 11 matching surrounding FBReader style (tabs for indentation in most upstream files; `my*` prefix for instance fields, `our*` for static fields). Mark fork-specific edits with brief `// aplicatii.romanesti: <reason>` comments when modifying upstream FBReader classes.
- **Automated Tests & Verification Gates (`ADR-0009`)**: Validate every change by:
  1. Checking IDE inspections (`analyze_file`) on modified files.
  2. Running JVM/Robolectric unit tests (`:util:testDebugUnitTest :zip-amse:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest`).
  3. **Mandatory Real-Device / Emulator Verification**: Always execute connected instrumentation tests (`:app:connectedFatDebugAndroidTest`) and runtime smoke checks on at least one connected Android device (`adb devices -l`; e.g., connected Pixel 8 Pro or boot an installed AVD such as `Pixel_10a-37` / `Pixel_9a` via `~/Android/Sdk/emulator/emulator` if none is attached). Never skip device verification when changing native C++/JNI, AndroidManifest, IPC, UI, or R8 rules.
  4. Building `:app:assembleFatDebug` (and `:app:assembleFatRelease -PallowDebugSignForLocalR8Test=true` when touching JNI/ProGuard/R8/resources) and verifying binary Play Store contracts (`bash scripts/verify_release_contracts.sh Molitfelnic <apk> --check-repo-hygiene`).
  5. Running `bash scripts/test_build_scripts.sh` when touching `scripts/` or `molitfelnic_to_any_app_res/`.
- **Mandatory GitHub Issue & Milestone Closing Protocol**:
  - After committing and pushing completed Task(s) (`T<NN>`) or an Epic (`EPIC-<N>`), **ALWAYS** close every solved GitHub Task issue, close the umbrella `[EPIC-<N>]` issue once all of its tasks are done, and close the corresponding GitHub Milestone (`gh api -X PATCH repos/aplicatii-romanesti/FBReader-Android-2/milestones/<id> -f state=closed`).
  - Every closing comment **MUST** include:
    1. The exact full + short closing commit SHA (e.g., `99c5698d02a9765f6b9337a60042cab05e1b97c7` / `99c5698d0`).
    2. Concise **Implementation details** (key classes, build/manifest/script changes, ADRs updated).
    3. Concrete **Verification** evidence (unit/Robolectric tests, connected device/emulator tests, lint, R8 release, binary contract checks).
  - Keep `docs/tasks/T<NN>-*.md`, `docs/tasks/README.md`, and `docs/tasks/.github_issue_map.json` synced with the closed issue states.
- **Minimal, Scoped Diffs**: This is a large legacy codebase with multi-process state and C++ JNI hooks. Avoid broad unsolicited refactors; keep changes surgical and verified.
