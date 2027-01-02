---
task_id: "T08"
title: "[T08] Implement Mandatory Edge-to-Edge & Display Cutout Safe Insets Across Reader & All Activities"
epic: "Epic 1: SDK 36+ P0 Runtime, UI & Security Fixes"
milestone: "Epic 1: SDK 36+ P0 Runtime & Security Fixes"
priority: "P0"
labels: ["priority:P0-blocker", "epic:1-sdk36", "area:sdk36-ui"]
findings: ["F-SDK-02", "F-SDK-06", "F-3RD-03"]
adrs: ["ADR-0005"]
blocked_by: ["T06", "T07"]
unblocks: ["T14", "T19"]
regime: "molitfelnic-pre-decoupling"
status: "DONE"
---

# [T08] Implement Mandatory Edge-to-Edge & Display Cutout Safe Insets Across Reader & All Activities

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` (`aplicatii.romanesti` fork) — targeting Android 16+ (`minSdk = 36`, `targetSdk = 36+`).
- **Epic 1 Role**: Android 16 (`targetSdk 36`) enforces mandatory Edge-to-Edge and `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` (`windowOptOutEdgeToEdgeEnforcement` was removed in API 36). Currently there are **zero `WindowInsets` or `DisplayCutout` calls anywhere in the 11 modules** (`F-SDK-02`), causing:
  - Book text and footers in `ZLAndroidWidget` (`TopMargin=0`, `BottomMargin=4`) to draw **directly behind punch-hole/notch cameras** and system bars.
  - `BookInfoActivity` bottom `"Open"` / `"Edit"` / `"Reload"` buttons (`res/layout/book_info.xml:9-52`) to sit **directly underneath the 3-button / gesture navigation bar**.
  - `BookmarksActivity` top tabs (`res/layout/bookmarks.xml:14-19`) and `TOCActivity` top/bottom rows to collide with the status bar, camera cutout, and navigation bar.
  - Reader bottom `PopupPanel`s (`NavigationPopup`, `SelectionPopup`, `TextSearchPopup`) and `SuperActivityToast` footnote banners (`F-3RD-03`) to collide with the bottom navigation bar.
  - Deprecated `SYSTEM_UI_FLAG_IMMERSIVE_STICKY` + looper-less `new Handler()` 2500ms anonymous `Runnable` leaks in `FBReaderMolitfelnic` and `ImageViewActivity` (`F-SDK-06`).

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-SDK-02`, `F-SDK-06`, `F-3RD-03`)
  - [`FBReaderMolitfelnic.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/FBReaderMolitfelnic.java), [`ZLAndroidWidget.java`](../../fbreader/app/src/main/java/org/geometerplus/zlibrary/ui/android/aplicatii/romanesti_molitfelnic/view/ZLAndroidWidget.java), [`ImageViewActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/image/ImageViewActivity.java), [`BookInfoActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/library/BookInfoActivity.java), [`BookmarksActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/bookmark/BookmarksActivity.java), [`TOCActivity.java`](../../fbreader/app/src/main/java/org/geometerplus/android/fbreader/TOCActivity.java)
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.
- **White-Label Regime (`molitfelnic` Pre-Decoupling)**: Any new helper class placed inside `zlibrary/ui/android/aplicatii/romanesti_molitfelnic/...` or `org.geometerplus.android.fbreader.util` must follow existing package conventions (`org.geometerplus.android.util.WindowInsetsUtil` in `:common` or `:app` is brand-neutral and needs zero `git mv`!).

## 3. Detailed Implementation Specification

On `minSdk = 36`, Android framework `android.view.WindowInsets`, `android.view.WindowInsetsController`, and `android.graphics.Insets` are 100% native (`API 30+`) — zero heavy external dependencies required!

