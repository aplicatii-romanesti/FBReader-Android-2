# Master Audit Findings Catalog (`FBReader-Android-2`, SDK 36+ & Clean-Core Audit)

**Audit Baseline**: Commit `844db9585` (`molitfelnic` branch, `VERSION = 2.6.72`, AGP `9.5.3`, Gradle `9.9.4`, NDK `31.0.16996043`)
**Target Baseline**: Android 16+ (`minSdk = 36+`, 64-bit `arm64-v8a` / `x86_64`), Zero-Mutation Clean OSS Core + 13 White-Label Play Store Apps

This document is the **complete, unabridged technical record of all 73 granular findings** uncovered across the project's Java/Android SDK 36+ layer, `AndroidManifest.xml` & IPC security layer, 8-process architecture, C++/NDK/JNI parsers, Gradle/R8/release scripts, third-party modules, white-label coupling, legacy OEM hardware remnants ([`docs/LEGACY_HARDWARE_AUDIT.md`](LEGACY_HARDWARE_AUDIT.md)), and zero-bloat observability/symbols/crash-reporting audit (2027-01-02).

Every finding has a stable ID (`F-<DOMAIN>-<NN>`) mapped **1-to-1** to an atomic implementation task in [`docs/tasks/`](tasks/README.md), an Epic in [`docs/MODERNIZATION_AND_DECOUPLING_ROADMAP.md`](MODERNIZATION_AND_DECOUPLING_ROADMAP.md), and an Architecture Decision Record in [`docs/adr/`](adr/README.md).

---

## Summary Matrix (All 73 Findings -> Tasks & Epics)

