# App-Private Storage Migration & Legacy Unbundling Report

**Date**: 2026-12-29  
**Branch**: `molitfelnic` (`FBReader-Android-2-dev`)  
**Scope**: Full implementation, build, and end-to-end verification of `docs/ROADMAP_STORAGE_AND_BUGS.md` (Phases 1–5), removal of obsolete 2018 Nicolae asset-bundling workarounds to restore upstream FBReader behavior, white-label script fix, and Android Studio local build/keystore setup.

---

## 1. Executive Summary

All 4 implementation phases from `docs/ROADMAP_STORAGE_AND_BUGS.md` plus a complete audit & cleanup of Nicolae's 2018 direct-from-assets commits (`8988ed080`, `0bac6c417`, `ca89d09c4`, `7f57f42f0`) have been implemented, statically analyzed, built (`:app:assembleFatDebug`), verified end-to-end on a live Android 16 (API 36) `Pixel_9a` emulator, and validated against the white-label pipeline (`Molitfelnic`, `Liturghier`, `BibliotecaOrtodoxa_bibliotecaortodoxa`).

### Status by Audited Bug & Legacy Workaround

| Item | Severity | Status | Summary of Fix |
| :--- | :--- | :--- | :--- |
| **Bug 1**: Total user data loss on every upgrade (`SQLiteBooksDatabase.drop_all()`) | High | **FIXED** | Removed `drop_all()`, decoupled DB schema from `BuildConfig.VERSION_CODE` using fixed `CURRENT_SCHEMA_VERSION = 42`, and added one-time `updateTables41()` migration from legacy asset rows (`data/SDCard/Books/...`) to physical paths (`<filesDir>/Books/...`) while preserving `book_id`, `Bookmarks`, `BookState`, `BookLabel`, `BookHistory`, and `BookReadingProgress`. |
| **Bug 2**: Asset-backed books (`ZLResourceFile`) breaking FBReader core assumptions | High | **FIXED** | Bundled EPUBs are extracted into permission-free `context.getFilesDir()/Books` (`ZLPhysicalFile`), enabling real `FileInfoSet.check()` change detection, real SHA-1 hashes in `BookHash`, native `BookCollection.startBuild()` scanning, and direct POSIX I/O in `libNativeFormats-v4.so`. |
| **Bug 3**: Startup `CountDownLatch` deadlock / ANR risk & `ProgressDialog` flicker | High | **FIXED** | Replaced Nicolae's `CountDownLatch.await()` (`0bac6c417`) and `FBReaderApp.copyBooksToSDCard()` with `BundledBooksSyncManager` using async `bindToService` callbacks, zero work/UI on non-upgrade launches, lifecycle-safe `AlertDialog` + `ProgressBar` held via `WeakReference`s, and `onActivityDestroyed()` cleanup. |
| **Bug 4**: Cross-process SQLite locking (`BookSearchHintProvider` vs `LibraryService`) | Medium | **FIXED** | Moved `BookSearchHintProvider` into `android:process=":libraryService"`, enabled SQLite WAL mode (`enableWriteAheadLogging()`), shared a single `SQLiteBooksDatabase.getInstance(context)` connection, moved `BookSearchHintsV2` view ownership into `SQLiteBooksDatabase`, and removed Nicolae's `resetDbConnection()` hack (`0bac6c417`). |
| **Bug 5**: Dead external storage defaults (`/sdcard/Books`) in `Paths.java` | Medium | **FIXED** | Initialized `Paths.init(this)` in `ZLAndroidApplication.onCreate()` to point `defaultBookDirectory()`, `bookPath()`, and `mainBookDirectory()` at `<filesDir>/Books`, with `Paths.migrateBookPathIfNeeded()` migrating persisted `BooksDirectory`/`DownloadsDirectory` away from unreadable legacy external paths. |
| **Bug 6**: Test beta SDK values in root `build.gradle` | Release Note | **KEPT ON BETA TEST VALUES** | `globalMinSdkVersion=37`, `globalTargetSdkVersion=37`, and `globalCompileSdkVersion="android-38.0-beta2"` remain set in root `build.gradle` (temporarily lowered to `33` only during `Pixel_9a` API 36 emulator testing, then restored to `37`). **Verify before Play Store release.** |
| **Legacy Unbundling (2018 Nicolae Commits)** | High (Cleanup) | **REMOVED** | Removed all 2018 direct-from-assets workarounds (`0bac6c417`, `7f57f42f0`, `8988ed080`): reverted `ZLAndroidLibrary.AndroidAssetsFile.getInputStream()` (removed brittle `readEntry()` `ZipInputStream` hack), reverted `AbstractBookCollection.sameBook()` (removed `ZERO_HASH` hack), reverted `FileFirstLevelTree.java` (removed `addEmbeddedBooksDir()` + obsolete `fileTreeEmbedded` in `ro.xml`), and removed dead commented-out SQL in `SQLiteBooksDatabase.java`. |
| **Bonus Discovery 1**: `ZLFile.createFileByPath()` archive entry ordering for `intro-ro.epub` | High (Rendering) | **FIXED** | Emulator testing after removing `readEntry()` caught that page 1 of `data/intro/intro-ro.epub` (`OEBPS/Images/HowTO.png`) rendered blank because `ZLFile.createFileByPath()` returned `ZLResourceFile` before checking `lastIndexOf(':')`. Reordering `lastIndexOf(':')` above `if (first != '/')` resolves asset archive entries natively via FBReader's `ZLZipEntryFile`. |
| **Bonus Discovery 2**: `scripts/molitfelnic_to_any_app.sh` `STEP 1.1` ordering note | Info (White-Label) | **SCRIPT KEPT UNMODIFIED** | Per user preference, `scripts/molitfelnic_to_any_app.sh` is left completely unmodified; `BookUtil.java` preserves the exact `"data/SDCard/Books/Molitfelnicul necenzurat - mirem.ro,bibliotecaortodoxa.ro.epub" //getFirstFileBookReplaceTOKEN` line verbatim. Note: because `STEP 1` replaces `Molitfelnic` -> `${NEWAPP_CAMEL}` before `STEP 1.1` runs, non-Molitfelnic apps safely fall back via `BookUtil.getFirstFile()` to `BookUtil.getHelpFile()` (`data/intro/intro-ro.epub`) if the rewritten filename does not exist. |
| **Bonus Discovery 3**: `SQLiteBooksDatabase.loadFileInfos()` parent-order assumption | High (Migration) | **FIXED** | Upstream `loadFileInfos()` assumed `parent_id < file_id`. When `updateTables41()` creates a new physical parent directory row (`file_id > child_id`) while preserving an existing book's `file_id`, upstream `loadFileInfos()` would have returned `parent = null`. Replaced with topological resolution (`resolveFileInfo()`). |

