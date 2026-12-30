# Known Bugs & Architectural Roadmap (App-Private Storage Migration)

This document catalogs verified runtime bugs and technical debt uncovered in the codebase, along with the recommended architectural plan to move bundled EPUBs from read-only APK assets (`ZLResourceFile`) to **permission-free app-private storage** (`context.getFilesDir()/Books`) so user bookmarks, reading positions, and library state survive app upgrades.

---

## 1. Audited Bugs & Technical Debt

### Bug 1 (High): Total Loss of User Data on Every App Upgrade (`SQLiteBooksDatabase.migrate`)
- **Location**: `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java` (`migrate()`, `drop_all()`)
- **Root Cause**: `currentVersion` is bound to `BuildConfig.VERSION_CODE`, and whenever `version <= currentVersion - 1`, `migrate()` calls `drop_all()` and recreates `books.db` from schema version `0`.
- **Impact**: Every app update permanently erases all **bookmarks**, **highlights**, **last reading positions (`BookState`)**, **favorites/labels (`BookLabel`)**, and **reading history (`BookHistory`)**.
- **Secondary Defect in `drop_all()`**: Queries `SELECT * FROM sqlite_master;` (which returns tables, views, AND indexes) and executes `DROP TABLE IF EXISTS <name>` on every returned entry instead of filtering by `type='table'`.

### Bug 2 (High): Asset-Backed Books (`ZLResourceFile`) Break FBReader Core Assumptions
- **Locations**: `FBReaderApp.java` (`copyFileOrDir`), `ZLFile.java`, `ZLAndroidLibrary.java` (`AndroidAssetsFile`), `BookCollection.java`, `FileInfoSet.java`
- **Root Cause**: Because bundled EPUBs are read directly from APK assets (`data/SDCard/Books/...`), `book.File` is an `AndroidAssetsFile` (`ZLResourceFile`), for which `getPhysicalFile()` returns **`null`**.
- **Concrete Consequences**:
  1. `FileInfoSet.check(physicalFile, ...)` immediately returns `true` when `physicalFile == null`, so FBReader **cannot detect modified or updated EPUBs** (the exact reason `drop_all()` was added as a workaround).
  2. `BookCollection.getHash()` returns `ZERO_HASH` (`000...0`) for every embedded book.
  3. `BookCollection.startBuild()` cannot auto-discover asset books (it only scans `Paths.bookPath()`, which still defaults to `/sdcard/Books` — unreadable on Android 10+ Scoped Storage!).
  4. `AndroidAssetsFile.sizeInternal()` falls back to `sizeSlow()` (streaming the entire compressed EPUB) when `openFd()` fails on compressed APK assets.
  5. `AndroidAssetsFile.isDirectory()` opens and closes an `InputStream` to probe asset existence.
  6. Native C++ (`libNativeFormats-v4.so`) must cross JNI via `JavaInputStream` / `JavaFSDir` on every read instead of using direct POSIX file I/O (`ZLUnixFileInputStream`).

