---
task_id: "T19"
title: "[T19] Adaptive Foldable WindowMetrics, ARGB_8888 Render Canvas & Modern Reader Overlay Toolbar"
epic: "Epic 4: Multi-Process Consolidation & Adaptive Large-Screen Modernization"
milestone: "Epic 4: Process Consolidation & Adaptive UI"
priority: "P1"
labels: ["priority:P1-high", "epic:4-process-adaptive", "area:sdk36-ui"]
findings: ["F-SDK-04", "F-SDK-05"]
adrs: ["ADR-0005"]
blocked_by: ["T08", "T18"]
unblocks: ["T20", "T21"]
regime: "clean-core-plus-pbrand"
status: "DONE"
---

# [T19] Adaptive Foldable `WindowMetrics`, `ARGB_8888` Render Canvas & Modern Reader Overlay Toolbar

## 1. Big-Picture Project & Epic Context
- **Project**: `FBReader-Android-2` — adapting the custom 2D book canvas (`ZLAndroidWidget` + `BitmapManagerImpl`) and reader chrome for modern Android 16+ phones, foldables, tablets, split-screen, and desktop windowing.
- **Epic 4 Role**: Resolves five deep Android 16+ adaptive rendering & UI regressions (`F-SDK-04`, `F-SDK-05`):
  1. `ZLAndroidLibrary.getMetrics()` caches `ApplicationContext` `DisplayMetrics` forever, leaving `ViewOptions` (`TwoColumnView`, margins) frozen when unfolding a foldable or resizing split-screen.
  2. `BitmapManagerImpl.setSize(w, h)` invokes **`System.gc()` three times synchronously on the UI render thread** on every resize frame, uses 16-bit `RGB_565` bitmaps (color banding on covers/images), lacks `w > 0 && h > 0` guards (`IllegalArgumentException` on 0px split-screen drag), and `ZLAndroidWidget.onDrawStatic()` leaks the transient UI-thread `Canvas` into background `PrepareService`.
  3. Android 16 ignores `setRequestedOrientation` on large screens (`sw >= 600dp`), leaving the 6-item `"Screen orientation"` submenu broken on tablets/foldables.
  4. `FBReader` still relies on Gingerbread `FEATURE_NO_TITLE` + `Activity.openOptionsMenu()`, which fails or looks broken on modern Android skins and desktop windowing.

## 2. Mandatory Guardrails & Context to Read First
- **Read First**:
  - [`AGENTS.md`](../../AGENTS.md)
  - [`docs/adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md`](../adr/0005-minimum-sdk-36-and-64bit-abi-baseline.md)
  - [`docs/AUDIT_FINDINGS.md`](../AUDIT_FINDINGS.md) (`F-SDK-04`, `F-SDK-05`)
  - `ZLAndroidLibrary.java`, `ViewOptions.java`, `BitmapManagerImpl.java`, `ZLAndroidWidget.java`, `FBReader.java`, `ShowMenuAction.java`, `MenuData.java`
- **Strict Secrets Rule**: **NEVER** read `local.properties`, `local.properties.*`, `*.keystore`, or `*.jks`.

## 3. Detailed Implementation Specification

1. **Live `WindowMetrics` & Foldable `configChanges` Continuity (`F-SDK-04`)**:
   - Update `android:configChanges` on `FBReader` in `AndroidManifest.xml` to include `orientation|keyboardHidden|screenSize|smallestScreenSize|screenLayout|density|uiMode` so folding/unfolding or resizing a window preserves reader state seamlessly without destroying the Activity.
   - Replace cached `myMetrics` in `ZLAndroidLibrary` with live `WindowManager.getCurrentWindowMetrics().getBounds()` + `Configuration.densityDpi` updated on `onConfigurationChanged` / `ZLAndroidWidget.onSizeChanged()`, refreshing responsive two-column layout thresholds cleanly.
   - In `FBReader` / `MenuData` / `SetScreenOrientationAction`: hide or disable orientation lock actions whenever `getResources().getConfiguration().smallestScreenWidthDp >= 600`.
2. **Modernize `BitmapManagerImpl` & `ZLAndroidWidget` Threading (`F-SDK-05`)**:
   - In `BitmapManagerImpl.setSize(int w, int h)`:
     - Delete `System.gc(); System.gc(); System.gc();` (`lines 48-50`)!
     - Guard `final int safeW = Math.max(1, w); final int safeH = Math.max(1, h);` so transient `0`-pixel split-screen states never throw `IllegalArgumentException`.
     - Upgrade `Bitmap.Config.RGB_565` -> `Bitmap.Config.ARGB_8888` (also in `ZLAndroidWidget.drawFooter` `line 268`), recycling or reusing buffers cleanly only when dimensions grow/change.
   - In `ZLAndroidWidget.onDrawStatic(final Canvas canvas)` (`lines 298-317`): **never** access the UI-thread `canvas` inside `myPrepareService.execute(...)`! Prepare the next page `Bitmap` off-thread using `myBitmapManager.getBitmap(ZLView.PageIndex.next)` (which draws onto its own `new Canvas(bitmap)`!) without holding `onDraw`'s hardware `Canvas`.
3. **In-Window Reader Overlay Toolbar / Bottom Action Sheet (`F-SDK-05`)**:
   - Replace `Activity.openOptionsMenu()` in `ShowMenuAction` with an explicit, clean translucent top/bottom reader overlay panel (respecting `WindowInsets` from `T08` and `brand_config.xml` menu items from `T14`: Library, Local Search, TOC, Bookmarks, In-Book Search, Day/Night toggle, Settings, More) that toggles smoothly on menu tap/key and dismisses via `T07`'s Predictive Back stack!

## 4. Mandatory Automated Tests & Verification Gate
1. **Write `AdaptiveCanvasAndToolbarTest.java` (`fbreader/app/src/test/java/...`, Robolectric)**:
   - Resize `BitmapManagerImpl` across `(1080, 2400)` -> `(0, 0)` -> `(2208, 1840)` and assert:
     - Zero `IllegalArgumentException` on `(0, 0)`,
     - Allocated `Bitmap.getConfig() == Bitmap.Config.ARGB_8888`.
   - Simulate `Configuration` with `smallestScreenWidthDp = 411` vs `700` and assert orientation-lock menu items are hidden at `700dp`.
   - Trigger `ShowMenuAction` in `FBReader` and assert the in-window reader overlay toolbar becomes visible and dismisses cleanly on Predictive Back.
2. **Execute Verification Suite**:
   - `analyze_file` on all modified Java and layout XML files.
   - `./gradlew testFatDebugUnitTest :app:lintFatDebug :app:assembleFatDebug`
   - `./scripts/verify_release_contracts.sh CleanCore fbreader/app/build/outputs/apk/fat/debug/app-fat-debug.apk`

## 5. Definition of Done
- [x] Zero synchronous `System.gc()` calls on the render thread; `ARGB_8888` bitmaps with `>= 1px` safety guards; no hardware `Canvas` leaked to `PrepareService`.
- [x] Foldable/multi-window resizes update live `WindowMetrics`, hide orientation locks on `sw >= 600dp`, and display a reliable modern in-window reader overlay toolbar.
- [x] Task marked `DONE` in `docs/tasks/T19-adaptive-windowmetrics-and-reader-toolbar.md` and `docs/tasks/README.md`.
