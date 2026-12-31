# ADR-0003: Data-Preserving WAL SQLite Schema (`v42`) & Co-Located Search Hints

- **Status**: Accepted (Implemented Dec 2026)
- **Date**: 2026-12-30 (updated 2026-12-31)
- **Related Commits**: `0bac6c417`, `646059140`, `81d7935f5`, `86008bbac`, `aa9208322`
- **Related Docs**: [`docs/STORAGE_MIGRATION_REPORT.md`](../STORAGE_MIGRATION_REPORT.md), [`.agents/skills/embedded-books-and-db/SKILL.md`](../../.agents/skills/embedded-books-and-db/SKILL.md)

## Context and Problem Statement

Two critical SQLite architecture defects existed in `books.db` from 2018 to 2026:

1. **Total Loss of User Data on Every App Upgrade (`drop_all()`)**:
   - In 2018 (`646059140`) and 2024 (`81d7935f5`), `SQLiteBooksDatabase.migrate()` set `currentVersion = BuildConfig.VERSION_CODE` (~`2,067,211`) and executed `drop_all()` whenever `version < currentVersion`.
   - Every Play Store update permanently wiped `Bookmarks`, `BookState` (reading positions), `BookLabel` (favorites), `BookHistory`, and `HighlightingStyle`.
2. **Cross-Process SQLite Locking (`SQLiteDatabaseLockedException`)**:
   - `LibraryService` opened `books.db` inside `android:process=":libraryService"`, while `BookSearchHintProvider` omitted `android:process` (running in the main process) and opened `books.db` independently via `context.openOrCreateDatabase("books.db", ...)` in default rollback-journal mode, requiring fragile `resetDbConnection()` workarounds.

## Considered Options

1. **Export/re-import bookmarks to JSON around `drop_all()`**: Rejected — fragile when book titles or metadata change, and unnecessary once [ADR-0002](0002-app-private-storage-and-bundled-epub-sync.md) restored real `ZLPhysicalFile` paths.
2. **Fixed schema versioning + in-place `Files` table remapping + WAL mode + process co-location**: Chosen.

## Decision Outcome

1. **Fixed Monotonic Schema Version (`CURRENT_SCHEMA_VERSION = 42`)**:
   - Decoupled `books.db` `PRAGMA user_version` from `BuildConfig.VERSION_CODE` (`SQLiteBooksDatabase.java`). Upstream FBReader 2.6.15 ended at schema `30`; this fork uses `CURRENT_SCHEMA_VERSION = 42` (and increments by `+1` **only** when DDL tables/views/indexes change).
   - **Removed `drop_all()` permanently.**
   - **Legacy Upgrade Bridge**: Because 2018–2025 app installs stored `BuildConfig.VERSION_CODE` (`> 2,000,000`) in `user_version`, `migrate()` detects `version > CURRENT_SCHEMA_VERSION` (or `version < 41`), runs `updateTables41()` + `createBookSearchHintsView()`, and normalizes `user_version` to `42`.
2. **In-Place Asset-to-Physical Path Migration (`updateTables41()`)**:
   - Rewrites legacy `Files` rows from virtual `data/SDCard/Books/[<Subdir>/]<File>.epub` to `<filesDir>/Books/[<Subdir>]` (`parent_id = NULL`) + `<File>.epub` (`parent_id = dir_id`) **without changing `Files.file_id` or `Books.book_id`**, preserving 100% of foreign-key-linked `Bookmarks`, `BookState`, `BookLabel`, and `BookHistory`.
   - Updated `loadFileInfos()` to resolve `parent_id` topologically (`resolveFileInfo()`) so newly inserted parent directory rows with `dir_id > child_file_id` never break parent resolution.
3. **Process Co-Location, WAL Mode & Single Schema Owner**:
   - Enabled `myDatabase.enableWriteAheadLogging()` and converted `SQLiteBooksDatabase` into a thread-safe singleton (`SQLiteBooksDatabase.getInstance(context)`).
   - Assigned `android:process=":libraryService"` to `BookSearchHintProvider` in `AndroidManifest.xml` so `LibraryService` and `BookSearchHintProvider` share the exact same in-process `SQLiteBooksDatabase` connection (compatible with future full process consolidation in [ADR-0007](0007-multi-process-consolidation.md)).
   - Moved `BookSearchHintsV2` view DDL into `SQLiteBooksDatabase.createBookSearchHintsView()`, filtering to `b.exists = 1` and formatting `suggest_text_2` cleanly as `<Subfolder>/<file>` or `Books/<file>`.
4. **Recent Books SQL Ordering Fix (`aa9208322`)**:
   - Fixed `loadRecentBookIds()` from `GROUP BY book_id ORDER BY timestamp DESC` to `GROUP BY book_id ORDER BY MAX(timestamp) DESC, MAX(rowid) DESC`.

## Consequences

- **Positive**:
  - Bookmarks, highlights, reading positions, favorites, and history survive all future app upgrades.
  - Zero cross-process SQLite lock contention; instant autocomplete & Romanian voice search hints.
- **Invariants for Future Maintainers**:
  - **NEVER** re-couple `books.db` `user_version` to `BuildConfig.VERSION_CODE`, and **NEVER** drop user tables in migrations.
  - Keep the `if (version > CURRENT_SCHEMA_VERSION)` legacy migration guard in `SQLiteBooksDatabase.migrate()` for at least 3–5 years so users upgrading from 2020–2025 Play Store installs migrate cleanly without crashing on SQLite downgrade checks.