---

## 2. Historical Audit of 2018 Nicolae Commits (`8988ed080`, `0bac6c417`, `ca89d09c4`, `7f57f42f0`)

Git history showed that the original app (`843588066`) copied bundled EPUBs to storage (`copyFileOrDir` -> `copyFile`) so FBReader operated natively on physical files. In May–July 2018, four commits introduced direct-from-APK-assets reading (to avoid Android 6+ `WRITE_EXTERNAL_STORAGE` runtime permissions) along with Romanian local library search hints:

| 2018 Commit | Change | Disposition |
| :--- | :--- | :--- |
| `8988ed080` + `0bac6c417` | `CountDownLatch` in `FBReader.onCreate()` + `FBReaderApp.copyFileOrDir()` asset-only DB registration | **Removed** — replaced by async `BundledBooksSyncManager` extracting to permission-free `context.getFilesDir()/Books`. |
| `0bac6c417` | `AbstractBookCollection.sameBook()` `"0000...0"` `ZERO_HASH` workaround | **Removed** — reverted to clean upstream `sameBook()`; all extracted books now compute genuine SHA-1 hashes. |
| `0bac6c417` | `FileFirstLevelTree.addEmbeddedBooksDir()` + `fileTreeEmbedded` in `ro.xml` | **Removed** — reverted to clean upstream `FileFirstLevelTree`; `fileTreeLibrary` (`"Biblioteca"`) now natively displays `<filesDir>/Books`. |
| `0bac6c417` | `BookSearchHintProvider.resetDbConnection()` cross-process hack | **Removed** — provider now runs in `:libraryService` sharing the singleton WAL `SQLiteBooksDatabase`. |
| `7f57f42f0` | `ZLAndroidLibrary.AndroidAssetsFile.getInputStream()` `path.split(":")` + `readEntry()` `ZipInputStream` hack | **Removed** — reverted to 1-line upstream `myApplication.getAssets().open(getPath())`, paired with the clean `ZLFile.createFileByPath()` archive-entry fix so `intro-ro.epub` images render via FBReader's native `ZLZipEntryFile`. |
| `0bac6c417` + `ca89d09c4` | Romanian local library search hints (`BookSearchHintProvider`, `LocalLibrarySearchActivity`, `ShowSearchLibraryAction`, `searchable_for_local_library_activity.xml`) | **Kept & Hardened** — user-facing `" - Caută o altă carte - "` + Romanian voice search feature preserved; DB locking fixed cleanly in `:libraryService` with WAL. |

