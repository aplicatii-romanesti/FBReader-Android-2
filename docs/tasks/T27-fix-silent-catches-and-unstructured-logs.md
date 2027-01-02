---
task_id: "T27"
title: "[T27] Fix Silent Exception Swallowing & Unstructured Logging in Core Data Paths"
epic: "Epic 6: Zero-Bloat Observability, Symbols & Crash Diagnostics"
milestone: "Epic 6: Observability, Symbols & Crash Diagnostics"
priority: "P2"
labels: ["priority:P2-medium", "epic:6-observability", "area:observability", "area:build"]
findings: ["F-OBS-04"]
adrs: ["ADR-0003", "ADR-0009"]
blocked_by: ["T01", "T03"]
unblocks: []
regime: "molitfelnic-pre-decoupling"
status: "TODO"
---

# [T27] Fix Silent Exception Swallowing & Unstructured Logging in Core Data Paths

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — lean, structured, actionable diagnostics without log spam.
- **Epic 6 Role**: Audits and cleans up active runtime logging and silent catches in **live** core paths.
- **Scope & Overlap Check (Do NOT Duplicate `T20` / `T23`!)**:
  - Audit (2027-01-02) counted **24 active `Log.*` calls** in `fbreader/` (very lean: 10 `Log.e`, 5 `Log.i`, 5 `Log.d`, 4 `Log.w`), **45 active `Log.*` calls** in `third-party/` (30 `Log.e`, 12 `Log.w`, 3 `Log.d`), **42 active `System.out`/`System.err` prints**, and **60 active `.printStackTrace()` calls**.
  - Most `System.err`/`.printStackTrace()` calls live in **dead** files already scheduled for deletion in [`T20`](T20-prune-dead-subsystems-jars-and-legacy-shims.md) (`network/`, `sync/`, `httpd/`, `OpenDictionary*`, `:drag-sort-listview`) and [`T23`](T23-remove-legacy-hardware-and-ant-remnants.md) (`Nook2Util.java` — 7 prints). **Do NOT waste effort refactoring those dead files.**
  - This task fixes **only live core paths** that remain after `T20` / `T23` (plus neutralizing one third-party external-storage log writer until `T20` deletes the module).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-OBS-04`)
  - [`docs/adr/0003-data-preserving-wal-sqlite-and-in-process-search.md`](../adr/0003-data-preserving-wal-sqlite-and-in-process-search.md)
  - [`SQLiteBooksDatabase.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java) (`lines 106-112, 1373-1375, 1390-1392, 1852, 1871`)
  - [`BookSearchHintProvider.java`](../../fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java)
  - [`LibraryService.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java) (`lines 66-86`)
  - [`BookCollection.java`](../../fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookCollection.java) (`line 496`)
  - [`SQLiteConfig.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/config/SQLiteConfig.java) (`lines 108, 125, 136, 149, 160`)
  - [`DragSortListView.java`](../../third-party/drag-sort-listview/library/src/com/mobeta/android/dslv/DragSortListView.java) (`lines 847, 2962-2973`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Zero-Bloat Logging Rule**: Never add per-frame, per-touch, per-paragraph, or per-row logging. Log only state transitions, unexpected `null`s, and caught failures (using `Log.w`/`Log.e` with concise tags, or `if (BuildConfig.DEBUG) Log.d(...)` for verbose event traces).

## 3. Detailed Implementation Specification
1. **Fix Silent Catches in [`SQLiteBooksDatabase.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabase.java)**:
   - `executeAsTransaction()` (`line 111`): log `Log.w(TAG, "Failed to begin DB transaction", t);` (if `beginTransaction()` fails, callers currently run outside a transaction silently!).
   - `getHash()` (`line 1373`) and `setHash()` (`line 1390`): log `Log.w(TAG, "BookHash read/write failed for bookId=" + bookId, t);` before throwing `NotAvailable()`.
   - Review `updateTables*` ignore catches (`lines 1852, 1871`): keep migration idempotent, log unexpected non-constraint errors at `Log.w` if appropriate.
2. **Audit `SQLException` Catches in [`SQLiteConfig.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/config/SQLiteConfig.java)**:
   - Inspect lines `108, 125, 136, 149, 160`: add `Log.w("SQLiteConfig", ...)` for genuine unexpected DB errors while keeping expected `SQLiteDoneException` / "not found" paths silent.
3. **Add Unexpected-Null Warning in [`BookSearchHintProvider.java`](../../fbreader/app/src/main/java/org/nicolae/search_molitfelnic/BookSearchHintProvider.java)**:
   - If `getSharedDatabase()` returns `null` (unexpected inside `:libraryService`), emit `Log.w("BookSearchHints", "Shared SQLiteDatabase unavailable for query");`.
4. **Replace Unstructured `System.err` / `printStackTrace` in Live Core Paths**:
   - [`LibraryService.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/libraryService/LibraryService.java) (`lines 66, 86`): replace unconditional `System.err.println("Event ...")` and `System.err.println("Unexpected event ...")` inside `FileObserver.onEvent()` with `if (BuildConfig.DEBUG) Log.d("LibraryService", ...)`.
   - [`BookCollection.java`](../../fbreader/app/src/main/java/org/geometerplus/fbreader/book/BookCollection.java) (`line 496`): replace `t.printStackTrace();` on `Library.build` failure with proper error logging (note `:app` vs `:common` — check module dependency; `android.util.Log.e("BookCollection", "Library build failed", t)` is available directly in `:app`).
   - Check [`BookCollectionShadow.java`](../../fbreader/api/src/main/java/org/geometerplus/android/fbreader/libraryService/BookCollectionShadow.java) (`lines 109, 114, 201`) and [`XMLSerializer.java`](../../fbreader/api/src/main/java/org/geometerplus/fbreader/book/XMLSerializer.java) (`lines 135, 163, 268, 337, 365`): replace `.printStackTrace()` with `Log.e`/`Log.w` where Android `Log` is available (no spam; failures only).
   - Check [`ZLAndroidWidget.java`](../../fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/view/ZLAndroidWidget.java) (`line 95`): replace `System.err.println(...)` with `Log.w(...)`.
5. **Neutralize `DragSortListView.DragSortTracker` File Write** *(if `T20` hasn't deleted `:drag-sort-listview` yet)*:
   - If `third-party/drag-sort-listview` is still present, guard or no-op `DragSortTracker`'s `Environment.getExternalStorageDirectory()` / `dslv_state.txt` creation and `Log.d("mobeta", ...)`. If `T20` already removed `:drag-sort-listview`, mark this bullet N/A.

## 4. Mandatory Automated Tests & Verification Gate
1. **Unit / Regression Tests**:
   - Extend/add tests verifying `SQLiteBooksDatabase` logs (via Robolectric `ShadowLog`) when `getHash`/`setHash`/`executeAsTransaction` encounter an error, and `BookSearchHintProvider` returns `null` cleanly with a warning when DB is unavailable.
   - Verify no `System.err.println` remains in `LibraryService.java` or `ZLAndroidWidget.java`.
2. **Execute Verification Suite**:
   - `analyze_file` on all modified Java files.
   - `./gradlew :util:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `bash scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --check-repo-hygiene`

## 5. Definition of Done
- [ ] Silent catches in `SQLiteBooksDatabase` (`executeAsTransaction`, `getHash`, `setHash`), `SQLiteConfig` (unexpected errors), and `BookSearchHintProvider` (null DB) emit structured `Log.w`/`Log.e`.
- [ ] `LibraryService.Observer`, `BookCollection`, `BookCollectionShadow`, `XMLSerializer`, and `ZLAndroidWidget` no longer dump unstructured `System.err` / `printStackTrace()` output.
- [ ] `DragSortTracker` external storage write neutralized (or already deleted by `T20`).
- [ ] All unit tests, lint, and binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T27-fix-silent-catches-and-unstructured-logs.md` and `docs/tasks/README.md`.