### Bug 3 (High): Startup Deadlock / ANR Risk & ProgressDialog Flicker
- **Locations**: `FBReaderMolitfelnic.java` (`onCreate`), `FBReaderApp.java` (`copyBooksToSDCard`, `countFiles`)
- **Issues**:
  1. **Latch Deadlock / ANR risk**: `getCollection().bindToService(this, ...)` invokes `configServiceAvailable.await()` inside its callback. If `bindToService` executes on the main thread before `ConfigService` connects, `await()` blocks the main thread indefinitely (and `ConfigService`'s `onServiceConnected` also needs the main thread to fire!).
  2. **Unconditional UI-thread work on every launch**: `copyBooksToSDCard(ctx)` recursively runs `countFiles("", ctx.getAssets())` and calls `ProgressDialog.show()` on the UI thread **before** spawning the worker thread that checks `TestIfCopyIsRequired(ctx)`. On every normal (non-upgrade) launch, it flashes a dialog and walks assets unnecessarily, and can throw `WindowLeaked` or `BadTokenException` if the activity rotates or finishes quickly.
  3. **Deprecated `ProgressDialog`** & thread-unsafe `dialog.dismiss()` called from a background thread (`new Thread(...).start()`).

### Bug 4 (Medium): Cross-Process SQLite Locking (`BookSearchHintProvider` vs. `LibraryService`)
- **Locations**: `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java`, `AndroidManifest.xml`, `LibraryService.java`
- **Root Cause**: `LibraryService` runs in `android:process=":libraryService"`, while `BookSearchHintProvider` has no `android:process` attribute (runs in the **main process**). Both open `books.db` directly via `openOrCreateDatabase("books.db", ...)` in separate OS processes, bypassing `SQLiteBooksDatabase` synchronization and causing `SQLiteDatabaseLockedException` / stale schemas (worked around today via `provider.resetDbConnection()`).

### Bug 5 (Medium): Dead External Storage Defaults in `Paths.java`
- **Location**: `fbreader/common/src/main/java/org/geometerplus/fbreader/Paths.java`
- **Root Cause**: `defaultBookDirectory()` still returns `Environment.getExternalStorageDirectory() + "/Books"`, and `LibraryService` attaches `FileObserver`s to it even though storage permissions are removed and Android 10+ Scoped Storage blocks direct access.

### Bug 6 (Release Blocker if Overlooked): Test Beta SDK Values in Root `build.gradle`
- **Location**: `build.gradle` (`globalMinSdkVersion=37`, `globalTargetSdkVersion=37`, `globalCompileSdkVersion="android-38.0-beta2"`)
- **Impact**: Set for beta/RC toolchain testing; must be lowered to production `minSdk` (e.g., `24`–`33`) and stable `compileSdk`/`targetSdk` before publishing to Google Play.

---

## 2. Recommended Target Architecture: Permission-Free App-Private Storage

### Does Modern Android Require Storage Permissions for App-Specific Storage?
**No.** Android provides two storage locations that require **zero runtime permissions** on ALL modern Android versions (API 19 through Android 16/17+ Scoped Storage):

| API | Typical Path | Permissions Required | Pros / Cons |
| :--- | :--- | :--- | :--- |
| **`context.getFilesDir()`** *(Recommended)* | `/data/user/0/<pkg>/files/Books` | **None** | Always mounted, fastest internal flash, strictly private to the app, never affected by external media state, automatically cleaned on uninstall. |
| `context.getExternalFilesDir(null)` | `/storage/emulated/0/Android/data/<pkg>/files/Books` | **None** | User-visible over USB / some file managers, but slower, can be unmounted (`null`), and can be modified externally. |

**Recommendation**: Extract and sync bundled EPUBs from `assets/data/SDCard/Books/` into **`new File(context.getFilesDir(), "Books")`**.

### Why This Solves the Bugs
1. Every bundled EPUB becomes a real **`ZLPhysicalFile`** on disk.
2. `FileInfoSet.check()` detects updated EPUBs automatically via file size/timestamp changes; `BookCollection.getHash()` computes real SHA-1 hashes; native C++ `libNativeFormats-v4.so` reads files directly with POSIX I/O.
3. **`SQLiteBooksDatabase` no longer needs `drop_all()`!** Schema version stays fixed (e.g., `41`), so user **bookmarks, highlights, reading positions, favorites, and history survive every app upgrade**.
4. `BookCollection.startBuild()` scans `context.getFilesDir()/Books` natively without bespoke asset-indexing hacks.

---

## 3. Phased Implementation Plan (TODO)

### Phase 1: Safe Background Asset-to-Internal-Storage Sync
- Create a dedicated `BundledBooksSyncManager` (replacing `FBReaderApp.copyBooksToSDCard()`).
- Check `versionCode > Paths.BookCollectionVersionOption().getValue()` **first** (without blocking the main thread and without showing any UI if already up to date).
- Wait for `ConfigService` + `LibraryService` asynchronously via chained callbacks (never `CountDownLatch.await()` on the UI thread).
- When an upgrade or fresh install is detected:
  - Copy/extract `assets/data/SDCard/Books/**` into `new File(context.getFilesDir(), "Books")`, preserving subfolder structure (`Slujbe/`, `Acatiste/`, etc. — `BookSearchHintsV2` uses parent folder names in `suggest_text_2`!).
  - Diff against existing files in `files/Books/`:
    - Skip unchanged files (e.g., compare a build-generated manifest/checksum or file size + version).
    - Overwrite modified EPUBs atomically (write to `.tmp` then `renameTo`).
    - Delete bundled EPUBs that were removed from the new APK.
  - Update `Paths.BookCollectionVersionOption()` only after sync succeeds.
  - Trigger `LibraryService` rescan (`reset(true)` / `rescan(...)`).
  - Show progress UI on the UI thread only while sync is actually running, and dismiss safely with `runOnUiThread` + activity lifecycle checks (`!isFinishing() && !isDestroyed()`).

### Phase 2: Point `Paths` & File Tree to App-Private `Books/`
- Update `Paths.java` so `defaultBookDirectory(Context)` returns `new File(context.getFilesDir(), "Books").getAbsolutePath()` (and migrate stored `BooksDirectory` option if it still points to `/sdcard/Books`).
- Update `BookUtil.getFirstFile()` (and `scripts/molitfelnic_to_any_app.sh` step 1.1) so the default first book resolves inside `context.getFilesDir()/Books/...` (falling back to `getHelpFile()` if missing).
- Update `FileFirstLevelTree.java` so the embedded books entry points to `context.getFilesDir()/Books` instead of `data/SDCard`.

### Phase 3: Preserve User Data in `SQLiteBooksDatabase` (Remove `drop_all()`)
- Decouple `SQLiteBooksDatabase.migrate()` from `BuildConfig.VERSION_CODE`: set a fixed schema version constant (e.g., `CURRENT_SCHEMA_VERSION = 41`).
- **Remove `drop_all()` completely.**
- Add a clean `updateTables41()` one-time migration (for users upgrading from the asset-based version) that either:
  - Remaps existing `Files` rows from virtual asset paths (`data/SDCard/Books/...`) to the new physical path tree (`<filesDir>/Books/...`) so `Books.file_id` and `Bookmarks.book_id` / `BookState.book_id` stay linked automatically, **OR**
  - Matches surviving `Bookmarks` / `BookState` / `BookLabel` records by book relative path / title after re-indexing.
- Note: Keep `BookSearchHintsV2` view creation inside `SQLiteBooksDatabase` (e.g., in `createTables()` and `updateTables41()`) so the schema has a single owner.

### Phase 4: Fix Multi-Process `BookSearchHintProvider` Contention
- Either move `BookSearchHintProvider` into `android:process=":libraryService"` in `AndroidManifest.xml` (so it shares the same process and SQLite connection lifecycle as `SQLiteBooksDatabase`), **or** enable SQLite WAL mode (`enableWriteAheadLogging()`) and remove the manual `resetDbConnection()` hack.
- Verify `LocalLibrarySearchActivity` and Android Quick Search still work across processes (they communicate via `ContentResolver` IPC, so moving the provider to `:libraryService` is transparent to callers!).

### Phase 5: Verification Checklist
- [x] Fresh install of `Molitfelnic` (with top-level + subfolder EPUBs): books appear in Library, Search Hints work (in `:libraryService`), default book opens cleanly at physical path with real SHA-1 hashes.
- [x] Upgrade test (`2.6.72` -> `2.6.73` + legacy `v2067211` asset-row migration): created bookmarks, highlights, favorites, and reading positions; installed upgraded APK over old one; confirmed all bookmarks, positions, and favorites survived and added/removed EPUBs synced incrementally.
- [x] Zero storage permissions requested or declared in `AndroidManifest.xml`.
- [x] Verified unmodified white-label script `scripts/molitfelnic_to_any_app.sh` + Java compilation for `Molitfelnic`, `Liturghier`, and `BibliotecaOrtodoxa_bibliotecaortodoxa` (keeping `BookUtil.getFirstFile()` `getFirstFileBookReplaceTOKEN` line intact).

> **Implementation & Test Report**: See [`docs/STORAGE_MIGRATION_REPORT.md`](STORAGE_MIGRATION_REPORT.md) for the complete list of changes, emulator verification evidence, and pre-Play-Store release notes.
