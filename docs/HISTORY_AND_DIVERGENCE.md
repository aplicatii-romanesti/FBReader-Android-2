# 9-Year Project History, Upstream Divergence & White-Label Contract Map (`2017–2026`)

This document captures the complete institutional memory of the `aplicatii.romanesti/FBReader-Android-2` fork:
1. **What Was**: Upstream `geometer/FBReader-Android-2` (`v2.6.15`, June 2017) and why it froze on an Android 2.x branch.
2. **How It Evolved**: Chronological reconstruction of all **211 fork commits across 4 eras (`2017–2026`)**, including why workarounds were introduced and how they were resolved.
3. **What Changed (`589` Files Classified)**: Complete 3-bucket inventory of every difference between upstream `90779f9ed` and `HEAD`, separating universal modernizations (**Bucket A**), reusable bundled-library/search features (**Bucket B**), and brand/domain-specific hardcodings (**Bucket C**) so future Clean-Core decoupling misses zero files.
4. **White-Label Play Store Contract Matrix**: Exact production invariants across all **13 Google Play apps** + `scripts/*` operational forensics.

---

## 1. Upstream Origin & Branch Topology

### 1.1 Exact Fork Point from `geometer/FBReader-Android-2`
- **Last upstream code commit**: `10e02bf007f9deb69bfa939548fe6845d1fb314a` (`2017-06-15`, Nikolay Pultsin `<geometer@fbreader.org>`, tagged **`2.6.15`**).
- **Exact fork merge-base (`origin/master`)**: **`90779f9ed922e12c67b5df835d0aba5f09e9dc70`** (`2017-06-16`, *"Update README.md"*, `9,107` upstream commits).
- **First fork commit**: **`655967ebeb7ea6e82c1dec1672a2b3f501610db1`** (`2017-12-19`, Angelo Javonitalla, *"Update sdk"*).

### 1.2 Why Upstream `master` Targeted Android 2.x (`docs/branches.html` Forensics)
As documented in upstream [`docs/branches.html`](branches.html) and [`README.md`](../README.md), GeometerPlus maintained a multi-branch release DAG (`master` -> `ice-cream-sandwich` -> `yota2` -> `kindle`, and `2.6ics` -> `2.6`) before closing the source of FBReader 2.7+ in September 2016:
- Only the GPLv2+ **`master` (Android 2.x, `minSdkVersion 5`, `maxSdkVersion 10`, `targetSdkVersion 9`)** and **`nook` (Nook Simple Touch)** branches remained public in `geometer/FBReader-Android-2`.
- Consequently, this fork inherited an **Android 2.x Dalvik architecture**: 8–9 separate OS processes (to survive 16–24 MB Dalvik heap limits), `ListActivity` / `PreferenceActivity` / `TabHost` views, Gingerbread `FEATURE_NO_TITLE` options-menu panels, and 32-bit `stlport_static` NDK makefiles.

### 1.3 Repository Branch & Tag Inventory

| Branch / Tag | Commit / Tip | Date | Commits vs `90779f9ed` | Status & Notes |
| :--- | :--- | :--- | :---: | :--- |
| `molitfelnic` (`HEAD`, `origin/HEAD`) | `844db9585` | `2026-12-31` | **205** | **Sole active canonical branch** (`VERSION` = `2.6.72`). Builds all 13+ apps. |
| `origin/bibliotecaortodoxa` | `164e24cef` | `2025-08-19` | 176 *(4 unique)* | **Deprecated** Aug 2025 after `BibliotecaOrtodoxa_bibliotecaortodoxa` was unified into `molitfelnic`. (4 post-split cleanup commits: `425a61117`, `62a154bd5`, `df8ff4f9f`, `164e24cef`). |
| `origin/feature/upgrade_sdk` | `138dbf3b3` | `2019-05-13` | 16 *(2 unique)* | Historical 2017–2018 Gradle/SDK port + PR #2 (`ce0f1dd2a`, `138dbf3b3` Linux `ndk-build`, superseded by `externalNativeBuild` in `8e5bb4306`). |
| `origin/master` | `90779f9ed` | `2017-06-16` | 0 | Frozen upstream `geometer/FBReader-Android-2` `2.6.15` baseline. |
| `origin/nook` / `origin/gh-pages` | `ace795fcd` / `ebb685946` | 2017 | 0 | Frozen upstream Nook Simple Touch (`2.6.15-nst`) and GitHub Pages branches. |
| Tag `SfCuvioasaParascheva` | `4340fb400` | `2018-10-13` | — | Added local library search entry to Back-button Cancel Menu. |
| Tag `2.6.29_sdk24_plus` | `1159fb912` | `2018-10-17` | — | API 28 / minSdk 24 milestone (`drop_all()` introduced; permissions stripped). |
| Tag `molitfelnic_2020` | `728339ebe` | `2020-10-14` | — | First multi-app Docker white-label pipeline milestone. |
| Tag `IudaTadeu_2.6.67_Android14_sdk34` | `b3d9b84f7` | `2024-02-26` | — | Android 14 (`targetSdk 34`) receiver/menu/PendingIntent compliance milestone. |