---

## 3. Files Created & Modified

### New File
- `fbreader/app/src/main/java/org/geometerplus/android/fbreader/BundledBooksSyncManager.java`
  - Fast `isSyncNeeded()` check (compares APK `versionCode` vs `Paths.BookCollectionVersionOption()` and `.bundled_manifest` presence).
  - Background recursive extraction of `assets/data/SDCard/Books/**` into `context.getFilesDir()/Books`, preserving all category subfolders (`Slujbe/`, `Psalmi/`, `Biblia/`, etc.).
  - Incremental diff via hidden `.bundled_manifest` (`relativePath\tsize\tcrc32`): skips unchanged EPUBs (preserving mtime and avoiding flash wear), atomically writes new/modified EPUBs (`.tmp` -> `renameTo`), deletes bundled EPUBs dropped from newer APKs (pruning empty parent folders), and never touches user-placed files.
  - Lifecycle-safe non-deprecated `AlertDialog` + horizontal `ProgressBar` (only shown when sync actually runs), dismissed on UI thread and on `onActivityDestroyed()`.
  - Calls `collection.reset(true)` and runs queued post-sync callbacks on the main thread.

### Modified Files
- `fbreader/common/src/main/java/org/geometerplus/fbreader/Paths.java`
  - Added `init(Context)`, `internalBooksDirectory()`, `internalBooksDirectory(Context)`, and `migrateBookPathIfNeeded(Context)`.
  - Updated `defaultBookDirectory()`, `bookPath()`, and `mainBookDirectory()` to prioritize canonicalized `<filesDir>/Books` and drop unreadable legacy external storage paths.
  - Added `context.getCacheDir()` fallback in `internalTempDirectoryValue()`.
- `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/library/ZLAndroidApplication.java`
  - Calls `Paths.init(this)` early in `onCreate()` across all processes (`main`, `:libraryService`, `:library`, etc.).
- `fbreader/common/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/library/ZLAndroidLibrary.java`
  - Reverted `AndroidAssetsFile.getInputStream()` to upstream 1-line `myApplication.getAssets().open(getPath())` (removed 2018 `readEntry()` `ZipInputStream` hack).
- `fbreader/common/src/main/java/org/geometerplus/zlibrary/core/filesystem/ZLFile.java`
  - Moved `lastIndexOf(':')` archive-entry resolution above `if (first != '/')` in `createFileByPath()` so asset-backed archives like `data/intro/intro-ro.epub:OEBPS/Images/HowTO.png` resolve natively via `ZLZipEntryFile`.
- `fbreader/api/src/main/java/org/geometerplus/fbreader/book/AbstractBookCollection.java`
  - Reverted `sameBook()` to upstream behavior (removed 2018 `ZERO_HASH` workaround).
