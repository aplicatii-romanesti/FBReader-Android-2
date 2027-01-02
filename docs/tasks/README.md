# Master Task Execution Board & Agent Orchestration Guide (`T01`–`T27`)

This directory contains **27 self-contained, priority-ordered, agent-executable Task Specifications** covering **100% of the 73 granular findings** cataloged in [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) across **Epics 0 through 6** ([`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](../MODERNIZATION_AND_DECOUPLING_ROADMAP.md)).

Every task:
1. Explains its **exact role in its Epic and the overarching project** (Android 16+ / `minSdk = 36` modernization + Clean Open-Source `FBReader-Android-2` core + zero-mutation white-label engine for 13 Google Play apps).
2. Enforces **mandatory per-task automated testing**: **`T01` builds the JUnit/Robolectric/AndroidTest + Binary Contract test harness first**, and **every subsequent task `T02`–`T23` writes new regression tests and executes the full cumulative test gate** before closing.
3. Syncs 1-to-1 to **GitHub Milestones, Epic Umbrella Issues, and Task Issues** via [`scripts/github/sync_github_issues.sh`](../../scripts/github/sync_github_issues.sh).

---

## 1. Execution Dependency Graph & Parallelization Waves

Tasks within the same wave that touch disjoint files/modules can be executed **in parallel by separate subagents** (using isolated git branches/worktrees), while respecting `Blocked By` gates:

```mermaid
flowchart TD
    subgraph Wave1["Wave 1: P0 Test Harness & Hygiene Foundation (Epic 0)"]
        T01["T01 [P0]: Test Harness & Binary Contract Verifier"]
        T02["T02 [P0]: .gitignore, Manifest & Build Hygiene"]
        T03["T03 [P0]: SDK 36 Floor & 64-Bit-Only ABIs"]
        T04["T04 [P0]: Fix Release Orchestration Scripts"]
        T01 --> T02
        T01 --> T03
        T01 --> T04
    end

    subgraph Wave2["Wave 2: P0 Android 16+ (SDK 36+) Crash & Compliance Fixes (Epic 1)"]
        T05["T05 [P0]: Fix Share Book FileUriExposedException (FileProvider)"]
        T06["T06 [P0]: Harden Manifest, Ghost Services & Broadcast Scoping"]
        T07["T07 [P0]: Implement SDK 36+ Predictive Back"]
        T08["T08 [P0]: Implement Edge-to-Edge & DisplayCutout Insets"]
    end

    subgraph Wave3["Wave 3: P1 Native C++/JNI Hardening & R8 Shrinking (Epic 2)"]
        T09["T09 [P1]: Upgrade expat-2.0.1 -> libexpat 2.6.4+ & DTD Guard"]
        T10["T10 [P1]: Harden OleStorage, HuffDecompressor & LineBreaker"]
        T11["T11 [P1]: JNI UTF-16 Strings, ExceptionCheck & GlobalRefs"]
        T12["T12 [P1]: Retire libDeflatingDecompressor-v3.so (Inflater)"]
        T13["T13 [P1]: Sync proguard.cfg with AndroidUtil.cpp & Enable R8"]
        T09 --> T13
        T10 --> T13
        T11 --> T13
        T12 --> T13
    end

    subgraph Wave4["Wave 4: P1 Clean OSS Core & Zero-Mutation -Pbrand Engine (Epic 3)"]
        T14["T14 [P1]: Declarative brand_config.xml & Dynamic Authority"]
        T15["T15 [P1]: Restore Clean Upstream Packages & FBReader.java"]
        T16["T16 [P1]: -Pbrand=<App> Overlay, <activity-alias> & whitelabel_build.sh"]
        T17["T17 [P1]: Zero-Permission SAF External Book Import"]
        T14 --> T15 --> T16 --> T17
    end

    subgraph Wave5["Wave 5: P1/P2 Process Consolidation & Adaptive Canvas (Epic 4)"]
        T18["T18 [P1]: Consolidate 8 Processes -> 1 + :crash & Sync Config"]
        T19["T19 [P1]: Foldable WindowMetrics, ARGB_8888 & Reader Toolbar"]
        T18 --> T19
    end

    subgraph Wave6["Wave 6: P2/P3 Dead-Code Pruning, UI Framework & UX Polish (Epic 5)"]
        T20["T20 [P2]: Prune Dead Network/HTTPD/FileChooser/DragSort & JARs"]
        T21["T21 [P2]: Migrate PreferenceFragment, RecyclerView, ViewPager2, Snackbar"]
        T22["T22 [P3]: RootTree Folder Top, Direct Book Tap & System Dark Mode"]
        T23["T23 [P2]: Remove Legacy Hardware (DeviceType/Nook/Yota/Trackball/Ant)"]
        T20 --> T21 --> T22
        T20 --> T23
    end

    subgraph Wave7["Wave 7 (Parallelizable Now): P1/P2 Zero-Bloat Observability, Symbols & Crash Diagnostics (Epic 6)"]
        T24["T24 [P1]: FULL Native Debug Symbols, Prune 32-bit .sym & Archive mapping.txt"]
        T25["T25 [P1]: Zero-Overhead ZLLogger & JniEnvelope Fast-Path"]
        T26["T26 [P1]: Harden Crash Reporting, App Handler & ApplicationExitInfo"]
        T27["T27 [P2]: Fix Silent Catches & Unstructured Core Logging"]
    end

    T02 --> T09
    T02 --> T25
    T03 --> T05 & T06 & T07 & T08 & T24 & T25 & T26 & T27
    T06 --> T07 & T08
    T07 & T08 & T13 --> T14
    T16 --> T18
    T19 --> T20
```

---

## 2. Priority-Ordered Master Task Backlog (`T01`–`T27`)

| Order | Task | Priority | Epic | Regime | Findings Resolved | Blocked By | Status | GitHub Issue |
| :---: | :--- | :---: | :---: | :---: | :--- | :--- | :---: | :---: |
| 1 | [`T01-test-harness-and-contract-verifier.md`](T01-test-harness-and-contract-verifier.md) | **P0** | Epic 0 | `molitfelnic` | `F-TST-01`, `F-TST-02` | — | `DONE` | [#6](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/6) |
| 2 | [`T02-gitignore-manifest-and-build-hygiene.md`](T02-gitignore-manifest-and-build-hygiene.md) | **P0** | Epic 0 | `molitfelnic` | `F-BLD-01`, `F-BLD-04`, `F-BLD-05`, `F-MAN-02`, `F-MAN-03`, `F-3RD-02` | `T01` | `DONE` | [#7](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/7) |
| 3 | [`T03-sdk36-baseline-and-64bit-abis.md`](T03-sdk36-baseline-and-64bit-abis.md) | **P0** | Epic 0 | `molitfelnic` | `F-BLD-02`, `F-NAT-01` | `T01` | `DONE` | [#8](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/8) |
| 4 | [`T04-fix-release-orchestration-scripts.md`](T04-fix-release-orchestration-scripts.md) | **P0** | Epic 0 | `molitfelnic` | `F-SCR-01`, `F-SCR-02`, `F-SCR-03` | `T01` | `DONE` | [#9](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/9) |
| 5 | [`T05-share-book-fileprovider-fix.md`](T05-share-book-fileprovider-fix.md) | **P0** | Epic 1 | `molitfelnic` | `F-SDK-03` | `T01`, `T03` | `DONE` | [#10](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/10) |
| 6 | [`T06-ipc-manifest-and-ghost-service-hardening.md`](T06-ipc-manifest-and-ghost-service-hardening.md) | **P0** | Epic 1 | `molitfelnic` | `F-MAN-01`, `F-MAN-04`, `F-IPC-01`, `F-IPC-02`, `F-IPC-03` | `T01`, `T03` | `DONE` | [#11](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/11) |
| 7 | [`T07-sdk36-predictive-back-navigation.md`](T07-sdk36-predictive-back-navigation.md) | **P0** | Epic 1 | `molitfelnic` | `F-SDK-01` | `T06` | `DONE` | [#12](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/12) |
| 8 | [`T08-sdk36-edge-to-edge-and-cutout-insets.md`](T08-sdk36-edge-to-edge-and-cutout-insets.md) | **P0** | Epic 1 | `molitfelnic` | `F-SDK-02`, `F-SDK-06`, `F-3RD-03` | `T06`, `T07` | `DONE` | [#13](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/13) |
| 9 | [`T09-upgrade-libexpat-and-xml-security.md`](T09-upgrade-libexpat-and-xml-security.md) | **P1** | Epic 2 | `molitfelnic` | `F-NAT-02` | `T02`, `T03` | `DONE` | [#14](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/14) |
| 10 | [`T10-harden-cpp-parsers-and-compiler-flags.md`](T10-harden-cpp-parsers-and-compiler-flags.md) | **P1** | Epic 2 | `molitfelnic` | `F-NAT-03`, `F-NAT-04`, `F-NAT-05`, `F-NAT-08` | `T02`, `T03` | `DONE` | [#15](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/15) |
| 11 | [`T11-jni-utf16-strings-and-ref-lifecycle.md`](T11-jni-utf16-strings-and-ref-lifecycle.md) | **P1** | Epic 2 | `molitfelnic` | `F-NAT-07` | `T02`, `T03` | `DONE` | [#16](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/16) |
| 12 | [`T12-retire-deflating-decompressor-jni.md`](T12-retire-deflating-decompressor-jni.md) | **P1** | Epic 2 | `molitfelnic` | `F-NAT-06` | `T01`, `T03` | `DONE` | [#17](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/17) |
| 13 | [`T13-fix-proguard-jni-rules-and-enable-r8.md`](T13-fix-proguard-jni-rules-and-enable-r8.md) | **P1** | Epic 2 | `molitfelnic` | `F-BLD-03` | `T09`, `T10`, `T11`, `T12` | `DONE` | [#18](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/18) |
| 14 | [`T14-declarative-brand-config-and-dynamic-authority.md`](T14-declarative-brand-config-and-dynamic-authority.md) | **P1** | Epic 3 | Transition | `F-WL-03`, `F-WL-04`, `F-WL-05`, `F-WL-06` | `T08`, `T13` | `DONE` | [#19](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/19) |
| 15 | [`T15-restore-clean-upstream-packages-and-classes.md`](T15-restore-clean-upstream-packages-and-classes.md) | **P1** | Epic 3 | Clean Core | `F-WL-01`, `F-WL-02` | `T14` | `DONE` | [#20](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/20) |
| 16 | [`T16-zero-mutation-pbrand-overlay-engine.md`](T16-zero-mutation-pbrand-overlay-engine.md) | **P1** | Epic 3 | Clean Core + `-Pbrand` | `F-WL-02`, `F-WL-07`, `F-SCR-04`, `F-SCR-05` | `T15` | `DONE` | [#21](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/21) |
| 17 | [`T17-saf-external-book-import.md`](T17-saf-external-book-import.md) | **P1** | Epic 3 | Clean Core + `-Pbrand` | `F-SDK-07` | `T05`, `T16` | `DONE` | [#22](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/22) |
| 18 | [`T18-consolidate-multiprocess-and-sync-config.md`](T18-consolidate-multiprocess-and-sync-config.md) | **P1** | Epic 4 | Clean Core + `-Pbrand` | `F-IPC-04`, `F-IPC-05`, `F-IPC-06` | `T16` | `DONE` | [#23](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/23) |
| 19 | [`T19-adaptive-windowmetrics-and-reader-toolbar.md`](T19-adaptive-windowmetrics-and-reader-toolbar.md) | **P1** | Epic 4 | Clean Core + `-Pbrand` | `F-SDK-04`, `F-SDK-05` | `T08`, `T18` | `DONE` | [#24](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/24) |
| 20 | [`T20-prune-dead-subsystems-jars-and-legacy-shims.md`](T20-prune-dead-subsystems-jars-and-legacy-shims.md) | **P2** | Epic 5 | Clean Core + `-Pbrand` | `F-DEAD-01..04`, `F-3RD-01`, `F-3RD-04`, `F-BLD-06` | `T17`, `T19` | `DONE` | [#25](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/25) |
| 21 | [`T21-modernize-deprecated-ui-components.md`](T21-modernize-deprecated-ui-components.md) | **P2** | Epic 5 | Clean Core + `-Pbrand` | `F-UI-01..05`, `F-3RD-02`, `F-3RD-03` | `T20` | `DONE` | [#26](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/26) |
| 22 | [`T22-reader-and-library-ux-enhancements.md`](T22-reader-and-library-ux-enhancements.md) | **P3** | Epic 5 | Clean Core + `-Pbrand` | `F-UX-01`, `F-UX-02`, `F-UX-03`, `F-UX-04` | `T21` | `DONE` | [#27](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/27) |
| 23 | [`T23-remove-legacy-hardware-and-ant-remnants.md`](T23-remove-legacy-hardware-and-ant-remnants.md) | **P2** | Epic 5 | Clean Core + `-Pbrand` | `F-HW-01..06` | `T20` | `DONE` | [#34](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/34) |
| 24 | [`T24-full-native-debug-symbols-and-symbol-hygiene.md`](T24-full-native-debug-symbols-and-symbol-hygiene.md) | **P1** | Epic 6 | Clean Core + `-Pbrand` | `F-OBS-01` | `T01`, `T03` | `DONE` | [#35](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/35) |
| 25 | [`T25-zero-overhead-native-logging-fastpath.md`](T25-zero-overhead-native-logging-fastpath.md) | **P1** | Epic 6 | Clean Core + `-Pbrand` | `F-OBS-02` | `T02`, `T03` | `DONE` | [#36](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/36) |
| 26 | [`T26-harden-crash-reporting-and-diagnostics.md`](T26-harden-crash-reporting-and-diagnostics.md) | **P1** | Epic 6 | Clean Core + `-Pbrand` | `F-OBS-03`, `F-OBS-05` | `T01`, `T03` | `DONE` | [#37](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/37) |
| 27 | [`T27-fix-silent-catches-and-unstructured-logs.md`](T27-fix-silent-catches-and-unstructured-logs.md) | **P2** | Epic 6 | Clean Core + `-Pbrand` | `F-OBS-04` | `T01`, `T03` | `DONE` | [#38](https://github.com/aplicatii-romanesti/FBReader-Android-2/issues/38) |

---

## 3. Syncing Tasks to GitHub Issues & Milestones

Once authenticated with GitHub CLI (`gh auth login`), run:

```bash
# Preview labels, 7 Epic Milestones, 7 Epic Tracking Issues, and 27 Task Issues without network writes:
bash scripts/github/sync_github_issues.sh --dry-run

# Create/sync all labels, milestones, and issues on aplicatii-romanesti/FBReader-Android-2 (idempotent):
bash scripts/github/sync_github_issues.sh
```

The script automatically enables GitHub Issues on the fork if disabled (`gh repo edit --enable-issues`), skips already-created `[T<NN>]` issues so re-runs never duplicate tickets, and writes issue URLs back into `docs/tasks/.github_issue_map.json`.

---

## 4. Standard Prompt Template for Spawning Implementation Agents

When spawning an agent (or starting a new IDE session) for task `T<NN>`, pass this exact prompt structure:

```text
Execute Task T<NN> defined in docs/tasks/T<NN>-<slug>.md.

1. Read AGENTS.md, docs/tasks/T<NN>-<slug>.md, and every ADR / Finding / Skill linked in Section 2 of the task spec.
2. Strictly obey NEVER reading local.properties* or *.keystore / *.jks files, and obey the White-Label Regime stated in the task spec.
3. Implement all code/build changes specified in Section 3 with minimal, surgical diffs matching project conventions.
4. Write all new automated tests specified in Section 4, run IDE inspections (`analyze_file`), execute the full test & verification gate (`./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug` + contract/instrumented tests specified), and fix any failures before finishing.
5. Update the task's status to `DONE` in docs/tasks/T<NN>-<slug>.md and docs/tasks/README.md.
6. After committing and pushing, ALWAYS close the corresponding GitHub Task issue (and umbrella `[EPIC-<N>]` issue + GitHub Milestone when the epic finishes) with a structured closing comment containing:
   - Exact full & short closing commit SHA (e.g., `99c5698d02a9765f6b9337a60042cab05e1b97c7` / `99c5698d0`)
   - Concrete implementation details (files, classes, build/manifest/ADR updates)
   - Verification results (unit tests, connected device/emulator tests, lint, R8, binary contracts)
   - Sync `docs/tasks/.github_issue_map.json` to reflect closed states.
```
