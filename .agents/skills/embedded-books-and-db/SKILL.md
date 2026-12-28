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
| Asset indexing & version check | `fbreader/app/src/main/java/org/geometerplus/fbreader/fbreader/FBReaderApp.java` | Main (default) |
| Search hints ContentProvider | `fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java` | Main (default) *(lock hazard!)* |
| Library IPC service | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java` | `:libraryService` |
| Books DB (`books.db`) | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java` | `:libraryService` |
| In-memory book index | `fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookCollection.java` | `:libraryService` |
| File metadata & change detection | `fbreader/app/src/main/java/org/geometerplus/fbreader/book/FileInfoSet.java` | `:libraryService` |
| Config DB (`config.db`) | `fbreader/app/src/main/java/org/geometerplus/android/fbreader/config/SQLiteConfig.java` | `:configService` |
| Paths & `BookCollectionVersion` | `fbreader/common/src/main/java/org/geometerplus/fbreader/Paths.java` | Shared |
| Virtual FS (`ZLFile` / Assets) | `fbreader/common/src/main/java/org/geometerplus/zlibrary/core/filesystem/ZLFile.java` & `.../library/ZLAndroidLibrary.java` | Shared |
| First book & help fallback | `fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookUtil.java` | Shared |
| File browser embedded node | `fbreader/app/src/main/java/org/geometerplus/fbreader/library/FileFirstLevelTree.java` | `:library` |

## 2. Critical Invariants When Editing DB / Storage Logic

1. **Multi-Process Boundary**:
   - Never assume static fields in `:libraryService` (like `SQLiteBooksDatabase`) are visible in the main process or `:library`. Always communicate across processes via `BookCollectionShadow` (`LibraryInterface.aidl`), `ConfigShadow` (`ConfigInterface.aidl`), or package-scoped broadcasts.
   - `Config.Instance()` is asynchronous! Never call `CountDownLatch.await()` on the UI thread waiting for `ConfigService` or `LibraryService` to connect. Chain `runOnConnect` / `bindToService` callbacks asynchronously instead.
2. **SQLite `Files` Tree Structure**:
   - `books.db` stores file paths hierarchically in `Files(file_id, name, parent_id, size)`.
   - `BookSearchHintProvider`'s `BookSearchHintsV2` view joins `Books b, Files f1, Files f2 WHERE b.file_id = f1.file_id AND f1.parent_id = f2.file_id` and displays `f2.name || '/' || f1.name` as `suggest_text_2`. Keep meaningful parent folder names (e.g., `Books/<Category>/<Book>.epub`) when extracting to app-private storage!
3. **Physical Files vs. Asset Files (`ZLFile`)**:
   - Paths starting with `/` become `ZLPhysicalFile` (full `FileInfoSet` change detection, SHA-1 hashing, native POSIX I/O in `libNativeFormats-v4.so`).
   - Paths NOT starting with `/` become `ZLResourceFile` (`AndroidAssetsFile`), where `getPhysicalFile() == null`.
4. **White-Label Coupling**:
   - `BookSearchHintProvider.AUTHORITY` (`org.nicolae.search_molitfelnic.BookSearchHintProvider`) and `BookUtil.getFirstFile()` are rewritten by `scripts/molitfelnic_to_any_app.sh`. Never break those token patterns without updating the script.
   - `fbreader/app/src/main/assets/data/SDCard/` is `.gitignore`d and empty in a clean IDE checkout; always ensure empty-assets fallback (`BookUtil.getHelpFile()`) works without crashing.

## 3. Target Architecture Reference

Before implementing the migration from APK assets to permission-free app-private storage (`context.getFilesDir()/Books`) and removing `SQLiteBooksDatabase.drop_all()`, read `docs/ROADMAP_STORAGE_AND_BUGS.md` for the full root-cause audit and 5-phase migration plan.
