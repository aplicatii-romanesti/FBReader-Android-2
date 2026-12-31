# SDK 36+ Modernization, Security & Clean-Core Decoupling Roadmap

This roadmap translates our full-stack codebase audit ([`docs/AUDIT_FINDINGS.md`](AUDIT_FINDINGS.md) — **61 granular findings** across Java, Android 16/17 SDK 36+, Multi-Process IPC, C++/NDK JNI, R8/Gradle, Third-Party libraries, and the 13-app White-Label factory) into **6 sequenced Epics** and **22 priority-ordered, agent-executable Task Specifications** in [`docs/tasks/README.md`](tasks/README.md) (synced to GitHub Issues & Milestones via [`scripts/github/sync_github_issues.sh`](../scripts/github/sync_github_issues.sh)).

Every task enforces **mandatory post-task automated testing** starting with [`T01`](tasks/T01-test-harness-and-contract-verifier.md) (JUnit 4 + Robolectric + AndroidX Instrumented Tests + `scripts/verify_release_contracts.sh` against [`docs/play_store_contracts.json`](play_store_contracts.json)).

> [!NOTE]
> **Completed Prerequisite**: The App-Private Storage Migration (`BundledBooksSyncManager` -> `<filesDir>/Books`) and WAL SQLite `v42` Data-Preserving Schema (`SQLiteBooksDatabase`, removing `drop_all()`) were completed and emulator-verified in December 2026 — see [`docs/STORAGE_MIGRATION_REPORT.md`](STORAGE_MIGRATION_REPORT.md), [ADR-0002](adr/0002-app-private-storage-and-bundled-epub-sync.md), and [ADR-0003](adr/0003-data-preserving-wal-sqlite-and-in-process-search.md).

---

## Execution Dependency Graph

```mermaid
flowchart TD
    E0["Epic 0: Build Hygiene, 64-Bit ABIs & Script Bug Fixes<br/>(Low risk, immediate 50% NDK speedup & -4.08 MiB/APK)"]
    E1["Epic 1: SDK 36+ P0 Runtime & Crash Fixes<br/>(Predictive Back, Edge-to-Edge/Cutouts, Share FileProvider, Broadcast/Service Cleanup)"]
    E2["Epic 2: Native C++/JNI Hardening & R8 Enablement<br/>(libexpat 2.6.4+, OleStorage/Huff/UTF-16 JNI fixes, retire DeflatingDecompressor JNI, R8 rules)"]
    E3["Epic 3: Clean OSS Core Decoupling & Zero-Mutation -Pbrand Overlays<br/>(brand_config.xml, restore upstream packages/FBReader.java, activity-alias, SAF import)"]
    E4["Epic 4: Multi-Process Consolidation & Adaptive WindowMetrics<br/>(8 processes -> 1 + :crash, sync Config, foldable WindowMetrics, ARGB_8888, reader toolbar)"]
    E5["Epic 5: Dead Code Pruning, UI Framework Refresh & UX Backlog<br/>(Delete dead network/HTTPD/JARs/filechooser, RecyclerView/PreferenceFragment, RootTree UX)"]
    T["Automated Tests & Play Store Contract Gates (ADR-0009)<br/>(Built incrementally alongside Epics 0–4)"]

    E0 --> E1
    E0 --> E2
    E1 --> E3
    E2 --> E3
    E3 --> E4
    E4 --> E5
    E0 -.-> T
    E1 -.-> T
    E3 -.-> T
```

---

## Epic 0 — Build Hygiene, 64-Bit ABIs, SDK Floor & Script Bug Fixes *(Priority: P0, Quick Wins)*

**Goal**: Eliminate silent git traps, drop unreachable 32-bit binaries on `minSdk = 36+`, lock stable Play Store SDK baselines, and fix verified bugs in `scripts/`.
**Related ADRs**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md), [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md).

### 0.1. Fix `.gitignore` Hiding New Files in `fbreader/text-formats/`
- **Problem**: `.gitignore:32` contains `fbreader/text-formats/` (accidentally added in Dec 2017 commit `607e13180`). While 416 already-tracked files show diffs, **any newly created file** in `:text-formats` (e.g., upgraded `libexpat` headers or new C++ helpers) is silently ignored by `git status` and deleted by `git clean -fdx`.
- **Action**:
  - Edit [`.gitignore`](../.gitignore): delete `fbreader/text-formats/` (line 32) and obsolete pre-AGP flavor lines (`fbreader/app/{arm64v8a,armv7a,fat,x86,x8664}/`, lines 33–37); add `**/src/main/obj/` and `**/src/main/libs/`.
  - Verify `git status` stays clean after `./gradlew :app:assembleFatDebug`.

