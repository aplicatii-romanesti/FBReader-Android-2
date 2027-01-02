---
task_id: "T18"
title: "[T18] Consolidate 8 Legacy Dalvik OS Processes into Single App Process (+ :crash) & Synchronous In-Process Config"
epic: "Epic 4: Multi-Process Consolidation & Adaptive Large-Screen Modernization"
milestone: "Epic 4: Process Consolidation & Adaptive UI"
priority: "P1"
labels: ["priority:P1-high", "epic:4-process-adaptive", "area:ipc-manifest"]
findings: ["F-IPC-04", "F-IPC-05", "F-IPC-06"]
adrs: ["ADR-0007"]
blocked_by: ["T12", "T16"]
unblocks: ["T19", "T20"]
regime: "clean-core-plus-pbrand"
status: "DONE"
---

# [T18] Consolidate 8 Legacy Dalvik OS Processes into Single App Process (+ `:crash`) & Synchronous In-Process Config

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — retiring Android 2.x Dalvik 16 MB heap workarounds now that `minSdk = 36` guarantees 256–512 MB+ ART heaps and native C++ / ZIP libraries have been hardened (`T09`–`T12`).
- **Epic 4 Role**: Today the app spawns **8 separate Linux/ART processes** (`default`, `:libraryService`, `:configService`, `:library`, `:bookmarks`, `:networkLibrary` [hosting *only* `PreferenceActivity`!], `:imageView`, `:error`/`:crash`) (`F-IPC-04`). This wastes 60–120 MB RAM across 5 Zygote forks, causes cold-read default config bugs (`ImageViewActivity`, `RootTree`) and stale `SharedPreferences` that force `FBReader` to `finish()` and self-restart when toggling `ShowStatusBar` (`F-IPC-05`), and risks silent 1 MB Binder `TransactionTooLargeException` data truncation on large libraries (`BibliotecaOrtodoxa`, `Mineiele`) via `SerializerUtil` XML-over-Binder marshaling (`F-IPC-06`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0007-multi-process-consolidation.md`](../adr/0007-multi-process-consolidation.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-IPC-04`, `F-IPC-05`, `F-IPC-06`)
  - [`.agents/skills/embedded-books-and-db/SKILL.md`](../../.agents/skills/embedded-books-and-db/SKILL.md)
  - `ZLAndroidApplication.java`, `ConfigShadow.java`, `ConfigService.java`, `SQLiteConfig.java`, `BookCollectionShadow.java`, `LibraryService.java`
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Keep `:crash` Isolated**: Retain `android:process=":crash"` on `BugReportActivity` (`:common/AndroidManifest.xml`), `FixBooksDirectoryActivity`, and `MissingNativeLibraryActivity` so `UncaughtExceptionHandler` can still display the crash-report dialog cleanly before `Process.killProcess(Process.myPid())`!

## 3. Detailed Implementation Specification

1. **Manifest Process Consolidation (`F-IPC-04`)**:
   - In `fbreader/app/src/main/AndroidManifest.xml`, remove `android:process=":libraryService"`, `":configService"`, `":library"`, `":bookmarks"`, `":networkLibrary"`, `":imageView"`, and `":error"` from all active `<activity>`, `<service>`, and `<provider>` declarations (`LibraryService`, `BookSearchHintProvider`, `ConfigService`, `LibraryActivity`, `BookInfoActivity`, `EditBookInfoActivity`, `LibrarySearchActivity`, `LocalLibrarySearchActivity`, `BookmarksActivity`, `PreferenceActivity`, `ImageViewActivity`, `BookReadingErrorActivity`).
   - Verify `SQLiteBooksDatabase.getInstance(context)` singleton (`WAL` mode) serves both `LibraryService` / `BookCollection` and `BookSearchHintProvider` in-process cleanly.
2. **Synchronous Thread-Safe In-Process `Config` (`F-IPC-05`)**:
   - Initialize an in-process thread-safe `SQLiteConfig` singleton directly in `ZLAndroidApplication.onCreate()` (backed by the existing `config.db` schema so 100% of user settings survive upgrades!).
   - Make `Config.Instance().runOnConnect(Runnable)` execute synchronously (or immediately on main handler if off-thread) because `SQLiteConfig` is already ready before any `Activity.onCreate()` runs — eliminating `NotAvailableException` cold-read bugs in `ImageViewActivity` and `RootTree`!
   - Remove the `finish(); startActivity(new Intent(this, FBReader.class));` self-restart hack in `FBReader.onStart()` (`lines 482-490`): apply `ShowStatusBarOption` changes dynamically via `WindowInsetsUtil.configureSystemBars(...)` (`T08`)!
3. **In-Process `BookCollection` Fast-Path Without 1 MB XML-over-Binder Serialization (`F-IPC-06`)**:
   - Allow `BookCollectionShadow` (when bound in-process to `LibraryService`) to delegate directly to the in-process `BookCollection` Java object references rather than round-tripping `List<Book>` and `List<Bookmark>` through `XMLSerializer` strings over Binder's 1 MB transaction buffer, and log errors instead of silently swallowing exceptions into `Collections.emptyList()`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `SingleProcessConsolidationAndConfigTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - Parse `fbreader/app/src/main/AndroidManifest.xml` and assert that **no** active `<activity>`, `<service>`, or `<provider>` declares `android:process` other than `":crash"`.
   - Assert `ZLOption` values persisted in `config.db` are readable **synchronously** immediately after `Application.onCreate()` without `NotAvailableException` fallback defaults.
   - Insert **2,500 synthetic `Book` + `Bookmark` records** into `SQLiteBooksDatabase` / `BookCollection` and query via `BookCollectionShadow.books(...)` and `bookmarks(...)`, asserting all 2,500 items return intact without `TransactionTooLargeException` or silent `emptyList()` truncation!
2. **Execute Verification Suite**:
   - `analyze_file` on all modified files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`
   - `./gradlew -Pbrand=BibliotecaOrtodoxa_bibliotecaortodoxa -PallowEmptyBooks=true :app:assembleFatDebug && ./scripts/verify_release_contracts.sh BibliotecaOrtodoxa_bibliotecaortodoxa fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [x] App runs in 1 primary OS process (+ `:crash` only on fatal crash), eliminating 4 unnecessary ART VM forks.
- [x] `Config` reads are immediately consistent in `Activity.onCreate()`, `FBReader` no longer self-restarts on `ShowStatusBar` toggle, and 2,500+ book/bookmark queries bypass the 1 MB Binder cap.
- [x] [ADR-0007](../adr/0007-multi-process-consolidation.md) updated to `Accepted` and `docs/ARCHITECTURE.md` process diagram updated.
- [x] Task marked `DONE` in `docs/tasks/T18-consolidate-multiprocess-and-sync-config.md` and `docs/tasks/README.md`.
