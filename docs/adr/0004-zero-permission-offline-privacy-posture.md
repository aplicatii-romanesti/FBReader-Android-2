# ADR-0004: Zero-Permission Offline Privacy Posture & Scoped File Sharing

- **Status**: Accepted *(core posture active since 2018; SDK 36+ `FileProvider`, `POST_NOTIFICATIONS` removal, and SAF import refinements proposed for immediate P0/P2 execution)*
- **Date**: 2019-09-18 (updated 2026-12-31)
- **Related Commits**: `646059140`, `97a06240a`, `844db9585`
- **Related Docs**: [`PrivacyPolicy.md`](../../PrivacyPolicy.md), [`AGENTS.md`](../../AGENTS.md)

## Context and Problem Statement

As documented in [`PrivacyPolicy.md`](../../PrivacyPolicy.md), the `aplicatii.romanesti` eBook suite promises users **zero analytics, zero ads, zero tracking, zero network access, and zero broad storage access**. Furthermore, Google Play Policy (`play-policy-insights`) strictly audits unused dangerous permissions (`READ/WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`) and Android 7.0+ (`StrictMode` `VmPolicy`) throws `FileUriExposedException` whenever `file://` URIs cross app boundaries.

At the same time, a clean brand-neutral Open-Source `FBReader-Android-2` ([ADR-0006](0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)) still needs a modern, permission-free way for users to open/import personal `.epub` / `.fb2` / `.mobi` files and custom wallpaper textures, and existing apps expose `"Share book"` in `MenuData` now that books are physical files in `<filesDir>/Books/`.

## Decision Outcome

1. **Zero Manifest Permissions Baseline (White-Label Suite)**:
   - `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, and `WAKE_LOCK` (replaced by per-window `FLAG_KEEP_SCREEN_ON` in `844db9585`) MUST remain absent from white-label Play Store builds.
   - **Immediate Cleanup Required**: Remove unused `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` (`fbreader/app/src/main/AndroidManifest.xml:15`), added during 2023 API 33 testing (`54650889d`) when all notification-producing services (`SyncService`, `BookDownloaderService`) were already disabled.
2. **Scoped Outbound Book Sharing via `FileProvider` (P0 Crash Fix)**:
   - `FBUtil.shareBook()` (`fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBUtil.java:44-51`) currently attaches `Uri.fromFile(file.javaFile())`, which crashes with `android.os.FileUriExposedException` on every physical book in `<filesDir>/Books/`.
   - Replace `Uri.fromFile(...)` with `androidx.core.content.FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", file.javaFile())` backed by `<files-path name="books" path="Books/"/>` and `Intent.FLAG_GRANT_READ_URI_PERMISSION` (with a `brand_config.xml` boolean `enable_share_book` if specific white-label variants prefer hiding export).
3. **Zero-Permission Inbound User Book & Wallpaper Import via SAF (`ACTION_OPEN_DOCUMENT` & `content://`)**:
   - **Never re-add `READ_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE`**, even in the general-purpose Open-Source `FBReader-Android-2` core!
   - Instead, support external user books and custom reader wallpapers on Android 16+ (`minSdk = 36`) using the system Storage Access Framework (`Intent.ACTION_OPEN_DOCUMENT`) and incoming `ACTION_VIEW` `content://` streams:
     - Stream `ContentResolver.openInputStream(uri)` into `<filesDir>/Books/Imported/<DisplayName>` (or `<filesDir>/Wallpapers/`), then index via `BookCollection` as a first-class `ZLPhysicalFile`.
     - Retire `third-party/android-filechooser` (`/sdcard` `java.io.File` browser, non-functional under Scoped Storage).
4. **Strict Internal Component & Broadcast Isolation**:
   - Every internal Intent and `sendBroadcast()` (including `SQLiteConfig.sendChangeEvent()` and `ApiServerImplementation.sendEvent()`) MUST call `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)`.
   - Every internal runtime `registerReceiver(...)` MUST specify `Context.RECEIVER_NOT_EXPORTED`.
   - Exported `FBReader` launcher activity MUST NOT expose unauthenticated `fbreader-action://` URI schemes to third-party apps.

## Consequences

- **Positive**:
  - 100% Google Play Data Safety & Permissions compliance with zero permission prompts ever shown to users.
  - Eliminates `FileUriExposedException` crashes and enables clean SAF book import for OSS FBReader users without compromising the sandbox.
- **Negative / Trade-offs**:
  - Importing an external EPUB via SAF copies it into `<filesDir>/Books/Imported/` rather than reading it in-place from `/sdcard/Download` — which actually guarantees bookmarks survive even if the user clears their `Download/` folder.