### 0.2. Set Production `minSdk = 36` Floor & Drop Dead 32-Bit ABIs (`armeabi-v7a`, `x86`)
- **Problem**: Root [`build.gradle:44-50`](../build.gradle) currently holds beta test values (`minSdk = 37`, `targetSdk = 37`, `compileSdk = "android-38.0-beta2"`), while [`fbreader/app/build.gradle:170`](../fbreader/app/build.gradle) and all 3 `Application.mk` files still compile 32-bit `armeabi-v7a` and `x86` — which cannot run on any Android 15/16+ (`SDK >= 35`) hardware.
- **Measured Savings**: Removes **4.08 MiB (-43.6% native payload)** per fat APK, **1.27 MiB (-47.5% native payload)** per AAB, and cuts NDK C/C++ build time by **50%** across all 13 apps (while keeping `abiVersionCodes = [fat: 1]` so `versionCode` continuity is untouched).
- **Action**:
  - Set `globalMinSdkVersion = 36`, stable `globalTargetSdkVersion = 36` (or stable `37` once out of beta), and stable `compileSdk` in root `build.gradle` before Play Store release builds.
  - Update `abiFilters` in `fbreader/app/build.gradle:170` and `APP_ABI` in `fbreader/{app,text-formats,zip-amse}/src/main/jni/Application.mk` to `arm64-v8a x86_64`.

### 0.3. Fix Verified Bugs in Current Release Scripts (`scripts/`) & Minor Hygiene
- **`scripts/build_all_molitfelnic_based.sh:7`**: `APPS_M_BASED=(Molitfelnic $(ls -d ../molitfelnic_to_any_app_res/[A-Z]* | cut -d/ -f3))` builds `Molitfelnic` **twice** when run without arguments. Deduplicate `Molitfelnic` from the `[A-Z]*` expansion.
- **`scripts/dockerbuild.sh:24-29`**: CLI arg `apk` sets `RELEASE_TYPE="aab"` and `aab` sets `RELEASE_TYPE="apk"` (inverted `case` branches!). Fix so `apk -> apk` and `aab -> aab`.
- **Orphaned artifacts & AGP 9 manifest warnings**:
  - Delete unreferenced `fbreader/common/libs/json-simple-1.1.1.jar` on disk.
  - Delete unused `import android.util.FloatMath;` in `third-party/AmbilWarna/src/yuku/ambilwarna/widget/AmbilWarnaPrefWidgetView.java:8`.
  - Remove legacy `package="..."` attributes from `third-party/AmbilWarna/AndroidManifest.xml:2` and `third-party/android-filechooser/code/AndroidManifest.xml:8`.
  - Remove invalid `android:launchMode="singleTask"` from `<service>` tags (`ApiService`, `LibraryService`, `ConfigService`) in `fbreader/app/src/main/AndroidManifest.xml:53,191,196` and remove `multiDexEnabled true` in `fbreader/app/build.gradle:95`.

---

## Epic 1 — SDK 36+ P0 Runtime, UI & Crash Fixes *(Priority: P0 — Mandatory for Android 16+)*

**Goal**: Fix all five verified P0 regressions enforced by Android 16 (`targetSdk >= 36`) before shipping any SDK 36+ Play Store update.
**Related ADRs**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md), [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md).

### 1.1. Implement Predictive Back (`OnBackInvokedDispatcher` / AndroidX `OnBackPressedDispatcher`)
- **Root Cause**: On `targetSdk >= 36`, Android enables Predictive Back by default and **stops dispatching `KeyEvent.KEYCODE_BACK` (`onKeyDown`/`onKeyUp`) and `Activity.onBackPressed()`**.
- **Broken Flows**:
  1. **`LibraryActivity` (`TreeActivity.java:105-123`)**: Swiping Back inside a subfolder (`Slujbe/`, `Acatiste/`, `Biblia/`) skips `onKeyDown(KEYCODE_BACK)` and immediately exits `LibraryActivity` instead of popping `myHistory` to the parent folder.
  2. **`FBReaderMolitfelnic` (`FBReaderMolitfelnic.java:935-942`, `ZLAndroidWidget.java:460-505`, `ShowCancelMenuAction.java:37-59`)**: Swiping Back skips active `PopupPanel` dismissal (`NavigationPopup`, `TextSearchPopup`, `SelectionPopup`), skips `Reader.jumpBack()` after tapping a footnote/TOC link, and skips `CancelActivity` (*"Caută o altă carte"* / previous book).
