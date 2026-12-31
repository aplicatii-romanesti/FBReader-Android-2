# Long-Term Multi-Year Maintenance Playbook (`5–10+ Year Horizon`)

Maintaining a multi-app Android + C++/JNI repository across a **10-year horizon** — where maintenance often happens in focused bursts separated by 6–18 months, and where both human developers and autonomous AI coding agents contribute — requires **explicit institutional memory, mechanical guardrails, and zero hidden state**.

Every major incident in this project's 9-year history (`2017–2026`) traced back to an undocumented invariant:
- *2017*: Ignoring `fbreader/text-formats/` in `.gitignore` hid native C++ files from git.
- *2018*: Coupling `SQLiteBooksDatabase` to `BuildConfig.VERSION_CODE` + `drop_all()` wiped user bookmarks on upgrades for 8 years.
- *2024*: Enabling R8 without syncing `proguard.cfg` to `AndroidUtil.cpp` broke JNI startup and forced `-dontshrink`.
- *2025*: Merging `molitfelnic` backwards into `bibliotecaortodoxa` (`cc59d367b`) silently overwrote a live Play Store `applicationId`.

This playbook codifies the practices that prevent those failures permanently.

---

## 1. Documentation & Knowledge Architecture ("Docs-as-Memory" for Humans & Agents)

To prevent `AGENTS.md` from bloating (which degrades AI agent attention) while ensuring **zero context is ever lost between years or agent runs**, documentation follows a strict **3-Tier Pyramid**:

1. **Tier 1 — Always-Loaded Router (`AGENTS.md`, keep `< 200 lines`)**:
   - Contains **only** non-negotiable guardrails (secrets policy, white-label invariants, SDK/build rules) and a **task-oriented routing table** pointing to Tier 2/3 documents and `.agents/skills/*/SKILL.md`.
   - Whenever you add a new doc, ADR, or invariant, add a 1-line link in `AGENTS.md` Section 1.
2. **Tier 2 — Living System Maps (`docs/*.md` & `.agents/skills/*/SKILL.md`)**:
   - [`docs/ARCHITECTURE.md`](ARCHITECTURE.md): Current **as-is** module, IPC, DB, JNI, and build-pipeline state. Update in the **same commit** whenever modules, processes, DB schemas, or scripts change.
   - [`docs/HISTORY_AND_DIVERGENCE.md`](HISTORY_AND_DIVERGENCE.md): Chronological archive and 13-app Play Store external contract matrix.
   - [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](MODERNIZATION_AND_DECOUPLING_ROADMAP.md): Sequenced backlog (Epics 0–5). Mark items `[x]` with commit SHAs as they land.
   - Skills ([`embedded-books-and-db`](../.agents/skills/embedded-books-and-db/SKILL.md), [`white-label-app-build`](../.agents/skills/white-label-app-build/SKILL.md)): Procedural checklists for high-risk subsystems.
3. **Tier 3 — Immutable Architecture Decision Log (`docs/adr/NNNN-*.md`)**:
   - Before changing any cross-cutting mechanism (storage paths, SQLite schema versioning, white-label build mechanics, process boundaries, NDK libraries, permissions), read [`docs/adr/README.md`](adr/README.md).
   - When changing a previous decision, write a **new** ADR (`NNNN-...`) and mark the old ADR `Status: Superseded by ADR-NNNN`. **Never delete old ADRs.**

---

## 2. Five Golden Invariants (Never Violate Across Years)

### Invariant 1: SQLite User Data Is Sacred (`SQLiteBooksDatabase.java`)
- `books.db` contains irreplaceable user bookmarks, highlights, reading positions (`BookState`), favorites (`BookLabel`), and reading history.
- **NEVER** drop user tables or couple `PRAGMA user_version` to `BuildConfig.VERSION_CODE`.
- Bump `CURRENT_SCHEMA_VERSION` (`42` -> `43`, etc.) by `+1` **only** when table/view/index DDL changes, add an additive `updateTables43()` step, and write a unit test migrating a `v42` + legacy `v2067211` database forward.
- Retain the `if (version > CURRENT_SCHEMA_VERSION)` legacy migration bridge in `migrate()` through at least **2030** so users upgrading from 2020–2025 APK installs migrate without data loss.

