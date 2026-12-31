# ADR-0001: Single-Branch White-Label Source-Mutation Pipeline (`molitfelnic`)

- **Status**: Accepted *(currently active in production; targeted to be superseded by [ADR-0006](0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md))*
- **Date**: 2019-06-22 (generalized 2019-09-13; unified 2025-08-19)
- **Related Commits**: `bdb1174f7`, `928758a16`, `c917b00bb`, `e33a1d9d9`, `cc59d367b`, `09a823e9c`, `164e24cef`, `201029974`
- **Related Docs**: [`scripts/molitfelnic_to_any_app.sh`](../../scripts/molitfelnic_to_any_app.sh), [`scripts/dockerbuild.sh`](../../scripts/dockerbuild.sh), [`.agents/skills/white-label-app-build/SKILL.md`](../../.agents/skills/white-label-app-build/SKILL.md)

## Context and Problem Statement

Starting from a single Romanian Orthodox reader app (`Biblioteca Ortodoxa` / `Acatiste Rugaciuni Biblia Ortodoxa`, package `org.geometerplus.zlibrary.ui.android.aplicatii.romanesti`), `aplicatii.romanesti` needed to publish **13+ standalone Google Play apps** (`Molitfelnic`, `Liturghier`, `BibliaOrtodoxa`, `Pidalion`, `Sinaxar`, `Triodul`, `Mineiele`, `VietileSfintilor`, `Apostolul`, `Evanghelia`, `ColindeUraturiPlugusor`, `BibliotecaOrtodoxa`, and the legacy flagship `BibliotecaOrtodoxa_bibliotecaortodoxa`) from the same reader engine, each bundling different EPUB files, launcher icons, app titles, and default first-opened books.

For users to install multiple apps from the suite simultaneously on the same phone without Android `INSTALL_FAILED_CONFLICTING_PROVIDER` errors or cross-app implicit Intent hijacking, each app required:
1. A unique `applicationId`.
2. A unique `ContentProvider` authority (`BookSearchHintProvider`).
3. Distinct implicit Intent action namespaces (`android.mfbreader<app>.action.*`).

Between 2019 and July 2025, two long-lived branches were maintained:
- `bibliotecaortodoxa` (legacy `aplicatii.romanesti` package without suffix), merged periodically into `molitfelnic`.
- `molitfelnic` (template branch with `_molitfelnic` / `Molitfelnic` tokens).

On `2025-07-21`, an accidental reverse merge (`cc59d367b`, merging `molitfelnic` into `bibliotecaortodoxa`) overwrote `bibliotecaortodoxa`'s Play Store package identifiers, demonstrating the fragility of maintaining parallel divergent branches.

## Considered Options

1. **Maintain one git branch per app (13+ branches)**: Rejected due to massive merge conflict overhead on every Android SDK/Gradle upgrade.
2. **Dual-branch (`bibliotecaortodoxa` + `molitfelnic`)**: Used 2019–2025; rejected after the July 2025 reverse-merge incident (`cc59d367b`).
3. **Single canonical `molitfelnic` branch + scripted source transformation (`molitfelnic_to_any_app.sh`) + containerized Docker builds (`dockerbuild.sh`)**: Chosen in August 2025 (`09a823e9c`..`164e24cef`).

## Decision Outcome

`molitfelnic` became the **sole active development and release branch** (`origin/bibliotecaortodoxa` was formally deprecated in `164e24cef` on `2025-08-19`).

1. **Per-App Metadata Repository**: All per-app assets live in `molitfelnic_to_any_app_res/<App>/` (`name.metadata`, `epubs.list`, `epub_first_internal_path.list`, `drawable-*dpi/fbreader.png`).
2. **Build-Time Working-Tree Mutation (`scripts/molitfelnic_to_any_app.sh`)**:
   - In a clean release clone (`~/FBReader-Android-2`, never `-dev`), `build_all_molitfelnic_based.sh` runs `git reset --hard HEAD` before each app.
   - Copies icons and EPUBs (from `~/Books/`, verifying `cksum` against `~/Books_with_HowTO/`).
   - Executes `perl` global substitutions across `*.java`, `*.xml`, `*.gradle`, `*.properties` (`molitfelnic` -> `${NEWAPP_SMALL}`, `Molitfelnic` -> `${NEWAPP_CAMEL}`, plus a dedicated special-case block for `BibliotecaOrtodoxa_bibliotecaortodoxa` restoring `aplicatii.romanesti`, `org.nicolae.test`, `android.fbreader.action`, and `FBReader`).
   - Patches `BookUtil.getFirstFile()` via `//getFirstFileBookReplaceTOKEN`.
   - Executes `git mv` on 5 template directories/files.
3. **Containerized Dual-Keystore Release Builds (`scripts/dockerbuild.sh`)**:
   - Runs `./gradlew assembleRelease` (signed with `local.properties.docker` / release keystore) and `./gradlew bundleRelease` (signed with `local.properties.docker.upload.aab` / Play Store upload key) inside `mingc/android-build-box:1.29.0` with host `~/Android/Sdk` mounted to `/opt/android-sdk/`.

## Consequences

- **Positive**:
  - Eliminated multi-branch drift; all 13+ apps build reproducibly from a single commit on `molitfelnic`.
  - Preserved Play Store upgrade compatibility for the legacy `BibliotecaOrtodoxa_bibliotecaortodoxa` flagship alongside newer apps.
- **Negative / Technical Debt (Why ADR-0006 Supersedes This)**:
  - Tracked source code on the default branch is polluted with `Molitfelnic` / `romanesti_molitfelnic` identifiers across ~180 files, preventing the repository from serving directly as a clean brand-neutral upstream `FBReader-Android-2` replacement.
  - Relies on `git reset --hard HEAD` and fragile `perl` regexes (which historically mutated copyright headers like `FBReaderMolitfelnic.ORG`).
  - Forces 13 sequential full Gradle/packaging passes over a mutated working tree.