- **Fix**:
  - Register a state-driven `OnBackInvokedCallback` (`PRIORITY_DEFAULT` on `minSdk >= 36`, or AndroidX `OnBackPressedCallback` once `ComponentActivity`/`AppCompatActivity` is adopted):
    - In `TreeActivity`: enable callback **only** when `!myHistory.isEmpty()`; toggle enabled state whenever `openTree()` pushes or Back pops `myHistory`, so root-level Back plays Android 16's native predictive back-to-reader animation.
    - In `FBReader`: enable callback when `myFBReaderApp.getActivePopup() != null` (hide popup), or `myFBReaderApp.Model != null` with `jumpBack()` / multi-item `CancelMenuHelper.getActionsList(myCollection)` available; remove obsolete `backKeyLongPressAction` from `PreferenceActivity.java:740-752` (gesture navigation has no long-press Back).

### 1.2. Implement Mandatory Edge-to-Edge & Display Cutout Safe Insets
- **Root Cause**: There are **0 `WindowInsets` / `DisplayCutout` / `WindowInsetsController` calls** in the entire repository, and SDK 36 removes `windowOptOutEdgeToEdgeEnforcement` while enforcing `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`.
- **Concrete Visual Defects**:
  - `ZLAndroidWidget.java:234-292` + `ViewOptions.java:56-59` (`TopMargin = 0`, `BottomMargin = 4`): First 1–2 lines of book text draw **behind punch-hole/notch cameras**, and when `ShowStatusBarOption == true`, system status/navigation bars draw directly over book text and `FooterArea`.
  - `BookInfoActivity` (`res/layout/book_info.xml:9-52`, `FEATURE_NO_TITLE`): Bottom `"Open"` / `"Edit"` / `"Reload"` buttons draw **directly underneath the 3-button/gesture navigation bar**.
  - `BookmarksActivity` (`res/layout/bookmarks.xml:14-19`): Top `TabWidget` tabs sit at `y = 0` directly under the status bar and camera cutout.
  - `TOCActivity` (`TOCActivity.java:53`, `FEATURE_NO_TITLE`): Top and bottom chapter rows collide with status bar/cutout and navigation bar.
  - `PopupPanel`s (`navigation_panel.xml`, `selection_panel.xml`, `search_panel.xml`) and `SuperActivityToast`: Bottom panels collide with the navigation bar when visible.
- **Fix**:
  1. Replace `FLAG_FULLSCREEN`, `FLAG_FORCE_NOT_FULLSCREEN`, `setSystemUiVisibility(SYSTEM_UI_FLAG_IMMERSIVE_STICKY...)`, and the leaking looper-less `new Handler()` 2500ms `Runnable` in `FBReaderMolitfelnic.java:259-280,506-533,863` and `ImageViewActivity.java:56-77,115-143` with `WindowCompat.getInsetsController(window, decorView)` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, `hide(Type.systemBars())` vs `show(Type.systemBars())`).
  2. Attach `ViewCompat.setOnApplyWindowInsetsListener` to `myRootView`:
     - Always feed `insets.getInsetsIgnoringVisibility(Type.displayCutout())` into `ZLAndroidWidget` safe viewport padding so book text and footer never render under hardware camera cutouts even in immersive fullscreen.
     - Add visible `insets.getInsets(Type.systemBars())` padding whenever system bars are shown (`myShowStatusBarFlag`) and as bottom margin on `PopupPanel` containers and `SuperActivityToast`.
  3. Apply `Type.systemBars() | Type.displayCutout() | Type.ime()` insets (`clipToPadding="false"` on scrolling `ListView`/`ScrollView`s) across `BookInfoActivity`, `BookmarksActivity`, `TOCActivity`, `LibraryActivity`, and `ZLPreferenceActivity`.

