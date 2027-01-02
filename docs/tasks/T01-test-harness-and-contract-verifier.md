---
task_id: "T01"
title: "[T01] Bootstrap Automated Test Harness & Play Store Binary Contract Verifier"
epic: "Epic 0: Build Hygiene, 64-Bit ABIs & Test Foundation"
milestone: "Epic 0: Build Hygiene & Test Foundation"
priority: "P0"
labels: ["priority:P0-blocker", "epic:0-hygiene", "area:testing"]
findings: ["F-TST-01", "F-TST-02"]
adrs: ["ADR-0009", "ADR-0002", "ADR-0003"]
blocked_by: []
unblocks: ["T02", "T03", "T04", "T05", "T06", "T07", "T08", "T09", "T10", "T11", "T12", "T13", "T14", "T15", "T16", "T17", "T18", "T19", "T20", "T21", "T22"]
regime: "molitfelnic-pre-decoupling"
status: "DONE"
---

# [T01] Bootstrap Automated Test Harness & Play Store Binary Contract Verifier

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) powers **13+ Romanian Orthodox eBook apps on Google Play** and is being modernized to target **Android 16+ (`minSdk = 36+`)** and decoupled into a clean, brand-neutral Open-Source `FBReader-Android-2` alternative with zero-mutation `-Pbrand=<App>` white-label overlays.
- **Epic 0 Role**: Today the repository has **zero unit tests, zero instrumented tests, and zero automated APK contract assertions** (`F-TST-01`, `F-TST-02`). Because our engineering rule requires **automated tests after every single task (`T01`–`T22`)**, `T01` builds the fast local JVM/Robolectric unit test harness, the connected emulator `androidTest` runner, baseline regression suites for our core storage/SQLite/filesystem layers, and the binary APK/AAB Play Store contract verification script.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0009-automated-verification-and-contract-testing.md`](../adr/0009-automated-verification-and-contract-testing.md)
  - [`docs/adr/0002-app-private-storage-and-bundled-epub-sync.md`](../adr/0002-app-private-storage-and-bundled-epub-sync.md) & [`docs/adr/0003-data-preserving-wal-sqlite-and-in-process-search.md`](../adr/0003-data-preserving-wal-sqlite-and-in-process-search.md)
  - [`docs/play_store_contracts.json`](../play_store_contracts.json)
  - [`.agents/skills/embedded-books-and-db/SKILL.md`](../../.agents/skills/embedded-books-and-db/SKILL.md)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **White-Label Regime (`molitfelnic` Pre-Decoupling)**: Preserve all `molitfelnic` / `Molitfelnic` tokens and `BookUtil.getFirstFile()`'s `//getFirstFileBookReplaceTOKEN` marker. Note that `molitfelnic_to_any_app.sh` mutates `*.java` files globally (`molitfelnic` -> `<app>`), so avoid hardcoding `molitfelnic` inside test assertions unless asserting against `FBReaderIntents.DEFAULT_PACKAGE` dynamically!

## 3. Detailed Implementation Specification