| Finding ID | Severity | Domain | Short Title | Epic | Implementing Task |
| :--- | :---: | :--- | :--- | :---: | :--- |
| [`F-TST-01`](#f-tst-01-zero-unit-or-instrumented-tests-across-all-11-modules) | **P0** | Testing | Zero unit or instrumented tests across all 11 modules | Epic 0 | [`T01`](tasks/T01-test-harness-and-contract-verifier.md) |
| [`F-TST-02`](#f-tst-02-no-automated-play-store-binary-contract-gate-for-13-apps) | **P0** | Testing | No automated Play Store binary contract gate (`applicationId`, launcher FQN, 16 KB ELF, permissions) | Epic 0 | [`T01`](tasks/T01-test-harness-and-contract-verifier.md) |
| [`F-BLD-01`](#f-bld-01-gitignore-silently-hides-new-files-in-fbreadertext-formats) | **P0** | Build / Git | `.gitignore` (`line 32`) silently ignores newly created files in `fbreader/text-formats/` | Epic 0 | [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md) |
| [`F-BLD-04`](#f-bld-04-orphaned-json-simple-jar-on-disk) | P2 | Build | Orphaned unreferenced `fbreader/common/libs/json-simple-1.1.1.jar` on disk | Epic 0 | [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md) |
| [`F-BLD-05`](#f-bld-05-bogus-aidl-configs-and-obsolete-multidex-flag) | P2 | Build | Bogus `aidl` sourceSets on non-AIDL modules (`:common`, `:resources`, `:text-formats`) & obsolete `multiDexEnabled` | Epic 0 | [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md) |
| [`F-MAN-02`](#f-man-02-legacy-package-attributes-in-third-party-manifests) | P1 | Manifest | Legacy `package="..."` attributes remain in `AmbilWarna` and `android-filechooser` manifests under AGP 9 | Epic 0 | [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md) |
| [`F-MAN-03`](#f-man-03-invalid-launchmodesingletask-on-service-elements) | P2 | Manifest | Invalid `android:launchMode="singleTask"` declared on 3 `<service>` tags (`ApiService`, `LibraryService`, `ConfigService`) | Epic 0 | [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md) |
| [`F-3RD-02`](#f-3rd-02-ambilwarna-unused-removed-floatmath-import-and-ui-debt) | P1 | 3rd-Party | `AmbilWarnaPrefWidgetView.java:8` retains `import android.util.FloatMath;` (methods removed in API 23) | Epic 0 / 5 | [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md), [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-BLD-02`](#f-bld-02-beta-test-sdk-constants-left-in-root-buildgradle) | **P0** | Build / SDK | Root `build.gradle` holds beta test values (`minSdk=37`, `targetSdk=37`, `compileSdk=38-beta2`) instead of release `minSdk=36` baseline | Epic 0 | [`T03`](tasks/T03-sdk36-baseline-and-64bit-abis.md) |
| [`F-NAT-01`](#f-nat-01-dead-32-bit-abis-bloat-apk-by-408-mib-and-double-ndk-build-time) | **P0** | Native / Build | Dead 32-bit ABIs (`armeabi-v7a`, `x86`) bloat fat APK by `4.08 MiB` (`43.6%`) and double NDK compile time on `minSdk >= 36` *(16 KB alignment verified PASS)* | Epic 0 | [`T03`](tasks/T03-sdk36-baseline-and-64bit-abis.md) |
| [`F-SCR-01`](#f-scr-01-duplicate-molitfelnic-build-in-batch-orchestrator) | P1 | Scripts | `build_all_molitfelnic_based.sh:7` builds `Molitfelnic` twice when invoked with no arguments | Epic 0 | [`T04`](tasks/T04-fix-release-orchestration-scripts.md) |
| [`F-SCR-02`](#f-scr-02-inverted-apk-and-aab-cli-switch-in-dockerbuildsh) | P1 | Scripts | `dockerbuild.sh:24-29` maps `apk -> aab` and `aab -> apk` (inverted `case` branches) | Epic 0 | [`T04`](tasks/T04-fix-release-orchestration-scripts.md) |
| [`F-SCR-03`](#f-scr-03-dirty-tree-git-pull-hazard-in-dockerbuildsh) | P1 | Scripts | `dockerbuild.sh:43-48` runs `git pull` *after* `molitfelnic_to_any_app.sh` dirties 186 tracked files | Epic 0 | [`T04`](tasks/T04-fix-release-orchestration-scripts.md) |
| [`F-SDK-03`](#f-sdk-03-fileuriexposedexception-crash-on-share-book) | **P0** | SDK 36+ / Crash | Tapping `"Share book"` calls `FBUtil.shareBook()` with `Uri.fromFile()`, immediately crashing with `FileUriExposedException` | Epic 1 | [`T05`](tasks/T05-share-book-fileprovider-fix.md) |
| [`F-MAN-01`](#f-man-01-unused-post_notifications-dangerous-permission) | **P0** | Manifest / Policy | `AndroidManifest.xml:15` requests unused `android.permission.POST_NOTIFICATIONS` (violates zero-permission posture) | Epic 1 | [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) |
| [`F-MAN-04`](#f-man-04-exported-fbreader-action-scheme-allows-external-action-execution) | **P0** | Security | Exported launcher activity exposes `<data android:scheme="fbreader-action"/>` allowing any app to trigger internal `ActionCode`s | Epic 1 | [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) |
| [`F-IPC-01`](#f-ipc-01-live-bindservice-and-startservice-calls-to-commented-out-ghost-services) | **P0** | IPC / Lifecycle | `FBReaderMolitfelnic` and `LibraryService` call `bindService(DataService)` and `startService(SyncService)` on every launch/resume despite both being commented out in manifest | Epic 1 | [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) |
| [`F-IPC-02`](#f-ipc-02-internal-sync-receiver-registered-with-receiver_exported) | **P0** | Security / IPC | `FBReaderMolitfelnic.java:626` registers internal `mySyncUpdateReceiver` with `Context.RECEIVER_EXPORTED` | Epic 1 | [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) |
| [`F-IPC-03`](#f-ipc-03-unscoped-global-implicit-broadcasts-in-sqliteconfig-and-apiserver) | **P0** | Security / IPC | `SQLiteConfig.java:165` and `ApiServerImplementation.java:43` broadcast internal events globally without `.setPackage(DEFAULT_PACKAGE)` | Epic 1 | [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) |
| [`F-SDK-01`](#f-sdk-01-predictive-back-breaks-library-subfolders-and-reader-back-actions) | **P0** | SDK 36+ / Nav | Android 16 (`targetSdk >= 36`) suppresses `KEYCODE_BACK` & `onBackPressed()`, breaking `LibraryActivity` folder Up-navigation and `FBReader` `jumpBack()` / `CancelMenu` / popup dismissal | Epic 1 | [`T07`](tasks/T07-sdk36-predictive-back-navigation.md) |
| [`F-SDK-02`](#f-sdk-02-mandatory-edge-to-edge-and-display-cutout-overlap-across-all-screens) | **P0** | SDK 36+ / UI | Zero `WindowInsets` / `DisplayCutout` handling; book text renders under camera cutouts, `BookInfo` buttons under nav bar, `Bookmarks` tabs under status bar | Epic 1 | [`T08`](tasks/T08-sdk36-edge-to-edge-and-cutout-insets.md) |
| [`F-SDK-06`](#f-sdk-06-deprecated-system-ui-flags-and-leaking-2500ms-looper-less-handler) | P1 | SDK 36+ / Leak | `FBReaderMolitfelnic` and `ImageViewActivity` use deprecated `SYSTEM_UI_FLAG_*` and leak `Activity` via uncanceled 2500ms `new Handler()` `Runnable` | Epic 1 | [`T08`](tasks/T08-sdk36-edge-to-edge-and-cutout-insets.md) |
| [`F-NAT-02`](#f-nat-02-bundled-2007-expat-201-xml-parser-cves-and-billion-laughs-exposure) | **Critical** | Native Security | Bundled `expat-2.0.1` (June 2007) has `XML_DTD=1` + `XML_UseForeignDTD(TRUE)` with 15+ years of heap/integer overflow CVEs (CVE-2015-1283, CVE-2021-46143, etc.) and Billion Laughs DoS | Epic 2 | [`T09`](tasks/T09-upgrade-libexpat-and-xml-security.md) |
| [`F-NAT-03`](#f-nat-03-olestorage-unvalidated-sector-shift-ub-and-stack-vlas) | **High** | Native Security | `OleStorage.cpp:69-70` shifts `1 << uSectorShift` without bounds validation and allocates 4 stack VLAs `char buffer[mySectorSize]` on `.doc` input | Epic 2 | [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) |
| [`F-NAT-04`](#f-nat-04-huffdecompressor-unsigned-underflows-and-missing-index-checks) | **High** | Native Security | `HuffDecompressor.cpp:63,124,138-145,171` has unsigned underflows and 3 literal `//TODO need index check` dictionary dereferences on `.mobi` input | Epic 2 | [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) |
| [`F-NAT-05`](#f-nat-05-linebreaker-missing-jni-array-bounds-and-nullptr-checks) | **High** | Native / JNI | `LineBreaker.cpp:28-65` writes into `breaks` array without length/`nullptr` validation and copies unmodified `dataArray` back instead of `JNI_ABORT` | Epic 2 | [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) |
| [`F-NAT-08`](#f-nat-08-missing-cpp17-standard-warning-flags-and-hidden-symbol-visibility) | P2 | Native / Build | Native `Android.mk` files lack `-std=c++17 -Wextra -Werror=vla -fvisibility=hidden -Wl,--exclude-libs,ALL` and link unneeded `c++_static` into pure-C `LineBreak` | Epic 2 | [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) |
| [`F-NAT-07`](#f-nat-07-jni-newstringutf-art-abort-missing-exceptioncheck-and-localref-leaks) | **High** | Native / JNI | `AndroidUtil.cpp:265,277` calls `NewStringUTF` on raw book metadata (ART `SIGABRT` on 4-byte UTF-8/emojis); `JniEnvelope` lacks `ExceptionCheck()`; `JavaEncodingConverter` stores raw local refs in heap fields | Epic 2 | [`T11`](tasks/T11-jni-utf16-strings-and-ref-lifecycle.md) |
| [`F-NAT-06`](#f-nat-06-un-mutexed-10-slot-static-z_stream-table-in-deflatingdecompressor) | **High** | Native / Concurrency | `DeflatingDecompressor.cpp:27` mutates `static z_stream* ourStreams[10]` across threads with no mutex and crashes when >10 ZIP streams open | Epic 2 | [`T12`](tasks/T12-retire-deflating-decompressor-jni.md) |
| [`F-BLD-03`](#f-bld-03-r8-broken-by-missing-proguard-path-dontshrink-and-stale-1x-jni-rules) | **High** | Build / R8 | `:app/build.gradle:154` points to non-existent `app/proguard.cfg`; root `proguard.cfg` sets `-dontshrink` and keeps deleted 1.x `BookModelImpl` while missing 7 active `AndroidUtil.cpp` JNI classes/methods | Epic 2 | [`T13`](tasks/T13-fix-proguard-jni-rules-and-enable-r8.md) |
| [`F-WL-03`](#f-wl-03-booksearchhintprovider-static-clinit-urimatcher-authority-coupling) | P1 | White-Label | `BookSearchHintProvider.java:35` builds `sURIMatcher` in static `<clinit>` before dynamic `ProviderInfo.authority` is attached | Epic 3 | [`T14`](tasks/T14-declarative-brand-config-and-dynamic-authority.md) |
| [`F-WL-04`](#f-wl-04-scattered-hardcoded-mfbreadermolitfelnic-intent-action-strings) | P1 | White-Label | 5 Java files outside `FBReaderIntents` hardcode `android.mfbreadermolitfelnic.action.*` literals | Epic 3 | [`T14`](tasks/T14-declarative-brand-config-and-dynamic-authority.md) |
| [`F-WL-05`](#f-wl-05-hardcoded-ro_ro-locale-lock-first-book-token-and-brand-urls) | P1 | White-Label | Forced `ro_RO` in 3 classes, `getFirstFileBookReplaceTOKEN` in `BookUtil`, Romanian strings in `BundledBooksSyncManager`/`searchable.xml`, and `bibliotecaortodoxa.ro` / `aplicatii.romanesti@gmail.com` in code & `en.xml` | Epic 3 | [`T14`](tasks/T14-declarative-brand-config-and-dynamic-authority.md) |
| [`F-WL-06`](#f-wl-06-commented-out-menus-preferences-and-hardcoded-reader-defaults) | P1 | White-Label | Decluttered menus/settings and `byFlick` / `1.5x` font / brightness `75` defaults are hardcoded via comments/edits instead of resource config flags | Epic 3 | [`T14`](tasks/T14-declarative-brand-config-and-dynamic-authority.md) |
| [`F-WL-01`](#f-wl-01-pre-agp-package-pollution-across-180-files-and-5-git-mv-paths) | P1 | White-Label | 28 ZLibrary UI classes, `FBReader`, `FBReaderApplication`, and `:app` `namespace` use `romanesti_molitfelnic` / `Molitfelnic` identifiers across ~180 files (plus 5 accidental regex fossils like `FBReaderMolitfelnic.ORG`) | Epic 3 | [`T15`](tasks/T15-restore-clean-upstream-packages-and-classes.md) |
| [`F-WL-02`](#f-wl-02-launcher-componentname-shortcut-compatibility-trap-across-13-apps) | **P0 (Gate)** | White-Label | Changing exported `FBReader<Camel>` launcher class to `FBReader` without `<activity-alias>` breaks pinned homescreen icons on 12 Play Store apps (while adding alias named `FBReader` on `BibliotecaOrtodoxa_bibliotecaortodoxa` collides with `<activity>`) | Epic 3 | [`T15`](tasks/T15-restore-clean-upstream-packages-and-classes.md), [`T16`](tasks/T16-zero-mutation-pbrand-overlay-engine.md) |
| [`F-WL-07`](#f-wl-07-in-place-186-file-perl-mutation-and-13x-redundant-ndk-rebuilds) | P1 | White-Label | `molitfelnic_to_any_app.sh` mutates 186 tracked files via `perl` + `git mv` and requires `git reset --hard` instead of staging into `build/generated/whitelabel/<App>/` via `-Pbrand=<App>` | Epic 3 | [`T16`](tasks/T16-zero-mutation-pbrand-overlay-engine.md) |
| [`F-SCR-04`](#f-scr-04-epubs-list-backslash-escaping-missing-newlines-and-3-gnu-cp-modes) | P1 | White-Label | `.list` files in `Apostolul`/`Sinaxar` lack trailing newlines, escape spaces with `\ `, and rely on 3 distinct `cp -rfp` staging behaviors (single file flattened, named subfolder, `.` full corpus) | Epic 3 | [`T16`](tasks/T16-zero-mutation-pbrand-overlay-engine.md) |
| [`F-SCR-05`](#f-scr-05-stale-2018-xml-layout-snapshot-and-krita-files-in-variant-res-dirs) | P2 | White-Label | `molitfelnic_to_any_app_res/BibliotecaOrtodoxa_bibliotecaortodoxa/` contains stale 2018 `layout/`/`xml/`/`values/` folders and `Triodul`/`_Template` store `.png.kra` inside `drawable-*dpi/` | Epic 3 | [`T16`](tasks/T16-zero-mutation-pbrand-overlay-engine.md) |
| [`F-SDK-07`](#f-sdk-07-broken-external-epub-opening-under-scoped-storage) | P1 | SDK 36+ / SAF | `FBReader.openBook()` uses `data.getPath()` (fails on `content://` URIs) and Clean Core lacks zero-permission SAF `ACTION_OPEN_DOCUMENT` book import | Epic 3 | [`T17`](tasks/T17-saf-external-book-import.md) |
| [`F-IPC-04`](#f-ipc-04-8-process-dalvik-split-wastes-60-120-mb-ram-and-forks-5-zygote-vms) | P1 | Architecture | Inherited 2011 Android 2.x 8-process split forks 5 ART VMs for basic navigation (`:networkLibrary` hosts *only* `PreferenceActivity`!) | Epic 4 | [`T18`](tasks/T18-consolidate-multiprocess-and-sync-config.md) |
| [`F-IPC-05`](#f-ipc-05-async-configshadow-cold-read-bugs-and-fbreader-self-restart-loop) | P1 | IPC / Bugs | Cold `ConfigShadow` reads return wrong defaults (`ImageViewActivity.java:44`, `RootTree.java:41`) and stale cross-process `SharedPreferences("fbreader.ui")` forces `FBReader` to `finish()` and self-restart (`lines 484-488`) | Epic 4 | [`T18`](tasks/T18-consolidate-multiprocess-and-sync-config.md) |
| [`F-IPC-06`](#f-ipc-06-xml-over-binder-1-mb-limit-and-silently-swallowed-transactiontoolargeexception) | P1 | IPC / Bugs | `SerializerUtil` marshals verbose XML strings over Binder; `BookCollectionShadow.listCall()` (`lines 629-637`) silently catches `TransactionTooLargeException` and returns `emptyList()` | Epic 4 | [`T18`](tasks/T18-consolidate-multiprocess-and-sync-config.md) |
| [`F-SDK-04`](#f-sdk-04-orientation-locks-ignored-on-sw600dp-and-stale-cached-displaymetrics-on-foldables) | P1 | SDK 36+ / Adaptive | SDK 36 ignores `setRequestedOrientation` on `sw >= 600dp`; `ZLAndroidLibrary` caches `ApplicationContext` `DisplayMetrics` forever, breaking foldable unfold & multi-window `TwoColumnView` layout | Epic 4 | [`T19`](tasks/T19-adaptive-windowmetrics-and-reader-toolbar.md) |
| [`F-SDK-05`](#f-sdk-05-triple-systemgc-on-ui-thread-rgb_565-banding-0px-crash-and-gingerbread-options-menu) | P1 | SDK 36+ / Render | `BitmapManagerImpl.setSize()` calls `System.gc()` 3× synchronously on render thread, uses 16-bit `RGB_565` without `w/h > 0` guard, leaks `onDraw` `Canvas` to background thread, and reader relies on fragile `FEATURE_NO_TITLE` + `openOptionsMenu()` | Epic 4 | [`T19`](tasks/T19-adaptive-windowmetrics-and-reader-toolbar.md) |
| [`F-DEAD-01`](#f-dead-01-double-dead-dataservice-and-nanohttpd-205jar) | P2 | Dead Code | `DataService` (`nanohttpd-2.0.5.jar`) only served `<video>` / external cover URLs, is commented out in manifest, and cannot bind sockets without `INTERNET` | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-DEAD-02`](#f-dead-02-unreachable-2012-apache-http-opdslitres-sync-packages-and-jars) | P2 | Dead Code | ~150 Java files in `network/` & `sync/` + `org.apache.http.legacy` + `httpmime-4.2.5.jar` + `json-simple` + `SQLiteCookieDatabase` are unreachable | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-DEAD-03`](#f-dead-03-broken-2012-external-dictionary-sdks-on-api-30) | P2 | Dead Code / SDK | `LingvoIntegration` & `open-dictionary-api` JARs fail on API 30+ (no `<queries>`, `OpenDictionaryActivity` commented out); replaceable by zero-SDK `Intent.ACTION_PROCESS_TEXT` | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-DEAD-04`](#f-dead-04-17-dead-sdk_int-36-branches-async-task-reflection-and-tips-stubs) | P2 | Dead Code | 17 `< 36` `SDK_INT` checks, `Class.forName("android.os.AsyncTask")`, `pdfparse.jar` stub, and `tips/` are dead on `minSdk = 36` *(full OEM/E-Ink hardware removal tracked in `F-HW-01`..`06`)* | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-3RD-01`](#f-3rd-01-100-unreachable-drag-sort-listview-module-and-legacy-support-v4) | P2 | 3rd-Party | `third-party/drag-sort-listview` (~4,589 LOC) is only referenced by commented-out `CatalogManagerActivity` and pulls `androidx.legacy:legacy-support-v4:1.0.0` | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-3RD-04`](#f-3rd-04-broken-android-filechooser-under-scoped-storage) | P2 | 3rd-Party | `third-party/android-filechooser` (~5,100 LOC) traverses `/sdcard` via `java.io.File` (`AsyncTask` + `ProgressDialog`), failing under Scoped Storage and letting users break `BookPathOption` | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-BLD-06`](#f-bld-06-api-dependency-leakage-and-missing-version-catalog) | P2 | Build | `:app` declares 9 `api project(...)` dependencies, library modules leak internal dependencies via `api`, and root build lacks `gradle/libs.versions.toml` | Epic 5 | [`T20`](tasks/T20-prune-dead-subsystems-jars-and-legacy-shims.md) |
| [`F-UI-01`](#f-ui-01-deprecated-androidpreferencepreferenceactivity) | P2 | UI Framework | `ZLPreferenceActivity` (`PreferenceActivity`, `EditBookInfoActivity`) uses `android.preference.*` (deprecated API 29) | Epic 5 | [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-UI-02`](#f-ui-02-12-deprecated-listactivity-subclasses) | P2 | UI Framework | 12 screens (`TOCActivity`, `TreeActivity`/`LibraryActivity`, `CancelActivity`, etc.) extend `android.app.ListActivity` (deprecated API 30) | Epic 5 | [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-UI-03`](#f-ui-03-deprecated-tabhost-and-tabwidget-in-bookmarks) | P2 | UI Framework | `BookmarksActivity` and `EditBookmarkActivity` use `TabHost`/`TabWidget` (deprecated API 30) | Epic 5 | [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-UI-04`](#f-ui-04-static-cross-thread-progressdialog-in-uiutil) | P2 | UI / Leak | `UIUtil.java:36,100` holds a `static ProgressDialog ourProgress` across threads (deprecated API 26; `WindowLeaked`/`BadTokenException` hazard) | Epic 5 | [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-UI-05`](#f-ui-05-obsolete-pre-hc-resource-qualifiers-and-manifest-screen-attributes) | P2 | UI / Resources | Obsolete `drawable-ldpi`, `layout-large`, `values-xlarge-land`, `values-v11`/`v14`, `<supports-screens>`, and `android:installLocation="auto"` remnants across `:app`, `:common`, `:AmbilWarna` | Epic 5 | [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-3RD-03`](#f-3rd-03-supertoasts-type_toast-landmine-and-static-activity-leak) | P2 | 3rd-Party | `SuperToast.java:316` uses forbidden `TYPE_TOAST` (crashes if ever called on API 26+), `ManagerSuperActivityToast` holds static `Activity` refs with looper-less `Handler()` | Epic 1 / 5 | [`T08`](tasks/T08-sdk36-edge-to-edge-and-cutout-insets.md), [`T21`](tasks/T21-modernize-deprecated-ui-components.md) |
| [`F-HW-01`](#f-hw-01-obsolete-devicetype-nook-e-ink-and-kindle-fire-1st-gen-branches) | P2 | Legacy HW | `DeviceType`, `EInkUtil`, `EInkOptions`, `Nook2Util`, `keymap-nook.xml`, `KINDLE_FIRE_1ST_GENERATION`, 4 `hasStandardSearchDialog()` branches, and `eink` nodes in 36 locale XMLs | Epic 5 | [`T23`](tasks/T23-remove-legacy-hardware-and-ant-remnants.md) |
| [`F-HW-02`](#f-hw-02-yotaphone-dual-screen-leftovers) | P2 | Legacy HW | `DeviceType.YOTA_PHONE`, `FBReaderIntents.Action.SWITCH_YOTA_SCREEN`, `<base screen="Yota">` in `styles.xml`, and `yota*` nodes across 36 locale XMLs | Epic 5 | [`T23`](tasks/T23-remove-legacy-hardware-and-ant-remnants.md) |
| [`F-HW-03`](#f-hw-03-capacitive-button-backlight-option-and-froyo-reflection) | P2 | Legacy HW | `SAMSUNG_GT_S5830` `hasButtonLightsBug()`, `DisableButtonLightsOption`, `setButtonLight()` (`attrs.buttonBrightness` + `@TargetApi(FROYO)`), and `disableButtonLights` in 36 locale XMLs | Epic 5 | [`T23`](tasks/T23-remove-legacy-hardware-and-ant-remnants.md) |
| [`F-HW-04`](#f-hw-04-physical-trackball-input-plumbing) | P2 | Legacy HW | Dead physical trackball plumbing: `ZLAndroidWidget.onTrackballEvent()` and `ZLView`/`FBView.onTrackballRotated()` | Epic 5 | [`T23`](tasks/T23-remove-legacy-hardware-and-ant-remnants.md) |
| [`F-HW-05`](#f-hw-05-apache-ant-build-files-commented-abi-flavors-and-min-api-8-plugins) | P2 | Legacy Build | Root `build.xml`, `ant.properties`, `project.properties`, commented-out `arm`/`mips`/`x86` flavors in `:app/build.gradle`, and `min-api="8"`/`"9"` in `plugins.xml` | Epic 5 | [`T23`](tasks/T23-remove-legacy-hardware-and-ant-remnants.md) |
| [`F-HW-06`](#f-hw-06-telephonymanager-sim-network-country-lookup-and-unused-imports) | P2 | Legacy HW | `ZLAndroidLibrary.defaultLanguageCodes()` queries `TelephonyManager` SIM/network country ISO (unreliable on tablets/Wi-Fi); unused `TelephonyManager` import in `PackageUtil.java` | Epic 5 | [`T23`](tasks/T23-remove-legacy-hardware-and-ant-remnants.md) |
| [`F-UX-01`](#f-ux-01-folder-tree-biblioteca-buried-at-bottom-of-roottree) | P3 | UX Backlog | `RootTree.java:44` adds `FileFirstLevelTree` (`Biblioteca` subfolders) last instead of first (`TODO_aplicatii.romanesti.txt` #4) | Epic 5 | [`T22`](tasks/T22-reader-and-library-ux-enhancements.md) |
| [`F-UX-02`](#f-ux-02-tapping-a-book-in-library-detours-through-bookinfoactivity) | P3 | UX Backlog | `LibraryActivity.java:133` opens `BookInfoActivity` on tap instead of opening the book directly (`TODO_aplicatii.romanesti.txt` #6) | Epic 5 | [`T22`](tasks/T22-reader-and-library-ux-enhancements.md) |
| [`F-UX-03`](#f-ux-03-no-system-dark-mode-sync-for-default-colorprofile) | P3 | UX Backlog | `ViewOptions.java:68` always defaults to `ColorProfile.DAY` regardless of Android system Dark Theme (`TODO_aplicatii.romanesti.txt` #2) | Epic 5 | [`T22`](tasks/T22-reader-and-library-ux-enhancements.md) |
| [`F-UX-04`](#f-ux-04-hardcoded-ffffff-text-color-across-22-xml-layouts) | P3 | UX / Theme | 22 XML layouts in `fbreader/app/src/main/res/layout/` hardcode `android:textColor="#FFFFFF"`, risking white-on-white text under light Material/AppCompat themes | Epic 5 | [`T22`](tasks/T22-reader-and-library-ux-enhancements.md) |
| [`F-OBS-01`](#domain-10-zero-bloat-observability-symbols--crash-diagnostics-f-obs-) | **P1** | Symbols / Build | `native-debug-symbols.zip` ships `SYMBOL_TABLE` only (no DWARF line numbers) + stale `armeabi-v7a`/`x86` `.sym` files; `dockerbuild.sh` does not yet archive R8 `mapping.txt` | Epic 6 | [`T24`](tasks/T24-full-native-debug-symbols-and-symbol-hygiene.md) |
| [`F-OBS-02`](#domain-10-zero-bloat-observability-symbols--crash-diagnostics-f-obs-) | **P1** | Native / Perf | Disabled `ZLLogger` calls in `JniEnvelope.cpp` still allocate/copy strings & scan for `%` before checking registration; dead `CSS-SELECTOR` registered in `StyleSheetParser.cpp` | Epic 6 | [`T25`](tasks/T25-zero-overhead-native-logging-fastpath.md) |
| [`F-OBS-03`](#domain-10-zero-bloat-observability-symbols--crash-diagnostics-f-obs-) | **P1** | Crash Reporting | `UncaughtExceptionHandler` only set in `Activity.onCreate()`, known `CRASH` routes drop `STACKTRACE`, `BugReportActivity`/`BookReadingErrorActivity` lack SDK/ABI/thread metadata & `ActivityNotFoundException` fallback | Epic 6 | [`T26`](tasks/T26-harden-crash-reporting-and-diagnostics.md) |
| [`F-OBS-04`](#domain-10-zero-bloat-observability-symbols--crash-diagnostics-f-obs-) | P2 | Logging | Silent catches in `SQLiteBooksDatabase` (`executeAsTransaction`, `getHash`, `setHash`), null-DB silence in `BookSearchHintProvider`, `System.err`/`.printStackTrace()` in live core paths, and `DragSortTracker` file write | Epic 6 | [`T27`](tasks/T27-fix-silent-catches-and-unstructured-logs.md) |
| [`F-OBS-05`](#domain-10-zero-bloat-observability-symbols--crash-diagnostics-f-obs-) | **P1** | Privacy / Crash | `INTERNET` permission tradeoff for remote crash reporting vs Play Vitals + zero-permission local crash/exit history (`ADR-0004` preserved) | Epic 6 | [`T26`](tasks/T26-harden-crash-reporting-and-diagnostics.md) |

*(Note: Total cataloged items = **73 granular findings** grouped across 10 technical domains, 100% mapped to Tasks `T01`–`T27`.)*

---

## Detailed Technical Findings by Domain

### Domain 1: Testing & Verification Gaps (`F-TST-*`)

#### `F-TST-01`: Zero Unit or Instrumented Tests Across All 11 Modules
- **Severity**: P0 (Foundational Blocker) | **Task**: [`T01`](tasks/T01-test-harness-and-contract-verifier.md) | **ADR**: [ADR-0009](adr/0009-automated-verification-and-contract-testing.md)
- **Locations**: All 11 subprojects (`fbreader/*`, `third-party/*`) have no `src/test/` or `src/androidTest/` directories and no test dependencies (`junit`, `robolectric`, `androidx.test`).
- **Impact**: High-risk state transitions (`SQLiteBooksDatabase` `v42` / `updateTables41()` migrations, `BundledBooksSyncManager` manifest diffing & pruning, `ZLFile.createFileByPath()` colon archive parsing, JNI `AndroidUtil::init` under R8) have zero automated regression guards.

#### `F-TST-02`: No Automated Play Store Binary Contract Gate for 13 Apps
- **Severity**: P0 (Foundational Blocker) | **Task**: [`T01`](tasks/T01-test-harness-and-contract-verifier.md) | **ADR**: [ADR-0009](adr/0009-automated-verification-and-contract-testing.md)
- **Locations**: `scripts/build_all_molitfelnic_based.sh`, `scripts/dockerbuild.sh`
- **Impact**: Nothing mechanically verifies that built APKs/AABs preserve each of the 13 Play Store apps' immutable `applicationId`, exported `MAIN`/`LAUNCHER` component FQN, `<provider>` authority, monotonic `versionCode`, 16 KB ELF page alignment, 64-bit-only ABIs, and zero-permission manifest contract (which allowed the July 2025 `cc59d367b` reverse-merge incident to go unnoticed for a month).

---

### Domain 2: Android 16+ (`SDK 36+`) Runtime & UI Regressions (`F-SDK-*`)

#### `F-SDK-01`: Predictive Back Breaks Library Subfolders and Reader Back Actions
- **Severity**: P0 | **Task**: [`T07`](tasks/T07-sdk36-predictive-back-navigation.md) | **ADR**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Locations**: `fbreader/app/src/main/AndroidManifest.xml`, `TreeActivity.java:105-123`, `FBReaderMolitfelnic.java:935-942`, `ZLAndroidWidget.java:460-505`, `ShowCancelMenuAction.java:37-59`, `PreferenceActivity.java:740-752`
- **Root Cause**: `android:enableOnBackInvokedCallback` is omitted, so on `targetSdk >= 36` Android enables Predictive Back by default and **stops dispatching `KeyEvent.KEYCODE_BACK` (`onKeyDown`/`onKeyUp`) and `Activity.onBackPressed()`**.
- **Impact**:
  1. In `LibraryActivity` (`TreeActivity`), swiping Back inside any subfolder (`Slujbe/`, `Biblia/`, `Colinde/`) exits the entire Library screen instead of popping `myHistory` to the parent folder.
  2. In `FBReaderMolitfelnic`, swiping Back fails to close active `PopupPanel`s (`NavigationPopup`, `TextSearchPopup`, `SelectionPopup`), fails to call `Reader.jumpBack()` after tapping a footnote/TOC link, and skips `CancelActivity`.
  3. `PreferenceActivity` still exposes `backKeyLongPressAction`, which does not exist under Android gesture navigation.

#### `F-SDK-02`: Mandatory Edge-to-Edge and Display Cutout Overlap Across All Screens
- **Severity**: P0 | **Task**: [`T08`](tasks/T08-sdk36-edge-to-edge-and-cutout-insets.md) | **ADR**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Locations**: `FBReaderMolitfelnic.java:231,259-280`, `ZLAndroidWidget.java:234-292`, `ViewOptions.java:56-59`, `PopupPanel.java`, `res/layout/{book_info,bookmarks,navigation_panel,selection_panel,search_panel}.xml`, `TOCActivity.java:53`, `TreeActivity.java:56-61`
- **Root Cause**: There are **0 occurrences** of `WindowInsets`, `WindowInsetsController`, `DisplayCutout`, or `fitsSystemWindows` across all 11 modules. Android 16 (`targetSdk 36`) removes `windowOptOutEdgeToEdgeEnforcement` and forces `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`.
- **Impact**:
  - `ZLAndroidWidget` defaults `TopMargin = 0` and `BottomMargin = 4` px, rendering the top 1–2 lines of book text directly underneath punch-hole/notch cameras and drawing book text/footer behind system bars when `ShowStatusBarOption == true`.
  - `BookInfoActivity` (`book_info.xml:9-52`) places its bottom `"Open"` / `"Edit"` / `"Reload"` buttons at `y = bottom` directly behind the system navigation bar.
  - `BookmarksActivity` (`bookmarks.xml:14-19`) renders its top `TabWidget` tabs under the status bar and camera cutout.
  - `TOCActivity` (`FEATURE_NO_TITLE`) renders top/bottom chapter rows behind status/cutout/navigation bars.

#### `F-SDK-03`: `FileUriExposedException` Crash on "Share Book"
- **Severity**: P0 | **Task**: [`T05`](tasks/T05-share-book-fileprovider-fix.md) | **ADR**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md)
- **Locations**: `FBUtil.java:44-51`, `MenuData.java:49`, `LibraryActivity.java:214`
- **Root Cause**: Because [ADR-0002](adr/0002-app-private-storage-and-bundled-epub-sync.md) extracted bundled EPUBs to `<filesDir>/Books/` (`ZLPhysicalFile`), `book.File.getPhysicalFile() != null` is now `true` for every book, exposing `"Share book"`. Tapping it executes `Uri.fromFile(file.javaFile())`, immediately crashing with an uncaught `android.os.FileUriExposedException`.

#### `F-SDK-04`: Orientation Locks Ignored on `sw >= 600dp` & Stale Cached `DisplayMetrics` on Foldables
- **Severity**: P1 | **Task**: [`T19`](tasks/T19-adaptive-windowmetrics-and-reader-toolbar.md) | **ADR**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Locations**: `SetOrientationAction.java:30-45`, `OrientationUtil.java:25-48`, `MenuData.java:52-62`, `ZLAndroidLibrary.java:108-131`, `ViewOptions.java:43-69`
- **Root Cause & Impact**:
  - Android 16 ignores `setRequestedOrientation` on screens with `smallestScreenWidthDp >= 600dp`, making the 6-item `"Screen orientation"` reader submenu a broken no-op on tablets, unfolded foldables, and desktop windows.
  - `ZLAndroidLibrary.getMetrics()` caches `ApplicationContext.getResources().getDisplayMetrics()` forever in `myMetrics`; unfolding a foldable or resizing a multi-window split leaves `ViewOptions` (`TwoColumnView`, margins, DPI) stuck on launch-screen metrics instead of live Activity `WindowMetrics`.

#### `F-SDK-05`: Triple `System.gc()` on UI Thread, `RGB_565` Banding, `0px` Resize Crash & Gingerbread Options Menu
- **Severity**: P1 | **Task**: [`T19`](tasks/T19-adaptive-windowmetrics-and-reader-toolbar.md) | **ADR**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Locations**: `BitmapManagerImpl.java:40-72`, `ZLAndroidWidget.java:268,298-317`, `FBReaderMolitfelnic.java:231,403,822`, `ShowMenuAction.java:31`
- **Root Cause & Impact**:
  - `BitmapManagerImpl.setSize(w, h)` calls `System.gc(); System.gc(); System.gc();` synchronously on the UI render thread on every `(w, h)` change during freeform/split-screen dragging, allocates legacy 16-bit `Bitmap.Config.RGB_565` without checking `w > 0 && h > 0` (`IllegalArgumentException` if collapsed to `0`), and `ZLAndroidWidget.onDrawStatic()` passes `onDraw`'s transient `Canvas` reference to background `PrepareService.execute(...)`.
  - `FBReader` uses `requestWindowFeature(Window.FEATURE_NO_TITLE)` + `Activity.openOptionsMenu()`, relying on Gingerbread's hidden bottom options panel, which already broke on Android 14 (`49e5ec3e3`) and fails on modern OEM/desktop windowing.

#### `F-SDK-06`: Deprecated System UI Flags & Leaking 2500ms Looper-Less `Handler`
- **Severity**: P1 | **Task**: [`T08`](tasks/T08-sdk36-edge-to-edge-and-cutout-insets.md)
- **Locations**: `FBReaderMolitfelnic.java:259-280,506-533,863`, `ImageViewActivity.java:56-77,115-143`
- **Root Cause & Impact**: Uses deprecated `FLAG_FULLSCREEN`, `FLAG_FORCE_NOT_FULLSCREEN`, `SYSTEM_UI_FLAG_IMMERSIVE_STICKY`, and instantiates `new Handler()` (deprecated looper-less constructor) inside `onWindowFocusChanged`, posting a 2500ms anonymous `Runnable` capturing `this` that is never removed in `onStop()`/`onDestroy()`.

#### `F-SDK-07`: Broken External EPUB Opening Under Scoped Storage
- **Severity**: P1 | **Task**: [`T17`](tasks/T17-saf-external-book-import.md) | **ADR**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md)
- **Locations**: `FBReaderMolitfelnic.java:141-145`, `AndroidManifest.xml:98-160`
- **Root Cause & Impact**: `FBReaderMolitfelnic.openBook()` calls `data.getPath()` on incoming Intent URIs, which fails for modern `content://` URIs from Files/Downloads/Gmail/Telegram, and there is no zero-permission SAF (`ACTION_OPEN_DOCUMENT`) import flow into `<filesDir>/Books/Imported/`.

---

### Domain 3: Manifest, Permissions, Security & Multi-Process IPC (`F-MAN-*`, `F-IPC-*`)

#### `F-MAN-01`: Unused `POST_NOTIFICATIONS` Dangerous Permission
- **Severity**: P0 | **Task**: [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) | **ADR**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md)
- **Locations**: `fbreader/app/src/main/AndroidManifest.xml:15`, `AppNotifier.java:74`
- **Root Cause & Impact**: Added during 2023 SDK 33 testing (`54650889d`). No active feature posts notifications (`SyncService` and `BookDownloaderService` are disabled, and `AppNotifier` constructs `NotificationCompat.Builder` without a `NotificationChannel` ID, which silently fails on API 26+ anyway). Keeping `POST_NOTIFICATIONS` pollutes Play Store permission declarations.

#### `F-MAN-02`: Legacy `package="..."` Attributes in Third-Party Manifests
- **Severity**: P1 | **Task**: [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md)
- **Locations**: `third-party/AmbilWarna/AndroidManifest.xml:2`, `third-party/android-filechooser/code/AndroidManifest.xml:8`
- **Impact**: Deprecated/disallowed by AGP 9+ when `namespace` is configured in `build.gradle`.

#### `F-MAN-03`: Invalid `android:launchMode="singleTask"` on `<service>` Elements
- **Severity**: P2 | **Task**: [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md)
- **Locations**: `fbreader/app/src/main/AndroidManifest.xml:53,191,196` (`ApiService`, `LibraryService`, `ConfigService`). `launchMode` is only valid on `<activity>`.

#### `F-MAN-04`: Exported `fbreader-action://` Scheme Allows External Action Execution
- **Severity**: P0 | **Task**: [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) | **ADR**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md)
- **Locations**: `fbreader/app/src/main/AndroidManifest.xml:86-90`, `FBReaderMolitfelnic.java:418-420`
- **Root Cause & Impact**: Because the `LAUNCHER` activity must be `android:exported="true"`, attaching `<action android:name="android.intent.action.VIEW"/> <data android:scheme="fbreader-action"/>` allows any unprivileged third-party app on the device to execute arbitrary internal `myFBReaderApp.runAction(...)` commands via `Intent.ACTION_VIEW`.

#### `F-IPC-01`: Live `bindService` and `startService` Calls to Commented-Out Ghost Services
- **Severity**: P0 | **Task**: [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md)
- **Locations**: `FBReaderMolitfelnic.java:96,210,592,684,719`, `LibraryService.java:448,457`, `SyncOperations.java:30-43`, `AndroidManifest.xml:193-200,409`
- **Root Cause & Impact**: `DataService` and `SyncService` are commented out in `AndroidManifest.xml`, yet every cold start and `onResume`/`onPause` executes `bindService(DataService)` and `context.startService(SyncService)` (inside an async `Config.runOnConnect` callback, which would throw `BackgroundServiceStartNotAllowedException` if `SyncService` were ever active).

#### `F-IPC-02`: Internal Sync Receiver Registered with `RECEIVER_EXPORTED`
- **Severity**: P0 | **Task**: [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) | **ADR**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md)
- **Locations**: `FBReaderMolitfelnic.java:617,626`
- **Impact**: `mySyncUpdateReceiver` is registered with `RECEIVER_EXPORTED` for internal event `FBReaderIntents.Event.SYNC_UPDATED`, allowing external apps to spoof sync refresh broadcasts (`ACTION_BATTERY_CHANGED` at line 617 can also safely use `RECEIVER_NOT_EXPORTED`).

#### `F-IPC-03`: Unscoped Global Implicit Broadcasts in `SQLiteConfig` & `ApiServerImplementation`
- **Severity**: P0 | **Task**: [`T06`](tasks/T06-ipc-manifest-and-ghost-service-hardening.md) | **ADR**: [ADR-0004](adr/0004-zero-permission-offline-privacy-posture.md)
- **Locations**: `SQLiteConfig.java:165-171`, `ApiServerImplementation.java:43-47`
- **Root Cause & Impact**: `sendBroadcast(new Intent(FBReaderIntents.Event.CONFIG_OPTION_CHANGE)...)` and `sendBroadcast(new Intent(FBReaderIntents.Action.API_CALLBACK)...)` omit `.setPackage(FBReaderIntents.DEFAULT_PACKAGE)`, leaking every option key/value mutation and reader lifecycle event globally to all apps on the device and failing delivery to `RECEIVER_NOT_EXPORTED` receivers across Android 14+ restrictions.

#### `F-IPC-04`: 8-Process Dalvik Split Wastes 60–120 MB RAM and Forks 5 Zygote VMs
- **Severity**: P1 | **Task**: [`T18`](tasks/T18-consolidate-multiprocess-and-sync-config.md) | **ADR**: [ADR-0007](adr/0007-multi-process-consolidation.md)
- **Locations**: `fbreader/app/src/main/AndroidManifest.xml` (`:libraryService`, `:configService`, `:library`, `:bookmarks`, `:networkLibrary`, `:imageView`, `:error`, `:crash`)
- **Impact**: Navigating Reader -> Library -> Bookmarks -> Settings forks 5 separate ART VM processes (`:networkLibrary` hosts **only** `PreferenceActivity`!), running `ZLAndroidApplication.onCreate()` 5 times (`:configService` even binds a `ConfigShadow` client to itself!).

#### `F-IPC-05`: Async `ConfigShadow` Cold-Read Bugs & `FBReader` Self-Restart Loop
- **Severity**: P1 | **Task**: [`T18`](tasks/T18-consolidate-multiprocess-and-sync-config.md) | **ADR**: [ADR-0007](adr/0007-multi-process-consolidation.md)
- **Locations**: `ImageViewActivity.java:43-44`, `RootTree.java:41`, `ConfigShadow.java:108-127`, `FBReaderMolitfelnic.java:229,482-490`
- **Impact**:
  - `ImageViewActivity` (`:imageView`) reads `ShowStatusBarOption.getValue()` during field initialization before `:configService` connects, catching `NotAvailableException` and permanently ignoring the user's setting.
  - Because `PreferenceActivity` runs in `:networkLibrary`, toggling `ShowStatusBar` updates `:networkLibrary`'s `SharedPreferences("fbreader.ui")` while leaving `main`'s in-memory `SharedPreferences` stale; returning to `FBReaderMolitfelnic` triggers `finish(); startActivity(new Intent(this, FBReaderMolitfelnic.class));` (destroying and recreating the reader with a blank Intent!).

#### `F-IPC-06`: XML-over-Binder 1 MB Limit & Silently Swallowed `TransactionTooLargeException`
- **Severity**: P1 | **Task**: [`T18`](tasks/T18-consolidate-multiprocess-and-sync-config.md) | **ADR**: [ADR-0007](adr/0007-multi-process-consolidation.md)
- **Locations**: `SerializerUtil.java:27-126`, `BookCollectionShadow.java:629-637`
- **Impact**: Books and bookmarks are serialized to verbose XML strings over the 1 MB shared Binder mmap buffer; if a large corpus (`BibliotecaOrtodoxa`, `Mineiele`) or large bookmark set exceeds 1 MB, `BookCollectionShadow.listCall()` catches `Exception` and silently returns `Collections.emptyList()`, making the user's library or bookmarks appear empty.

---

### Domain 4: Native C++/NDK & JNI Layer (`F-NAT-*`)

#### `F-NAT-01`: Dead 32-Bit ABIs Bloat APK by `4.08 MiB` and Double NDK Build Time *(16 KB Page Size Verified PASS)*
- **Severity**: P0 | **Task**: [`T03`](tasks/T03-sdk36-baseline-and-64bit-abis.md) | **ADR**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Locations**: `fbreader/app/build.gradle:170`, `fbreader/{app,text-formats,zip-amse}/src/main/jni/Application.mk`
- **Verified Measurements**:
  - **16 KB Page Alignment**: Verified **PASS** across all 64-bit `.so` files (`PT_LOAD p_align = 0x4000`, uncompressed APK ZIP offsets `% 16384 == 0`, zero prebuilt `.so` in any JAR).
  - **32-Bit Dead Weight**: `armeabi-v7a` (`1.52 MiB`) + `x86` (`2.56 MiB`) = **`4.08 MiB` (`43.6%`)** in fat APKs and **`1.27 MiB` (`47.5%`)** in AABs — 100% unreachable on Android 15/16+ (`minSdk >= 36`) and doubling NDK compile time across 13 apps (`26` wasted NDK ABI builds per release batch).

#### `F-NAT-02`: Bundled 2007 `expat-2.0.1` XML Parser CVEs & Billion Laughs Exposure
- **Severity**: Critical | **Task**: [`T09`](tasks/T09-upgrade-libexpat-and-xml-security.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `fbreader/text-formats/src/main/jni/expat-2.0.1/` (`xmlparse.c:1614-1645`, `expat_config.h:79`), `ZLXMLReaderInternal.cpp:149`
- **Root Cause & Impact**: `expat-2.0.1` (June 2007) compiles `#define XML_DTD 1` and enables `XML_UseForeignDTD(myParser, XML_TRUE)` with zero entity amplification protection (CVE-2013-0340 Billion Laughs DoS) and 15+ years of unpatched integer/heap overflow CVEs (CVE-2009-3560/3720, CVE-2012-0876, CVE-2015-1283 right at `/* FIXME avoid integer overflow */` in `XML_GetBuffer`, CVE-2016-0718, CVE-2019-15903, CVE-2021-46143, CVE-2022-25235/25236/25315, CVE-2024-45490/45491/45492). Critical blocker before opening external user EPUB/FB2 files in Clean Core.

#### `F-NAT-03`: `OleStorage` Unvalidated Sector Shift UB and Stack VLAs
- **Severity**: High | **Task**: [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/doc/OleStorage.cpp:69-70,91,110,146,177`
- **Root Cause & Impact**: `mySectorSize = 1 << OleUtil::getU2Bytes(oleBuf, 0x1e);` shifts signed `1` by an unvalidated 16-bit header field and allocates stack VLAs `char buffer[mySectorSize];` in 4 functions — enabling signed shift UB, stack-clash overflow, and heap OOB reads on crafted `.doc` files.

#### `F-NAT-04`: `HuffDecompressor` Unsigned Underflows & Missing Index Checks
- **Severity**: High | **Task**: [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `fbreader/text-formats/src/main/jni/NativeFormats/common/fbreader/formats/pdb/HuffDecompressor.cpp:63,124,138-145,171`
- **Root Cause & Impact**: Unchecked `endHuffDataOffset - huffDataOffset` underflow, commented-out `codelen == 0` check causing `myBaseTable[(codelen - 1) * 2]` underflow, 3 literal `//TODO need index check` dereferences (`myDicts[dicno]`, `dict[off1]`, `dict[off2]`), and `data[size - num - 1]` underflow on crafted `.mobi`/`.prc` files.

#### `F-NAT-05`: `LineBreaker` Missing JNI Array Bounds and `nullptr` Checks
- **Severity**: High | **Task**: [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `fbreader/app/src/main/jni/LineBreak/LineBreaker.cpp:28-65`
- **Impact**: No checks that `offset + length <= GetArrayLength(data)`, `GetArrayLength(breaks) >= length`, or `Get*ArrayElements != nullptr` (heap corruption if `breaks` is undersized), plus unnecessary copy-back (`0` instead of `JNI_ABORT`) on read-only `dataArray`.

#### `F-NAT-06`: Un-Mutexed 10-Slot Static `z_stream` Table in `DeflatingDecompressor`
- **Severity**: High | **Task**: [`T12`](tasks/T12-retire-deflating-decompressor-jni.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `fbreader/zip-amse/src/main/jni/DeflatingDecompressor/DeflatingDecompressor.cpp:27-82`
- **Root Cause & Impact**: `static z_stream* ourStreams[10] = { 0 };` has **no mutex** (data race / double-free / memory corruption when cover loading and book indexing decompress ZIP entries concurrently in the same process — especially critical once processes are consolidated in `T18`!) and throws `ZipException` if >10 streams open concurrently. Entire `.so` can be cleanly retired using `java.util.zip.Inflater(true)`.

#### `F-NAT-07`: JNI `NewStringUTF` ART Abort, Missing `ExceptionCheck()` & LocalRef Leaks
- **Severity**: High | **Task**: [`T11`](tasks/T11-jni-utf16-strings-and-ref-lifecycle.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `NativeFormats/android/util/{AndroidUtil.cpp:118-122,265-293, JniEnvelope.cpp:58-240}`, `JavaEncodingConverter.cpp:42-125`, `JavaNativeFormatPlugin.cpp:216-222,284`, `JavaFSDir.cpp:61`
- **Root Cause & Impact**:
  - `env->NewStringUTF(str.c_str())` is called directly on raw book metadata/TOC bytes; any 4-byte UTF-8 sequence (emoji / supplementary Unicode) or invalid byte triggers an immediate ART fatal `SIGABRT` (`input is not valid Modified UTF-8`).
  - `AndroidUtil::getEnv()` leaves `JNIEnv *env` uninitialized on `JNI_EDETACHED`; `JniEnvelope` never calls `env->ExceptionCheck()`; `JavaEncodingConverter` stores raw local JNI refs in heap object fields across JNI frames; `JavaNativeFormatPlugin` and `JavaFSDir` leak local refs and evaluate `&data.front()` on empty `std::vector`s.

#### `F-NAT-08`: Missing C++17 Standard, Warning Flags & Hidden Symbol Visibility
- **Severity**: P2 | **Task**: [`T10`](tasks/T10-harden-cpp-parsers-and-compiler-flags.md)
- **Locations**: `fbreader/{app,text-formats,zip-amse}/src/main/jni/{Android.mk,Application.mk}`
- **Impact**: Missing `-std=c++17 -Wall -Wextra -Werror=vla -fvisibility=hidden -Wl,--exclude-libs,ALL` exports all internal `expat`/`liblinebreak`/`ZLibrary` symbols in `.dynsym`, and `libLineBreak-v2.so` links `c++_static` despite using zero C++ stdlib symbols.

---

### Domain 5: Build System, R8 / ProGuard & Release Scripts (`F-BLD-*`, `F-SCR-*`)

#### `F-BLD-01`: `.gitignore` Silently Hides New Files in `fbreader/text-formats/`
- **Severity**: P0 | **Task**: [`T02`](tasks/T02-gitignore-manifest-and-build-hygiene.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Location**: `.gitignore:32` (`fbreader/text-formats/`, added in Dec 2017 commit `607e13180`)
- **Impact**: Verified via `git check-ignore -v`: any new file added under `fbreader/text-formats/` (such as `libexpat 2.6.4+` headers in `T09`) is silently omitted from `git status` / `git add` and destroyed by `git clean -fdx`.

#### `F-BLD-02`: Beta Test SDK Constants Left in Root `build.gradle`
- **Severity**: P0 | **Task**: [`T03`](tasks/T03-sdk36-baseline-and-64bit-abis.md) | **ADR**: [ADR-0005](adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Location**: `build.gradle:44-50` (`globalMinSdkVersion=37`, `globalTargetSdkVersion=37`, `globalCompileSdkVersion="android-38.0-beta2"`)
- **Impact**: Google Play rejects production AAB uploads targeting beta/preview SDKs, and `minSdk = 37` blocks Android 16 (`API 36`) production devices.

#### `F-BLD-03`: R8 Broken by Missing ProGuard Path, `-dontshrink`, and Stale 1.x JNI Rules
- **Severity**: High | **Task**: [`T13`](tasks/T13-fix-proguard-jni-rules-and-enable-r8.md) | **ADR**: [ADR-0008](adr/0008-native-jni-security-expat-upgrade-and-r8-enablement.md)
- **Locations**: `fbreader/app/build.gradle:145-155`, `proguard.cfg:1-105`, `AndroidUtil.cpp:39-206`
- **Root Cause & Impact**:
  1. `:app/build.gradle:154` references `'proguard.cfg'` (`fbreader/app/proguard.cfg`, non-existent) instead of `rootProject.file('proguard.cfg')`.
  2. `proguard.cfg:1-3` sets `-dontshrink -dontobfuscate -dontoptimize` (incompatible with `shrinkResources true`).
  3. `proguard.cfg:87-100` keeps deleted FBReader 1.x classes (`BookModelImpl`, `NativeBookModel`) while omitting `BookModel`, `AbstractBook#getPath`, `FileInfo`, `FileEncryptionInfo`, `SystemInfo`, `FormatPlugin`, `ZLFile#lastModified`, and `Serializable` extras (`FBTree$Key`, `CancelMenuHelper$ActionDescription`), causing `JNI_OnLoad` `ClassNotFoundException` / `NoSuchMethodError` if R8 is turned on without updating `proguard.cfg`.

#### `F-BLD-04`, `F-BLD-05`, `F-BLD-06`: Orphaned JAR, Bogus AIDL Blocks & Dependency Leakage
- **Locations**: `fbreader/common/libs/json-simple-1.1.1.jar` (unreferenced orphan on disk -> `T02`); `:common`, `:resources`, `:text-formats` `build.gradle` (`aidl` enabled with 0 `.aidl` files, `:app` `multiDexEnabled true` -> `T02`); `:app/build.gradle:12-22` (9 `api project(...)` declarations, legacy `buildscript {}`, no `libs.versions.toml` -> `T20`).

#### `F-SCR-01`, `F-SCR-02`, `F-SCR-03`, `F-SCR-04`, `F-SCR-05`: Release Script Bugs & Variant Resource Quirks
- **`F-SCR-01` (`T04`)**: `scripts/build_all_molitfelnic_based.sh:7` builds `Molitfelnic` **twice** when invoked with no arguments (`Molitfelnic` hardcoded + matched by `[A-Z]*`).
- **`F-SCR-02` (`T04`)**: `scripts/dockerbuild.sh:24-29` sets `RELEASE_TYPE="aab"` when passed `apk` and `"apk"` when passed `aab`.
- **`F-SCR-03` (`T04`)**: `scripts/dockerbuild.sh:43-48` runs `git pull` on a working tree already dirtied across 186 files by `molitfelnic_to_any_app.sh`.
- **`F-SCR-04` (`T16`)**: `Apostolul` and `Sinaxar` `.list` files lack trailing newlines, escape spaces as `\ `, and depend on 3 distinct `cp -rfp` behaviors (`file` flattened, `Subdir/` nested, `.` full corpus).
- **`F-SCR-05` (`T16`)**: `molitfelnic_to_any_app_res/BibliotecaOrtodoxa_bibliotecaortodoxa/` contains an unused 2018 snapshot of `layout/`, `layout-large/`, `xml/`, `values/`, `drawable/` directories, and `Triodul`/`_Template` store Krita `*.png.kra` files inside `drawable-*dpi/`.

---

### Domain 6: White-Label Coupling & Clean-Core Decoupling (`F-WL-*`)

Detailed file-by-file in [`docs/HISTORY_AND_DIVERGENCE.md` §3–4](HISTORY_AND_DIVERGENCE.md) and [ADR-0006](adr/0006-clean-core-decoupling-and-zero-mutation-whitelabel-overlays.md):
- **`F-WL-01` (`T15`)**: 334 occurrences of `(?i)molitfelnic` across ~180 files (28 ZLibrary UI classes moved under `...aplicatii/romanesti_molitfelnic/`, `FBReaderMolitfelnic`, `FBReaderApplicationMolitfelnic`, `:app` `namespace`, and 5 accidental global-regex fossils like `FBReaderMolitfelnic.ORG`).
- **`F-WL-02` (`T15`, `T16`)**: **Launcher Shortcut Contract**: 12 Play Store apps have `FBReader<Camel>` pinned in users' launcher databases, whereas `BibliotecaOrtodoxa_bibliotecaortodoxa` and Clean Core use `FBReader` directly (where an `<activity-alias>` named `FBReader` would collide with `<activity android:name="...FBReader">`). Solved cleanly via conditional `src/whitelabelAlias/AndroidManifest.xml`.
- **`F-WL-03` (`T14`)**: `BookSearchHintProvider.java:35` initializes `sURIMatcher` in `<clinit>` instead of `attachInfo(Context, ProviderInfo)`.
- **`F-WL-04` (`T14`)**: 5 Java files (`PluginApi`, `network/Util`, `TipsActivity`, `TreeActivity`, `LocalLibrarySearchActivity`) hardcode `android.mfbreadermolitfelnic.action.*` outside `FBReaderIntents`.
- **`F-WL-05` & `F-WL-06` (`T14`)**: Forced `ro_RO` locale (3 files), `//getFirstFileBookReplaceTOKEN` (`BookUtil.java:49`), hardcoded Romanian strings (`BundledBooksSyncManager`, `searchable.xml`), `aplicatii.romanesti@gmail.com` / `bibliotecaortodoxa.ro` (`BugReportActivity`, `BookReadingErrorActivity`, `en.xml`, `ro.xml`), commented-out menus/settings (`MenuData`, `PreferenceActivity`), and opinionated reader defaults (`byFlick`, `1.5x` font size, brightness `75`).
- **`F-WL-07` (`T16`)**: In-place 186-file `perl` + `git mv` working-tree mutation instead of clean `-Pbrand=<App>` `build/generated/whitelabel/<App>/` overlays reusing NDK `.so` outputs.

---

### Domain 7: Dead Subsystems & Third-Party Module Debt (`F-DEAD-*`, `F-3RD-*`)

- **`F-DEAD-01` (`T20`)**: `DataService` (`org.geometerplus.android.fbreader.httpd.*` + `nanohttpd-2.0.5.jar`) is commented out in manifest, lacks `INTERNET` permission (`SocketException: EACCES`), and had zero readers other than dead `OpenVideoAction` and unused `getCoverUrl`.
- **`F-DEAD-02` (`T20`)**: ~150 files in `network/` & `sync/` + `useLibrary 'org.apache.http.legacy'` + `httpmime-4.2.5.jar` + `json-simple:1.1.1` + `SQLiteCookieDatabase` are unreachable.
- **`F-DEAD-03` (`T20`)**: `LingvoIntegration_2.5.2.12.jar` and `open-dictionary-api-1.2.1.jar` cannot discover apps on API 30+ (missing `<queries>`, `OpenDictionaryActivity` commented out); replaceable by native `Intent.ACTION_PROCESS_TEXT`.
- **`F-DEAD-04` (`T20`)**: 17 `< 36` `SDK_INT` branches, `Class.forName("android.os.AsyncTask")`, `pdfparse.jar`, and `tips/` are dead on `minSdk = 36` *(full OEM/E-Ink hardware removal is tracked in Domain 9 `F-HW-01`..`06` -> `T23`)*.
- **`F-3RD-01` (`T20`)**: `third-party/drag-sort-listview` (~4,589 LOC) is 100% dead (only referenced by commented-out `CatalogManagerActivity`) and pulls `androidx.legacy:legacy-support-v4:1.0.0`.
- **`F-3RD-02` (`T02`, `T21`)**: `third-party/AmbilWarna` (298 LOC, live) has unused `import android.util.FloatMath;`, deprecated `removeGlobalOnLayoutListener`, `onDraw` shader allocations, and missing accessibility/performClick.
- **`F-3RD-03` (`T08`, `T21`)**: `third-party/SuperToasts` (~5,600 LOC) contains forbidden `WindowManager.LayoutParams.TYPE_TOAST` in unused `SuperToast.java:316`, static `Activity` reference leaks in `ManagerSuperActivityToast`, looper-less `Handler()`, and missing bottom `WindowInsets`.
- **`F-3RD-04` (`T20`)**: `third-party/android-filechooser` (~5,100 LOC) browses `/sdcard` via `java.io.File` (`AsyncTask` + `ProgressDialog`), which fails under Scoped Storage without storage permissions and lets users corrupt `BookPathOption` in Settings.

---

### Domain 8: Deprecated UI Framework & UX Backlog (`F-UI-*`, `F-UX-*`)

- **`F-UI-01` (`T21`)**: `ZLPreferenceActivity` extends deprecated `android.preference.PreferenceActivity` (API 29).
- **`F-UI-02` (`T21`)**: 12 classes extend deprecated `android.app.ListActivity` (API 30).
- **`F-UI-03` (`T21`)**: `BookmarksActivity` & `EditBookmarkActivity` use deprecated `TabHost`/`TabWidget` (API 30).
- **`F-UI-04` (`T21`)**: `UIUtil.java:36,100` stores a `static ProgressDialog ourProgress` across threads (deprecated API 26, window leak hazard).
- **`F-UI-05` (`T21`)**: Obsolete pre-Honeycomb/ICS resource qualifiers & manifest screen attributes: `drawable-ldpi` (`:app`, `:AmbilWarna`), `layout-large` (`:app`), `values-xlarge-land` (`:AmbilWarna`), `values-v11`/`values-v14` (`:common`), `<supports-screens>` (`AndroidManifest.xml:14`), and `android:installLocation="auto"` (`AndroidManifest.xml:5`). *(Also skip `drawable-ldpi/` during `T16`'s `prepareBrandAssetsAndRes` icon staging.)*
- **`F-UX-01` (`T22`)**: `RootTree.java:44` places `FileFirstLevelTree` (`Biblioteca` folders) at the bottom instead of top (`TODO_aplicatii.romanesti.txt` #4).
- **`F-UX-02` (`T22`)**: `LibraryActivity.java:133` detours through `BookInfoActivity` on book tap instead of opening the book directly (`TODO_aplicatii.romanesti.txt` #6).
- **`F-UX-03` (`T22`)**: `ViewOptions.java:68` defaults to `ColorProfile.DAY` instead of syncing with Android system Dark Mode (`TODO_aplicatii.romanesti.txt` #2).
- **`F-UX-04` (`T22`)**: 22 XML layouts hardcode `android:textColor="#FFFFFF"`, risking illegible text under light themes.

---

### Domain 9: Legacy OEM Hardware, Physical Input & Ant Remnants (`F-HW-*`)

Full file-by-file inventory and **DO-NOT-DELETE** guardrails (`x86_64`, volume/keyboard/DPad keys, MOBI/AZW3 `EncryptionMethod.KINDLE`) are documented in [`docs/LEGACY_HARDWARE_AUDIT.md`](LEGACY_HARDWARE_AUDIT.md):
- **`F-HW-01` (`T23`)**: `DeviceType.java` (Nook Touch, Nook Classic, Kindle Fire 1st-gen, Samsung GT-S5830), `EInkUtil.java`, `EInkOptions.java`, `Nook2Util.java`, `keymap-nook.xml`, `ZLKeyBindings.java:60-66`, `PreferenceActivity.java:295`, `FBReaderMolitfelnic.java:923`, 4 `hasStandardSearchDialog()` / `SearchDialogUtil` branches (`FBReaderMolitfelnic`, `BookmarksActivity`, `LibraryActivity`, `RunSearchAction`), and `eink` nodes across 36/37 locale XMLs in `fbreader/resources/`.
- **`F-HW-02` (`T23`)**: YotaPhone dual-screen remnants: `DeviceType.YOTA_PHONE`, `FBReaderIntents.Action.SWITCH_YOTA_SCREEN` (`FBReaderIntents.java:51`), `<base screen="Yota" family="PT Sans" fontSize="10"/>` (`styles.xml:4`), and `yota` / `yotaSwitchToBackScreen` / `yotaSwitchToFrontScreen` nodes across 36/37 locale XMLs.
- **`F-HW-03` (`T23`)**: Capacitive button-backlight controls: `DeviceType.hasButtonLightsBug()`, `DisableButtonLightsOption` (`ZLAndroidLibrary.java:48,54`), `setButtonLight()`/`setButtonLightInternal()` using `attrs.buttonBrightness` + `@TargetApi(FROYO)` (`FBReaderMolitfelnic.java:601-603,700-702,942-953`), `PreferenceActivity.java:293`, and `disableButtonLights` nodes across 36/37 locale XMLs.
- **`F-HW-04` (`T23`)**: Physical trackball input plumbing: `ZLAndroidWidget.onTrackballEvent()` (`lines 325-331`) and `ZLView`/`FBView.onTrackballRotated()` (`ZLView.java:75`, `FBView.java:334-345`).
- **`F-HW-05` (`T23`)**: Apache Ant build remnants (`build.xml`, `ant.properties`, `project.properties`), commented-out `arm`/`armv7a`/`arm64v8a`/`x86`/`x8664`/`mips` flavor blocks in `fbreader/app/build.gradle:172-213`, and `min-api="8"`/`"9"` entries in `fbreader/app/src/main/assets/default/plugins.xml`. *(Scheduled in Epic 5 after `T16` retires `molitfelnic_to_any_app.sh`.)*
- **`F-HW-06` (`T23`)**: `TelephonyManager.getSimCountryIso()`/`getNetworkCountryIso()` lookup in `ZLAndroidLibrary.defaultLanguageCodes()` (`lines 32,137-162`) and unused `import android.telephony.TelephonyManager;` in `PackageUtil.java:32`.

---

### Domain 10: Zero-Bloat Observability, Symbols & Crash Diagnostics (`F-OBS-*`)

*(Added from the 2027-01-02 debugging, symbols, logging overhead, and crash-reporting audit; zero user APK bloat, preserving `ADR-0004` zero-permission posture.)*
- **`F-OBS-01` (`T24`)**: Java/DEX release keeps full `source_file_idx` and `positions` (`minifyEnabled false`), and release APK `.so` files are properly stripped (`1.2 MB` vs `19 MB` for `arm64-v8a/libNativeFormats-v4.so`), **but** `fbreader/app/build/outputs/native-debug-symbols/fatRelease/native-debug-symbols.zip` (`6.4 MB` uncompressed, 10 `.sym` files) contains only `.symtab`/`.strtab` (no `.debug_line`/`.debug_info` DWARF sections despite unstripped `merged_native_libs/fatRelease/` already having them), includes stale `armeabi-v7a`/`x86` `.sym` files from `:text-formats` and `:zip-amse` intermediates, and `scripts/dockerbuild.sh` does not yet archive `mapping.txt` for `T13`.
- **`F-OBS-02` (`T25`)**: `JniEnvelope.cpp` (`lines 70, 115-237`) comments out `registerClass(JNI_LOGGER_CLASS)` yet unconditionally allocates/concatenates two `std::string`s per JNI call and passes them to `ZLLogger::println()` (`android/.../ZLLogger.cpp:24-34`), which copies the string and runs a redundant `%` -> `%%` loop **before** checking `myRegisteredClasses`. `StyleSheetParser.cpp:36` also unconditionally calls `registerClass("CSS-SELECTOR")` with zero active callers using that tag. Coordinates cleanly with `T11` (which adds `ExceptionCheck()` in `JniEnvelope.cpp`).
- **`F-OBS-03` (`T26`)**: `UncaughtExceptionHandler` is registered only in `Activity.onCreate()` (missing `:libraryService`, `:configService`, `Application.onCreate()`, and pre-Activity background crashes), logs via `System.err.println`, drops `STACKTRACE` on matched `Action.CRASH` routes (`FixBooksDirectoryActivity`, `MissingNativeLibraryActivity`), `BugReportActivity` has typo `"has been crached"`, hardcodes `"FBReader"` (coordinates with `T14`), and lacks `SDK_INT`/`SUPPORTED_ABIS`/process/thread/timestamp metadata; `BookReadingErrorActivity` sends only raw `STACKTRACE`; both call `startActivity(sendIntent)` without catching `ActivityNotFoundException`.
- **`F-OBS-04` (`T27`)**: Runtime `Log.*` volume is lean (`fbreader/`: 10 E, 5 I, 5 D, 4 W; `third-party/`: 30 E, 12 W, 3 D), **but** core paths have silent catches in `SQLiteBooksDatabase.java` (`executeAsTransaction:111`, `getHash:1373`, `setHash:1390`), 5 `SQLException` catches to audit in `SQLiteConfig.java`, no null-DB warning in `BookSearchHintProvider.java`, unstructured `System.err.println` in `LibraryService.Observer` (`lines 66,86`) & `ZLAndroidWidget.java:95`, `.printStackTrace()` in `BookCollection.java:496`/`BookCollectionShadow`/`XMLSerializer`, and `DragSortListView.DragSortTracker` writing `dslv_state.txt` to external storage (until `T20` removes the module). *(Dead files carrying most legacy prints are already deleted by `T20`/`T23`.)*
- **`F-OBS-05` (`T26`)**: `android.permission.INTERNET` is a `normal` permission (no runtime popup or Play Store upgrade prompt since Android 6.0 / API 23), **but** re-enabling it changes Play Store "Network access" disclosure, requires Data Safety & `PrivacyPolicy.md` updates if sending crash telemetry, and contradicts `ADR-0004` / `verify_release_contracts.sh`. Recommended path keeps `INTERNET` disabled, combining Play Console Android Vitals (with `T24` `FULL` DWARF symbols) + hardened local crash reports / `ApplicationExitInfo` (`API 30+`, zero permissions) + safe share/clipboard fallback.