### 1.3. Fix `FBUtil.shareBook()` `FileUriExposedException` Crash
- **Root Cause**: Because [ADR-0002](adr/0002-app-private-storage-and-bundled-epub-sync.md) extracted bundled EPUBs into `<filesDir>/Books/` (`ZLPhysicalFile`), `book.File.getPhysicalFile() != null` is now `true`, exposing `"Share book"` in `MenuData.java:49` and `LibraryActivity.java:214`. Tapping it calls `FBUtil.shareBook()` (`FBUtil.java:44-51`) with `Uri.fromFile(file.javaFile())`, immediately crashing with `android.os.FileUriExposedException`.
- **Fix**:
  - Register `androidx.core.content.FileProvider` (`android:authorities="${applicationId}.fileprovider"`, `android:exported="false"`, `android:grantUriPermissions="true"`) with `res/xml/file_provider_paths.xml` (`<files-path name="books" path="Books/"/>`).
  - Update `FBUtil.shareBook()` to generate a `content://` URI via `FileProvider.getUriForFile(...)` and set `Intent.FLAG_GRANT_READ_URI_PERMISSION` (and optionally gate `ActionCode.SHARE_BOOK` on `@bool/enable_share_book` if specific white-label variants prefer hiding raw EPUB export).

### 1.4. Eliminate Ghost Service Calls, Over-Exported Receivers/Intents & Unused Permissions
- **Fix in `FBReaderMolitfelnic.java` & `LibraryService.java`**:
  - Remove dead `DataConnection` (`bindService(new Intent(this, DataService.class), ...)` at `FBReaderMolitfelnic.java:96,210,719` and `LibraryService.java:448,457` — `DataService` is commented out at `AndroidManifest.xml:409`).
  - Remove dead `SyncOperations.enableSync()` / `quickSync()` calls (`FBReaderMolitfelnic.java:592,684` — `SyncService` is commented out at `AndroidManifest.xml:193` and would throw `BackgroundServiceStartNotAllowedException` if active) and remove `mySyncUpdateReceiver` (`line 626`, currently mis-registered with `RECEIVER_EXPORTED`!).
  - Change `ACTION_BATTERY_CHANGED` registration (`line 617`) to `Context.RECEIVER_NOT_EXPORTED`.
- **Fix Unscoped Implicit Broadcasts**:
  - Add `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)` in `SQLiteConfig.sendChangeEvent()` (`SQLiteConfig.java:165`) and `ApiServerImplementation.sendEvent()` (`ApiServerImplementation.java:43`).
- **Hardening `AndroidManifest.xml`**:
  - Remove `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` (`line 15`).
  - Remove the `<data android:scheme="fbreader-action"/>` `<intent-filter>` (`lines 86-90`) from exported `FBReaderMolitfelnic` so external apps cannot invoke internal `ActionCode`s, and use explicit component intents (`new Intent(context, FBReader.class)`) for internal `LOCAL_SEARCH_RESULT_VIEW` / `VIEW` navigation.

---

## Epic 2 — Native C++/JNI Hardening & R8 Shrinking *(Priority: P1 — Critical before Opening Arbitrary External Books)*

**Goal**: Eliminate 15+ years of XML/binary C++ parser memory-safety CVEs, prevent ART CheckJNI aborts on modern UTF-8 metadata, retire 1 of the 3 NDK libraries, and enable R8 code + resource shrinking safely.
**Related ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md).

### 2.1. Upgrade `expat-2.0.1` (2007) -> `libexpat 2.6.4+` / `2.7.x` & Block DTD Entity Bombs
- Replace `fbreader/text-formats/src/main/jni/expat-2.0.1/` with modern `libexpat` (`xmlparse.c`, `xmlrole.c`, `xmltok.c`, `expat.h`, compiled with `-DXML_GE=1 -DHAVE_EXPAT_CONFIG_H`, using `getrandom()` / `arc4random_buf()` on Android Bionic API 36+).
- In `ZLXMLReaderInternal.cpp:146-165`, configure entity amplification thresholds and reject unexpected internal entity declarations in untrusted book streams while preserving `EntityFilesCollector::xhtmlDTDs()` (`xhtml-merged.ent`).

