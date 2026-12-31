# ADR-0002: Permission-Free App-Private Storage & Incremental Bundled EPUB Sync

- **Status**: Accepted (Implemented Dec 2026)
- **Date**: 2026-12-30
- **Related Commits**: `197286cb1`, `843588066`, `0bac6c417`, `7f57f42f0`, `646059140`, `86008bbac`
- **Related Docs**: [`docs/ROADMAP_STORAGE_AND_BUGS.md`](../ROADMAP_STORAGE_AND_BUGS.md), [`docs/STORAGE_MIGRATION_REPORT.md`](../STORAGE_MIGRATION_REPORT.md), [`.agents/skills/embedded-books-and-db/SKILL.md`](../../.agents/skills/embedded-books-and-db/SKILL.md)

## Context and Problem Statement

Each white-label app ships 1 to 1,000+ bundled EPUB books staged inside the APK at `assets/data/SDCard/Books/**`. Over 8 years, two previous storage approaches failed:

1. **2017–May 2018 (`/sdcard/Books` extraction)**: Required `WRITE_EXTERNAL_STORAGE` (forcing `targetSdkVersion = 18` in `197286cb1` before Android 6+ runtime permissions and Android 10+ Scoped Storage made unprompted `/sdcard` access impossible).
2. **May 2018–Dec 2026 (Direct-from-APK-Assets via `ZLResourceFile` / `AndroidAssetsFile`, commits `0bac6c417` & `7f57f42f0`)**: Achieved zero permissions, but broke fundamental FBReader invariants because `AndroidAssetsFile.getPhysicalFile()` returns `null`:
   - `FileInfoSet.check()` always returned `true` (unable to detect updated EPUBs across app upgrades, which forced the destructive `SQLiteBooksDatabase.drop_all()` workaround in [ADR-0003](0003-data-preserving-wal-sqlite-and-in-process-search.md)).
   - `BookCollection.getHash()` returned `ZERO_HASH` (`000...0`) for every book, requiring hacks in `AbstractBookCollection.sameBook()`.
   - `BookCollection.startBuild()` could not discover books automatically because `Paths.bookPath()` still pointed to dead `/sdcard/Books`.
   - Native C++ (`libNativeFormats-v4.so`) had to stream compressed APK assets across JNI (`JavaInputStream`) instead of fast native POSIX file I/O (`ZLUnixFileInputStream`).
   - Startup `CountDownLatch.await()` in `FBReader.onCreate()` created a UI-thread deadlock/ANR risk and flashed a deprecated `ProgressDialog` on every cold launch.

## Considered Options

1. **Keep reading bundled EPUBs directly from APK `AssetManager` and patch `FileInfoSet` / hashing around virtual files**: Rejected — fighting FBReader's `ZLPhysicalFile` assumption across Java and C++ JNI adds fragile hacks and penalizes native I/O performance.
2. **Request `MANAGE_EXTERNAL_STORAGE` or user-selected SAF folder on first launch**: Rejected — violates Google Play policy for bundled reader apps and breaks zero-friction startup.
3. **Extract & sync bundled EPUBs asynchronously into app-private internal storage (`context.getFilesDir()/Books`)**: Chosen.

## Decision Outcome

1. **App-Private `Books` Root (`Paths.java` & `ZLAndroidApplication.java`)**:
   - `Paths.init(this)` runs in `ZLAndroidApplication.onCreate()`, setting `internalBooksDirectory` to `<context.getFilesDir()>/Books` (`ZLPhysicalFile`) with **zero storage permissions**.
   - `Paths.migrateBookPathIfNeeded()` automatically migrates persisted `/sdcard/Books` values in `config.db` to `<filesDir>/Books`.
2. **Incremental Manifest-Driven Sync (`BundledBooksSyncManager.java`)**:
   - Waits asynchronously via chained `Config.runOnConnect` / `BookCollectionShadow.bindToService` callbacks (never blocking the main thread with `CountDownLatch`).
   - Fast-exits in `<1 ms` with zero UI when `apkVersionCode == Paths.BookCollectionVersionOption().getValue()` and `.bundled_manifest` exists (or when `assets/data/SDCard/Books` is empty in clean IDE/OSS builds).
   - On install or APK `versionCode` change, extracts `assets/data/SDCard/Books/**` into `<filesDir>/Books/**` preserving subfolders (`Slujbe/`, `Biblia/`, `Colinde/`, etc.):
     - Tracks `(relativePath, size, crc32)` in `<filesDir>/Books/.bundled_manifest`.
     - Skips unchanged EPUBs, atomically replaces modified EPUBs via `.tmp` + `renameTo`, and prunes only previously-bundled EPUBs removed from the new APK (never deleting user-imported files).
     - Displays a lifecycle-safe `AlertDialog` + horizontal `ProgressBar` held via `WeakReference`s only while extraction is actively running.
3. **Upstream Archive Entry Fix (`ZLFile.java`)**:
   - Moved `path.lastIndexOf(':')` check above `if (first != '/')` in `ZLFile.createFileByPath()` so entries inside asset-backed help EPUBs (`data/intro/intro-*.epub:OEBPS/...`) resolve cleanly through `ZLZipEntryFile`, allowing all 2018 `AndroidAssetsFile.readEntry()` / `ZERO_HASH` / `addEmbeddedBooksDir()` hacks to be deleted.

## Consequences

- **Positive**:
  - Every bundled book is a real `ZLPhysicalFile` with real SHA-1 `BookHash`, automatic `BookCollection.startBuild()` discovery, `FileInfoSet` modification detection, and direct C++ POSIX file I/O.
  - Zero permissions required on any Android version.
  - Zero-cost no-op when `assets/data/SDCard/Books/` is empty (compatible with both IDE development and a brand-neutral OSS `FBReader-Android-2`).
- **Negative / Trade-offs**:
  - Bundled EPUB bytes exist both compressed in the base APK under `/data/app/` and extracted in `/data/user/0/<pkg>/files/Books/` (acceptable on modern devices; typically 2–60 MB).
  - Because `book.File.getPhysicalFile()` is now non-null, `"Share book"` appears in menus — requiring `FileProvider` instead of legacy `Uri.fromFile()` (tracked as P0 in [ADR-0004](0004-zero-permission-offline-privacy-posture.md)).