1. **Create Reusable `WindowInsetsUtil` (`org.geometerplus.android.util.WindowInsetsUtil`)**:
   - Helper methods using platform `WindowInsets` (`WindowInsets.Type.systemBars()`, `WindowInsets.Type.displayCutout()`, `WindowInsets.Type.ime()`):
     - `configureSystemBars(Window window, boolean hideSystemBars)`: calls `window.setDecorFitsSystemWindows(false)`, gets `WindowInsetsController`, sets `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, and hides or shows `WindowInsets.Type.systemBars()`.
     - `applySystemBarPadding(View rootHeaderOrContainer, View scrollableBottomView)` for standard Activities (`BookInfoActivity`, `BookmarksActivity`, `TOCActivity`, `TreeActivity`, `ZLPreferenceActivity`, `CancelActivity`, `EditBookmarkActivity`).
2. **Modernize Immersive Mode & Safe Canvas Insets in `FBReaderMolitfelnic`, `ImageViewActivity` & `ZLAndroidWidget` (`F-SDK-02`, `F-SDK-06`)**:
   - Delete all `FLAG_FULLSCREEN`, `FLAG_FORCE_NOT_FULLSCREEN`, `setSystemUiVisibility(SYSTEM_UI_FLAG_IMMERSIVE_STICKY | ...)`, and the leaking looper-less `new Handler()` 2500ms `Runnable` in `FBReaderMolitfelnic.java:259-280,506-533,863` and `ImageViewActivity.java:56-77,115-143` (if delayed re-hide on focus gain is kept, use `new Handler(Looper.getMainLooper())` with a named `Runnable` canceled in `onPause()`/`onDestroy()`). *(Note: `setButtonLight()`/`attrs.buttonBrightness` in `FBReaderMolitfelnic.java:601-603,700-702,942-953` is dead capacitive-button hardware slated for complete removal in `T23` (`F-HW-03`); do not spend effort modernizing it here.)*
   - Attach `myRootView.setOnApplyWindowInsetsListener(...)`:
     - Compute safe reader insets:
       - When `hideSystemBars == true` (immersive reading): apply `insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout())` (`top`, `bottom`, `left`, `right`) so `ZLAndroidWidget` (`myMainView`) fills the screen background color edge-to-edge while keeping text & `FooterArea` strictly inside the cutout-safe rect! (When `ZLAndroidWidget` insets change, invalidate/reset `BitmapManager` & text pagination cleanly).
       - When `hideSystemBars == false` (`ShowStatusBarOption == true`): apply `Insets.max(cutoutInsets, systemBarInsets)` so status bar and navigation bar never overlap book text or footer.
     - Apply bottom `navigationBars() | displayCutout()` margin/padding to `PopupPanel` (`NavigationPopup`, `SelectionPopup`, `TextSearchPopup`) and `SuperActivityToast` (`third-party/SuperToasts/.../SuperActivityToast.java`) so bottom controls never sit behind the gesture handle or 3-button nav bar.
3. **Fix All Auxiliary Activities & Layouts (`F-SDK-02`)**:
   - **`BookInfoActivity` (`res/layout/book_info.xml`)**: Apply top `statusBars() | displayCutout()` padding to top content and bottom `navigationBars() | displayCutout()` padding to `book_info_button_panel` (`"Open"` / `"Edit"` / `"Reload"` buttons) + horizontal cutout padding in landscape.
   - **`BookmarksActivity` (`res/layout/bookmarks.xml`)**: Apply top `statusBars() | displayCutout()` padding to the root/`TabHost` container so `@android:id/tabs` clears the status bar and punch-hole camera, and bottom `navigationBars()` padding (`clipToPadding="false"`) to bookmark `ListView`s.
   - **`TOCActivity`**: Apply top + bottom + horizontal cutout/system-bar insets (`clipToPadding="false"`) to `getListView()`.
   - **`LibraryActivity` (`TreeActivity`), `ZLPreferenceActivity`, `EditBookmarkActivity`**: Apply bottom `navigationBars() | ime()` and horizontal `displayCutout()` insets (`clipToPadding="false"` on `ListView`s); remove dead `requestWindowFeature(Window.FEATURE_INDETERMINATE_PROGRESS)` in `TreeActivity.java:60`.

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `WindowInsetsEdgeToEdgeTest` (`fbreader/app/src/test/java/org/geometerplus/android/util/WindowInsetsEdgeToEdgeTest.java`) + Instrumented `EdgeToEdgeCutoutAndroidTest`**:
   - Construct a synthetic `WindowInsets.Builder()` with `displayCutout` (`top = 88px`, `left = 0`, `right = 0`, `bottom = 0`) and `systemBars` (`top = 88px`, `bottom = 132px`).
   - Dispatch insets to `WindowInsetsUtil` / `BookInfoActivity` / `BookmarksActivity` / `FBReaderMolitfelnic` root views and assert:
     - `book_info_button_panel` bottom padding `>= 132`.
     - `BookmarksActivity` tabs container top padding `>= 88`.
     - `ZLAndroidWidget` safe area insets `top >= 88` even when immersive fullscreen hides status bars (preventing camera punch-hole text clipping!).
     - Destroying `FBReaderMolitfelnic` leaves zero pending delayed callbacks on `Looper.getMainLooper()`.
2. **Execute Verification Suite**:
   - `analyze_file` on all modified Java and XML layout files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh Molitfelnic fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [x] Zero deprecated `setSystemUiVisibility` / `FLAG_FULLSCREEN` / looper-less `new Handler()` calls remain in `FBReaderMolitfelnic` or `ImageViewActivity`.
- [x] Reader canvas, footer, popups, `BookInfo` buttons, `Bookmarks` tabs, `TOC`, `Library`, and `Preferences` respect `DisplayCutout` and `systemBars` insets across portrait and landscape.
- [x] All unit tests, lint, and binary contract checks pass.
- [x] Task marked `DONE` in `docs/tasks/T08-sdk36-edge-to-edge-and-cutout-insets.md` and `docs/tasks/README.md`.