### 2.2. Harden Binary Format Parsers (`OleStorage.cpp`, `HuffDecompressor.cpp`, `LineBreaker.cpp`) & Compiler Flags
- `NativeFormats/common/fbreader/formats/doc/OleStorage.cpp:69-70,91,110,146,177`: Validate MS-CFB `uSectorShift` (`9` or `12`) and `uMiniSectorShift` (`6`) before `1u << shift`, and replace all 4 stack VLAs (`char buffer[mySectorSize]`) with heap `std::vector<char>`.
- `NativeFormats/common/fbreader/formats/pdb/HuffDecompressor.cpp:63,124,138-145,171`: Guard `endHuffDataOffset >= huffDataOffset`, guard `codelen == 0`, implement the 3 missing `//TODO need index check` bounds checks (`dicno < myDicts.size()`, `off1`, `off2`), and guard `num < size`.
- `fbreader/app/src/main/jni/LineBreak/LineBreaker.cpp:28-65`: Validate `data != nullptr`, `breaks != nullptr`, `offset >= 0`, `length >= 0`, `offset + length <= GetArrayLength(data)`, `GetArrayLength(breaks) >= length`, check `Get*ArrayElements` for `nullptr`, and pass `JNI_ABORT` when releasing read-only `dataArray`.
- Add `-std=c++17 -Wall -Wextra -Werror=vla -fvisibility=hidden` and `LOCAL_LDFLAGS := -Wl,--exclude-libs,ALL` across native `Android.mk` files; remove `APP_STL := c++_static` from `:app` (`LineBreak` is pure C + `<jni.h>`).

