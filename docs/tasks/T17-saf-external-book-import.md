---
task_id: "T17"
title: "[T17] Add Zero-Permission SAF External Book Import (ACTION_OPEN_DOCUMENT & content:// ACTION_VIEW)"
epic: "Epic 3: Clean OSS Core Decoupling & Zero-Mutation -Pbrand Overlays"
milestone: "Epic 3: Clean OSS Core & -Pbrand White-Label Engine"
priority: "P1"
labels: ["priority:P1-high", "epic:3-clean-core-whitelabel", "area:sdk36-ui", "area:ipc-manifest"]
findings: ["F-SDK-07"]
adrs: ["ADR-0004", "ADR-0006"]
blocked_by: ["T05", "T09", "T10", "T11", "T16"]
unblocks: ["T20"]
regime: "clean-core-plus-pbrand"
status: "TODO"
---

# [T17] Add Zero-Permission SAF External Book Import (`ACTION_OPEN_DOCUMENT` & `content://` `ACTION_VIEW`)

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — making the Clean Open-Source `FBReader-Android-2` core (`main`) a genuinely complete, daily-driver Android 16+ eBook reader without EVER requesting `READ_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE` ([ADR-0004](../adr/0004-zero-permission-offline-privacy-posture.md)).
- **Epic 3 Role (Step 4 of 4)**: Without bundled Orthodox EPUBs, a Clean OSS Core user needs to open and import `.epub`, `.fb2`, `.mobi`, `.rtf`, `.html`, and `.txt` books from their device's `Downloads/` folder, cloud storage providers (Nextcloud, Drive), email attachments, or browsers. Today `FBReader.openBook()` calls `Uri.getPath()` (`F-SDK-07`), which fails on all Android 10–17 `content://` URIs, and external file intent filters are commented out in `AndroidManifest.xml`.
- **Why Blocked By `T09`–`T11`**: Opening untrusted external user files safely requires `libexpat 2.6.4+` (`T09`), C++ parser bounds checks (`T10`), and UTF-16 JNI string sanitization (`T11`) to be in place first!

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0004-zero-permission-offline-privacy-posture.md`](../adr/0004-zero-permission-offline-privacy-posture.md) & [`docs/adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md`](../adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-SDK-07`)
  - [`BundledBooksSyncManager.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/BundledBooksSyncManager.java) (verify `.bundled_manifest` pruning never touches `Books/Imported/`)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Intent & Stream Security Rules**:
  - Validate and sanitize `OpenableColumns.DISPLAY_NAME` strictly: strip `/` and `\`, reject `..`, enforce supported extension fallback (`.epub`, `.fb2`, `.mobi`, `.rtf`, `.txt`, `.html`), and verify canonical destination path starts with `<filesDir>/Books/Imported/` (preventing `ZipSlip` / `ContentProvider` display-name path traversal!).
  - Enforce a sensible stream size guard (e.g., max 512 MB / available internal free space check) and stream off the main UI thread.

## 3. Detailed Implementation Specification

1. **Create `ExternalBookImporter` (`org.geometerplus.android.fbreader.ExternalBookImporter`)**:
   - Imports a `content://` `Uri` via `ContentResolver.openInputStream(uri)` into `<filesDir>/Books/Imported/`:
     - Queries `OpenableColumns.DISPLAY_NAME` (falling back to URI last path segment + MIME-inferred extension).
     - Sanitizes filename and streams to a temporary `.tmp` file while computing SHA-256 / SHA-1; if an identical file already exists in `<filesDir>/Books/Imported/`, reuses the existing file (`ZLPhysicalFile`) without duplicating storage or losing existing bookmarks!
     - Atomically renames `.tmp` -> `<filesDir>/Books/Imported/<name>`, calls `collection.getBookByFile(path)` / `collection.saveBook(book)`, and invokes completion callback on main thread to open the `Book`.
2. **Add `"Import book"` Action (`Intent.ACTION_OPEN_DOCUMENT`) to `LibraryActivity` & Reader Menu**:
   - Gate visibility on `@bool/enable_external_file_intents` (`true` on Clean OSS Core; configurable per white-label brand, default `false` on single-book Orthodox apps).
   - Launch `Intent.ACTION_OPEN_DOCUMENT` (`CATEGORY_OPENABLE`, `*/*` or multi-MIME array `application/epub+zip`, `application/x-fictionbook+xml`, `application/fb2+zip`, `application/x-mobipocket-ebook`, `application/rtf`, `text/plain`, `text/html`).
3. **Conditional External `ACTION_VIEW` `<activity-alias>` in `AndroidManifest.xml`**:
   - Add `<activity-alias android:name="org.geometerplus.android.fbreader.ExternalBookLauncherAlias" android:targetActivity="org.geometerplus.android.fbreader.FBReader" android:enabled="@bool/enable_external_file_intents" android:exported="true">` handling `Intent.ACTION_VIEW` with `scheme="content"` for `.epub`, `.fb2`, `.mobi`, `.rtf`, `.txt`.
   - Update `FBReader.java` (`onCreate` / `onNewIntent`) to route `content://` `ACTION_VIEW` URIs through `ExternalBookImporter` instead of broken `data.getPath()`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `ExternalBookImporterTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - **Test 1 (Normal Import & Dedup)**: Import `intro-ro.epub` bytes from a mock `content://` URI twice; assert it writes once to `<filesDir>/Books/Imported/`, returns the same canonical path on second import, and produces a valid `ZLPhysicalFile`.
   - **Test 2 (Path Traversal Defense)**: Supply malicious `DISPLAY_NAME = "../../shared_prefs/evil.epub"` and `"..\u0000/test.epub"`; assert sanitized output stays strictly inside `<filesDir>/Books/Imported/`.
   - **Test 3 (Coexistence with `BundledBooksSyncManager`)**: Run `BundledBooksSyncManager` upgrade sync after importing a user book into `Books/Imported/` and assert the imported book is **not** pruned.
2. **Execute Verification Suite**:
   - `analyze_file` on all new/modified files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`
   - `./gradlew -Pbrand=Liturghier -PallowEmptyBooks=true :app:assembleFatDebug && ./scripts/verify_release_contracts.sh Liturghier fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk` (confirming `ExternalBookLauncherAlias` is `enabled=false` on white-label apps and zero permissions added!).

## 5. Definition of Done
- [ ] Clean OSS Core opens external `.epub`/`.fb2`/`.mobi` files via both SAF picker (`ACTION_OPEN_DOCUMENT`) and Files/browser `ACTION_VIEW` (`content://`) with **zero storage permissions**.
- [ ] Path-traversal sanitization, SHA deduplication, and `BundledBooksSyncManager` coexistence unit tests pass.
- [ ] Task marked `DONE` in `docs/tasks/T17-saf-external-book-import.md` and `docs/tasks/README.md`.