### Invariant 2: Play Store External App Contracts Are Immutable
For all **13 published Google Play apps** (see [`docs/HISTORY_AND_DIVERGENCE.md` §4](HISTORY_AND_DIVERGENCE.md#4-production-play-store-contract-matrix-all-13-apps)):
1. **`applicationId`** must never change (`...aplicatii.romanesti` for `BibliotecaOrtodoxa_bibliotecaortodoxa`; `...aplicatii.romanesti_<small>` for the 12 suffixed apps).
2. **Exported `MAIN` / `LAUNCHER` `ComponentName`** must never change (`...fbreader.FBReader` for `BibliotecaOrtodoxa_bibliotecaortodoxa`; `...fbreader.FBReader<Camel>` via `<activity>` or `<activity-alias>` for the 12 suffixed apps) — changing it deletes users' pinned homescreen shortcuts!
3. **`<provider android:authorities>`** must remain globally unique per app (`org.nicolae.test.BookSearchHintProvider` vs `org.nicolae.search_<small>.BookSearchHintProvider`).
4. **`versionCode`** (`major*1_000_000 + minor*10_000 + patch*100 + 11` for `fat`) must strictly increase on every Play Store upload.
5. **Signing keys** (`aplicatii.romanesti-release-key.keystore` for standalone APKs; `aplicatii.romanesti-upload-key.jks` for Play Store AABs) must remain backed up offline in multiple encrypted locations — losing an upload key requires a Play Console key reset ticket; losing an un-enrolled APK signing key permanently orphans direct-APK upgraders.

### Invariant 3: JNI Reflection <-> `proguard.cfg` Lockstep
- `libNativeFormats-v4.so` (`fbreader/text-formats/src/main/jni/NativeFormats/android/AndroidUtil.cpp`) resolves Java classes, fields, and method descriptors by string literal inside `JNI_OnLoad`.
- Whenever any Java class/method referenced in `AndroidUtil.cpp` is renamed or changed — or whenever R8 (`minifyEnabled true`) is active — `proguard.cfg` **must** be verified against `AndroidUtil.cpp` and tested on a **minified release APK** (debug builds do not run R8!).

### Invariant 4: Zero-Permission & Offline Privacy Guarantee
- White-label Play Store builds must request **zero dangerous or network permissions** (`INTERNET`, `ACCESS_NETWORK_STATE`, `READ/WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `WAKE_LOCK` all absent).
- Verify merged permissions on built APKs via `aapt2 dump permissions <app>.apk` before every release batch — transitive AndroidX libraries occasionally inject unwanted permissions (`ACCESS_NETWORK_STATE`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is fine on API 33+, `AD_ID`, etc.) that must be blocked with `tools:node="remove"` if undesired.

### Invariant 5: Strict Secrets & Clean Release Workspace Isolation
- **NEVER** commit or print `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks` passwords.
- Keep interactive development (`~/FBReader-Android-2-dev`) strictly separate from clean automated release builds (`~/FBReader-Android-2`). Once [ADR-0006](adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md) (`-Pbrand=<App>`) lands, release builds will no longer mutate tracked files at all.

---

## 3. Annual Maintenance Cadence (Google Play `targetSdk`, AGP & NDK)

Google Play raises its required `targetSdkVersion` every August/November. Follow this annual 6-step checklist instead of ad-hoc emergency bumps:

1. **Separate Preview Testing from Release Constants**:
   - Never leave beta/preview `compileSdk` or inflated test `minSdk` values committed on a release tag. Use stable integers (`globalMinSdkVersion = 36`, `globalTargetSdkVersion = <latest-stable>`) in root `build.gradle` (or `gradle/libs.versions.toml`).
2. **Read Android Behavior Changes for Both *All Apps* and *Apps Targeting API X***:
   - Check Window/Insets/Cutout rules, Lifecycle/Back-navigation changes, Intent/Broadcast/PendingIntent security restrictions, and native linker/page-size requirements.
3. **Pin Reproducible Build Toolchains**:
   - Pin exact versions in `gradle-wrapper.properties`, root `build.gradle` (`AGP`, `globalNdkVersion`, `globalBuildToolsVersion`), and `scripts/dockerBuilderImage.txt`.
   - When upgrading `mingc/android-build-box` (or migrating to a self-contained `Dockerfile` under `scripts/docker/`), test a single variant (`Liturghier`) end-to-end (APK + AAB + native debug symbols) before running a full 13-app batch.
4. **Audit Native Dependencies (`libexpat`, `liblinebreak`, NDK)**:
   - Check `libexpat` advisories annually (especially if Clean OSS Core opens user-supplied EPUB/FB2 files).
   - Verify 16 KB ELF load-segment alignment (`readelf -lW lib/arm64-v8a/libNativeFormats-v4.so | grep LOAD` -> `0x4000`) and uncompressed 16 KB-aligned APK ZIP offsets (`zipalign -c -P 16 -v 4 app.apk`) after any AGP or NDK upgrade.
5. **Run the Automated Verification & Binary Contract Suite ([ADR-0009](adr/0009-automated-verification-and-contract-testing.md))**:
   - Unit tests (`SQLiteBooksDatabase` upgrades, `BundledBooksSyncManager`, `ZLFile`).
   - Binary contract check (`apkanalyzer` verifying `applicationId`, `launchable-activity`, `<provider>` authority, and zero unintended permissions).
6. **Live Upgrade Smoke Test (`adb install -r`) — Mandatory Before Batch Upload**:
   - Install the *currently published* Play Store APK of at least 1 standard app (`Liturghier` or `Molitfelnic`) and the legacy flagship (`BibliotecaOrtodoxa_bibliotecaortodoxa`) on a physical device or emulator.
   - Pin its icon to the launcher homescreen, open a book to page 15, add a bookmark and highlight, then run `adb install -r <new-release>.apk`.
   - Tap the **pinned homescreen icon** and verify: (a) app launches without "App isn't installed", (b) opens directly to page 15, (c) bookmark and highlight are intact, (d) search autocomplete hints work, and (e) swipe-Back navigates cleanly.

---

## 4. Branching, Versioning & Upstream Open-Source Strategy

### 4.1 Transition Roadmap: From `molitfelnic` Branch to Clean `main` ([ADR-0006](adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md))
1. **Current State**: `molitfelnic` is `HEAD` (`origin/HEAD`), containing `Molitfelnic` template tokens transformed by `scripts/molitfelnic_to_any_app.sh`. (`origin/master` sits frozen at upstream `2.6.15` `90779f9ed`; `origin/bibliotecaortodoxa` is deprecated).
2. **Target State (After Epic 3)**:
   - Create/promote **`main`** as the brand-neutral Open-Source `FBReader-Android-2` default branch (preserving full git history from `90779f9ed` -> `molitfelnic` -> `main`).
   - Keep `molitfelnic_to_any_app_res/` (or `brands/` — which contains **only** small metadata lists and icons, *not* the multi-hundred-MB `~/ToateCartile_EPUB_latest.zip` book corpus, which already lives outside git!) or optionally host `aplicatii.romanesti` brand metadata in a tiny private/companion `brands/` git submodule if 100% zero-brand-asset separation is ever desired for upstream contributors.
   - Tag every public Play Store batch release in git (e.g., `v2.6.73`, `v2.7.0-sdk36`) — historically only 4 tags were created across 9 years, making rollback archaeology harder than necessary.

### 4.2 Protocol for Future AI Agent Sessions
Every AI agent working on this repository should follow this 4-step execution loop:
1. **Orient**: Read `AGENTS.md`, then read only the targeted doc(s) / ADR(s) / `SKILL.md` for the task scope. Never read `local.properties*`.
2. **Verify Baseline & Invariants**: Check whether the change touches SQLite schema (`ADR-0003`), bundled sync (`ADR-0002`), native JNI (`ADR-0008`), manifest/permissions (`ADR-0004`, `ADR-0005`), or white-label tokens (`ADR-0001` / `ADR-0006`).
3. **Implement Minimal, Tested Changes**: Keep diffs scoped; run IDE `analyze_file` inspections, unit tests, and `:app:assembleFatDebug` (plus white-label contract checks if manifest/build/package tokens changed).
4. **Update Living Memory**: Before ending a multi-step architectural or roadmap task, update the status checkboxes in `docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`, update `docs/ARCHITECTURE.md` if topology changed, and author/supersede an ADR in `docs/adr/` if an architectural decision changed.