- `fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookUtil.java`
  - Changed `getFirstFile()` return type from `ZLResourceFile` to `ZLFile` and added `resolveExtractedBundledBook()` so `"data/SDCard/Books/..."` resolves to `<filesDir>/Books/...` (`ZLPhysicalFile`), keeping the exact `getFirstFileBookReplaceTOKEN` line intact for white-label builds and preserving `data/intro/intro-ro.epub` fallback.
- `fbreader/app/src/main/java/org/geometerplus/fbreader/library/FileFirstLevelTree.java` & `fbreader/resources/src/main/assets/resources/application/ro.xml`
  - Reverted `FileFirstLevelTree` to upstream behavior (removed `addEmbeddedBooksDir()` and unused `fileTreeEmbedded` node); standard `fileTreeLibrary` (`"Biblioteca"`) now exposes `<filesDir>/Books`.
- `fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java`
  - Removed `CountDownLatch` deadlock in `onCreate()`; wired async `BundledBooksSyncManager.syncIfNeeded(...)` in `onCreate()` and `onResume()`; added `BundledBooksSyncManager.onActivityDestroyed(this)` in `onDestroy()`.
- `fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/FBReaderApp.java`
  - Removed legacy `TestIfCopyIsRequired()`, `copyBooksToSDCard()`, `copyFileOrDir()`, `countFiles()`, `copyFile()`, and unused imports.
- `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java`
  - Removed `drop_all()`, dead commented-out SQL block, and `BuildConfig.VERSION_CODE` coupling.
  - Set `CURRENT_SCHEMA_VERSION = 42`, enabled WAL mode, added thread-safe `getInstance(Context)` and `getDatabase()`.
  - Handled upgrades from legacy fork versions (`version > CURRENT_SCHEMA_VERSION`, e.g., `2067211`) by running `updateTables41()` without dropping tables.
  - Implemented `updateTables41()`: remaps `Files` rows under `data/SDCard/Books/...` to physical `<filesDir>/Books/...` parent rows while preserving `file_id` and `Books.book_id`, cleans up orphaned virtual asset directory rows, and owns `BookSearchHintsV2` with clean relative `suggest_text_2` formatting (`Books/<file>` or `<Subfolder>/<file>`) filtered to `b.exists = 1`.
  - Fixed `loadFileInfos()` to resolve `parent_id` links topologically regardless of `file_id` order.
- `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java`
  - Uses shared `SQLiteBooksDatabase.getInstance(this)`.
  - Calls `Paths.migrateBookPathIfNeeded(this)` in `resetInternal()`.
  - Ignores `null` and dot-prefixed paths (`.tmp`, `.bundled_manifest`) in `FileObserver.onEvent()`.
  - Added `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)` to `LIBRARY_BOOK` and `LIBRARY_BUILD` broadcasts.
- `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java` & `fbreader/app/src/main/AndroidManifest.xml`
  - Moved `BookSearchHintProvider` to `android:process=":libraryService"`.
  - Switched provider to query `SQLiteBooksDatabase.getInstance(context).getDatabase()` using `SQLiteBooksDatabase.BOOK_SEARCH_HINTS_VIEW`.
  - Fixed null/empty `selectionArgs` handling and avoided mutating caller arrays.
- `fbreader/app/build.gradle`
  - Added optional `k.hostStoreFile` fallback in `local.properties` so local Android Studio builds can use a host keystore alongside Docker's `/p/...` `k.storeFile`, and allowed `debug` builds to fall back to `signingConfigs.debug` when neither release keystore path exists on the host (`release` APK and AAB builds still strictly require `signingConfigs.release`).
  - Preserved `applicationId 'org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_molitfelnic'` for `scripts/molitfelnic_to_any_app.sh` step 0.4 sanity check.
