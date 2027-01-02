# ADR-0007: Consolidating the Legacy 8-Process Dalvik Split into a Single App Process

- **Status**: Accepted (Implemented in Epic 4 / `T18`)
- **Date**: 2026-12-31 (Accepted 2027-01-02)
- **Related Docs**: [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md), [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](../MODERNIZATION_AND_DECOUPLING_ROADMAP.md)

## Context and Problem Statement

In `fbreader/app/src/main/AndroidManifest.xml`, the app currently spawns **8 distinct Linux/ART OS processes**:
1. Default process (`FBReaderMolitfelnic`, `TOCActivity`, `CancelActivity`, `EditBookmarkActivity`, `EditStyleActivity`, `ApiService`, etc.)
2. `:libraryService` (`LibraryService`, `BookSearchHintProvider`, `books.db`)
3. `:configService` (`ConfigService`, `config.db`)
4. `:library` (`LibraryActivity`, `BookInfoActivity`, `EditBookInfoActivity`, `LibrarySearchActivity`, `LocalLibrarySearchActivity`)
5. `:bookmarks` (`BookmarksActivity` — while `EditBookmarkActivity` runs in the default process!)
6. `:networkLibrary` (**`PreferenceActivity` ONLY** — all network/OPDS components are commented out!)
7. `:imageView` (`ImageViewActivity`)
8. `:error` / `:crash` (`BookReadingErrorActivity`, `BugReportActivity`, `FixBooksDirectoryActivity`, `MissingNativeLibraryActivity`)

*(Plus `:dataService`, commented out at `AndroidManifest.xml:409` though still called via `bindService`!)*

Upstream GeometerPlus designed this split in 2010–2012 solely to survive **Android 2.x 16 MB Dalvik per-process heap limits**. On Android 16+ (`minSdk = 36`, 256–512 MB+ ART heaps), this 8-process split causes verified bugs and severe overhead:
- **60–120 MB Wasted RAM & Cold-Start Latency**: Basic navigation forks 5 separate ART VMs, each running `ZLAndroidApplication.onCreate()` and binding its own `ConfigShadow` client (`:configService` even binds to itself!).
- **Cold-Read `ConfigShadow` Races**: `ZLOption.getValue()` silently returns hardcoded defaults before `ConfigService` connects (e.g., `ImageViewActivity.java:44` permanently ignores `ShowStatusBarOption`).
- **Stale Multi-Process `SharedPreferences`**: Toggling `ShowStatusBar` in `PreferenceActivity` (`:networkLibrary`) leaves the main process's `SharedPreferences("fbreader.ui")` stale, forcing `FBReaderMolitfelnic.onStart()` (`lines 484-488`) to `finish()` and self-restart with a blank Intent.
- **XML-over-Binder Bottleneck & Silent Data Truncation**: `SerializerUtil` serializes books and bookmarks to verbose XML strings across the 1 MB Binder transaction buffer; `BookCollectionShadow.listCall()` (`lines 629-637`) silently catches `TransactionTooLargeException` and returns `Collections.emptyList()`.

## Considered Options

1. **Keep all 8 OS processes**: Rejected — wastes RAM, slows screen transitions, and perpetuates `ConfigShadow` / `SharedPreferences` / Binder 1 MB bugs.
2. **Consolidate to 1 App Process + 1 Isolated `:crash` Process (Two-Stage Migration)**: Chosen.

## Decision Outcome

1. **Target Process Topology**:
   - **Default Application Process**: Hosts all UI Activities, `LibraryService` (`BookCollection` + `SQLiteBooksDatabase` WAL singleton), `BookSearchHintProvider`, and configuration storage (`SQLiteConfig`).
   - **`:crash` Process (`android:process=":crash"`)**: Retained **only** for `BugReportActivity`, `FixBooksDirectoryActivity`, and `MissingNativeLibraryActivity` so `UncaughtExceptionHandler` can launch crash UI cleanly before terminating a crashed main process.
2. **Two-Stage Execution**:
   - **Stage A (Low-Risk Manifest Consolidation)**: Remove `android:process` from `:libraryService`, `:configService`, `:library`, `:bookmarks`, `:networkLibrary`, `:imageView`, and `:error` in `AndroidManifest.xml`. Same-process `bindService` returns the local `Binder` directly with zero IPC serialization overhead, shared `SharedPreferences`, and a single `SQLiteBooksDatabase` WAL singleton.
   - **Stage B (Direct In-Process Services)**: Replace `ConfigService` + `ConfigShadow` AIDL + `CONFIG_OPTION_CHANGE` broadcasts with a synchronous, thread-safe in-process `SQLiteConfig` singleton initialized in `ZLAndroidApplication.onCreate()`, eliminating `NotAvailableException` and async `runOnConnect` startup races; allow UI screens to query `BookCollection` directly without `XMLSerializer` round-trips.

## Consequences

- **Positive**:
  - Instant transitions to Library, Bookmarks, Settings, Book Info, and Image View (zero Zygote fork + service bind delay).
  - Eliminates `ImageViewActivity` / `RootTree` cold-config bugs, `FBReader` `ShowStatusBar` self-restarts, and 1 MB Binder `TransactionTooLargeException` truncation on large libraries (`BibliotecaOrtodoxa`, `Mineiele`, `VietileSfintilor`).
- **Negative / Trade-offs**:
  - A native `SIGSEGV` in `libNativeFormats-v4.so` during background indexing kills the main UI process as well (mitigated by hardening `libexpat` and C++ parsers in [ADR-0008](0008-native-jni-security-expat-upgrade-and-r8-enablement.md) and keeping `:crash` isolated).
