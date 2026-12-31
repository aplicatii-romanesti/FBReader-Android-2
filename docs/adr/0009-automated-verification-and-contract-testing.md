# ADR-0009: Automated Verification & Play Store Binary Contract Gates

- **Status**: Proposed
- **Date**: 2026-12-31
- **Related Docs**: [`docs/MAINTENANCE_PLAYBOOK.md`](../MAINTENANCE_PLAYBOOK.md), [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](../MODERNIZATION_AND_DECOUPLING_ROADMAP.md)

## Context and Problem Statement

The repository currently has **zero unit tests, zero instrumentation tests, and zero automated APK contract assertions**. Historically, subtle regressions survived for months or years before manual discovery:
- `SQLiteBooksDatabase.drop_all()` silently wiped user bookmarks on upgrades for 8 years (`2018–2026`).
- Removing `AndroidAssetsFile.readEntry()` rendered `intro-ro.epub` page 1 blank until visually caught on an emulator (`86008bbac`).
- The July 2025 reverse merge (`cc59d367b`) silently altered `BibliotecaOrtodoxa`'s `applicationId`.
- `FBUtil.shareBook()` `FileUriExposedException` and Android 16 Predictive Back / Edge-to-Edge regressions went undetected by compilation alone.

As we modernize for SDK 36+ ([ADR-0005](0005-minimum-sdk-36-and-64bit-abi-baseline.md)), decouple Clean OSS Core with `-Pbrand=<App>` overlays ([ADR-0006](0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md)), consolidate processes ([ADR-0007](0007-multi-process-consolidation.md)), and enable R8 ([ADR-0008](0008-native-jni-security-expat-upgrade-and-r8-enablement.md)), manual testing across 14 variants (Clean Core + 13 Play Store apps) does not scale over a multi-year maintenance horizon.

## Decision Outcome

Adopt a **three-tier automated verification pyramid** focusing on high-risk invariants rather than brittle UI mocks:

1. **Tier 1 — Fast Local JVM / Robolectric Unit Tests (`./gradlew testFatDebugUnitTest`)**:
   - **`SQLiteBooksDatabase` Migration & Query Suite**: Tests fresh `v42` schema creation, upgrade from synthetic legacy `v2067211` asset-backed `books.db` (`data/SDCard/Books/...` -> `<filesDir>/Books/...` verifying 100% survival of `Bookmarks`, `BookState`, `BookLabel`, `BookHistory`), topological `loadFileInfos()` with `parent_id > file_id`, `BookSearchHintsV2` results, and `loadRecentBookIds()` `MAX(timestamp)` ordering.
   - **`BundledBooksSyncManager` Suite**: Tests fresh extraction, unchanged CRC32 fast-skip, modified EPUB atomic replacement, removed-bundled-book pruning while preserving user-imported books in `Books/Imported/`, and empty-assets Clean Core no-op.
   - **`ZLFile` & `BookUtil` Suite**: Tests `createFileByPath()` colon archive resolution for both physical (`/data/.../book.epub:OEBPS/img.png`) and asset (`data/intro/intro-ro.epub:OEBPS/Images/HowTO.png`) paths.
2. **Tier 2 — Binary APK/AAB Contract Verification Script (`scripts/verify_release_contracts.sh`)**:
   - Runs automatically at the end of every release build using Android SDK `apkanalyzer` / `aapt2` + `readelf` / Python `zipfile`:
     - Asserts exact `applicationId`, `versionCode > lastPublishedVersionCode`, exported `MAIN`/`LAUNCHER` component FQN (`FBReader` vs `FBReader<Camel>`), and `<provider android:authorities>` against a checked-in golden manifest table (`docs/play_store_contracts.json`) for all 13 Play Store apps.
     - Asserts **zero forbidden permissions** (`INTERNET`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`) on white-label builds.
     - Asserts **16 KB page alignment** (`PT_LOAD p_align >= 0x4000` and uncompressed ZIP `data_offset % 16384 == 0`) and **64-bit-only `.so` presence** (`arm64-v8a`, `x86_64`).
3. **Tier 3 — Connected Emulator Release Smoke Test (`connectedFatReleaseAndroidTest` or ADB Journey)**:
   - Runs on an R8-minified release build (`minifyEnabled true`) to verify `JNI_OnLoad` (`AndroidUtil::init` reflection), opening an EPUB with images + supplementary UTF-8 characters, creating a bookmark, searching via `BookSearchHintProvider`, navigating Back via Predictive Back, and performing an in-place `adb install -r` upgrade test preserving bookmarks and launcher shortcut resolution.

## Consequences

- **Positive**:
  - Makes multi-year SDK, NDK, R8, and build-pipeline refactors safe for both human maintainers and autonomous AI coding agents.
  - Mechanically prevents Play Store `applicationId`, signing, permission, 16 KB alignment, or launcher-shortcut regressions across all 13+ apps.
- **Negative / Trade-offs**:
  - Adds `junit:junit` + `org.robolectric:robolectric` + `androidx.test:core` `testImplementation` dependencies (zero impact on production APK size or permissions).