---

## 2. Chronological Era-by-Era Evolution (`2017–2026`)

```mermaid
flowchart LR
    E0["Era 0 (<= Jun 2017)<br/>Upstream v2.6.15 (90779f9ed)<br/>AGP 1.3, maxSdk 10, 9 Processes"] --> E1["Era 1 (Dec 2017 – Oct 2018)<br/>AGP 3.1, 64-bit Clang NDK,<br/>Nicolae Search & Asset Hacks,<br/>Zero-Perm + drop_all()"]
    E1 --> E2["Era 2 (2019 – 2020)<br/>AndroidX, externalNativeBuild,<br/>molitfelnic White-Label Script<br/>& Docker Build Box"]
    E2 --> E3["Era 3 (2021 – Aug 2025)<br/>SDK 33/34/36, AAB Upload Key,<br/>13 Orthodox Apps Unified on<br/>molitfelnic Branch"]
    E3 --> E4["Era 4 (Dec 2026)<br/>AGP 9.5.3 / Gradle 9.9.4 / NDK 31,<br/>App-Private BundledBooksSync,<br/>WAL SQLite v42 (No drop_all!)"]
```

### Era 1: Toolchain Revival, Direct-from-Assets Pivot & Zero-Permission Hardening (Dec 2017 – Oct 2018)
1. **Gradle 4 / AGP 3 Revival (`655967ebe`..`5125e2792`, Dec 2017 – Apr 2018)**:
   - Collaborator Angelo Javonitalla (`gelojavonitalla`) flattened `settings.gradle` subprojects, replaced removed `android.util.FloatMath` with `java.lang.Math`, and updated Gradle dependencies (`PR #1`).
   - *Side effect introduced in `607e13180` (`2017-12-20`)*: Added `fbreader/text-formats/` to `.gitignore` to hide `ndk-build` intermediate outputs (creating a trap where new files inside `fbreader/text-formats/` are ignored by git).
   - `3f7ba15ea` & `5125e2792` (`2018-04-17`): Centralized SDK versions into root `build.gradle` (`project.ext`), deleted upstream's `android:maxSdkVersion="10"`, and standardized on the `fat` multi-ABI flavor.
2. **Porting 1.x Customizations & The SDCard Permission Crisis (`197286cb1`..`843588066`, May 2018)**:
   - Previous FBReader 1.x apps (`acatiste.rugaciuni.biblia.ortodox`) copied bundled books to `/sdcard/Books`, which broke on Android 6.0+ runtime permissions (`197286cb1` temporarily pinned `targetSdkVersion = 18`).
   - `843588066` (`2018-05-11`) ported forced `ro_RO` locale (`ZLTreeResource`, `ZLLanguageUtil`, `BookUtil`), `FingerScrollingType.byFlick` default (preventing accidental tap page turns while holding the phone during prayers), disabled `TipsActivity`, and added initial `BookSearchHintProvider` + `TODO_aplicatii.romanesti.txt`.
3. **Nicolae's Direct-from-Assets Architecture (`8988ed080`, `0bac6c417`, `ca89d09c4`, `7f57f42f0`; May – Jul 2018)**:
   - To meet Google Play's API 26 target requirement with **zero storage permissions**, collaborator Nicolae (`0bac6c417`) wired `LocalLibrarySearchActivity` + `BookSearchHintProvider` and indexed bundled EPUBs directly as virtual APK `AndroidAssetsFile` (`ZLResourceFile`) rows (`data/SDCard/Books/...`) without extracting them.
   - Because `AndroidAssetsFile.getPhysicalFile() == null`, four compensatory hacks had to be added:
     - `ZERO_HASH` path fallback in `AbstractBookCollection.sameBook()`;
     - UI-thread `CountDownLatch.await()` in `FBReader.onCreate()`;
     - `provider.resetDbConnection()` for cross-process `books.db` locking between main and `:libraryService`;
     - `AndroidAssetsFile.readEntry()` `ZipInputStream` streaming loop (`7f57f42f0`) because `ZLFile.createFileByPath()` checked `first != '/'` before `lastIndexOf(':')`.
