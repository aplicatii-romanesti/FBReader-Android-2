---
task_id: "T21"
title: "[T21] Modernize Deprecated UI Framework Surfaces (PreferenceFragmentCompat, RecyclerView, ViewPager2, Snackbar)"
epic: "Epic 5: Dead-Code Pruning, UI Framework Refresh & UX Backlog"
milestone: "Epic 5: Codebase Pruning, UI Refresh & UX Polish"
priority: "P2"
labels: ["priority:P2-medium", "epic:5-cleanup-ux", "area:sdk36-ui"]
findings: ["F-UI-01", "F-UI-02", "F-UI-03", "F-UI-04", "F-UI-05", "F-3RD-02", "F-3RD-03"]
adrs: ["ADR-0005"]
blocked_by: ["T20"]
unblocks: ["T22"]
regime: "clean-core-plus-pbrand"
status: "TODO"
---

# [T21] Modernize Deprecated UI Framework Surfaces (`PreferenceFragmentCompat`, `RecyclerView`, `ViewPager2`, `Snackbar`)

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — bringing UI screens onto supported AndroidX components so the codebase compiles without `-Xlint:deprecation` framework warnings for years to come (`API 36–40+`).
- **Epic 5 Role**: Replaces deprecated Android 2.x/3.x UI framework classes (`android.preference.PreferenceActivity` `F-UI-01`, `android.app.ListActivity` `F-UI-02`, `TabHost`/`TabWidget` `F-UI-03`, `UIUtil`'s static `ProgressDialog` `F-UI-04`), retires `:SuperToasts` (`TYPE_TOAST` landmine & static `Activity` leak `F-3RD-03`), and polishes `:AmbilWarna` (`F-3RD-02`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-UI-01`, `F-UI-02`, `F-UI-03`, `F-UI-04`, `F-UI-05`, `F-3RD-02`, `F-3RD-03`)
  - [`docs/LEGACY_HARDWARE_AUDIT.md`](../LEGACY_HARDWARE_AUDIT.md) (Section 2.6 obsolete resource qualifiers & manifest screen attributes)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **Preserve Edge-to-Edge & Predictive Back**: Every migrated `AppCompatActivity` screen must preserve `T07`'s `OnBackPressedDispatcher` / `OnBackInvokedCallback` behavior and `T08`'s `WindowInsets` safe padding!

## 3. Detailed Implementation Specification

1. **Migrate `ZLPreferenceActivity` (`PreferenceActivity` & `EditBookInfoActivity`) (`F-UI-01`)**:
   - Replace `android.preference.PreferenceActivity` (deprecated API 29) with `AppCompatActivity` hosting `androidx.preference.PreferenceFragmentCompat`, preserving programmatic `ZLOption` preference adapters (`ZLBooleanPreference`, `ZLStringChoicePreference`, `ColorPreference`, font/margin sliders).
2. **Migrate Surviving `ListActivity` Screens to `AppCompatActivity` + `RecyclerView` (`F-UI-02`)**:
   - Migrate active `ListActivity` subclasses (`TOCActivity`, `TreeActivity` / `LibraryActivity`, `CancelActivity`, `Chooser`, `PredefinedImages`, `EditListDialogActivity` / `EditAuthorsDialogActivity` / `EditTagsDialogActivity`) to `AppCompatActivity` + `RecyclerView` (`LinearLayoutManager`, `DiffUtil` / clean `ViewHolder`s).
3. **Migrate `BookmarksActivity` & `EditBookmarkActivity` (`TabHost` -> `TabLayout` + `ViewPager2`) (`F-UI-03`)**:
   - Replace deprecated `TabHost` / `TabWidget` with `ViewPager2` + `TabLayout` ("This book" / "All books" / "Search" tabs).
4. **Eliminate `UIUtil` Static `ProgressDialog` & Retire `:SuperToasts` (`F-UI-04`, `F-3RD-03`)**:
   - Replace `UIUtil.ourProgress` (`static ProgressDialog`) with lifecycle-aware in-window progress overlays (`WeakReference<Activity>` + `!isFinishing() && !isDestroyed()` checks, matching `BundledBooksSyncManager`).
   - Replace `SuperActivityToast` usages (`ProcessHyperlinkAction` footnote/link banner, `SelectionBookmarkAction` confirmation) with a clean 120-line in-Activity bottom banner / Material `Snackbar` (respecting bottom `WindowInsets`), then remove `:SuperToasts` from `settings.gradle` and `third-party/SuperToasts/`!
5. **Polish `:AmbilWarna` (`F-3RD-02`)**:
   - Replace `removeGlobalOnLayoutListener` with `removeOnGlobalLayoutListener`, move `LinearGradient` / `ComposeShader` allocations from `AmbilWarnaKotak.onDraw()` to `onSizeChanged()`, and add `performClick()` + content descriptions for TalkBack accessibility.

6. **Remove Obsolete Pre-Honeycomb/ICS Resource Qualifiers & Manifest Attributes (`F-UI-05`)**:
   - Delete obsolete `drawable-ldpi/` folders in `fbreader/app/src/main/res/` and `third-party/AmbilWarna/src/main/res/`.
   - Fold or remove obsolete `layout-large/` (`:app`), `values-xlarge-land/` (`:AmbilWarna`), and `values-v11/` + `values-v14/` (`:common` — fold any still-used theme/style values into base `values/` since `minSdk = 36`).
   - Remove obsolete `<supports-screens .../>` (`AndroidManifest.xml:14`) and `android:installLocation="auto"` (`AndroidManifest.xml:5`) from `fbreader/app/src/main/AndroidManifest.xml`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `ModernUiActivitiesSmokeTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - Launch `LibraryActivity`, `TOCActivity`, `BookmarksActivity`, `PreferenceActivity`, `CancelActivity`, and `AmbilWarnaDialog`, rotate configuration (`portrait` -> `landscape`), and assert clean lifecycle transitions with zero `WindowLeaked` or `ClassCastException` errors.
   - Assert via static reflection/grep test that **zero** classes in `fbreader/` extend `android.app.ListActivity`, `android.preference.PreferenceActivity`, or reference `android.app.ProgressDialog` / `WindowManager.LayoutParams.TYPE_TOAST`, and that obsolete `drawable-ldpi/`, `values-v11/`, `values-v14/`, `<supports-screens>`, and `android:installLocation` remnants are absent.
2. **Execute Verification Suite**:
   - `./gradlew clean testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [ ] Zero deprecated `PreferenceActivity`, `ListActivity`, `TabHost`, `ProgressDialog`, `:SuperToasts` dependencies, or obsolete `drawable-ldpi`/`values-v11`/`values-v14`/`<supports-screens>`/`installLocation` remnants remain (module count drops from 9 -> 8 modules; update `docs/ARCHITECTURE.md` & `AGENTS.md`).
- [ ] All activity lifecycle & rotation tests, lint, and binary contract checks pass.
- [ ] Task marked `DONE` in `docs/tasks/T21-modernize-deprecated-ui-components.md` and `docs/tasks/README.md`.
