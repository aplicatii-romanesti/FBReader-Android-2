# ADR-0006: Clean Upstream Core Decoupling & Zero-Mutation `-Pbrand=<App>` Overlays

- **Status**: Accepted *(supersedes [ADR-0001](0001-single-branch-white-label-template.md); implemented in Epic 3 / T14–T17)*
- **Date**: 2026-12-31
- **Related Docs**: [`docs/HISTORY_AND_DIVERGENCE.md`](../HISTORY_AND_DIVERGENCE.md), [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](../MODERNIZATION_AND_DECOUPLING_ROADMAP.md)

## Context and Problem Statement

Upstream [`geometer/FBReader-Android-2`](https://github.com/geometer/FBReader-Android-2) was abandoned in June 2017 at `v2.6.15` (`maxSdkVersion="10"`, AGP 1.3, Gradle 2.5, 32-bit `stlport_static` NDK) when FBReader 2.7+ became closed-source. Over 9 years, this fork solved modern Gradle 9 / AGP 9 / NDK 31 builds, 64-bit 16 KB page-aligned native libraries, Android 12–16+ security rules, WAL SQLite data preservation, and app-private storage.

We now have two strategic goals that must coexist cleanly in one repository:
1. **Clean Open-Source `FBReader-Android-2` Alternative on `main`**: Brand-neutral package/class names (`org.geometerplus.zlibrary.ui.android`, `FBReader.java`), system locale by default (supporting all 30+ languages), SAF external book opening, and zero `aplicatii.romanesti` / `molitfelnic` / `Biblioteca Ortodoxa` hardcodings.
2. **100% Backwards-Compatible White-Label Builds for All 13+ Play Store Apps**: Must build every existing app (`Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, ..., plus special legacy `BibliotecaOrtodoxa_bibliotecaortodoxa`) from `molitfelnic_to_any_app_res/<App>/` **without breaking existing users' `applicationId`, pinned homescreen launcher shortcuts (`ComponentName`), `ContentProvider` authorities, intent actions, or SQLite databases**.

Forensic investigation revealed that **all 5 `git mv` paths and ~186 `perl`-mutated files in `molitfelnic_to_any_app.sh` are historical artifacts** from pre-AGP `<manifest package="...">` coupling and a 2018 global regex pass — none of them require mutating Java source files under AGP 9.5.3!

## Considered Options

1. **Keep `molitfelnic_to_any_app.sh` `perl` + `git mv` mutations, just inverting tokens from `FBReader` -> `Molitfelnic`**:
   - *Pros*: Familiar bash script mechanics.
   - *Cons*: Still mutates ~180 tracked files in-place, requires `git reset --hard`, risks regex corruption of string literals/comments, and forces recompiling Java across every variant.
2. **Gradle Product Flavors (`flavorDimensions += ['brand', 'abi']`, 14 flavors)**:
   - *Pros*: Native Android Studio Build Variants dropdown.
   - *Cons*: Multiplies variants (`14 × 2 = 28`), duplicates NDK `.cxx/` metadata 14×, slows IDE Gradle sync, and complicates cross-module `:api` constants (`FBReaderIntents`).
3. **Clean Brand-Neutral Core + `-Pbrand=<App>` Gradle Property Overlay (`build/generated/whitelabel/<App>/`) + Manifest Merger `<activity-alias>`**:
   - *Pros*: `main` is 100% pure OSS `FBReader-Android-2` (`./gradlew :app:assembleFatDebug` works out of the box with 2 fast variants and zero external `~/Books/` dependency); `-Pbrand=Liturghier` stages icons, EPUBs, `resValue`s, and `<activity-alias>` under `build/generated/` with **zero tracked file edits** and **reuses compiled C++ `.so` binaries across all 13 apps**.
   - *Chosen.*

## Decision Outcome

### 1. Brand-Neutral Java & Package Structure on `main`
- Unify `:app` compile `namespace = 'org.geometerplus.zlibrary.ui.android'` across all builds (compile `namespace` is completely decoupled from Play Store `applicationId`).
- Restore the 28 ZLibrary Android classes in `:app` and `:common` to `org.geometerplus.zlibrary.ui.android.*`.
- Restore `FBReaderMolitfelnic` -> `org.geometerplus.android.fbreader.FBReader` and `FBReaderApplicationMolitfelnic` -> `FBReaderApplication`.
- Move `org.nicolae.search_molitfelnic.*` -> `org.geometerplus.android.fbreader.search.{BookSearchHintProvider,LocalLibrarySearchActivity}`, building `BookSearchHintProvider`'s `UriMatcher` dynamically in `attachInfo(Context, ProviderInfo)` from `info.authority`.
- Consolidate all intent action strings through `FBReaderIntents.ACTION_PREFIX` (backed by `:api` `BuildConfig`).

### 2. Declarative Feature & Brand Configuration (`res/values/brand_config.xml`)
All behavioral differences between Clean OSS Core and white-label apps are controlled via resource values (`brand_config.xml`, overridden by `-Pbrand=<App>` `resValue`s):
- `first_bundled_book_path` (`""` on OSS Core -> falls back to localized `getHelpFile()`; replaces `//getFirstFileBookReplaceTOKEN`)
- `forced_locale` (`""` on OSS Core -> uses Android system locale; `"ro_RO"` on Romanian Orthodox apps)
- `crash_report_email`, `about_website_url`, `default_finger_scrolling` (`"byTapAndFlick"` vs `"byFlick"`), `enable_immersive_sticky`, `enable_network_library`, `enable_clutter_free_menu`, `enable_tips`, `enable_external_file_intents`.

### 3. Preserving All 13 Play Store External Contracts via `-Pbrand=<App>` & `<activity-alias>`

| Property | Clean OSS Core (no `-Pbrand`) | `-Pbrand=BibliotecaOrtodoxa_bibliotecaortodoxa` | `-Pbrand=<StandardApp>` (`Molitfelnic`, `Liturghier`, +10) |
| :--- | :--- | :--- | :--- |
| `applicationId` | `org.fbreader.open` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti` | `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti_<small>` |
| `MAIN`/`LAUNCHER` Component | `...fbreader.FBReader` (direct) | `...fbreader.FBReader` (direct — no alias collision!) | `<activity-alias android:name="...fbreader.FBReader<Camel>" android:targetActivity="...fbreader.FBReader"/>` |
| `searchAuthority` | `org.fbreader.open.BookSearchHintProvider` | `org.nicolae.test.BookSearchHintProvider` | `org.nicolae.search_<small>.BookSearchHintProvider` |
| `actionPrefix` | `android.fbreader.action` | `android.fbreader.action` | `android.mfbreader<small>.action` |

- **Untouched Working Tree Staging**: A Gradle task `prepareBrandAssetsAndRes` stages `drawable-*dpi/*.png` and `epubs.list` books (preserving `cksum` verification against `~/Books_with_HowTO/` and all 3 copy modes: flattened single file, named subfolder, and `.` full tree) into `build/generated/whitelabel/<App>/`.
- **Next-Gen Release Wrapper (`scripts/whitelabel_build.sh`)**: Replaces `molitfelnic_to_any_app.sh` + `dockerbuild.sh` working-tree mutations with clean `gradlew -Pbrand=<App> assembleFatRelease bundleFatRelease`.

## Consequences

- **Positive**:
  - The repository immediately becomes a genuine, clean, community-ready open-source `FBReader-Android-2` successor on `main`.
  - Eliminates `git reset --hard`, 186-file `perl` mutations, and `git mv` hacks while reusing NDK builds across all 13 apps.
  - Preserves 100% of Play Store `applicationId`s, homescreen shortcuts, search authorities, and `books.db` user data.
- **Migration Safeguard**:
  - Before uploading the first `-Pbrand`-built AAB to Google Play, [ADR-0009](0009-automated-verification-and-contract-testing.md) requires passing an automated `apkanalyzer manifest print` diff and `adb install -r` homescreen-shortcut upgrade test against the current production APKs.