4. **64-Bit Clang NDK, `aplicatii.romanesti` Package Move & `drop_all()` (`005f9121f`..`1159fb912`, Jun – Oct 2018)**:
   - `005f9121f` (`2018-06-23`): Migrated NDK from `stlport_static` (`armeabi`/`mips`) to `c++_static` (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) and fixed C++11 narrowing in `OleStorage.cpp`.
   - `9b22579c0` (`2018-07-29`): Moved `applicationId` and 28 ZLibrary UI classes from `org.geometerplus.zlibrary.ui.android` to `...aplicatii.romanesti`.
   - `646059140` & `1159fb912` (Sept–Oct 2018): Stripped `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE`, and `WRITE_EXTERNAL_STORAGE`; commented out network/OPDS/sync/`DataService` manifest entries. Because `FileInfoSet` could not detect updated virtual asset EPUBs across upgrades, `SQLiteBooksDatabase.migrate()` added **`drop_all()`** on every version bump — wiping user bookmarks/positions on upgrade for the next 8 years.
   - `8045d3344`, `75a27eacb`, `4e5d9ada5`, `4340fb400`: Decluttered menus/preferences, set crash email to `aplicatii.romanesti@gmail.com`, scaled default font size by `1.5x` (`ZLTextBaseStyle.java`), enabled sticky immersive fullscreen, added `HowTO.png` (`intro-ro.epub`), and added `"Caută o altă carte"` to `CancelMenuHelper`.

### Era 2: AndroidX, `externalNativeBuild` & White-Label Factory (2019 – 2020)
- `e1f9a9b67` (`2019-01-16`): Migrated `com.android.support:support-v4` to AndroidX (`androidx.legacy:legacy-support-v4`, `NotificationCompat`, `CursorAdapter`, platform `LruCache`).
- `8e5bb4306` & `960f41d31` (`2019-05-22`): Replaced manual `ndk-build` `Exec` tasks with AGP `externalNativeBuild { ndkBuild { ... } }` and forced `Paths.TempDirectoryOption` to `context.getExternalCacheDir()`.
- `bdb1174f7` (`2019-05-30`): Created the `molitfelnic` template branch (`romanesti_molitfelnic`, `FBReaderMolitfelnic`, `org.nicolae.search_molitfelnic`, `android.mfbreadermolitfelnic.action.*`).
- `928758a16`, `c917b00bb`..`e33a1d9d9` (Jun–Oct 2019): Created `scripts/molitfelnic_to_any_app.sh`, `scripts/dockerbuild.sh` (`mingc/android-build-box`), `scripts/build_all_molitfelnic_based.sh`, `BookUtil.getFirstFile()` (`//getFirstFileBookReplaceTOKEN`), `PrivacyPolicy.md`, and onboarded `Molitfelnic`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa`, `Pidalion`, `VietileSfintilor`, `Liturghier`, and `ColindeUraturiPlugusor`.

### Era 3: Android 12–16 `targetSdk` Upgrades & Single-Branch Unification (2021 – Aug 2025)
- `54650889d` & `23051e481` (Mar–Dec 2023): Upgraded to Gradle 8.3 / AGP 8.x / SDK 34 (with Florin-Gabriel Haja); migrated manifest `package` attributes to `build.gradle` `namespace`; added `.setPackage(DEFAULT_PACKAGE)` to search intents.
- `552b6f98c`, `49e5ec3e3` (`PR #3`), `1c177dffd` (Feb 2024): Added Android 14 `RECEIVER_NOT_EXPORTED` / `RECEIVER_EXPORTED` flags, fixed Android 14 empty-on-second-open options menu via `invalidateOptionsMenu()`, and added `PendingIntent.FLAG_IMMUTABLE`.
- `8f9687de1`..`a4569a7e5` (Mar–Apr 2024): Added Play Store `bundleRelease` (AAB) + native debug symbols, onboarded `Mineiele`, `Evanghelia`, `Apostolul`, `Sinaxar`, and `Triodul` (bringing the suite to **13 production apps**), and explicitly disabled R8 shrinking (`-dontshrink -dontobfuscate` in `a4569a7e5`) after stale ProGuard rules broke C++ JNI reflection.
- `1daa3d013`..`814ed19f5` (Jul–Aug 2025): Upgraded to SDK 36 / Gradle 8.13 / NDK 29 / `mingc/android-build-box:1.29.0`. After an accidental reverse merge (`cc59d367b`, `molitfelnic` -> `bibliotecaortodoxa`), added the `BibliotecaOrtodoxa_bibliotecaortodoxa` legacy mapping to `molitfelnic_to_any_app.sh` (`09a823e9c`), added dual APK/AAB signing (`local.properties.docker` + `local.properties.docker.upload.aab` in `201029974`), and **deprecated `bibliotecaortodoxa` (`164e24cef`)**, unifying all 13 apps on `molitfelnic`.