### 2.3. Retire `libDeflatingDecompressor-v3.so` (`:zip-amse`) via `java.util.zip.Inflater`
- Replace the 3 `native` methods in `fbreader/zip-amse/src/main/java/org/amse/ys/zip/DeflatingDecompressor.java` with an instance-owned `java.util.zip.Inflater(true)` (which uses Android Bionic's native `libz.so` under the hood without the un-mutexed 10-slot `static z_stream* ourStreams[10]` table in `DeflatingDecompressor.cpp`!).
- Delete `fbreader/zip-amse/src/main/jni/` and `externalNativeBuild` from `fbreader/zip-amse/build.gradle`.

### 2.4. Fix JNI Modified-UTF-8 Crashes, Pending-Exception Aborts & LocalRef Leaks
- `NativeFormats/android/util/AndroidUtil.cpp:265-280`: Replace `env->NewStringUTF(str.c_str())` with safe UTF-8 -> UTF-16 decoding (handling 4-byte supplementary codepoints as UTF-16 surrogate pairs and invalid bytes as `U+FFFD`) + `env->NewString(utf16.data(), utf16.size())`.
- `AndroidUtil.cpp:118-122`: Initialize `JNIEnv *env = nullptr;` and return `nullptr` if `GetEnv(...) != JNI_OK`.
- `JniEnvelope.cpp:58-240`: Add `if (env->ExceptionCheck()) { env->ExceptionClear(); ... }` safety checks across `call()` helpers.
- `JavaEncodingConverter.cpp:42-125`: Promote `myJavaConverter`, `myInBuffer`, and `myOutBuffer` to `NewGlobalRef` (freed in `~JavaEncodingConverter()`), null-check `javaEncoding`, and check exceptions after `convert()`.
- Fix local-ref leaks in `JavaNativeFormatPlugin.cpp:284` (`DeleteLocalRef(javaBook)`) and `JavaFSDir.cpp:61` (`DeleteLocalRef(array)`), and replace `&data.front()` on potentially empty `std::vector`s (`AndroidUtil.cpp:286,293`, `JavaNativeFormatPlugin.cpp:216-220`) with `data.empty() ? nullptr : data.data()`.

### 2.5. Fix `proguard.cfg` & Enable R8 (`minifyEnabled true`, `shrinkResources true`)
- Update `fbreader/app/build.gradle:154` to `proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), rootProject.file('proguard.cfg')`.
- Remove `-dontshrink`, `-dontobfuscate`, `-dontoptimize`, `-dontpreverify` from `proguard.cfg:1-8`.
- Replace stale FBReader 1.x rules (`BookModelImpl`, `NativeBookModel`) with the exact 1-to-1 `AndroidUtil.cpp` JNI keep rules (`BookModel`, `AbstractBook`, `FileInfo`, `FileEncryptionInfo`, `SystemInfo`, `FormatPlugin`, `NativeFormatPlugin`, `ZLFile#lastModified`, `Serializable` extras) documented in [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md).
- Enable `minifyEnabled true` and `shrinkResources true` on `release`, and verify via connected release smoke test (`JNI_OnLoad` + opening EPUBs + bookmarks + search).

---

## Epic 3 — Clean OSS Core Decoupling & Zero-Mutation `-Pbrand=<App>` Overlays *(Priority: P1 — Strategic Goal)*

**Goal**: Transform the repository's `main` branch into a clean, brand-neutral Open-Source `FBReader-Android-2` alternative while building all 13 existing `aplicatii.romanesti` Play Store apps via `-Pbrand=<App>` with **zero tracked file mutations** and **100% Play Store upgrade compatibility**.
**Related ADRs**: [ADR-0006](adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md), [ADR-0009](adr/0009-automated-verification-and-contract-testing.md), [`docs/HISTORY_AND_DIVERGENCE.md`](HISTORY_AND_DIVERGENCE.md) (§3 Bucket C & §4 Contract Matrix).

### 3.1. Introduce Declarative `res/values/brand_config.xml` & Dynamic `BookSearchHintProvider`
- Create `fbreader/app/src/main/res/values/brand_config.xml` with Clean OSS Core defaults (`first_bundled_book_path=""`, `forced_locale=""`, `crash_report_email=""`, `default_finger_scrolling="byTapAndFlick"`, `enable_immersive_sticky=false`, `enable_clutter_free_menu=false`, `enable_external_file_intents=true`, etc.).
- Update `BookUtil.getFirstFile()`, `ZLTreeResource`, `ZLLanguageUtil`, `BookUtil.getHelpFile()`, `PageTurningOptions`, `MenuData`, `BugReportActivity`, `BookReadingErrorActivity`, and `BundledBooksSyncManager` to read from `brand_config.xml` / localized resources instead of hardcoded constants.
- Update `BookSearchHintProvider` to override `attachInfo(Context context, ProviderInfo info)` and construct its `UriMatcher` dynamically from `info.authority` (eliminating static `<clinit>` coupling).
- Centralize all 5 scattered intent-action files (`PluginApi`, `network/Util`, `TipsActivity`, `TreeActivity`, `LocalLibrarySearchActivity`) into `FBReaderIntents.ACTION_PREFIX` backed by `:api` `BuildConfig`.

### 3.2. Restore Brand-Neutral Upstream Packages & Class Names on `main`
- Set `:app` `namespace = 'org.geometerplus.zlibrary.ui.android'` in `fbreader/app/build.gradle`.
- `git mv` the 3 `:app` + 25 `:common` ZLibrary classes from `...aplicatii/romanesti_molitfelnic/` back to `org.geometerplus.zlibrary.ui.android.*` (and update `res/layout/main.xml` + `:common/AndroidManifest.xml`).
- `git mv` `org.nicolae.search_molitfelnic` -> `org.geometerplus.android.fbreader.search`.
- `git mv` `FBReaderApplicationMolitfelnic.java` -> `FBReaderApplication.java` and `FBReaderMolitfelnic.java` -> `FBReader.java`.
- Clean up the 5 regex fossils (`DataInterface.aidl`, `BookDownloaderInterface.aidl`, `ZLNetworkUtil`, `SyncService`, `BookReadingErrorActivity`) and restore neutral About links in `assets/resources/application/en.xml`.

### 3.3. Add Zero-Permission SAF External Book Opening (`ACTION_OPEN_DOCUMENT` & `content://`)
- In `FBReader.java` (`openBook` / `onNewIntent`) and `LibraryActivity` (*"Import book"* toolbar/menu item when `enable_external_file_intents == true`):
  - Handle `Intent.ACTION_VIEW` with `content://` URIs and `ActivityResultContracts.OpenDocument` (`application/epub+zip`, `application/x-fictionbook+xml`, `application/x-mobipocket-ebook`) by copying the stream via `ContentResolver.openInputStream(uri)` into `<filesDir>/Books/Imported/<DisplayName>` (deduplicating by SHA-1 / filename), indexing in `BookCollection`, and opening immediately.

### 3.4. Wire `-Pbrand=<App>` Gradle Overlay, `<activity-alias>` & `scripts/whitelabel_build.sh`
- Implement `ext.brandConfig` in root `build.gradle` supporting:
  - **No `-Pbrand`**: Clean OSS Core (`org.fbreader.open`, direct `FBReader` launcher).
  - **`-Pbrand=BibliotecaOrtodoxa_bibliotecaortodoxa`**: `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti`, `org.nicolae.test.BookSearchHintProvider`, `android.fbreader.action`, direct `FBReader` launcher (no `<activity-alias>` collision!).
  - **`-Pbrand=<StandardApp>` (12 apps)**: `...aplicatii.romanesti_<small>`, `org.nicolae.search_<small>.BookSearchHintProvider`, `android.mfbreader<small>.action`, plus `src/whitelabelAlias/AndroidManifest.xml` swapping `MAIN`/`LAUNCHER` onto `<activity-alias android:name="org.geometerplus.android.fbreader.FBReader${appCamel}" android:targetActivity="org.geometerplus.android.fbreader.FBReader"/>`.
- Add Gradle task `prepareBrandAssetsAndRes` staging `drawable-*dpi/*.png` and `epubs.list` EPUBs (with `~/Books_with_HowTO` `cksum` verification and all 3 copy modes) into `build/generated/whitelabel/${brand}/`.
- Clean up stale 2018 `layout/`/`xml/`/`values/`/`drawable/` directories inside `molitfelnic_to_any_app_res/BibliotecaOrtodoxa_bibliotecaortodoxa/` and move `.png.kra` files out of `drawable-*dpi/`.
- Add `scripts/whitelabel_build.sh` + `scripts/verify_release_contracts.sh` ([ADR-0009](adr/0009-automated-verification-and-contract-testing.md)) and verify 100% binary manifest contract parity and live emulator `adb install -r` homescreen-shortcut survival against production APKs across `Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, and `BibliotecaOrtodoxa_bibliotecaortodoxa`.

---

## Epic 4 — Process Consolidation & Adaptive Large-Screen / Foldable Modernization *(Priority: P1/P2)*

**Goal**: Eliminate the 8-process Dalvik overhead and IPC races, and make the reader shine on foldables, tablets, and desktop windowing.
**Related ADRs**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md), [ADR-0007](adr/0007-multi-process-consolidation.md).

### 4.1. Consolidate 8 OS Processes -> 1 Primary App Process + `:crash`
- **Stage A**: Remove `android:process` from `LibraryService`, `BookSearchHintProvider`, `ConfigService`, `LibraryActivity`, `BookInfoActivity`, `EditBookInfoActivity`, `LibrarySearchActivity`, `LocalLibrarySearchActivity`, `BookmarksActivity`, `PreferenceActivity`, `ImageViewActivity`, and `BookReadingErrorActivity` in `AndroidManifest.xml` (retaining `android:process=":crash"` on `BugReportActivity`, `FixBooksDirectoryActivity`, `MissingNativeLibraryActivity`).
- **Stage B**: Replace `ConfigService` + `ConfigShadow` AIDL + `CONFIG_OPTION_CHANGE` broadcasts with a synchronous, thread-safe in-process `SQLiteConfig` singleton initialized in `ZLAndroidApplication.onCreate()` (eliminating cold-read default bugs in `ImageViewActivity` / `RootTree` and eliminating `FBReader`'s `ShowStatusBar` self-restart loop!), and allow in-process `BookCollection` queries without `SerializerUtil` XML-over-Binder marshaling.

### 4.2. Live Foldable `WindowMetrics`, `ARGB_8888` Canvas & Modern Reader Overlay Toolbar
- Replace forever-cached `ApplicationContext` `myMetrics` in `ZLAndroidLibrary.java:108-131` with live Activity `WindowManager.getCurrentWindowMetrics().getBounds()` so `ViewOptions` (`TwoColumnView`, margins) adapts dynamically when unfolding a foldable or resizing split-screen.
- In `BitmapManagerImpl.java:40-72` and `ZLAndroidWidget.java:268-317`:
  - Remove the triple synchronous `System.gc(); System.gc(); System.gc();` on the render thread!
  - Guard `Math.max(1, width)` / `Math.max(1, height)` against `0`-px split-screen resize states.
  - Upgrade page bitmaps from `Bitmap.Config.RGB_565` to `Bitmap.Config.ARGB_8888`.
  - Stop capturing `onDraw(Canvas)`'s transient `Canvas` reference inside background `PrepareService.execute(...)`.
- Hide/disable the `"Screen orientation"` menu item when `Configuration.smallestScreenWidthDp >= 600` (ignored by Android 16+ OS).
- Replace Gingerbread `FEATURE_NO_TITLE` + `Activity.openOptionsMenu()` with an explicit, modern translucent top/bottom reader overlay bar triggered by center tap or menu action.

---

## Epic 5 — Dead Code Pruning, UI Framework Refresh & UX Backlog *(Priority: P2/P3)*

**Goal**: Cut ~35–45% of dead legacy code/JARs, replace deprecated Android 2.x–9 UI base classes, and complete the remaining UX improvements from [`TODO_aplicatii.romanesti.txt`](../TODO_aplicatii.romanesti.txt).

### 5.1. Prune Unreachable Packages, Third-Party Modules & Legacy JARs
- Delete `org.geometerplus.android.fbreader.httpd.*` (`DataService`, `DataServer`, `DataUtil`, `DataInterface.aidl`, `OpenVideoAction`) + `fbreader/app/libs/nanohttpd-2.0.5.jar`.
- Decide whether Clean OSS Core wants legacy OPDS Network Library:
  - *Recommended*: Archive/delete the unmaintained 2012 Apache-HTTP/LitRes `network/` + `sync/` + `zlibrary/core/network/` packages (~150 files), `useLibrary 'org.apache.http.legacy'`, `fbreader/app/libs/httpmime-4.2.5.jar`, `com.googlecode.json-simple:json-simple:1.1.1`, `SQLiteCookieDatabase`, and `third-party/drag-sort-listview` (users on modern Android obtain DRM-free EPUBs via browser/OPDS clients + SAF `ACTION_OPEN_DOCUMENT`, or a clean modern `HttpURLConnection`/OkHttp OPDS 1.2/2.0 module can be added cleanly later).
- Retire `third-party/android-filechooser` (~5,100 LOC) in favor of SAF `ACTION_OPEN_DOCUMENT` (for custom wallpapers in `Chooser.java` and EPUB import) and locked app-private `Paths`.
- Replace `LingvoIntegration_2.5.2.12.jar` and `open-dictionary-api-1.2.1.jar` in `DictionaryUtil` with Android's native zero-SDK `Intent.ACTION_PROCESS_TEXT` text-selection lookup (or add `<queries>` to `AndroidManifest.xml` if external dictionary app discovery is kept).
- Replace `androidx.legacy:legacy-support-v4:1.0.0` with targeted modern `androidx.core:core`, `androidx.activity:activity`, `androidx.appcompat:appcompat`, `androidx.recyclerview:recyclerview`, and `androidx.preference:preference`.
- Delete `eink/` (`Nook2Util`), `tips/` (`TipsActivity`, `TipsManager`), and Android `< 36` `SDK_INT` branches.

### 5.2. Migrate Deprecated Android Framework UI Classes
- Migrate `ZLPreferenceActivity` (`PreferenceActivity`, deprecated API 29) -> `AppCompatActivity` + `PreferenceFragmentCompat`.
- Migrate the 12 `ListActivity` subclasses (`TOCActivity`, `TreeActivity`/`LibraryActivity`, `CancelActivity`, etc., deprecated API 30) -> `AppCompatActivity` + `RecyclerView`.
- Migrate `BookmarksActivity` & `EditBookmarkActivity` (`TabHost`/`TabWidget`, deprecated API 30) -> `TabLayout` + `ViewPager2`.
- Replace `UIUtil`'s static cross-thread `ProgressDialog` (`deprecated API 26`) with lifecycle-scoped in-window progress indicators, and replace `SuperToasts` (~5,600 LOC, unused `TYPE_TOAST` landmine) with Material `Snackbar` / lightweight in-Activity bottom banners.

### 5.3. Complete `TODO_aplicatii.romanesti.txt` UX Enhancements
1. **Folder Tree (`Biblioteca`) at Top of Library (`RootTree.java:34-44`)**: Move `new FileFirstLevelTree(this)` to the first position (configurable via `brand_config.xml`) so multi-folder collections (`Slujbe/`, `Acatiste/`, `Biblia/`) appear immediately at the top of `LibraryActivity`.
2. **Direct Tap-to-Open Book in Library (`LibraryActivity.java:133`)**: Add a `ZLBooleanOption` (`OpenBookDirectlyFromLibrary`, defaulting to `true` on white-label apps) so tapping a book opens it immediately in `FBReader` instead of detouring through `BookInfoActivity` (`BookInfo` remains accessible via long-press context menu).
3. **System Dark Mode / Night Profile Sync (`ViewOptions.java:68`)**: Default `ColorProfile` to follow Android's system night mode (`Configuration.UI_MODE_NIGHT_YES` -> `ColorProfile.NIGHT`, `UI_MODE_NIGHT_NO` -> `ColorProfile.DAY`) on first install, while honoring manual Day/Night toggles in the reader menu.
