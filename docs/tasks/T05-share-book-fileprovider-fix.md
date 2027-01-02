---
task_id: "T05"
title: "[T05] Fix FBUtil.shareBook() FileUriExposedException Crash via Scoped FileProvider"
epic: "Epic 1: SDK 36+ P0 Runtime, UI & Security Fixes"
milestone: "Epic 1: SDK 36+ P0 Runtime & Security Fixes"
priority: "P0"
labels: ["priority:P0-blocker", "epic:1-sdk36", "area:ipc-manifest"]
findings: ["F-SDK-03"]
adrs: ["ADR-0004", "ADR-0002"]
blocked_by: ["T01", "T03"]
unblocks: ["T17"]
regime: "molitfelnic-pre-decoupling"
status: "DONE"
---

# [T05] Fix `FBUtil.shareBook()` `FileUriExposedException` Crash via Scoped `FileProvider`

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — modernizing to Android 16+ (`minSdk = 36+`) across 13+ Google Play apps and a future Clean OSS Core.
- **Epic 1 Role**: When [ADR-0002](../adr/0002-app-private-storage-and-bundled-epub-sync.md) extracted bundled EPUBs from virtual APK assets into `<filesDir>/Books/` (`ZLPhysicalFile`), `book.File.getPhysicalFile() != null` became `true` for every bundled book. That re-enabled `"Share book"` in the reader menu (`MenuData.java:49`) and Library long-press menu (`LibraryActivity.java:214`). Tapping `"Share book"` calls `FBUtil.shareBook()` (`FBUtil.java:44-51`), which attaches `Uri.fromFile(file.javaFile())` (`file://`) and **immediately crashes the app with `android.os.FileUriExposedException`** (`F-SDK-03`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0004-zero-permission-offline-privacy-posture.md`](../adr/0004-zero-permission-offline-privacy-posture.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-SDK-03`)
  - [`fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBUtil.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBUtil.java)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **White-Label Authority Uniqueness Rule (CRITICAL)**: Because users install multiple white-label Orthodox apps side-by-side (`Molitfelnic`, `Liturghier`, `BibliotecaOrtodoxa`, etc.), the `<provider>` authority in `AndroidManifest.xml` **MUST** use `${applicationId}.fileprovider` (and in Java `activity.getPackageName() + ".fileprovider"`). Never hardcode a static authority string!

## 3. Detailed Implementation Specification

1. **Add `androidx.core:core` (or confirm `androidx.core.content.FileProvider` availability)**:
   - Check `:app`'s classpath (`androidx.core.content.FileProvider` is already present via AndroidX core; replace or supplement cleanly without pulling unneeded transitive permissions).
2. **Create `fbreader/app/src/main/res/xml/file_provider_paths.xml`**:
   ```xml
   <?xml version="1.0" encoding="utf-8"?>
   <paths>
       <files-path name="books" path="Books/" />
       <cache-path name="cache" path="." />
       <external-cache-path name="external_cache" path="." />
   </paths>
   ```
3. **Register Non-Exported `FileProvider` in [`fbreader/app/src/main/AndroidManifest.xml`](../../fbreader/app/src/main/AndroidManifest.xml)**:
   ```xml
   <provider
       android:name="androidx.core.content.FileProvider"
       android:authorities="${applicationId}.fileprovider"
       android:exported="false"
       android:grantUriPermissions="true">
       <meta-data
           android:name="android.support.FILE_PROVIDER_PATHS"
           android:resource="@xml/file_provider_paths" />
   </provider>
   ```
4. **Update [`FBUtil.shareBook()`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBUtil.java) (`lines 32-55`)**:
   - Replace `Uri.fromFile(file.javaFile())` with `FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", file.javaFile())`.
   - Replace deprecated single-arg `Html.fromHtml(text)` (`line 43`) with `Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY)` (safe on `minSdk >= 24`/`36`).
   - Add `Intent.FLAG_GRANT_READ_URI_PERMISSION` and `intent.setClipData(ClipData.newRawUri(book.getTitle(), uri))` so Android's Sharesheet previews and grants temporary read permission cleanly to the chosen target app.
   - Catch `IllegalArgumentException` gracefully (logging and showing an error toast rather than crashing if a file ever resides outside configured `<paths>`).

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `FBUtilShareBookTest`** (`fbreader/app/src/test/java/org/geometerplus/android/fbreader/FBUtilShareBookTest.java`, Robolectric):
   - Enable `StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().detectFileUriExposure().penaltyDeath().build())`.
   - Create a dummy EPUB file inside `<context.getFilesDir()>/Books/Slujbe/TestBook.epub`, wrap in `ZLPhysicalFile` / `Book`, and invoke `FBUtil.shareBook(activity, book)`.
   - Assert:
     - No `FileUriExposedException` is thrown.
     - Started chooser `Intent` wraps an `ACTION_SEND` intent whose `EXTRA_STREAM` URI has scheme `"content"` and authority `context.getPackageName() + ".fileprovider"`.
     - `FLAG_GRANT_READ_URI_PERMISSION` is set on the inner intent.
2. **Update `scripts/verify_release_contracts.sh`**:
   - Assert `${applicationId}.fileprovider` is declared with `exported="false"` in the merged APK manifest and adds zero new permissions.
3. **Execute Verification Suite**:
   - `analyze_file` on `FBUtil.java`, `AndroidManifest.xml`, `file_provider_paths.xml`, and `FBUtilShareBookTest.java`.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --allow-legacy-post-notifications`

## 5. Definition of Done
- [x] Sharing a book from `<filesDir>/Books/` produces a valid `content://<applicationId>.fileprovider/books/...` URI with read grant and passes under `StrictMode.detectFileUriExposure()`.
- [x] All unit tests, lint, and binary contract checks pass.
- [x] Task marked `DONE` in `docs/tasks/T05-share-book-fileprovider-fix.md` and `docs/tasks/README.md`.