### Era 4: AGP 9.5 / NDK 31 & App-Private Storage Unbundling (Dec 2026)
- `39c897b4e` & `a56efaa68` (Dec 28–29, 2026): Upgraded to AGP `9.5.3`, Gradle `9.9.4`, Java `11`, NDK `31.0.16996043` (automatic 16 KB ELF page alignment!), `compileSdk` `38.0-beta2`, `androidComponents.onVariants` `versionCode` API, and non-final `R.id` `if/else` chains in `SelectionPopup`/`TextSearchPopup`.
- `1e32d73f8` & `86008bbac` (Dec 29–30, 2026): Implemented [ADR-0002](adr/0002-app-private-storage-and-bundled-epub-sync.md) and [ADR-0003](adr/0003-data-preserving-wal-sqlite-and-in-process-search.md) — added `BundledBooksSyncManager` (`<filesDir>/Books`), initialized `Paths.init(this)`, removed `SQLiteBooksDatabase.drop_all()`, locked `CURRENT_SCHEMA_VERSION = 42` (WAL singleton + `updateTables41()` data-preserving migration), moved `BookSearchHintProvider` into `:libraryService`, deleted all four 2018 Nicolae asset workarounds, and fixed upstream `ZLFile.createFileByPath()` colon ordering.
- `aa9208322`, `f2ebff2d1`, `844db9585` (Dec 31, 2026): Fixed upstream `loadRecentBookIds()` `GROUP BY` ordering (`MAX(timestamp) DESC`), enabled `lint { abortOnError = true }` in `:app`, lowercased exception URI schemes, made `PreferenceActivity` `exported="false"`, and replaced `PowerManager.WakeLock` (`WAKE_LOCK` permission removed) with per-window `FLAG_KEEP_SCREEN_ON`.

---

## 3. Complete 589-File Upstream Divergence Map (`90779f9ed..HEAD`)

Comparing `HEAD` (`844db9585`) against upstream `geometer/FBReader-Android-2` `2.6.15` (`90779f9ed`) yields **`589` changed files** (`365` Added, `191` Modified, `32` Renamed, `1` Deleted). Native C++ format parsers (`expat`, `epub/oeb`, `fb2`, `mobi`, `rtf`, `html`, `txt`), `:util`, `:zip-amse` C++, `SuperToasts`, and `android-filechooser` are untouched upstream sources (aside from 1 C++11 cast in `OleStorage.cpp` and `Application.mk` ABI/STL flags).

### Bucket A — Universal Bug Fixes & Platform Modernizations *(Keep in Clean OSS Core)*