### 3.1. Wire JUnit 4 + Robolectric + AndroidX Test Dependencies
1. Update [`fbreader/util/build.gradle`](../../fbreader/util/build.gradle), [`fbreader/common/build.gradle`](../../fbreader/common/build.gradle), and [`fbreader/app/build.gradle`](../../fbreader/app/build.gradle):
   - Enable `testOptions { unitTests { includeAndroidResources = true; returnDefaultValues = true } }` in `:common` and `:app`.
   - Add `testImplementation 'junit:junit:4.13.2'`, `testImplementation 'org.robolectric:robolectric:4.14.1'`, `testImplementation 'androidx.test:core:1.6.1'` (pure `testImplementation` — zero bytes added to production APK/AAB and zero transitive permissions!).
   - Configure `defaultConfig { testInstrumentationRunner "androidx.test.runner.AndroidJUnitRunner" }` and `androidTestImplementation 'androidx.test.ext:junit:1.2.1'`, `'androidx.test:runner:1.6.2'`, `'androidx.test:rules:1.6.1'` in `:app/build.gradle`.
   - **Robolectric SDK Compatibility Trap**: Because `compileSdk` / `targetSdk` in root `build.gradle` may point to SDK `36`, `37`, or `38-beta2` (newer than Robolectric's highest published Android framework JAR), add `fbreader/app/src/test/resources/robolectric.properties` and `fbreader/common/src/test/resources/robolectric.properties` pinning `sdk=34` (or `35`, highest supported by Robolectric `4.14.1`) so `./gradlew testFatDebugUnitTest` runs cleanly offline/online regardless of preview `compileSdk`!

### 3.2. Author Baseline Core Regression Unit Tests
1. **`ZLFileArchiveResolutionTest`** (`fbreader/common/src/test/java/org/geometerplus/zlibrary/core/filesystem/ZLFileArchiveResolutionTest.java`):
   - Verify `ZLFile.createFileByPath("data/intro/intro-ro.epub:OEBPS/Images/HowTO.png")` resolves to a `ZLArchiveEntryFile` (NOT a raw `ZLResourceFile`), preserving archive parent `"data/intro/intro-ro.epub"` and entry `"OEBPS/Images/HowTO.png"`.
   - Verify physical archive entry paths (`/data/user/0/pkg/files/Books/test.epub:OEBPS/ch1.xhtml`) and normal physical paths.
2. **`BundledBooksSyncManagerTest`** (`fbreader/app/src/test/java/org/geometerplus/android/fbreader/BundledBooksSyncManagerTest.java`, Robolectric):
   - Test empty-assets no-op (`isSyncNeeded` returns `false` when `assets/data/SDCard/Books` is empty).
   - Test `.bundled_manifest` round-trip, incremental CRC32 skip on unchanged files, atomic replacement when size/CRC32 changes, and pruning of removed bundled books **without deleting** non-manifest user files in `Books/Imported/user.epub`.
3. **`SQLiteBooksDatabaseMigrationTest`** (`fbreader/app/src/test/java/org/geometerplus/android/fbreader/libraryService/SQLiteBooksDatabaseMigrationTest.java`, Robolectric):
   - Build a synthetic legacy `books.db` at `PRAGMA user_version = 2067211` containing virtual asset `Files` rows (`data/SDCard/Books/Slujbe/Liturghier.epub` and `data/SDCard/Books/Molitfelnic.epub`), `Books`, `Bookmarks`, `BookState` (paragraph/word/char position), `Labels`/`BookLabel` (`favorite`), and `BookHistory` timestamps.
   - Open `SQLiteBooksDatabase` so `migrate()` + `updateTables41()` executes to `CURRENT_SCHEMA_VERSION = 42`.
   - Assert: (a) `user_version == 42`, (b) `Files` rows now map to `<filesDir>/Books/...` with valid topological `loadFileInfos()` parent links even when `parent_id > file_id`, (c) 100% of bookmarks, reading positions, and favorites survived on the exact `book_id`, (d) `BookSearchHintsV2` view returns `suggest_text_1` and clean relative `suggest_text_2`, and (e) `loadRecentBookIds()` orders by `MAX(timestamp) DESC` when an older book is re-opened.

### 3.3. Author Binary APK/AAB Play Store Contract Verifier (`scripts/verify_release_contracts.sh`)
Create an executable Python/Bash verification tool `scripts/verify_release_contracts.sh` reading [`docs/play_store_contracts.json`](../play_store_contracts.json) and inspecting any built `.apk` (via Android SDK `apkanalyzer` / `aapt2` + Python `zipfile` + `elftools`/ELF struct unpack):
- Usage: `./scripts/verify_release_contracts.sh <VariantName> <PathToApk> [--allow-32bit]` (note `--allow-32bit` is only used before `T03` drops 32-bit ABIs; default requires strict 64-bit-only `arm64-v8a` + `x86_64`).
- Verifies:
  1. `applicationId` matches `play_store_contracts.json`.
  2. Exported `MAIN` + `LAUNCHER` activity/alias FQN matches `launcherActivity`.
  3. `<provider>` authority for `BookSearchHintProvider` matches `searchAuthority` and `exported="false"`.
  4. Zero `whitelabelForbiddenPermissions` are present in merged manifest permissions (note: allow `POST_NOTIFICATIONS` only via `--allow-legacy-post-notifications` until `T06` removes it, then enforce zero!).
  5. Every 64-bit `.so` (`lib/arm64-v8a/*.so`, `lib/x86_64/*.so`) has ELF `PT_LOAD` `p_align >= 16384` (`0x4000`), `(p_vaddr - p_offset) % 16384 == 0`, and uncompressed APK ZIP data offset `% 16384 == 0`.

## 4. Mandatory Automated Tests & Verification Gate
Run and confirm **100% PASS** before completing `T01`:
1. IDE static inspection (`analyze_file`) on all modified Gradle and new Java test files.
2. `./gradlew :util:testDebugUnitTest :common:testDebugUnitTest :app:testFatDebugUnitTest`
3. `./gradlew :app:assembleFatDebug`
4. `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk --allow-32bit --allow-legacy-post-notifications`

## 5. Definition of Done
- [ ] All unit tests (`ZLFileArchiveResolutionTest`, `BundledBooksSyncManagerTest`, `SQLiteBooksDatabaseMigrationTest`) execute and pass via Gradle.
- [ ] `scripts/verify_release_contracts.sh` passes against `app-fat-debug.apk` and exits non-zero when tested against a deliberately mismatched variant name (e.g., passing `Liturghier` against a `Molitfelnic` APK).
- [ ] Task marked `DONE` in `docs/tasks/T01-test-harness-and-contract-verifier.md` and `docs/tasks/README.md`.
