# Architecture Decision Records (ADRs)

This directory records the significant architectural, build-system, storage, security, and product-strategy decisions for the `FBReader-Android-2` fork (`aplicatii.romanesti` white-label suite and future brand-neutral Open-Source `FBReader-Android-2` Modern baseline).

Future engineers and AI coding agents **must consult this index before modifying core architecture, build pipelines, database schemas, manifest contracts, or native C++/JNI layers**.

---

## ADR Index

| ADR | Title | Status | Era / Date | Summary |
| :--- | :--- | :--- | :--- | :--- |
| [ADR-0001](0001-single-branch-white-label-template.md) | Single-Branch White-Label Source-Mutation Pipeline (`molitfelnic`) | **Accepted** *(to be superseded by ADR-0006)* | 2019–2025 | Unified 13+ Orthodox eBook apps onto the `molitfelnic` branch using `molitfelnic_to_any_app.sh` (`perl` + `git mv`) and reproducible Docker builds (`mingc/android-build-box`). |
| [ADR-0002](0002-app-private-storage-and-bundled-epub-sync.md) | Permission-Free App-Private Storage & Incremental Bundled EPUB Sync | **Accepted** | Dec 2026 (`86008bbac`) | Replaced 2017 `/sdcard` copy and 2018 direct-from-assets (`ZLResourceFile`) hacks with `BundledBooksSyncManager` extracting to `<filesDir>/Books` (`ZLPhysicalFile`) + `.bundled_manifest` CRC32 diffing. |
| [ADR-0003](0003-data-preserving-wal-sqlite-and-in-process-search.md) | Data-Preserving WAL SQLite Schema (`v42`) & Co-Located Search Hints | **Accepted** | Dec 2026 (`86008bbac`, `aa9208322`) | Removed destructive `SQLiteBooksDatabase.drop_all()` and `VERSION_CODE` coupling; enabled WAL singleton at schema `42` with `updateTables41()` migration and moved `BookSearchHintProvider` into `:libraryService`. |
| [ADR-0004](0004-zero-permission-offline-privacy-posture.md) | Zero-Permission Offline Privacy Posture & Scoped File Sharing | **Accepted** *(SDK 36+ fixes pending)* | 2018–2026 | Stripped `INTERNET`, `READ/WRITE_EXTERNAL_STORAGE`, and `WAKE_LOCK`; mandates `FileProvider` for book export and SAF (`ACTION_OPEN_DOCUMENT`) for user book/wallpaper import. |
| [ADR-0005](0005-minimum-sdk-36-and-64bit-abi-baseline.md) | Android 16+ (`minSdk = 36`) & 64-Bit-Only ABI Baseline | **Proposed** | Dec 2026 | Targets `minSdk = 36` (`arm64-v8a` + `x86_64` only, 16 KB page alignment), mandating Predictive Back, Edge-to-Edge + `DisplayCutout` insets, and live `WindowMetrics`. |
| [ADR-0006](0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md) | Clean Upstream Core Decoupling & Zero-Mutation `-Pbrand=<App>` Overlays | **Proposed** *(supersedes ADR-0001)* | Dec 2026 | Restores brand-neutral `FBReader-Android-2` on `main` (`org.geometerplus.zlibrary.ui.android`, `FBReader.java`, `brand_config.xml`) while building all 13+ Play Store apps via `-Pbrand=<App>` overlays and `<activity-alias>` without mutating tracked files. |
| [ADR-0007](0007-multi-process-consolidation.md) | Consolidating the Legacy 8-Process Dalvik Split into a Single App Process | **Proposed** | Dec 2026 | Retires the 2011 Android 2.x 8-process split (`:libraryService`, `:configService`, `:library`, `:bookmarks`, `:networkLibrary`, `:imageView`, `:error`), keeping only `:crash` isolated. |
| [ADR-0008](0008-native-jni-security-expat-upgrade-and-r8-enablement.md) | Native C++/JNI Hardening, `libexpat` Upgrade, and R8 Shrinking | **Proposed** | Dec 2026 | Upgrades 2007 `expat-2.0.1` to `libexpat 2.6.4+`, hardens C++ parsers & JNI UTF-8/exception handling, retires `libDeflatingDecompressor-v3.so`, fixes `.gitignore`, and repairs `proguard.cfg` to enable R8. |
| [ADR-0009](0009-automated-verification-and-contract-testing.md) | Automated Verification & Play Store Binary Contract Gates | **Proposed** | Dec 2026 | Introduces JVM/Robolectric tests for DB/sync/FS layers and `apkanalyzer` binary contract checks (`applicationId`, launcher `ComponentName`, authorities, 16 KB ELF alignment, permissions) across all variants. |

---

## Status Lifecycle Rules

- **Proposed**: Agreed architectural target documented with full context, constraints, and migration steps; ready for implementation.
- **Accepted**: Currently active in production or enforced across the repository.
- **Superseded by ADR-XXXX**: Historically active decision replaced by a newer ADR. **Never delete superseded ADRs** — keep them intact so future maintainers and AI agents understand *why* legacy patterns or migration paths (`updateTables41()`, `<activity-alias>`, `BibliotecaOrtodoxa_bibliotecaortodoxa` package rules) exist.

---

## Template for New ADRs (`NNNN-short-imperative-title.md`)

```markdown
# ADR-NNNN: <Short Decision Title>

- **Status**: Proposed | Accepted | Superseded by [ADR-XXXX](XXXX-slug.md)
- **Date**: YYYY-MM-DD
- **Deciders**: Maintainers
- **Related Docs / Commits**: <links to docs, commits, or other ADRs>

## Context and Problem Statement
What technical, platform, or product forces require a decision? Include exact files, Android SDK rules, or historical constraints.

## Considered Options
1. **Option 1**: ...
2. **Option 2**: ...

## Decision Outcome
Chosen option and exact technical specification / invariants that code must obey.

## Consequences
- **Positive**: ...
- **Negative / Trade-offs**: ...
- **Compatibility & Migration Risks**: ...
```