| Category | Files | What Improved vs. Upstream `2.6.15` |
| :--- | :--- | :--- |
| **Core Reader, FS & SQLite Bug Fixes** | `ZLFile.java`, `SQLiteBooksDatabase.java`, `Paths.java`, `LibraryService.java`, `FBReaderMolitfelnic.java` (`FBReader.java`), `UncaughtExceptionHandler.java` | • `ZLFile.createFileByPath()` resolves `:` archive entries inside relative/asset archives (`intro-*.epub:OEBPS/...`).<br>• `SQLiteBooksDatabase`: WAL mode, cursor `try/finally` safety, topological `loadFileInfos()` parent resolution, `MAX(timestamp)` `loadRecentBookIds()` fix.<br>• `Paths`: permission-free `<filesDir>/Books` default + `getExternalCacheDir()`/`getCacheDir()` temp fallback.<br>• `LibraryService`: `FileObserver` ignores `.tmp` dotfiles; scoped broadcasts.<br>• `FBReader`: Android 14 `invalidateOptionsMenu()` fix; `FLAG_KEEP_SCREEN_ON` replacing `WAKE_LOCK`; lowercase crash/error URI schemes. |
| **Android 8–16+ Platform Compatibility** | `AnimationProvider.java`, `CurlAnimationProvider.java`, `ImageViewActivity.java`, `AmbilWarnaPrefWidgetView.java`, `AppNotifier.java`, `ServiceNetworkContext.java`, `CursorManager.java`, `DragSortCursorAdapter.java`, `BookDownloaderService.java`, `SyncService.java`, `ApiClientImplementation.java`, `ConfigShadow.java`, `BookCollectionShadow.java`, `LibrarySearchActivity.java`, `SelectionPopup.java`, `TextSearchPopup.java`, `AddCustomCatalogActivity.java`, `AndroidManifest.xml` | • Replaced removed `FloatMath` with `java.lang.Math`.<br>• Migrated `support-v4` to AndroidX.<br>• Added `PendingIntent.FLAG_IMMUTABLE` (API 31+) and removed dead `Notification.setLatestEventInfo()`.<br>• Added `Context.RECEIVER_NOT_EXPORTED` and `.setPackage(DEFAULT_PACKAGE)` (API 33/34+).<br>• Removed `android:maxSdkVersion="10"`, added explicit `android:exported`, un-exported `PreferenceActivity`, lowercased `<data android:scheme>`.<br>• Converted `switch (view.getId())` to `if/else` for AGP 9 non-final `R.id`. |
| **Gradle 9 / AGP 9 / NDK 31 Build System** | Root `build.gradle`, `settings.gradle`, `gradle.properties`, `gradle-wrapper.properties`, all 11 module `build.gradle` files, 8 library `AndroidManifest.xml` files, 3 `Application.mk` files, `OleStorage.cpp` | • AGP `9.5.3` + Gradle `9.9.4` + Java `11` + NDK `31.0.16996043` (16 KB ELF page-aligned 64-bit `.so` binaries, `c++_static`).<br>• Declarative `namespace`, `buildFeatures { aidl; buildConfig }`, `externalNativeBuild { ndkBuild }`, `androidComponents.onVariants` `versionCode` computation. |

### Bucket B — Optional Bundled-Library & Local-Search Capabilities *(Keep Clean & Configurable)*

| Capability | Files | Clean-Core Integration Strategy |
| :--- | :--- | :--- |
| **App-Private Bundled EPUB Sync** | `BundledBooksSyncManager.java`, `ZLAndroidApplication.java` (`Paths.init`), `Paths.BookCollectionVersionOption()`, `BookUtil.getFirstFile()` / `resolveExtractedBundledBook()`, `SQLiteBooksDatabase` (`v42` + `updateTables41()`) | **100% generic already** (`BundledBooksSyncManager` has zero brand tokens and fast-exits in `<1 ms` when `assets/data/SDCard/Books/` is empty). Replace hardcoded `BookUtil.getFirstFile()` string literal with `@string/first_bundled_book_path` (empty by default -> falls back to `getHelpFile()`) and localize progress dialog strings via `ZLResource` / `strings.xml`. |
| **Instant Local Library Autocomplete & Voice Search** | `BookSearchHintProvider.java`, `LocalLibrarySearchActivity.java`, `ShowSearchLibraryAction.java`, `ActionCode.SEARCH_LOCAL_LIBRARY`, `SQLiteBooksDatabase` (`BookSearchHintsV2` view), `searchable_for_local_library_activity.xml`, `CancelMenuHelper.java` | Move from `org.nicolae.search_molitfelnic` to `org.geometerplus.android.fbreader.search`; read `ProviderInfo.authority` dynamically in `BookSearchHintProvider.attachInfo()`; drive `searchable.xml` hints/voice language from `brand_config.xml` resources. Valuable upgrade for *all* FBReader users! |
| **Dark-Theme Dialog Readability & Wrapping Titles** | `res/layout/library_tree_item.xml` (`singleLine="false"`), 22 dialog/list XML layouts (`textColor="#FFFFFF"`), host/Docker keystore fallback in `:app/build.gradle` | Keep multi-line book titles and debug keystore fallback; replace hardcoded `#FFFFFF` with theme-resolved `?android:attr/textColorPrimary` when modernizing themes so both light and dark system themes render cleanly. |

### Bucket C — Complete 16-Point Checklist of Brand/Domain-Specific Hardcodings *(Decouple via ADR-0006)*

Every single `aplicatii.romanesti` / `molitfelnic` / Orthodox / `ro_RO` customization across the entire repository is accounted for below:

1. **`:app` Gradle `namespace` & `applicationId`** (`fbreader/app/build.gradle:69,102,175`, `ant.properties`): Set to `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_molitfelnic` -> decouple compile `namespace` (`org.geometerplus.zlibrary.ui.android`) from per-brand `applicationId`.
2. **28 Moved ZLibrary UI Classes** (`3` in `fbreader/app/.../aplicatii/romanesti_molitfelnic/{network,view}/` + `25` in `fbreader/common/.../aplicatii/romanesti_molitfelnic/{error,image,library,util,view}/` + `res/layout/main.xml` + `:common/AndroidManifest.xml` + `~62` `R`/`BuildConfig`/UI imports) -> `git mv` back to `org.geometerplus.zlibrary.ui.android.*`.
3. **Renamed Main `Activity` & `Application` Classes** (`FBReaderMolitfelnic.java`, `FBReaderApplicationMolitfelnic.java`, referenced in `AndroidManifest.xml` + `~38` `*Action`/`*Popup`/Activity files) -> restore to `FBReader.java` & `FBReaderApplication.java`; preserve `FBReader<Camel>` Play Store launcher component via `<activity-alias>` ([ADR-0006](adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)).
4. **Renamed Search Package** (`org.nicolae.search_molitfelnic.{BookSearchHintProvider,LocalLibrarySearchActivity}`) -> move to `org.geometerplus.android.fbreader.search`; set `android:authorities="${searchAuthority}"`.
5. **Mutated Intent Action Prefixes** (`android.mfbreadermolitfelnic.action.*` in `FBReaderIntents.java` [29], `AndroidManifest.xml` [30], `searchable_for_local_library_activity.xml` [1], `PluginApi.java` [2], `network/Util.java` [7], `TipsActivity.java` [2], `TreeActivity.java` [1], `LocalLibrarySearchActivity.java` [2]) -> centralize into `FBReaderIntents.ACTION_PREFIX` + manifest `${actionPrefix}`.
6. **5 Accidental Global-Regex Fossils**:
   - `DataInterface.aidl:2` & `BookDownloaderInterface.aidl:2`: `FBReaderMolitfelnic.ORG Limited` -> `FBReader.ORG Limited`
   - `ZLNetworkUtil.java`: User-Agent `"FBReaderMolitfelnic"` -> `"FBReader"`
   - `SyncService.java:45`: Log tag `"FBReaderMolitfelnic.Sync"` -> `"FBReader.Sync"`
   - `BookReadingErrorActivity.java:47` & `ZLAndroidWidget.java`: `"FBReaderMolitfelnic"` string literals -> `"FBReader"`
   - `AndroidManifest.xml`: 11 commented-out `@style/FBReaderMolitfelnic.*` references.
7. **Forced Romanian (`ro_RO`) Locale Lock (`3` files)**:
   - `ZLTreeResource.java:132-133,144` (`ourLanguage = "ro"`, `Locale.setDefault(...)`)
   - `ZLLanguageUtil.java:37-40` (`defaultLanguageCode()` forces `"ro"`)
   - `BookUtil.java:84` (`getHelpFile()` calls `Locale.setDefault(new Locale("ro", "RO"))`)
   -> Gate behind `@string/forced_locale` (`""` on Clean Core, `"ro_RO"` on Romanian white-label builds).
8. **Hardcoded Primary Bundled Book Token** (`BookUtil.java:49` `//getFirstFileBookReplaceTOKEN`) -> replace with `@string/first_bundled_book_path`.
9. **Hardcoded Romanian Strings in `BundledBooksSyncManager.java:474,487,515`** (`"Actualizare bibliotecă"`, `"Se pregătesc cărțile incluse..."`) -> move to localized `strings.xml` / `ZLResource`.
10. **Hardcoded Orthodox Search Metadata** (`res/xml/searchable_for_local_library_activity.xml`: `searchSettingsDescription="Biblioteca Ortodoxa"`, `voicePromptText="Spuneți numele unui sfânt..."`, `voiceLanguage="ro"`, and `res/values/strings.xml` `Molitfelnic`) -> drive from `brand_config.xml` `@string/*`.
11. **Commented-Out Manifest Permissions & External File/Network Components** (`fbreader/app/src/main/AndroidManifest.xml`: external `.epub`/`.fb2`/`.mobi` `ACTION_VIEW` filters at lines `98–157`, `INTERNET`/`ACCESS_NETWORK_STATE`, and lines `274–409` network/sync/tips/`DataService` block) -> enable SAF `content://` `ACTION_VIEW` via `@bool/enable_external_file_intents` `<activity-alias>` on Clean Core; delete truly dead legacy services (`DataService`) cleanly instead of leaving broken `bindService` calls.
12. **Hidden Menus & Preferences** (`MenuData.java`, `FBReaderMolitfelnic.java`, `PreferenceActivity.java`, `CancelMenuHelper.java`, `LibraryActivity.java`, `TipsActivity.java`, `TipsManager.java`) -> gate via `brand_config.xml` booleans (`enable_clutter_free_menu`, `enable_network_library`, `enable_tips`).
13. **Opinionated Reader Defaults**:
    - `PageTurningOptions.java`: `FingerScrollingType.byFlick` (upstream: `byTapAndFlick`) -> `@string/default_finger_scrolling`
    - `FBReaderMolitfelnic.java` / `ImageViewActivity.java`: sticky immersive fullscreen -> `@bool/enable_immersive_sticky`
    - `ZLTextBaseStyle.java`: `1.5 * fontSize` multiplier -> configurable default font scale
    - `ZLAndroidLibrary.java`: `ScreenBrightnessLevelOption` default `75` (upstream: `0` system auto) -> restore `0` (system brightness) or make brand-configurable
    - `Paths.java`: `TempDirectoryOption` unconditional overwrite -> default cleanly to `internalTempDirectoryValue(context)` when empty or unreadable.