- `AGENTS.md`, `docs/ARCHITECTURE.md`, `.agents/skills/embedded-books-and-db/SKILL.md`, `.agents/skills/white-label-app-build/SKILL.md`
  - Documented the white-label `molitfelnic` -> multi-app build flow (`Liturghier`, `ColindeUraturiPlugusor`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa_bibliotecaortodoxa`, etc.), both Android Studio and `scripts/dockerbuild.sh` APK/AAB builds, `local.properties` / `~/local.properties.upload` / `~/local.properties.docker*` / `~/local.properties.outsidedocker` key management, strict secrets policy, and updated architecture docs.

---

## 4. Build, Static Analysis & End-to-End Test Results

### A. Static Analysis & Build Verification
- **IDE Inspections (`analyze_file`)**: 0 errors across all modified and newly created files.
- **Gradle Build (`:app:assembleFatDebug`)**: **PASSED** cleanly after both the storage migration and the Nicolae unbundling cleanup (Java 11, AIDL, and NDK native libraries across `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`).

### B. Live Emulator Tests (`Pixel_9a`, Android 16 / API 36)

#### Test 1: Fresh Install (`v2.6.72`, `versionCode=2067211`) with Staged Multi-Folder EPUBs
- **Bundled EPUBs staged for test**:
  - `Molitfelnicul necenzurat - mirem.ro,bibliotecaortodoxa.ro.epub` (top-level)
  - `Slujbe/Liturgher - Un Crestin.epub` (subfolder)
- **Verified Results**:
  - `requested permissions`: ONLY `POST_NOTIFICATIONS` and `WAKE_LOCK` (**zero** storage permissions).
  - Extracted files under `files/Books/` matched exact byte sizes (`3,806,398` and `305,299`), preserving `Slujbe/` subfolder and writing `.bundled_manifest` with CRC32 checksums.
  - `logcat`:
    - `SQLiteBooksDatabase: Migrating books.db from version 0 to 42` -> `Finished migrating books.db to version 42`
    - `BundledBooksSync: Bundled books sync complete (version=2067211, total=2, extracted=2, skipped=0, deleted=0)`
  - `books.db`:
    - `PRAGMA user_version = 42`, `PRAGMA journal_mode = wal`
    - `Files`: physical paths `/data/data/.../files/Books` + `.../files/Books/Slujbe` with real file sizes.
    - `BookHash`: real SHA-1 hashes (`389797a66d5aebb10974a1f9d8f3148dfc11d155` and `eef41920f1a1cb4371be72740facc136c6f250e1`).
    - `BookSearchHintsV2`:
      - `(2, 'Molitfelnicul necenzurat', 'Books/Molitfelnicul necenzurat - mirem.ro,bibliotecaortodoxa.ro.epub')`
      - `(3, 'Liturgher', 'Slujbe/Liturgher - Un Crestin.epub')`
    - `config.db`: `BookCollectionVersion = 2067211`, `BooksDirectory = /data/data/.../files/Books`.
  - `dumpsys activity providers`: Confirmed `BookSearchHintProvider` live inside `:libraryService` (same PID as `LibraryService`), zero `SQLiteDatabaseLockedException`.
  - Visual screenshot verification: `Molitfelnicul necenzurat` rendered cleanly at page `1/1491`.

#### Test 2: In-Place Upgrade (`2.6.72` -> `2.6.73`) + Legacy Asset DB Migration (`user_version=2067211`)
- **Pre-Upgrade Setup on Device**:
  - Injected into `books.db` for `book_id=2` (`Molitfelnic`): visible bookmark (paragraph 42), highlight (paragraph 50), `BookState` (paragraph 42, word 5, char 0), and `favorite` label (`BookLabel`).
  - Simulated legacy pre-migration DB state: reverted `book_id=3` (`Liturgher`, `file_id=8`) to virtual asset path `data/SDCard/Books/Slujbe/Liturgher - Un Crestin.epub`, added legacy bookmark & `BookState` (paragraph 15, word 2), and set `PRAGMA user_version = 2067211`.
  - Added simulated dropped bundled book `OldCat/RemovedBook.epub` to `.bundled_manifest` + disk, and added an untracked user file `UserOwnFile.txt`.
  - Added new 3rd bundled book `Psalmi/Psalmul 50 - Un Crestin.epub` to `v2.6.73` APK, bumped `VERSION` to `2.6.73`, built, and ran `adb install -r -t`.
- **Verified Results**:
  - `logcat`:
    - `SQLiteBooksDatabase: Migrating books.db from version 2067211 to 42`
    - `SQLiteBooksDatabase: Migrated 1 asset book file rows to /data/data/.../files/Books`
    - `SQLiteBooksDatabase: Finished migrating books.db to version 42`
    - `BundledBooksSync: Bundled books sync complete (version=2067311, total=3, extracted=1, skipped=2, deleted=1)`
  - Incremental file sync:
    - Unchanged `Molitfelnic` and `Liturgher` skipped (original mtime preserved).
    - New `Psalmi/Psalmul 50 - Un Crestin.epub` extracted and indexed (`book_id=5`, SHA-1 `3ad39a51623033d4b4e7e8ca33d7433b643ca69c`, search hint `Psalmi/Psalmul 50 - Un Crestin.epub`).
    - Removed `OldCat/RemovedBook.epub` deleted and empty `OldCat/` folder pruned.
    - User file `UserOwnFile.txt` preserved untouched.
  - 100% User Data Survival:
    - `PRAGMA user_version = 42`, `PRAGMA journal_mode = wal` (zero `drop_all()`).
    - All 3 bookmarks preserved (`Test Bookmark on Molitfelnic`, `Test Highlight on Molitfelnic`, `Legacy Asset Bookmark on Liturghier`).
    - Both `BookState` rows preserved: `(2, 42, 5, 0)` and `(3, 15, 2, 0)`.
    - `BookLabel` rows preserved: `(2, 'favorite')`, `(2, 'read')`.
    - Visual screenshot verification: upgraded app opened directly at page `5/1491` (paragraph 42) of `Molitfelnicul necenzurat`.

#### Test 3: Normal (Non-Upgrade) Relaunch
- Force-stopped and relaunched `v2.6.73`.
- Confirmed **zero** `BundledBooksSync` thread execution, **zero** progress dialogs, **zero** DB migrations, and **zero** errors/crashes/ANRs.

#### Test 4: Clean IDE Checkout After Removing 2018 Nicolae Workarounds (`intro-ro.epub` Verification)
- Rebuilt clean `:app:assembleFatDebug` (no staged `assets/data/SDCard/`), uninstalled & reinstalled fresh on `Pixel_9a` (API 36).
- Initial test caught blank page 1 of `intro-ro.epub` (`OEBPS/Images/HowTO.png`) after removing `AndroidAssetsFile.readEntry()`.
- Fixed root cause cleanly in `ZLFile.createFileByPath()` (resolving `:` archive entries via native `ZLZipEntryFile`), rebuilt, reinstalled fresh, and verified via visual screenshot that `intro-ro.epub` page `1/5` (`HowTO.png`) renders crisply with zero errors.

### C. White-Label Multi-App Build Compatibility (`scripts/molitfelnic_to_any_app.sh`)
All changes on the `molitfelnic` branch were audited and tested against the **unmodified** `scripts/molitfelnic_to_any_app.sh` pipeline (which performs `perl`/`sed` rewrites and `git mv` to generate `Molitfelnic`, `Liturghier`, `ColindeUraturiPlugusor`, `BibliaOrtodoxa`, `BibliotecaOrtodoxa`, `BibliotecaOrtodoxa_bibliotecaortodoxa`, `Pidalion`, `Sinaxar`, `Triodul`, `Mineiele`, `VietileSfintilor`, etc.):
- **Verified Invariants**:
  - `BundledBooksSyncManager.java` contains zero app-specific tokens (`molitfelnic` / `Molitfelnic` / `nicolae`) and works identically across all variants.
  - `BookUtil.java` keeps the exact literal `ZLResourceFile file = ZLResourceFile.createResourceFile("data/SDCard/Books/Molitfelnicul necenzurat - mirem.ro,bibliotecaortodoxa.ro.epub" //getFirstFileBookReplaceTOKEN` line intact, resolving both top-level (`Liturghier`, `Molitfelnic`), subfolder (`BibliaOrtodoxa`), and `data/intro/intro-ro.epub` (`ColindeUraturiPlugusor`, `BibliotecaOrtodoxa*`) first-book paths cleanly.
  - `SQLiteBooksDatabase.java` removed its `BuildConfig` import and resolves `<filesDir>/Books` dynamically via `Paths.internalBooksDirectory(myContext)` for every variant's `applicationId`.
  - `AndroidManifest.xml` `<provider>` keeps standard `org.nicolae.search_molitfelnic.BookSearchHintProvider` tokens rewritten cleanly for both standard apps (`search_liturghier`, `search_bibliaortodoxa`, `search_colindeuraturiplugusor`, etc.) and `BibliotecaOrtodoxa_bibliotecaortodoxa` (`org.nicolae.test.BookSearchHintProvider`), preserving `android:process=":libraryService"`.
  - `fbreader/app/build.gradle` preserves `applicationId '...romanesti_molitfelnic'` for step 0.4 sanity checks.
- **Tested Variants** (full unmodified `molitfelnic_to_any_app.sh` transform + `:app:compileFatDebugJavaWithJavac` in isolated `/tmp` clones):
  - `Molitfelnic`: **PASSED**
  - `Liturghier`: **PASSED**
  - `BibliotecaOrtodoxa_bibliotecaortodoxa`: **PASSED**

---

## 5. Build Flows (Android Studio & Docker — APK + AAB) & Pre-Play-Store Checklist

1. **Building from Android Studio AND `scripts/dockerbuild.sh` (APK + AAB)**:
   - Both **Android Studio** and **`scripts/dockerbuild.sh`** can build both **APK** (`assembleRelease` / `assembleFatDebug`) and **AAB** (`bundleRelease`) bundles from this `molitfelnic` branch (and any white-label app transformed from it via `scripts/molitfelnic_to_any_app.sh`).
   - Signing keys and passwords are controlled via `local.properties` (never read or expose passwords through the LLM):
     - `~/local.properties.docker` — Docker release APK signing (`aplicatii.romanesti-release-key.keystore`).
     - `~/local.properties.docker.upload.aab` and `~/local.properties.upload` (in home dir) — Play Store AAB upload bundle signing (`aplicatii.romanesti-upload-key.jks`).
     - `~/local.properties.outsidedocker` — Android Studio host signing (automatically restored by `dockerbuild.sh` after Docker runs).
   - **Android Studio convenience**:
     - Debug builds (`:app:assembleFatDebug`) work out of the box even when `local.properties` points to `/p/...` (auto-fallback to `signingConfigs.debug`).
     - Optional `k.hostStoreFile=/path/to/keystore` in `local.properties` lets Android Studio sign release APK/AAB builds on the host alongside Docker's `k.storeFile=/p/...`.
2. **SDK Versions in Root `build.gradle` (Bug 6)**:
   - `globalMinSdkVersion=37`, `globalTargetSdkVersion=37`, and `globalCompileSdkVersion="android-38.0-beta2"` remain set in root `build.gradle` for beta/RC toolchain testing; lower `globalMinSdkVersion` (e.g. `24`–`33`) and switch to stable `compileSdk`/`targetSdk` before Play Store upload.
   - Verified `:app:assembleFatDebug` builds cleanly with `globalMinSdkVersion=37` intact.
3. **Official Docker Release Build**:
   - After reviewing and committing these changes on `molitfelnic`, run official Docker release builds from `/home/aplicatii-romanesti/FBReader-Android-2/scripts`:
     ```bash
     ./build_all_molitfelnic_based.sh Liturghier
     ./build_all_molitfelnic_based.sh Molitfelnic
     ./build_all_molitfelnic_based.sh BibliotecaOrtodoxa_bibliotecaortodoxa
     ```
4. **Workspace Hygiene**:
   - `fbreader/app/VERSION` is at `2.6.72`, `build.gradle` and `scripts/molitfelnic_to_any_app.sh` are unmodified from HEAD, temporary test EPUBs and `/tmp/test*` were cleaned up, and the test emulator was shut down cleanly.
