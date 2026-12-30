---
name: embedded-books-and-db
description: >-
  Use this skill when modifying embedded EPUB loading or extraction, SQLiteBooksDatabase,
  BookCollection, LibraryService, BookSearchHintProvider, Paths, FileFirstLevelTree,
  or migrating bundled books from APK assets to app-private storage to preserve user
  bookmarks and reading positions across app upgrades.
---

# Embedded Books, SQLite DB & Multi-Process Search Runbook

## 1. Key Files & Process Ownership

| Component | File | OS Process |
| :--- | :--- | :--- |
| Main reader startup | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java` | Main (default) |
| Bundled EPUB sync manager | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/BundledBooksSyncManager.java` | Main (default) |
| Search hints ContentProvider | `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java` | `:libraryService` |
| Library IPC service | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java` | `:libraryService` |
| Books DB (`books.db`) | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java` | `:libraryService` |
| In-memory book index | `fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookCollection.java` | `:libraryService` |
| File metadata & change detection | `fbreader/app/src/main/java/org/geometerplus/fbreader/book/FileInfoSet.java` | `:libraryService` |
| Config DB (`config.db`) | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/config/SQLiteConfig.java` | `:configService` |
| Paths & `BookCollectionVersion` | `fbreader/common/src/main/java/org/geometerplus/fbreader/Paths.java` | Shared (`ZLAndroidApplication.onCreate`) |
| Virtual FS (`ZLFile` / Assets) | `fbreader/common/src/main/java/org/geometerplus/zlibrary/core/filesystem/ZLFile.java` & `.../library/ZLAndroidLibrary.java` | Shared |
| First book & help fallback | `fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookUtil.java` | Shared |
| File browser | `fbreader/app/src/main/java/org/geometerplus/fbreader/library/FileFirstLevelTree.java` | `:library` |

## 2. Critical Invariants When Editing DB / Storage Logic

1. **Multi-Process Boundary**:
   - `SQLiteBooksDatabase` (singleton, WAL mode) and `BookSearchHintProvider` both live in `:libraryService` and share one `SQLiteDatabase` connection.
   - Never assume static fields in `:libraryService` are visible in the main process or `:library`. Always communicate across processes via `BookCollectionShadow` (`LibraryInterface.aidl`), `ConfigShadow` (`ConfigInterface.aidl`), or package-scoped broadcasts.
   - `Config.Instance()` is asynchronous! Never call `CountDownLatch.await()` on the UI thread. Chain `bindToService` / `runOnConnect` callbacks asynchronously.
2. **SQLite `Files` Tree Structure & `BookSearchHintsV2`**:
   - Physical files (`ZLPhysicalFile`) store their parent directory path in `f2.name` (`parent_id IS NULL`) and filename in `f1.name` (`parent_id = f2.file_id`).
   - `SQLiteBooksDatabase` owns the `BookSearchHintsV2` view, formatting `suggest_text_2` cleanly as `<Subfolder>/<file>` or `Books/<file>` and filtering to `b.exists = 1`.
   - `SQLiteBooksDatabase.loadFileInfos()` resolves parent links topologically so rows migrated by `updateTables41()` work regardless of `file_id` ordering.
3. **Physical Files vs. Asset Files (`ZLFile`)**:
   - Bundled EPUBs are extracted into `context.getFilesDir()/Books` (`ZLPhysicalFile`) so `FileInfoSet.check()`, SHA-1 `BookHash`, `FileFirstLevelTree`, and native POSIX I/O in `libNativeFormats-v4.so` work natively.
   - `ZLAndroidLibrary.AndroidAssetsFile.getInputStream()` and `AbstractBookCollection.sameBook()` follow clean upstream FBReader behavior (2018 Nicolae asset-reading hacks were removed).
4. **White-Label Coupling**:
   - `BookSearchHintProvider.AUTHORITY` (`org.nicolae.search_molitfelnic.BookSearchHintProvider`) and `BookUtil.getFirstFile()` (`//getFirstFileBookReplaceTOKEN`) are rewritten by `scripts/molitfelnic_to_any_app.sh`.
   - `fbreader/app/src/main/assets/data/SDCard/` is `.gitignore`d and empty in a clean IDE checkout; always ensure empty-assets fallback (`BookUtil.getHelpFile()`) works without crashing.

## 3. Migration Reference

See `docs/STORAGE_MIGRATION_REPORT.md` for the completed migration details, removed 2018 workarounds, and emulator verification results.