14. **Hardcoded Contact Emails & `bibliotecaortodoxa.ro` Links**:
    - `BugReportActivity.java:58` & `BookReadingErrorActivity.java:45` (`aplicatii.romanesti@gmail.com`) -> `@string/crash_report_email`
    - `fbreader/resources/src/main/assets/resources/application/en.xml:849-864` & `ro.xml:848-860` (`bibliotecaortodoxa.ro` & `mailto:aplicatii.romanesti@gmail.com`) -> restore neutral links in base resources, override via brand config
    - `assets/data/licences.html` & `PrivacyPolicy.md`.
15. **Launcher Icons & Intro EPUBs** (`res/drawable-*dpi/fbreader.png` Molitfelnic icon; `assets/data/intro/intro-{ro,en}.epub` `HowTO.png`) -> restore generic open-source FBReader icon & neutral intro EPUB on `main`; overlay Orthodox icons & `HowTO` intro EPUB from `molitfelnic_to_any_app_res/` during `-Pbrand=<App>` builds.
16. **White-Label Scripts & Variant Folders** (`scripts/*` [21 files], `molitfelnic_to_any_app_res/*` [329 files], `TODO_aplicatii.romanesti.txt`) -> retain in `scripts/` and `molitfelnic_to_any_app_res/` (or `brands/`) as the declarative brand pack repository consumed by `-Pbrand=<App>`.

---

## 4. Production Play Store Contract Matrix (All 13 Apps)

**CRITICAL**: Every production app listed below is live on Google Play. Any build-system or package refactor **MUST** produce identical values for the 4 external contract columns below:

| # | Variant Key (`molitfelnic_to_any_app_res/`) | Play Store `applicationId` | Exported `MAIN`/`LAUNCHER` Component FQN | `<provider>` `android:authorities` | Intent Action Prefix | Staging Source (`epubs.list`) |
| :- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | `Molitfelnic` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_molitfelnic` | `org.geometerplus.android.fbreader.FBReaderMolitfelnic` | `org.nicolae.search_molitfelnic.BookSearchHintProvider` | `android.mfbreadermolitfelnic.action` | Single EPUB (`Slujbe/Molitfelnicul...`) |
| 2 | `Liturghier` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_liturghier` | `org.geometerplus.android.fbreader.FBReaderLiturghier` | `org.nicolae.search_liturghier.BookSearchHintProvider` | `android.mfbreaderliturghier.action` | Single EPUB (`Slujbe/Liturgher...`) |
| 3 | `BibliaOrtodoxa` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_bibliaortodoxa` | `org.geometerplus.android.fbreader.FBReaderBibliaOrtodoxa` | `org.nicolae.search_bibliaortodoxa.BookSearchHintProvider` | `android.mfbreaderbibliaortodoxa.action` | Subfolder (`Biblia/`) |
| 4 | `BibliotecaOrtodoxa` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_bibliotecaortodoxa` | `org.geometerplus.android.fbreader.FBReaderBibliotecaOrtodoxa` | `org.nicolae.search_bibliotecaortodoxa.BookSearchHintProvider` | `android.mfbreaderbibliotecaortodoxa.action` | Full corpus (`.`) |
| 5 | **`BibliotecaOrtodoxa_bibliotecaortodoxa`** *(Legacy Flagship)* | **`org.geometerplus.zlibrary.ui.android.aplicatii.romanesti`** | **`org.geometerplus.android.fbreader.FBReader`** | **`org.nicolae.test.BookSearchHintProvider`** | **`android.fbreader.action`** | Full corpus (`.`) |
| 6 | `Pidalion` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_pidalion` | `org.geometerplus.android.fbreader.FBReaderPidalion` | `org.nicolae.search_pidalion.BookSearchHintProvider` | `android.mfbreaderpidalion.action` | Single EPUB (`Scrieri/Pidalion...`) |
| 7 | `Sinaxar` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_sinaxar` | `org.geometerplus.android.fbreader.FBReaderSinaxar` | `org.nicolae.search_sinaxar.BookSearchHintProvider` | `android.mfbreadersinaxar.action` | Single EPUB (`Slujbe/Sinaxar...`) |
| 8 | `Triodul` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_triodul` | `org.geometerplus.android.fbreader.FBReaderTriodul` | `org.nicolae.search_triodul.BookSearchHintProvider` | `android.mfbreadertriodul.action` | Single EPUB (`Slujbe/Triodul...`) |
| 9 | `Mineiele` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_mineiele` | `org.geometerplus.android.fbreader.FBReaderMineiele` | `org.nicolae.search_mineiele.BookSearchHintProvider` | `android.mfbreadermineiele.action` | Single EPUB (`Slujbe/Mineiele...`) |
| 10 | `VietileSfintilor` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_vietilesfintilor` | `org.geometerplus.android.fbreader.FBReaderVietileSfintilor` | `org.nicolae.search_vietilesfintilor.BookSearchHintProvider` | `android.mfbreadervietilesfintilor.action` | Single EPUB (`Scrieri/Vietile...`) |
| 11 | `Apostolul` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_apostolul` | `org.geometerplus.android.fbreader.FBReaderApostolul` | `org.nicolae.search_apostolul.BookSearchHintProvider` | `android.mfbreaderapostolul.action` | Single EPUB (`Slujbe/Apostolul...`) |
| 12 | `Evanghelia` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_evanghelia` | `org.geometerplus.android.fbreader.FBReaderEvanghelia` | `org.nicolae.search_evanghelia.BookSearchHintProvider` | `android.mfbreaderevanghelia.action` | Single EPUB (`Slujbe/Evanghelia...`) |
| 13 | `ColindeUraturiPlugusor` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_colindeuraturiplugusor` | `org.geometerplus.android.fbreader.FBReaderColindeUraturiPlugusor` | `org.nicolae.search_colindeuraturiplugusor.BookSearchHintProvider` | `android.mfbreadercolindeuraturiplugusor.action` | Subfolder (`Colinde/`) |

### Undocumented `scripts/*` Quirks & Bugs Discovered During Audit
1. **Duplicate `Molitfelnic` Build (`scripts/build_all_molitfelnic_based.sh:7`)**: When invoked with zero arguments, `APPS_M_BASED=(Molitfelnic $(ls -d ../molitfelnic_to_any_app_res/[A-Z]* | cut -d/ -f3))` builds `Molitfelnic` **twice** because `Molitfelnic` matches `[A-Z]*`.
2. **Inverted `apk`/`aab` Argument (`scripts/dockerbuild.sh:24-29`)**: Passing `apk` sets `RELEASE_TYPE="aab"` and passing `aab` sets `RELEASE_TYPE="apk"`! (Omitting the 2nd argument builds both).
3. **Dirty-Tree `git pull` (`scripts/dockerbuild.sh:43-48`)**: Runs `git pull` *after* `molitfelnic_to_any_app.sh` has already mutated 186 tracked files, which aborts if `origin/molitfelnic` received a commit while the batch was running.
4. **Missing Trailing Newlines & Backslash Escapes in `.list` Files**: `Apostolul/{epubs.list,epub_first_internal_path.list}` and `Sinaxar/epub_first_internal_path.list` lack trailing newlines, and `epubs.list` entries escape spaces as `\ ` (relying on `read B` *without* `-r` + `<<< "$(cat ...)"`). Any replacement Gradle/Python parser must trim and unescape `\ ` -> `' '`.
5. **Stale 2018 Resource Snapshot in `molitfelnic_to_any_app_res/BibliotecaOrtodoxa_bibliotecaortodoxa/`**: Contains unused `layout/`, `layout-large/`, `xml/`, `values/`, `drawable/` directories from 2018 (`molitfelnic_to_any_app.sh` only copies `drawable-*dpi`). Do not include those stale XML folders in future Gradle `res.srcDirs` overlays; delete them after verifying icons.
